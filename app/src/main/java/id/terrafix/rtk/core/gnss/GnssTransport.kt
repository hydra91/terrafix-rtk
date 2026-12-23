package id.terrafix.rtk.core.gnss

import kotlinx.coroutines.flow.Flow

interface GnssTransport {
    val label: String
    suspend fun connect()
    fun incomingBytes(): Flow<ByteArray>
    suspend fun write(bytes: ByteArray)
    fun close()
}
