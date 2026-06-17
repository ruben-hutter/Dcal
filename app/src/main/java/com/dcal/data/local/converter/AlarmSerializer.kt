package com.dcal.data.local.converter

import com.dcal.domain.model.Alarm
import com.dcal.domain.model.AlarmMethod
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Stable JSON shape for [Alarm] in the database:
 *
 * ```json
 * { "minutesBefore": 15, "method": "DISPLAY" }
 * ```
 *
 * Using a DTO + delegate avoids annotating the domain model with
 * kotlinx-serialisation annotations, keeping the domain layer dependency-free.
 */
@Serializable
private data class AlarmDto(
    @SerialName("minutesBefore") val minutesBefore: Int,
    @SerialName("method") val method: AlarmMethod = AlarmMethod.DISPLAY,
)

object AlarmSerializer : KSerializer<Alarm> {
    private val delegate = AlarmDto.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: Alarm) {
        encoder.encodeSerializableValue(delegate, AlarmDto(value.minutesBefore, value.method))
    }

    override fun deserialize(decoder: Decoder): Alarm {
        val dto = decoder.decodeSerializableValue(delegate)
        return Alarm(dto.minutesBefore, dto.method)
    }
}
