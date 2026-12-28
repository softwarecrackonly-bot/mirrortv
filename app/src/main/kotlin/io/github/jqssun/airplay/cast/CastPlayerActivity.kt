/*
 * Developed for MirrorTV. Simple TV-friendly cast player backed by Media3 ExoPlayer.
 * Plays HTTP/HLS media URLs sent by a Cast V2 LOAD request.
 */
package io.github.jqssun.airplay.cast

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer

/**
 * Plays a Cast media URL and reports real playback state back to the Cast session.
 * It is started by [CastPlayerBridge]; declare it in the manifest with exported=false.
 */
class CastPlayerActivity : Activity() {
    companion object {
        const val EXTRA_TOKEN = "io.github.jqssun.airplay.cast.TOKEN"
        const val EXTRA_URL = "io.github.jqssun.airplay.cast.URL"
        const val EXTRA_TITLE = "io.github.jqssun.airplay.cast.TITLE"
        const val EXTRA_MIME = "io.github.jqssun.airplay.cast.MIME"
        const val EXTRA_AUTOPLAY = "io.github.jqssun.airplay.cast.AUTOPLAY"
        const val EXTRA_POSITION_MS = "io.github.jqssun.airplay.cast.POSITION_MS"
        const val EXTRA_VOLUME = "io.github.jqssun.airplay.cast.VOLUME"
        private const val TAG = "MirrorTVCastPlayer"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var token: String? = null
    private var terminalReported = false
    private var completedNormally = false
    private var stoppedBySender = false
    private var loading = false
    private var videoWidth = 0
    private var videoHeight = 0
    private var root: FrameLayout? = null
    private var surfaceView: SurfaceView? = null
    private var titleView: TextView? = null
    private var statusView: TextView? = null
    private var progressView: ProgressBar? = null

    private val ticker = object : Runnable {
        override fun run() {
            if (token == null || terminalReported || loading || player == null) return
            updateUi()
            reportState()
            mainHandler.postDelayed(this, 1_000L)
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (token == null || terminalReported || loading) return
            when (playbackState) {
                Player.STATE_ENDED -> {
                    completedNormally = true
                    exitWith("IDLE", "FINISHED", false)
                }
                Player.STATE_IDLE -> {
                    if (player?.playerError != null) exitWith("IDLE", "ERROR", false)
                    else { updateUi(); reportState() }
                }
                else -> { updateUi(); reportState() }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (token != null && !terminalReported && !loading) {
                updateUi()
                reportState()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // Do not log the Throwable: source errors can contain signed URLs.
            Log.w(TAG, "Cast playback error code=${error.errorCode}")
            if (!terminalReported && !loading) exitWith("IDLE", "ERROR", false)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.height <= 0 || videoSize.width <= 0) return
            videoWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt().coerceAtLeast(1)
            videoHeight = videoSize.height
            applyAspect()
            if (token != null && !terminalReported && !loading) reportState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
        buildUi()
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, true)
            .build()
            .also { it.addListener(listener) }
        handleIntent(intent)
        if (token == null) {
            finish()
            return
        }
        CastPlayerLink.reportReady()
        mainHandler.postDelayed(ticker, 1_000L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        if (token != null) CastPlayerLink.reportReady()
    }

    private fun buildUi() {
        val frame = FrameLayout(this)
        val surface = SurfaceView(this)
        surface.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                player?.setVideoSurface(holder.surface)
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                player?.setVideoSurface(null)
            }
        })
        frame.addView(surface, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        surfaceView = surface

        val title = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 24f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        frame.addView(title, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.START).apply {
            setMargins(dp(40), dp(32), dp(40), 0)
        })
        titleView = title

        val status = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 18f
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        frame.addView(status, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.START).apply {
            setMargins(dp(40), 0, dp(40), dp(32))
        })
        statusView = status

        val progress = ProgressBar(this).apply { isIndeterminate = true }
        frame.addView(progress, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        progressView = progress

        frame.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) applyAspect()
        }
        root = frame
        setContentView(frame)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun applyAspect() {
        val view = surfaceView ?: return
        val parent = root ?: return
        val pw = parent.width
        val ph = parent.height
        if (pw <= 0 || ph <= 0) return
        if (videoWidth <= 0 || videoHeight <= 0) {
            view.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            return
        }
        val ratio = videoWidth.toFloat() / videoHeight.toFloat()
        var w = pw
        var h = (pw / ratio).toInt()
        if (h > ph) {
            h = ph
            w = (ph * ratio).toInt()
        }
        view.layoutParams = FrameLayout.LayoutParams(w.coerceAtLeast(1), h.coerceAtLeast(1), Gravity.CENTER)
    }

    private fun handleIntent(intent: Intent?) {
        val source = intent ?: return
        val newToken = source.getStringExtra(EXTRA_TOKEN) ?: return
        val url = source.getStringExtra(EXTRA_URL) ?: return
        val p = player ?: return
        val mediaTitle = source.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Google Cast"
        val mime = source.getStringExtra(EXTRA_MIME).orEmpty()
        val autoplay = source.getBooleanExtra(EXTRA_AUTOPLAY, true)
        val startPositionMs = source.getLongExtra(EXTRA_POSITION_MS, 0L).coerceAtLeast(0L)
        val volume = source.getFloatExtra(EXTRA_VOLUME, 1f).coerceIn(0f, 1f)

        loading = true
        token = newToken
        terminalReported = false
        completedNormally = false
        stoppedBySender = false
        videoWidth = 0
        videoHeight = 0
        applyAspect()
        titleView?.text = mediaTitle
        statusView?.text = "Buffering…"
        progressView?.visibility = View.VISIBLE
        CastPlayerLink.setPlayerCommands(newToken, ::onCommand)

        p.stop()
        p.clearMediaItems()
        p.volume = volume
        val builder = MediaItem.Builder()
            .setUri(url)
            .setMediaId(newToken)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(mediaTitle).build())
        val safeMime = mime.takeIf {
            it.startsWith("video/") || it.startsWith("audio/") || it.contains("mpegurl", ignoreCase = true)
        }
        if (safeMime != null) builder.setMimeType(safeMime)
        p.setMediaItem(builder.build(), startPositionMs)
        p.playWhenReady = autoplay
        p.prepare()
        loading = false
        updateUi()
        reportState()
    }

    private fun onCommand(command: CastCommand) {
        if (command.token != token || terminalReported) return
        val p = player ?: return
        when (command.type) {
            "PLAY" -> {
                p.playWhenReady = true
                updateUi()
                reportState()
            }
            "PAUSE" -> {
                p.playWhenReady = false
                updateUi()
                reportState()
            }
            "SEEK" -> {
                p.seekTo(command.value.toLong().coerceAtLeast(0L))
                updateUi()
                reportState()
            }
            "VOLUME" -> {
                p.volume = command.value.toFloat().coerceIn(0f, 1f)
                reportState()
            }
            "STOP" -> {
                stoppedBySender = true
                exitWith("IDLE", "CANCELLED", false)
            }
        }
    }

    private fun currentState(): String {
        val p = player ?: return "IDLE"
        return when {
            p.playerError != null -> "IDLE"
            p.playbackState == Player.STATE_ENDED -> "IDLE"
            p.playbackState == Player.STATE_BUFFERING -> "BUFFERING"
            p.playbackState == Player.STATE_READY -> if (p.playWhenReady) "PLAYING" else "PAUSED"
            else -> "IDLE"
        }
    }

    private fun reportState(forcedState: String? = null, reason: String? = null, ended: Boolean = false) {
        val currentToken = token ?: return
        val p = player
        val state = forcedState ?: currentState()
        val idleReason = if (state == "IDLE") {
            when {
                reason != null -> reason
                p?.playerError != null -> "ERROR"
                completedNormally || p?.playbackState == Player.STATE_ENDED -> "FINISHED"
                stoppedBySender -> "CANCELLED"
                else -> "CANCELLED"
            }
        } else null
        val position = p?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val duration = p?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
        val volume = p?.volume ?: 1f
        CastPlayerLink.reportState(
            CastPlaybackState(currentToken, state, position, duration, idleReason, volume), ended)
    }

    private fun updateUi() {
        val p = player ?: return
        if (terminalReported) {
            progressView?.visibility = View.GONE
            return
        }
        val buffering = p.playbackState == Player.STATE_BUFFERING || p.playbackState == Player.STATE_IDLE
        progressView?.visibility = if (buffering) View.VISIBLE else View.GONE
        statusView?.text = when (currentState()) {
            "BUFFERING" -> "Buffering…"
            "PLAYING" -> "Playing"
            "PAUSED" -> "Paused"
            else -> ""
        }
    }

    private fun exitWith(state: String, reason: String, ended: Boolean) {
        if (terminalReported) return
        terminalReported = true
        mainHandler.removeCallbacks(ticker)
        reportState(state, reason, ended)
        token?.let { CastPlayerLink.clearPlayerCommands(it) }
        finish()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (terminalReported) {
            super.onBackPressed()
            return
        }
        exitWith("IDLE", "CANCELLED", true)
    }

    override fun onDestroy() {
        if (token == null) {
            mainHandler.removeCallbacks(ticker)
            player?.removeListener(listener)
            player?.release()
            player = null
            super.onDestroy()
            return
        }
        if (!terminalReported && isFinishing) {
            terminalReported = true
            mainHandler.removeCallbacks(ticker)
            reportState("IDLE", "CANCELLED", true)
        }
        mainHandler.removeCallbacks(ticker)
        token?.let { CastPlayerLink.clearPlayerCommands(it) }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        player?.removeListener(listener)
        player?.release()
        player = null
        super.onDestroy()
    }
}
