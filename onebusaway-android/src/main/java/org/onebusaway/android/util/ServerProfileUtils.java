/*
 * Copyright (C) 2024 OneBusAway contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.onebusaway.android.util;

import android.content.Context;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.io.elements.ObaRegion;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistence and application logic for named {@link ServerProfile}s.
 *
 * <p>The critical method is {@link #applyServerConfig(Context, String, String)}, which applies the
 * OBA and OTP URLs <em>together</em> and reproduces the same side-effects the single-field flow in
 * {@code SettingsActivity} relies on (clearing the region, resetting the old-OTP-version flag). This
 * keeps the Home screen (OBA API) and the Trip Planner (OTP API) pointed at the same backend after a
 * switch.</p>
 *
 * <p>{@link #normalizeUrl(Context, String, boolean)} mirrors {@code ObaContext.setUrl()} (adds a
 * scheme when missing) and, for OTP, trims the trailing slash like
 * {@code RegionUtils.formatOtpBaseUrl()} — so the stored value matches what the API layer would
 * actually request.</p>
 */
public final class ServerProfileUtils {

    private static final String TAG = "ServerProfileUtils";

    private static final String KEY_NAME = "name";
    private static final String KEY_OBA = "oba";
    private static final String KEY_OTP = "otp";

    private ServerProfileUtils() {
    }

    /**
     * @return the saved profiles, or an empty list if none have been saved.
     */
    @NonNull
    public static List<ServerProfile> getProfiles() {
        List<ServerProfile> result = new ArrayList<>();
        String json = PreferenceUtils.getString(prefKey());
        if (TextUtils.isEmpty(json)) {
            return result;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String name = o.has(KEY_NAME) && !o.isNull(KEY_NAME)
                        ? o.getString(KEY_NAME) : null;
                if (TextUtils.isEmpty(name)) {
                    continue;
                }
                String oba = o.has(KEY_OBA) && !o.isNull(KEY_OBA) ? o.getString(KEY_OBA) : null;
                String otp = o.has(KEY_OTP) && !o.isNull(KEY_OTP) ? o.getString(KEY_OTP) : null;
                result.add(new ServerProfile(name, emptyToNull(oba), emptyToNull(otp)));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Failed to parse server profiles", e);
        }
        return result;
    }

    /**
     * Persists the given list of profiles, replacing any previously saved list.
     */
    public static void saveProfiles(@NonNull List<ServerProfile> profiles) {
        JSONArray arr = new JSONArray();
        try {
            for (ServerProfile p : profiles) {
                JSONObject o = new JSONObject();
                o.put(KEY_NAME, p.getName());
                o.put(KEY_OBA, p.getObaUrl() == null ? JSONObject.NULL : p.getObaUrl());
                o.put(KEY_OTP, p.getOtpUrl() == null ? JSONObject.NULL : p.getOtpUrl());
                arr.put(o);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Failed to serialize server profiles", e);
            return;
        }
        PreferenceUtils.saveString(prefKey(), arr.toString());
    }

    /**
     * Normalizes a user-entered server URL so the stored value matches what the API layer requests.
     * Adds an {@code https://} scheme when one is missing (mirrors {@code ObaContext.setUrl()}); an
     * explicit {@code http://} scheme is preserved for local/debug servers. For OTP URLs the trailing
     * slash is trimmed (mirrors {@code RegionUtils.formatOtpBaseUrl()}).
     *
     * @param url   the raw URL the user entered (may be null/blank)
     * @param isOtp true if this is an OpenTripPlanner URL
     * @return the normalized URL, or an empty string if the input was null/blank
     */
    @NonNull
    public static String normalizeUrl(@NonNull Context context, @Nullable String url, boolean isOtp) {
        if (url == null) {
            return "";
        }
        String value = url.trim();
        if (TextUtils.isEmpty(value)) {
            return "";
        }
        try {
            // URL() (unlike Uri.parse()) tells us when the scheme is missing (see ObaContext#setUrl)
            new URL(value);
        } catch (MalformedURLException e) {
            value = context.getString(R.string.https_prefix) + value;
        }
        if (isOtp) {
            value = RegionUtils.formatOtpBaseUrl(value);
        }
        return value;
    }

    /**
     * Atomically applies a custom OBA + OTP server configuration. After calling this the caller
     * should send the user home (e.g. {@code NavHelp.goHome(activity, false)}) so the region is
     * re-initialized through {@code HomeActivity.checkRegionStatus()}.
     *
     * @return {@code true} always, as a hint that the caller should now re-initialize via goHome.
     */
    public static boolean applyServerConfig(@NonNull Context context, @Nullable String obaUrl,
                                            @Nullable String otpUrl) {
        String oba = normalizeUrl(context, obaUrl, false);
        String otp = normalizeUrl(context, otpUrl, true);

        Application app = Application.get();
        app.setCustomApiUrl(emptyToNull(oba));
        app.setCustomOtpApiUrl(emptyToNull(otp));

        if (!TextUtils.isEmpty(oba)) {
            // A custom OBA server replaces any selected region, so Home and the Trip Planner both
            // resolve against this backend instead of a stale region.
            app.setCurrentRegion(null);
        }
        // The OTP URL structure may differ between servers; let it be re-detected for the new server.
        app.setUseOldOtpApiUrlVersion(false);
        return true;
    }

    /**
     * Builds one profile per active region in the bundled regions file (name + OBA base URL + OTP
     * base URL), de-duplicated by name. Note: this performs a synchronous parse of the packaged
     * resource and should be called off the main thread.
     */
    @NonNull
    public static List<ServerProfile> buildProfilesFromPackagedRegions(@NonNull Context context) {
        List<ServerProfile> result = new ArrayList<>();
        Set<String> seenNames = new HashSet<>();
        for (ObaRegion region : RegionUtils.getRegionsFromResources(context)) {
            if (region == null) {
                continue;
            }
            String name = region.getName();
            String oba = region.getObaBaseUrl();
            if (TextUtils.isEmpty(name) || TextUtils.isEmpty(oba)) {
                continue;
            }
            if (!seenNames.add(name)) {
                continue;
            }
            result.add(new ServerProfile(name, oba, emptyToNull(region.getOtpBaseUrl())));
        }
        return result;
    }

    private static String prefKey() {
        return Application.get().getString(R.string.preference_key_server_profiles);
    }

    @Nullable
    static String emptyToNull(@Nullable String s) {
        return TextUtils.isEmpty(s) ? null : s;
    }
}
