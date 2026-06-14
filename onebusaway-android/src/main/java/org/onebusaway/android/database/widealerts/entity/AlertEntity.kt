package org.onebusaway.android.database.widealerts.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Represents a region-wide GTFS alert in the database.
 *
 * The [id] (the GTFS feed entity id) is the primary key and is used to deduplicate alerts
 * so the same one is not shown as a popup twice. The remaining fields back the alerts
 * inbox; legacy rows created before the inbox existed only have an [id] and leave the rest
 * null (they act purely as dedup markers and are filtered out of the inbox).
 */
@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val regionId: Int? = null,
    val timestamp: Long? = null,
    @ColumnInfo(defaultValue = "0") val isRead: Boolean = false
)