/*
 * Ported from weekdayjast/MiracastReceiver (MIT License, Copyright (c) 2026 weekdayjast),
 * whose Cast receiver references yukarikaname/openchromecast (MIT License).
 * Adapted for MirrorTV.
 */
package io.github.jqssun.airplay.cast

import java.net.Inet4Address
import java.net.NetworkInterface

/** Picks the LAN IPv4 address that Cast senders can reach. */
internal object CastNetwork {
    fun localIpv4(): String? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
            .flatMap { nif ->
                nif.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    .map { nif.name to it.hostAddress }
            }
        val preferred = candidates.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("wifi") || name.startsWith("eth")
        }
        (preferred ?: candidates.firstOrNull())?.second?.takeIf { it != "127.0.0.1" }
    }.getOrNull()
}
