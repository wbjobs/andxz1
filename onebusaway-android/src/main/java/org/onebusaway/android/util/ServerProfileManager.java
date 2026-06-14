package org.onebusaway.android.util;

import android.content.Context;
import android.text.TextUtils;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.io.elements.ObaRegion;
import org.onebusaway.android.io.elements.ServerProfile;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * Utility class for managing server profiles — named configurations of OBA/OTP server URLs
 * that can be saved, switched, and deleted.
 */
public class ServerProfileManager {

    private static final Gson GSON = new Gson();
    private static final Type PROFILE_LIST_TYPE = new TypeToken<List<ServerProfile>>() {
    }.getType();

    /**
     * Returns all saved server profiles.
     */
    public static List<ServerProfile> getProfiles(Context context) {
        String json = Application.getPrefs().getString(
                context.getString(R.string.preference_key_server_profiles_list), null);
        if (TextUtils.isEmpty(json)) {
            return new ArrayList<>();
        }
        try {
            List<ServerProfile> profiles = GSON.fromJson(json, PROFILE_LIST_TYPE);
            return profiles != null ? profiles : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * Saves the full list of profiles to SharedPreferences.
     */
    public static void saveProfiles(Context context, List<ServerProfile> profiles) {
        String json = GSON.toJson(profiles, PROFILE_LIST_TYPE);
        PreferenceUtils.saveString(
                context.getString(R.string.preference_key_server_profiles_list), json);
    }

    /**
     * Adds a new profile. URLs are normalized before saving.
     *
     * @return true if added, false if a profile with the same name already exists
     */
    public static boolean addProfile(Context context, ServerProfile profile) {
        List<ServerProfile> profiles = getProfiles(context);
        for (ServerProfile p : profiles) {
            if (p.getName().equalsIgnoreCase(profile.getName())) {
                return false;
            }
        }
        profile.setObaUrl(normalizeUrl(profile.getObaUrl()));
        profile.setOtpUrl(normalizeUrl(profile.getOtpUrl()));
        profiles.add(profile);
        saveProfiles(context, profiles);
        return true;
    }

    /**
     * Deletes a profile at the given index.
     */
    public static void deleteProfile(Context context, int index) {
        List<ServerProfile> profiles = getProfiles(context);
        if (index >= 0 && index < profiles.size()) {
            profiles.remove(index);
            saveProfiles(context, profiles);
        }
    }

    /**
     * Activates a profile: writes its URLs into the same SharedPreferences keys used by the
     * manual EditTextPreference fields, clears the current region, resets OTP URL version,
     * and records the active profile name.
     */
    public static void activateProfile(Context context, ServerProfile profile) {
        String obaUrl = normalizeUrl(profile.getObaUrl());
        String otpUrl = normalizeUrl(profile.getOtpUrl());

        Application app = Application.get();

        // Write OBA URL — same key as EditTextPreference
        app.setCustomApiUrl(!TextUtils.isEmpty(obaUrl) ? obaUrl : null);

        // Clear region so downstream URL resolution uses the custom URLs
        app.setCurrentRegion(null);

        // Write OTP URL — same key as EditTextPreference
        app.setCustomOtpApiUrl(!TextUtils.isEmpty(otpUrl) ? otpUrl : null);

        // Reset OTP URL version tracking
        app.setUseOldOtpApiUrlVersion(false);

        // Record active profile
        setActiveProfileName(context, profile.getName());
    }

    /**
     * Creates a profile from the current region's OBA and OTP URLs.
     *
     * @return true if imported successfully, false if no region is set or region has no URLs
     */
    public static boolean importFromCurrentRegion(Context context, String profileName) {
        ObaRegion region = Application.get().getCurrentRegion();
        if (region == null) {
            return false;
        }
        String obaUrl = region.getObaBaseUrl();
        String otpUrl = region.getOtpBaseUrl();
        if (TextUtils.isEmpty(obaUrl)) {
            return false;
        }
        ServerProfile profile = new ServerProfile(profileName, obaUrl, otpUrl);
        return addProfile(context, profile);
    }

    /**
     * Normalizes a URL: prepends https:// if no scheme, strips trailing slashes.
     * Returns null if input is null or empty.
     */
    public static String normalizeUrl(String url) {
        if (TextUtils.isEmpty(url)) {
            return null;
        }
        url = url.trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        // Strip trailing slashes
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    /**
     * Returns the name of the currently active profile, or null if none.
     */
    public static String getActiveProfileName(Context context) {
        return Application.getPrefs().getString(
                context.getString(R.string.preference_key_active_server_profile), null);
    }

    /**
     * Sets the active profile name.
     */
    public static void setActiveProfileName(Context context, String name) {
        PreferenceUtils.saveString(
                context.getString(R.string.preference_key_active_server_profile), name);
    }

    /**
     * Clears the active profile indicator. Called when user manually edits URLs.
     */
    public static void clearActiveProfile(Context context) {
        PreferenceUtils.saveString(
                context.getString(R.string.preference_key_active_server_profile), null);
    }

    /**
     * Checks if a profile with the given name already exists.
     */
    public static boolean profileExists(Context context, String name) {
        List<ServerProfile> profiles = getProfiles(context);
        for (ServerProfile p : profiles) {
            if (p.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }
}
