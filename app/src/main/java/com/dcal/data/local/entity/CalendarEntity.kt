package com.dcal.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dcal.domain.model.Calendar

@Entity(
    tableName = "calendars",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("accountId"),
        Index(value = ["accountId", "url"], unique = true),
    ],
)
data class CalendarEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val url: String,
    val displayName: String,
    val color: Long? = null,
    val description: String? = null,
    val syncToken: String? = null,
    val ctag: String? = null,
    val supportsVEvents: Boolean = true,
    val isVisible: Boolean = true,
    val lastSyncAt: Long? = null,
    val lastSyncError: String? = null,
)

fun CalendarEntity.toDomain(): Calendar = Calendar(
    id = id,
    accountId = accountId,
    url = url,
    displayName = displayName,
    color = color,
    description = description,
    syncToken = syncToken,
    ctag = ctag,
    supportsVEvents = supportsVEvents,
    isVisible = isVisible,
    lastSyncAt = lastSyncAt,
    lastSyncError = lastSyncError,
)
