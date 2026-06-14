package org.onebusaway.android.widealerts;

import com.google.transit.realtime.GtfsRealtime;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.database.widealerts.AlertsRepository;
import org.onebusaway.android.database.widealerts.entity.AlertEntity;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.net.URL;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Fetches GTFS alerts and processes them.
 */
public class GtfsAlerts {

    private static final String TAG = "GtfsAlerts";
    private static final Set<String> fetchedRegions = new HashSet<>();
    private final Context mContext;

    public GtfsAlerts(Context context) {
        mContext = context;
    }

    /**
     * Fetches GTFS alerts from a specified URL and processes them.
     *
     * @param regionId The current region ID.
     * @param callback The callback to handle the alert data.
     */
    public void fetchAlerts(String regionId, GtfsAlertCallBack callback) {
        if (fetchedRegions.contains(regionId)) {
            Log.d(TAG, "Alerts already fetched for region: " + regionId);
            return;
        }
        String pathUrl = getGtfsAlertsUrl(regionId);
        if (pathUrl == null) {
            return;
        }
        Log.d(TAG, "fetchAlerts for region: " + regionId);
        new Thread(() -> {
            try {
                URL url = new URL(pathUrl);
                GtfsRealtime.FeedMessage feed = GtfsRealtime.FeedMessage.parseFrom(url.openStream());
                processAlerts(feed.getEntityList(), callback);
                fetchedRegions.add(regionId);
            } catch (Exception e) {
                Log.e(TAG, "Error fetching GTFS alert data for region: " + regionId, e);
                e.printStackTrace();
            }
        }).start();
    }

    /**
     * Fetches alerts for the inbox, bypassing the session dedup set.
     * Persists all valid alerts to the database without triggering a popup callback.
     *
     * @param regionId The region ID to fetch alerts for.
     */
    public void fetchAlertsForInbox(String regionId) {
        String pathUrl = getGtfsAlertsUrl(regionId);
        if (pathUrl == null) {
            return;
        }
        Log.d(TAG, "fetchAlertsForInbox for region: " + regionId);
        new Thread(() -> {
            try {
                URL url = new URL(pathUrl);
                GtfsRealtime.FeedMessage feed = GtfsRealtime.FeedMessage.parseFrom(url.openStream());
                persistAlerts(feed.getEntityList(), regionId);
            } catch (Exception e) {
                Log.e(TAG, "Error fetching alerts for inbox, region: " + regionId, e);
            }
        }).start();
    }

    /**
     * Processes the list of GTFS alerts: persists all valid alerts for the inbox,
     * and triggers the callback for the first unread alert (popup).
     *
     * @param alerts   The list of GTFS alert entities.
     * @param callback The callback to handle the first unread alert.
     */
    public void processAlerts(List<GtfsRealtime.FeedEntity> alerts, GtfsAlertCallBack callback) {
        String regionId = String.valueOf(Application.get().getCurrentRegion().getId());
        Context context = Application.get().getApplicationContext();
        boolean callbackFired = false;
        for (GtfsRealtime.FeedEntity entity : alerts) {
            // Check validity for inbox persistence (omit isAlertRead check)
            if (!GtfsAlertsHelper.isAgencyWideAlert(entity.getAlert()) ||
                    !GtfsAlertsHelper.isHighSeverity(entity.getAlert()) ||
                    !GtfsAlertsHelper.isStartDateWithin24Hours(entity.getAlert())) {
                continue;
            }

            GtfsRealtime.Alert alert = entity.getAlert();
            String id = entity.getId();
            String title = GtfsAlertsHelper.getAlertTitle(alert);
            String description = GtfsAlertsHelper.getAlertDescription(alert);
            String url = GtfsAlertsHelper.getAlertUrl(alert);
            long timestamp = alert.getActivePeriod(0).getStart() * 1000L;

            Log.d(TAG, "Alert: " + id + " - " + title + " - " + description + " - " + url);

            // Check read status BEFORE inserting (isAlertRead checks DB existence)
            boolean wasRead = GtfsAlertsHelper.isAlertRead(context, entity);

            // Persist full entity to Room for the inbox
            AlertEntity alertEntity = new AlertEntity(id, title, description, url, timestamp, regionId, wasRead);
            AlertsRepository.insertAlert(context, alertEntity);

            // Fire popup callback for the FIRST unread alert only
            if (!callbackFired && !wasRead) {
                GtfsAlertsHelper.markAlertAsRead(context, entity);
                callback.onAlert(title, description, url);
                callbackFired = true;
                // Do NOT break — continue persisting remaining alerts
            }
        }
    }

    /**
     * Persists all valid alerts to the database (used by inbox refresh).
     *
     * @param alerts   The list of GTFS alert entities.
     * @param regionId The region ID for these alerts.
     */
    private void persistAlerts(List<GtfsRealtime.FeedEntity> alerts, String regionId) {
        Context context = Application.get().getApplicationContext();
        for (GtfsRealtime.FeedEntity entity : alerts) {
            if (!GtfsAlertsHelper.isAgencyWideAlert(entity.getAlert()) ||
                    !GtfsAlertsHelper.isHighSeverity(entity.getAlert()) ||
                    !GtfsAlertsHelper.isStartDateWithin24Hours(entity.getAlert())) {
                continue;
            }

            GtfsRealtime.Alert alert = entity.getAlert();
            AlertEntity alertEntity = new AlertEntity(
                    entity.getId(),
                    GtfsAlertsHelper.getAlertTitle(alert),
                    GtfsAlertsHelper.getAlertDescription(alert),
                    GtfsAlertsHelper.getAlertUrl(alert),
                    alert.getActivePeriod(0).getStart() * 1000L,
                    regionId,
                    GtfsAlertsHelper.isAlertRead(context, entity)
            );
            AlertsRepository.insertAlert(context, alertEntity);
        }
    }

    /**
     * Constructs the URL for fetching GTFS alerts for a given region.
     *
     * @param regionId The ID of the region for which to fetch alerts.
     * @return The URL to fetch GTFS alerts.
     */
    public String getGtfsAlertsUrl(String regionId) {
        Application app = Application.get();
        SharedPreferences sharedPreferences = Application.getPrefs();
        String baseUrl = app.getCurrentRegion().getSidecarBaseUrl();
        if (baseUrl == null) return null;
        boolean isTestAlert = sharedPreferences.getBoolean(app.getString(R.string.preferences_display_test_alerts), false);
        String alertAPIURL = baseUrl + app.getString(R.string.alerts_api_endpoint);
        alertAPIURL = alertAPIURL.replace("regionID", regionId);
        if (isTestAlert) alertAPIURL += "?test=1";
        return alertAPIURL;
    }

}
