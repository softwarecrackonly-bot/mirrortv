/*
 * Ported from p3perLTU/wireless-display-receiver (MIT License) tests/java/lt/tvcast/displayreceiver/WfdCapsTest.java.
 * Adapted to JUnit 4 for MirrorTV.
 */
package io.github.jqssun.airplay.miracast;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What the receiver tells a source: it looks like a Samsung TV, claims no HDCP, and answers anything. */
public class WfdCapsTest {
    private static String answer(String asked) { return WfdCaps.describe(asked, 19000); }

    @Test public void everyNameAskedGetsOneLineInOrder() {
        String a = answer("wfd_video_formats\r\nwfd_audio_codecs\r\nwfd_client_rtp_ports");
        String[] lines = a.split("\r\n");
        assertEquals("three lines", 3, lines.length);
        assertTrue(lines[0].startsWith("wfd_video_formats: "));
        assertTrue(lines[1].startsWith("wfd_audio_codecs: "));
        assertTrue(lines[2].startsWith("wfd_client_rtp_ports: "));
    }

    @Test public void hdcpIsNeverClaimed() {
        assertEquals("wfd_content_protection: none\r\n", answer("wfd_content_protection"));
    }

    @Test public void unknownNamesAreAnsweredNone() {
        assertEquals("wfd_something_new: none\r\nwfd_sec_framerate: none\r\n",
                answer("wfd_something_new\r\nwfd_sec_framerate"));
    }

    @Test public void theRtpPortIsTheOneGiven() {
        assertEquals("wfd_client_rtp_ports: RTP/AVP/UDP;unicast 19000 0 mode=play\r\n", answer("wfd_client_rtp_ports"));
        assertTrue(WfdCaps.describe("wfd_client_rtp_ports", 12345).contains("unicast 12345 0"));
    }

    @Test public void theSamsungParametersAreAnswered() {
        String a = answer("wfd2_sec_version\r\nwfd_sec_dex_support\r\nwfd_sec_screensharing\r\nwfd_sec_dex_mouse_support");
        assertTrue(a.contains("wfd2_sec_version: 2.2.09100\r\n"));
        assertTrue(a.contains("wfd_sec_dex_support: yes\r\n"));
        assertTrue(a.contains("wfd_sec_screensharing: yes\r\n"));
        assertTrue(a.contains("wfd_sec_dex_mouse_support: no\r\n"));
    }

    @Test public void videoListOffersHevcUpTo1440p30() {
        String list = WfdCaps.R2_VIDEO;
        assertEquals("six entries", 6, list.split(", ").length);
        assertTrue(list.contains("02 01 0003"));
        assertTrue(list.contains("000151555555"));
        assertEquals(WfdCaps.R2_VIDEO, answer("wfd2_video_formats").trim().substring("wfd2_video_formats: ".length()));
    }

    /** A Windows source asks for the display EDID; without a valid one it never goes on to M4. */
    @Test public void theDisplayEdidIsAValidOneBlockEdid() {
        String a = answer("wfd_display_edid").trim();
        assertTrue(a.startsWith("wfd_display_edid: 0001 00ffffffffffff00"));
        String hex = a.substring("wfd_display_edid: 0001 ".length());
        assertEquals(256, hex.length());
        int sum = 0;
        for (int i = 0; i < 128; i++) sum += Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        assertEquals(0, sum & 0xFF);
        assertEquals(0x01, Integer.parseInt(hex.substring(2 * 18, 2 * 18 + 2), 16));
        assertTrue(hex.contains("416e64726f6964205456"));
        assertTrue(hex.contains("023a801871382d40582c4500"));
    }

    @Test public void theConnectorIsInternal() {
        assertEquals("wfd_connector_type: 07\r\n", answer("wfd_connector_type"));
    }

    @Test public void theNameIsASamsungTvOne() {
        assertEquals("SVDTZ8_0/SEC-UIBC3", WfdCaps.USER_AGENT);
    }

    /** Names come from the other device and go back into a message: only plain names are echoed. */
    @Test public void oddNamesAreNotEchoed() {
        assertEquals("", answer("bad name\r\nx: y\r\nz\u0000y\r\n\u00e5\u00e5"));
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i <= WfdCaps.MAX_KEY; i++) longName.append('a');
        assertEquals("", answer(longName.toString()));
        assertEquals("wfd_ok: none\r\n", answer("bad name\r\nwfd_ok"));
    }

    @Test public void emptyListGivesAnEmptyAnswer() {
        assertEquals("", answer(""));
        assertEquals("", answer("\r\n\r\n  \r\n"));
    }
}
