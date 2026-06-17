package com.dcal.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dcal.domain.model.ExceptionOverride

/**
 * Override for a single occurrence of a recurring event (RFC 5545
 * RECURRENCE-ID). The [overrideEventId] points at a full [EventEntity] row
 * whose fields replace the occurrence identified by [recurrenceIdMillis].
 */
@Entity(
    tableName = "event_exceptions",
    foreignKeys = [
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentEventId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EventEntity::class,
            parentColumns = ["id"],
            childColumns = ["overrideEventId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("parentEventId"),
        Index("overrideEventId"),
        Index(value = ["parentEventId", "recurrenceIdMillis"], unique = true),
    ],
)
data class ExceptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentEventId: Long,
    val recurrenceIdMillis: Long,
    val overrideEventId: Long,
)

fun ExceptionEntity.toDomain(): ExceptionOverride = ExceptionOverride(
    id = id,
    parentEventId = parentEventId,
    recurrenceIdMillis = recurrenceIdMillis,
    overrideEventId = overrideEventId,
)
