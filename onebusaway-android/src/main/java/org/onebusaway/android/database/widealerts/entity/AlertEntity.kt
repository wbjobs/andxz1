package org.onebusaway.android.database.widealerts.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Represents an alert entity in the database. */
@Entity(tableName = "alerts")
data class AlertEntity(
    @PrimaryKey val id: String,
    val title: String = "",
    val description: String = "",
    val url: String = "",
    val timestamp: Long = 0L,
    val regionId: String = "",
    val isRead: Boolean = false
)
