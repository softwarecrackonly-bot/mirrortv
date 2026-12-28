/*
 * Ported from weekdayjast/MiracastReceiver (MIT License, Copyright (c) 2026 weekdayjast),
 * whose Cast receiver references yukarikaname/openchromecast (MIT License).
 * Adapted for MirrorTV to use the in-process CastPlayerActivity.
 */
package io.github.jqssun.airplay.cast

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Main-thread adapter between the Cast V2 session and the player Activity. */
internal class CastPlayerBridge(private val context: Context) {
    private companion object { const val TAG = "MirrorTVCastPlayer" }

    private val owner = Any()
    private val handler = Handler(Looper.getMainLooper())
    val session = CastSession(::load, ::command)
    private var token: String? = null
    private var closed = false
    private val pending = ArrayDeque<CastCommand>()

    init {
        CastPlayerLink.installBridge(
            owner,
            onState = { state, ended -> handler.post { onPlayerState(state, ended) } },
            onReady = { handler.post { flushPending() } }
        )
    }

    private fun load(request: CastLoad) {
        handler.post {
            if (closed) return@post
            token = request.token
            pending.clear()
            try {
                context.startActivity(Intent(context, CastPlayerActivity::class.java).apply {
                    putExtra(CastPlayerActivity.EXTRA_TOKEN, request.token)
                    putExtra(CastPlayerActivity.EXTRA_URL, request.url)
                    putExtra(CastPlayerActivity.EXTRA_TITLE, request.title)
                    putExtra(CastPlayerActivity.EXTRA_MIME, request.contentType)
                    putExtra(CastPlayerActivity.EXTRA_AUTOPLAY, request.autoplay)
                    putExtra(CastPlayerActivity.EXTRA_POSITION_MS, request.positionMs)
                    putExtra(CastPlayerActivity.EXTRA_VOLUME, request.volume)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                })
            } catch (e: Exception) {
                Log.w(TAG, "Cannot open Cast player", e)
                session.update(CastPlaybackState(request.token, "IDLE", idleReason = "ERROR"))
                token = null
                pending.clear()
            }
        }
    }

    private fun command(request: CastCommand) {
        handler.post {
            if (closed || request.token != token) return@post
            if (CastPlayerLink.dispatchCommand(request)) return@post
            if (pending.size < 64) {
                pending.addLast(request)
            } else {
                pending.clear()
                session.update(CastPlaybackState(request.token, "IDLE", idleReason = "ERROR"))
                token = null
            }
        }
    }

    private fun flushPending() {
        if (closed) return
        while (pending.isNotEmpty()) {
            val next = pending.removeFirst()
            if (next.token != token) continue
            if (!CastPlayerLink.dispatchCommand(next)) {
                pending.addFirst(next)
                break
            }
        }
    }

    private fun onPlayerState(state: CastPlaybackState, ended: Boolean) {
        if (closed || state.token != token) return
        session.update(state)
        if (ended) {
            session.endFromPlayer(state.token)
            token = null
            pending.clear()
        } else if (state.state == "IDLE") {
            token = null
            pending.clear()
        }
    }

    fun stop() {
        val run = Runnable {
            if (closed) return@Runnable
            val current = token
            if (current != null) CastPlayerLink.dispatchCommand(CastCommand(current, "STOP"))
            closed = true
            token = null
            pending.clear()
            CastPlayerLink.clearBridge(owner)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else handler.post(run)
    }
}
