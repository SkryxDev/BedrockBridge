package dev.skryx.bedrockbridge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.ServerInfo
import uniffi.bridge_ffi.checkServer

/** What is known about a server without starting anything. */
sealed interface ServerCheck {
    data object Running : ServerCheck
    data class Online(val info: ServerInfo) : ServerCheck
    data class Offline(val reason: String) : ServerCheck
}

suspend fun askServer(address: String): ServerCheck = withContext(Dispatchers.IO) {
    try {
        ServerCheck.Online(checkServer(address))
    } catch (error: BridgeException) {
        ServerCheck.Offline(error.message.orEmpty())
    }
}
