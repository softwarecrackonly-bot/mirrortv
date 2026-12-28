/*
 * Ported from weekdayjast/MiracastReceiver (MIT License, Copyright (c) 2026 weekdayjast),
 * whose Cast receiver references yukarikaname/openchromecast (MIT License).
 * Adapted for MirrorTV: fallback Cast port and local LAN discovery.
 */
package io.github.jqssun.airplay.cast

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

/**
 * LAN-only experimental Cast V2 media receiver.
 *
 * The TV's built-in Chromecast usually owns port 8009. This server tries 8009..8020 and
 * advertises the first free port in its mDNS SRV record. Lifecycle methods run on the main thread.
 */
internal class CastReceiverServer(
    private val context: Context,
    private var name: String,
    private val deviceId: String,
    val session: CastSession
) {
    private companion object {
        const val TAG = "MirrorTVCast"
        const val FIRST_PORT = 8009
        const val LAST_PORT = 8020
    }

    private var scope: CoroutineScope? = null
    private var server: SSLServerSocket? = null
    private var advertiser: CastMdnsAdvertiser? = null
    private var startup: Job? = null
    private var acceptJob: Job? = null
    private var address: String? = null
    private var port = FIRST_PORT
    private var boundAt = 0L
    private val clients = ConcurrentHashMap<String, SSLSocket>()

    fun start() {
        if (scope != null) return
        val activeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = activeScope
        activeScope.launch {
            while (isActive) {
                val ip = CastNetwork.localIpv4()
                if (ip != address || (server == null && startup?.isActive != true) ||
                    (server != null && System.currentTimeMillis() - boundAt > 24 * 60 * 60_000L)) {
                    closeTransport()
                    address = ip
                    if (ip != null) bind(activeScope, ip)
                } else if (server != null && advertiser == null) advertise()
                delay(5_000)
            }
        }
    }

    private fun bind(activeScope: CoroutineScope, ip: String) {
        startup = activeScope.launch(Dispatchers.IO) {
            var socket: SSLServerSocket? = null
            var installed = false
            try {
                val identity = CastIdentity()
                var boundPort = -1
                var lastError: Exception? = null
                for (candidate in FIRST_PORT..LAST_PORT) {
                    var attempt: SSLServerSocket? = null
                    try {
                        attempt = identity.sslContext.serverSocketFactory.createServerSocket() as SSLServerSocket
                        attempt.reuseAddress = true
                        attempt.enabledProtocols = attempt.supportedProtocols
                            .filter { it == "TLSv1.2" || it == "TLSv1.3" }.toTypedArray()
                        attempt.bind(InetSocketAddress(ip, candidate))
                        socket = attempt
                        boundPort = candidate
                        break
                    } catch (e: Exception) {
                        lastError = e
                        runCatching { attempt?.close() }
                        socket = null
                    }
                }
                val bound = socket ?: throw (lastError ?: IllegalStateException("No free Cast port"))
                withContext(Dispatchers.Main.immediate) {
                    ensureActive()
                    server = bound
                    port = boundPort
                    installed = true
                    boundAt = System.currentTimeMillis()
                    advertise()
                    Log.i(TAG, "Cast receiver listening on $ip:$port")
                    acceptJob = activeScope.launch(Dispatchers.IO) {
                        try {
                            while (isActive) {
                                val client = bound.accept() as SSLSocket
                                if (clients.size >= 8) { client.close(); continue }
                                val id = UUID.randomUUID().toString()
                                clients[id] = client
                                launch { serve(id, client, identity) }
                            }
                        } catch (e: Exception) {
                            if (isActive) {
                                Log.w(TAG, "Cast listener stopped", e)
                                withContext(Dispatchers.Main.immediate) { closeTransport() }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (activeScope.isActive) Log.w(TAG, "Cast receiver unavailable; retrying in 5s", e)
            } finally {
                if (!installed) runCatching { socket?.close() }
            }
        }
    }

    private suspend fun serve(id: String, socket: SSLSocket, identity: CastIdentity) = coroutineScope {
        var ticker: Job? = null
        try {
            Log.i(TAG, "Cast client connected: ${socket.inetAddress.hostAddress}")
            socket.soTimeout = 30_000
            socket.startHandshake()
            Log.i(TAG, "Cast TLS established: ${socket.inetAddress.hostAddress}")
            val output = socket.outputStream
            fun send(message: CastMessage) = synchronized(output) { CastWire.write(output, message) }
            ticker = launch(Dispatchers.IO) {
                try {
                    while (isActive) {
                        delay(1_000)
                        synchronized(output) { session.updates(id).forEach { send(it) } }
                    }
                } catch (e: Exception) { runCatching { socket.close() } }
            }
            while (isActive) {
                val message = CastWire.read(socket.inputStream)
                if (message.namespace == CastWire.AUTH) {
                    send(CastMessage(message.destination, message.source, CastWire.AUTH,
                        binary = identity.authenticate(requireNotNull(message.binary))))
                    Log.i(TAG, "Cast device-auth response sent")
                } else {
                    try {
                        val payload = runCatching {
                            com.google.gson.JsonParser.parseString(message.text).asJsonObject
                        }.getOrNull()
                        val type = payload?.string("type") ?: ""
                        if (type !in listOf("GET_STATUS", "PING", "PONG")) {
                            // Log protocol shape, never sender URLs, credentials or metadata.
                            val contentType = runCatching {
                                payload?.get("media")?.takeIf { it.isJsonObject }?.asJsonObject?.string("contentType")
                            }.getOrNull()
                            Log.i(TAG, "Cast request: ${message.namespace} $type, " +
                                "mediaSessionId=${payload?.get("mediaSessionId")}, contentType=$contentType")
                        }
                        synchronized(output) {
                            // Serialize queued lifecycle notifications before a new
                            // request/reply so an old exit cannot arrive after relaunch.
                            session.drainNotifications(id).forEach { send(it) }
                            session.handle(id, message).forEach {
                                val response = runCatching {
                                    com.google.gson.JsonParser.parseString(it.text).asJsonObject
                                }.getOrNull()
                                if (response?.string("type") in listOf("INVALID_REQUEST", "LOAD_FAILED", "LAUNCH_ERROR")) {
                                    Log.w(TAG, "Cast request rejected: ${response?.string("type")} (${response?.string("reason")})")
                                }
                                send(it)
                            }
                        }
                    } catch (e: IllegalArgumentException) {
                        Log.d(TAG, "Invalid Cast request: ${e.message}")
                        val requestId = runCatching {
                            com.google.gson.JsonParser.parseString(message.text).asJsonObject.get("requestId")
                        }.getOrNull()
                        val error = obj("type" to "INVALID_REQUEST", "reason" to "INVALID_PARAMETER")
                        requestId?.let { error.add("requestId", it) }
                        send(CastMessage(message.destination, message.source, message.namespace, error.toString()))
                    }
                }
            }
        } catch (e: Exception) {
            Log.i(TAG, "Cast connection closed: ${e.javaClass.simpleName} ${e.message}")
        } finally {
            ticker?.cancel()
            runCatching { socket.close() }
            clients.remove(id)
            session.disconnect(id)
        }
    }

    private fun advertise() {
        if (advertiser != null) return
        val ip = address ?: return
        lateinit var registration: CastMdnsAdvertiser
        registration = CastMdnsAdvertiser(context, deviceId, name, ip, port) {
            scope?.launch {
                if (advertiser === registration) { registration.stop(); advertiser = null }
            }
        }
        advertiser = registration
        registration.start()
    }

    fun updateDisplayName(value: String) {
        name = value
        advertiser?.stop()
        advertiser = null
        if (server != null) advertise()
    }

    private fun closeTransport() {
        startup?.cancel(); startup = null
        advertiser?.stop(); advertiser = null
        runCatching { server?.close() }; server = null
        clients.values.forEach { runCatching { it.close() } }
        acceptJob?.cancel(); acceptJob = null
        clients.clear()
        session.reset()
    }

    fun stop() {
        closeTransport()
        scope?.cancel(); scope = null
        address = null
    }
}
