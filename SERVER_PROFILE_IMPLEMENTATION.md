# Server Profile Feature Implementation Summary

## Overview
Added a named server profile feature to the Advanced Settings screen, allowing developers to save, switch, delete, and import OBA/OTP URL configurations instead of manually re-typing URLs for different test environments.

## Files Created (3)

### 1. `ServerProfile.java`
**Location:** `onebusaway-android/src/main/java/org/onebusaway/android/io/elements/ServerProfile.java`

Simple POJO with three fields:
- `name` - user-defined profile name
- `obaUrl` - OBA API server URL
- `otpUrl` - OTP API server URL (nullable)

### 2. `ServerProfileManager.java`
**Location:** `onebusaway-android/src/main/java/org/onebusaway/android/util/ServerProfileManager.java`

Utility class providing:
- `getProfiles(context)` - deserialize profiles from SharedPreferences (Gson JSON array)
- `saveProfiles(context, profiles)` - serialize profiles to SharedPreferences
- `addProfile(context, profile)` - add with URL normalization, rejects duplicates
- `deleteProfile(context, index)` - remove by index
- `activateProfile(context, profile)` - **core method** that:
  - Normalizes URLs (prepends https://, strips trailing slashes)
  - Writes to same SharedPreferences keys as manual EditTextPreferences
  - Clears current region via `Application.get().setCurrentRegion(null)`
  - Resets OTP URL version tracking
  - Records active profile name
- `importFromCurrentRegion(context, name)` - creates profile from current region's URLs
- `normalizeUrl(url)` - URL normalization logic
- `getActiveProfileName(context)` / `clearActiveProfile(context)` - active profile tracking
- `profileExists(context, name)` - duplicate name check

### 3. `ServerProfilesDialog.java`
**Location:** `onebusaway-android/src/main/java/org/onebusaway/android/ui/ServerProfilesDialog.java`

DialogFragment with Material Design UI:
- **Main screen**: List of saved profiles with active indicator
- **Profile actions**: Tap profile → Activate / Delete options
- **Save current**: Prompt for name → save current OBA/OTP URLs
- **Import from region**: Prompt for name → import from current region's URLs
- **Empty state**: "No saved profiles" message

## Files Modified (4)

### 1. `preferences_advanced.xml`
**Added:** Server profiles preference entry above the OBA/OTP URL fields
```xml
<Preference
    android:key="@string/preference_key_server_profiles_list"
    android:title="@string/preferences_server_profiles_title"
    android:summary="@string/preferences_server_profiles_summary" />
```

### 2. `donottranslate.xml`
**Added:** 2 SharedPreferences keys
```xml
<string name="preference_key_server_profiles_list">server_profiles_list</string>
<string name="preference_key_active_server_profile">active_server_profile</string>
```

### 3. `strings.xml`
**Added:** 17 UI strings for server profiles feature (titles, messages, confirmations)

### 4. `SettingsActivity.java`
**Modified `AdvancedSettingsFragment`:**
- Added `mServerProfilesPref` field
- Implemented `ServerProfilesDialog.OnProfileChangedListener` interface
- Added click handler to show `ServerProfilesDialog`
- Added `updateServerProfilesSummary()` to show active profile name or count
- Added `onProfileActivated()` callback to set `mProfileChanged` flag
- **Clear active profile** when user manually edits OBA/OTP URLs (prevents stale indicator)
- **Hide server profiles preference** when `BuildConfig.USE_FIXED_REGION` is true

**Modified `SettingsActivity`:**
- Added `mProfileChanged` boolean field
- Added `setProfileChanged(boolean)` setter method
- Modified `onDestroy()` to call `NavHelp.goHome()` when profile changed (refreshes home page and trip planner)

## How It Works

### Storage
- Profiles stored as Gson-serialized JSON array in SharedPreferences key `"server_profiles_list"`
- Active profile name stored in SharedPreferences key `"active_server_profile"`
- Gson 2.10.1 already an explicit dependency

### Activation Flow
1. User taps profile in dialog → confirmation dialog appears
2. On confirm:
   - URLs normalized (https:// prefix, trailing slashes stripped)
   - Written to same SharedPreferences keys as manual EditTextPreferences
   - Region cleared → all downstream URL resolution picks up custom URLs
   - OTP URL version reset
   - Active profile name saved
3. `mProfileChanged` flag set on SettingsActivity
4. Dialog dismissed, user returns to settings
5. On leaving settings: `NavHelp.goHome(CLEAR_TOP)` recreates HomeActivity
6. HomeActivity refreshes with new URLs, trip planner uses new OTP URL

### URL Resolution (No Changes Needed)
The existing URL resolution chain already reads from SharedPreferences on every call:
- `ObaContext.setBaseUrl()` → `Application.getCustomApiUrl()` → SharedPreferences
- `ObaContext.setBaseOtpUrl()` → `Application.getCustomOtpApiUrl()` → SharedPreferences
- `TripRequestBuilder.execute()` → `Application.getCustomOtpApiUrl()` → SharedPreferences

By writing to the same keys, profiles automatically work with all downstream consumers.

### Consistency Guarantee
- Home page: `HomeActivity` recreated via `NavHelp.goHome(CLEAR_TOP)` → picks up new OBA URL
- Trip planner: `TripRequestBuilder` reads OTP URL fresh on each request → picks up new OTP URL
- Bikeshare: `ObaContext.setBaseOtpUrl()` reads fresh → picks up new OTP URL
- No caching anywhere in the URL resolution chain

### Fixed Region Hiding
When `BuildConfig.USE_FIXED_REGION` is true (agencyY flavor):
- Server profiles preference removed from Advanced Settings UI
- Same pattern as experimental regions preference hiding

## Testing Checklist

1. **Build:** `./gradlew installObaGoogleDebug` (requires network for Gradle download)
2. **Navigate:** Settings → Advanced → Server profiles
3. **Manual input:** Enter OBA/OTP URLs manually → verify they work
4. **Save:** Tap "Save current" → name it → verify it appears in list
5. **Switch:** Enter different URLs manually → tap a saved profile → verify summaries update and home page refreshes
6. **Import:** With a region selected, tap "Import from region" → verify profile created with region's URLs
7. **Delete:** Delete a profile → verify it's removed from list
8. **Active indicator:** Verify "(active)" shows next to currently applied profile
9. **Manual edit clears active:** Activate a profile → manually change OBA URL → verify active indicator disappears
10. **Fixed region:** Build agencyY flavor → verify Server profiles preference is hidden
11. **Trip planner sync:** Activate a profile with OTP URL → open trip planner → verify it uses the profile's OTP server

## Key Design Decisions

1. **Profiles write to same SharedPreferences keys** as manual input → zero changes needed to URL resolution chain
2. **`NavHelp.goHome(CLEAR_TOP)`** after activation → guarantees home page and trip planner refresh
3. **Active profile cleared on manual edit** → prevents stale indicator
4. **URL normalization on both save AND activate** → defense in depth
5. **Fixed-region flavors hide the preference entirely** → same guard as experimental regions
6. **Gson serialization** → simple, atomic, no database needed

## Benefits

- **No more re-typing URLs** for different test environments
- **One-tap switching** between server configurations
- **Named profiles** for easy identification
- **Import from region** for quick setup
- **Active indicator** shows current configuration at a glance
- **Consistent state** across home page and trip planner
- **Backward compatible** — existing manual input fields still work
