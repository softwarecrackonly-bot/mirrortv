/*
 * Developed for MirrorTV. Runs the experimental Cast V2 media receiver from a service.
 * Stock Google Cast senders require a real Cast device certificate and are not supported.
 */
package io.github.jqssun.airplay.cast

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.UUID

/**
 * Public entry point for the Cast V2 media receiver.
 *
 * Lifecycle calls are safe from the main thread. The receiver advertises itself on the LAN as
 * `deviceName`, uses the first free port in 8009..8020, and plays HTTP/HLS media URLs in
 * [CastPlayerActivity]. It does not implement Chromecast screen mirroring.
 */
class CastReceiverController(context: Context, deviceName: String) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var name = cleanName(deviceName)
    private var bridge: CastPlayerBridge? = null
    private var server: CastReceiverServer? = null

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else handler.post(block)
    }

    private fun cleanName(value: String) = value.trim().take(80).ifEmpty { "MirrorTV" }

    fun start() = onMain {
        if (server != null) return@onMain
        val newBridge = CastPlayerBridge(appContext)
        val newServer = CastReceiverServer(appContext, name, CastDeviceId.from(appContext), newBridge.session)
        bridge = newBridge
        server = newServer
        newServer.start()
    }

    fun stop() = onMain {
        server?.stop()
        server = null
        bridge?.stop()
        bridge = null
    }

    fun updateName(value: String) = onMain {
        name = cleanName(value)
        server?.updateDisplayName(name)
    }
}

internal object CastDeviceId {
    fun from(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val seed = if (androidId.isNotBlank()) "mirrortv-cast:$androidId"
        else "mirrortv-cast:${Build.MODEL}:${Build.DEVICE}"
        return UUID.nameUUIDFromBytes(seed.toByteArray(Charsets.UTF_8)).toString()
    }
}
