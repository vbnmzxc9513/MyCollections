package com.mycollections.app.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Serializable(with = PlatformSerializer::class)
enum class Platform(
    val serializedValue: String,
    val displayName: String,
    val shortLabel: String
) {
    FACEBOOK("facebook", "Facebook", "FB"),
    INSTAGRAM("instagram", "Instagram", "IG"),
    THREADS("threads", "Threads", "Threads");

    companion object {
        fun fromStringOrNull(raw: String?): Platform? {
            return when (raw?.trim()?.lowercase()) {
                "facebook", "fb" -> FACEBOOK
                "instagram", "ig" -> INSTAGRAM
                "threads" -> THREADS
                else -> null
            }
        }
    }
}

object PlatformSerializer : KSerializer<Platform> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Platform", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Platform) {
        encoder.encodeString(value.serializedValue)
    }

    override fun deserialize(decoder: Decoder): Platform {
        val raw = decoder.decodeString()
        return Platform.fromStringOrNull(raw)
            ?: throw IllegalArgumentException("不支援的平台值: $raw")
    }
}
