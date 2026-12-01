package com.nakibul.hassan.reelsblocker.core.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.protobuf.ProtoBuf

/** DataStore serializer for a kotlinx-serializable type in protobuf wire format (ADR-032). */
@OptIn(ExperimentalSerializationApi::class)
class ProtoSerializer<T>(private val serializer: KSerializer<T>, override val defaultValue: T) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T =
        try {
            ProtoBuf.decodeFromByteArray(serializer, input.readBytes())
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable stored data", e)
        } catch (e: IllegalArgumentException) {
            throw CorruptionException("Unreadable stored data", e)
        }

    override suspend fun writeTo(
        t: T,
        output: OutputStream
    ) {
        output.write(ProtoBuf.encodeToByteArray(serializer, t))
    }
}
