package org.onebusaway.android.database.widealerts.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import org.onebusaway.android.database.widealerts.entity.AlertEntity

/** Data Access Object (DAO) for the `AlertEntity` class. */

@Dao
interface AlertDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: AlertEntity)

    @Query("SELECT * FROM alerts WHERE id = :alertId")
    suspend fun getAlertById(alertId: String): AlertEntity?

    @Query("SELECT * FROM alerts")
    suspend fun getAllAlerts(): List<AlertEntity>

    /**
     * Returns the stored alerts for the inbox of a given region, newest first.
     * Legacy id-only rows (created before the inbox existed) have a null title and are
     * filtered out so they never appear as blank entries.
     */
    @Query("SELECT * FROM alerts WHERE regionId = :regionId AND title IS NOT NULL ORDER BY timestamp DESC")
    suspend fun getAlertsForRegion(regionId: Int): List<AlertEntity>

    @Query("UPDATE alerts SET isRead = 1 WHERE id = :alertId")
    suspend fun markAlertRead(alertId: String)

    @Query("SELECT COUNT(*) FROM alerts WHERE regionId = :regionId AND title IS NOT NULL AND isRead = 0")
    suspend fun getUnreadCountForRegion(regionId: Int): Int
}