package io.github.nich98.openfnb58.transport

import io.github.nich98.openfnb58.protocol.Fnb58Protocol.DecodedReading
import kotlinx.coroutines.flow.Flow

sealed interface TransportEvent {
    data class Reading(
        val data: DecodedReading,
        val receivedAtMs: Long = -1L
    ) : TransportEvent
    data class Status(val message: String) : TransportEvent
    data class Error(val message: String) : TransportEvent
}

interface BaseTransport {
    val events: Flow<TransportEvent>
    fun start()
    fun stop()
    fun sendCommand(cmd: ByteArray): Boolean
}
