package org.onebusaway.android.database.widealerts

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.onebusaway.android.database.DatabaseProvider
import org.onebusaway.android.database.widealerts.entity.AlertEntity

/** Provides methods to interact with the alerts database. */
object AlertsRepository {

    /**
     * Checks if an alert exists in the database.
     *
     * @param context The context to access the database.
     * @param alertId The ID of the alert to check.
     * @return True if the alert exists, false otherwise.
     */
    @JvmStatic
     fun isAlertExists(context: Context, alertId: String): Boolean {
        val db = DatabaseProvider.getDatabase(context)
        val alertDao = db.alertsDao()

        return runBlocking {
            withContext(Dispatchers.IO) {
                alertDao.getAlertById(alertId) != null
            }
        }
    }

    /**
     * Inserts a new alert into the database.
     *
     * @param context The context to access the database.
     * @param alert The `AlertEntity` object to insert.
     */
    @JvmStatic
    fun insertAlert(context: Context, alert: AlertEntity) {
        val db = DatabaseProvider.getDatabase(context)
        val alertDao = db.alertsDao()

        runBlocking {
            withContext(Dispatchers.IO) {
                alertDao.insertAlert(alert)
            }
        }
    }

    /**
     * Retrieves alerts for a given region, ordered by timestamp descending.
     *
     * @param context The context to access the database.
     * @param regionId The region ID to filter by.
     * @param callback Callback invoked on the main thread with the list of alerts.
     */
    @JvmStatic
    fun getAlertsByRegion(context: Context, regionId: String, callback: (List<AlertEntity>) -> Unit) {
        val db = DatabaseProvider.getDatabase(context)
        CoroutineScope(Dispatchers.IO).launch {
            val alerts = db.alertsDao().getAlertsByRegion(regionId)
            withContext(Dispatchers.Main) {
                callback(alerts)
            }
        }
    }

    /**
     * Marks an alert as read by setting isRead = true.
     *
     * @param context The context to access the database.
     * @param alertId The ID of the alert to mark as read.
     */
    @JvmStatic
    fun markAsRead(context: Context, alertId: String) {
        val db = DatabaseProvider.getDatabase(context)
        CoroutineScope(Dispatchers.IO).launch {
            db.alertsDao().markAsRead(alertId)
        }
    }

    /**
     * Retrieves the count of unread alerts for a given region.
     *
     * @param context The context to access the database.
     * @param regionId The region ID to filter by.
     * @param callback Callback invoked on the main thread with the unread count.
     */
    @JvmStatic
    fun getUnreadCount(context: Context, regionId: String, callback: (Int) -> Unit) {
        val db = DatabaseProvider.getDatabase(context)
        CoroutineScope(Dispatchers.IO).launch {
            val count = db.alertsDao().getUnreadCount(regionId)
            withContext(Dispatchers.Main) {
                callback(count)
            }
        }
    }
}
