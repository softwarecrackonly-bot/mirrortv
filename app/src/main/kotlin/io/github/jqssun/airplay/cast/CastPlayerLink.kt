/*
 * Developed for MirrorTV. Coordinates the Cast receiver session and its player Activity
 * inside the same app process without exposing an exported broadcast interface.
 */
package io.github.jqssun.airplay.cast

/**
 * Process-local link between the Cast receiver bridge and the single Cast player Activity.
 * The bridge receives player state; the Activity receives sender commands.
 */
internal object CastPlayerLink {
    private val lock = Any()
    private var bridgeOwner: Any? = null
    private var stateHandler: ((CastPlaybackState, Boolean) -> Unit)? = null
    private var readyHandler: (() -> Unit)? = null
    private var commandOwner: String? = null
    private var commandHandler: ((CastCommand) -> Unit)? = null

    fun installBridge(
        owner: Any,
        onState: (CastPlaybackState, Boolean) -> Unit,
        onReady: () -> Unit
    ) {
        synchronized(lock) {
            bridgeOwner = owner
            stateHandler = onState
            readyHandler = onReady
        }
    }

    fun clearBridge(owner: Any) {
        synchronized(lock) {
            if (bridgeOwner === owner) {
                bridgeOwner = null
                stateHandler = null
                readyHandler = null
            }
        }
    }

    fun setPlayerCommands(token: String, handler: (CastCommand) -> Unit) {
        synchronized(lock) {
            commandOwner = token
            commandHandler = handler
        }
    }

    fun clearPlayerCommands(token: String) {
        synchronized(lock) {
            if (commandOwner == token) {
                commandOwner = null
                commandHandler = null
            }
        }
    }

    fun dispatchCommand(command: CastCommand): Boolean {
        val handler = synchronized(lock) { commandHandler } ?: return false
        handler(command)
        return true
    }

    fun reportReady() {
        val handler = synchronized(lock) { readyHandler } ?: return
        handler()
    }

    fun reportState(state: CastPlaybackState, ended: Boolean) {
        val handler = synchronized(lock) { stateHandler } ?: return
        handler(state, ended)
    }
}
