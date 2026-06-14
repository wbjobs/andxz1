# Product Flavor Configuration

This directory contains modular Gradle configuration files for each white-label brand flavor.

## Architecture

Instead of a large `productFlavors {}` block in `build.gradle`, each brand has its own configuration file:

```
flavors/
├── README.md            # This file
├── load-flavors.gradle  # Auto-loader script (applied from build.gradle)
├── oba.gradle           # OneBusAway (original brand)
├── agencyX.gradle       # Sample multi-region brand
├── agencyY.gradle       # Sample fixed-region brand
└── kiedybus.gradle      # KiedyBus (Poland)
```

## Brand tooling

Three Gradle tasks (defined in `flavors/brand-tooling.gradle`) automate onboarding and guard against the most common white-label mistakes:

| Command | Purpose |
|---|---|
| `./gradlew scaffoldBrand -Pbrand=<name> -PappId=<applicationId> [-PfixedRegion=true] [-PappName="Name"]` | Generate a new brand: `flavors/<name>.gradle`, the `src/<name>/res` skeleton, and a placeholder `google-services.json` client so the first build succeeds. |
| `./gradlew validateBrands` | Fail-fast checks for every brand: required resources, a non-blank `app_name`, `%1$s` placeholder consistency in string overrides, and `google-services.json` coverage. Runs automatically as part of `check` (CI) and before the Google Services tasks. |
| `./gradlew brandReport` | Read-only summary of every brand: `applicationId`, Firebase coverage, and the Build Variant names it produces (e.g. `agencyXGoogleDebug`). |

You can also pass `-PbrandFilter=<name>[,<name>...]` to any build to configure only the listed brands' variants (handy for decluttering the Build Variants panel when many brands exist). Leaving it unset builds every brand as before.

## Adding a New White-Label Brand

### Step 1: Scaffold the brand (recommended)

Run `scaffoldBrand` to generate the flavor config, the `src/<brand>/res` skeleton, and a placeholder `google-services.json` client entry so the first build succeeds:

```bash
./gradlew scaffoldBrand -Pbrand=mybrand -PappId=com.mybrand.transit
# Fixed-region brand (single region, like agencyY):
./gradlew scaffoldBrand -Pbrand=mybrand -PappId=com.mybrand.transit -PfixedRegion=true -PappName="My Brand"
```

This generates `flavors/mybrand.gradle` and `src/mybrand/res/values/{strings,colors,do_not_translate}.xml` (plus `values-night/colors.xml`), each pre-filled with TODO placeholders. Customize the generated files as described in the steps below, then run `./gradlew validateBrands`.

<details>
<summary>Manual alternative (without scaffoldBrand)</summary>

Copy `agencyX.gradle` (for multi-region) or `agencyY.gradle` (for fixed-region) and rename it to your brand name:

```bash
cp flavors/agencyX.gradle flavors/mybrand.gradle
```

Edit the file and update:

1. **Flavor name** - Change `agencyX {` to `mybrand {`
2. **Application ID** - Your unique package name (e.g., `com.mybrand.transit`)
3. **Pelias key reference** - Update `getPeliasKey(name)` (or use empty string)
4. **Region settings** - Set `USE_FIXED_REGION` and related fields
</details>

### Step 2: Create Resource Directory

Create minimal resources in `src/mybrand/res/`:

```
src/mybrand/
└── res/
    ├── values/
    │   ├── strings.xml          # Just app_name (required)
    │   ├── colors.xml           # Theme colors (required)
    │   └── do_not_translate.xml # API keys, URLs (required)
    └── mipmap-*/
    │   ├── ic_launcher.png      # App icon (all densities)
    │   └── ic_launcher_round.png
    └── values-night/
        └── colors.xml          # Theme colors (required)
```

#### Minimal strings.xml (thanks to placeholder system)

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">My Brand</string>
</resources>
```

That's it! All other branded strings use `%1$s` placeholders that automatically substitute your app name.

**Note:** A few strings are referenced directly in XML layout files and cannot use placeholders (the placeholder would display as literal text). These strings are handled programmatically in the Java code to support the app name substitution. You don't need to do anything special for these.

#### colors.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="brand_color">#YOUR_PRIMARY_COLOR</color>
    <color name="brand_color_dark">#YOUR_DARK_COLOR</color>
    <color name="theme_muted">#YOUR_MUTED_COLOR</color>
    <color name="theme_accent">#YOUR_ACCENT_COLOR</color>
    <color name="tutorial_background">#dfYOUR_PRIMARY</color>
    <color name="ic_launcher_background">#YOUR_PRIMARY_COLOR</color>
    <!-- Keep on-time arrivals green even if your theme isn't green -->
    <color name="stop_info_ontime">#4CAF50</color>
</resources>
```
To override material 3 colors, please checkout the [theme builder](https://material-foundation.github.io/material-theme-builder).

#### do_not_translate.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="apiv2_key">YOUR_GOOGLE_MAPS_API_KEY</string>
    <!-- Only if using custom regions API: -->
    <string name="regions_api_url">https://your-domain.com/regions.json</string>
</resources>
```

### Step 3: Generate Launcher Icons

Use [Android Asset Studio](http://romannurik.github.io/AndroidAssetStudio/icons-launcher.html) to generate icons for all densities:
- mdpi (48x48)
- hdpi (72x72)
- xhdpi (96x96)
- xxhdpi (144x144)
- xxxhdpi (192x192)

### Step 4: Add Firebase Configuration (Optional)

Add your app's Firebase client info to `google-services.json`. See `REBRANDING.md` for detailed instructions.

**Note on API key security:** Firebase API keys in `google-services.json` are safe to commit to version control. Unlike server-side API keys, these client-side keys are designed to be embedded in apps and are protected by:
- Package name restrictions (the key only works for your specific app ID)
- SHA-1 certificate fingerprint restrictions (the key only works with your signing certificate)

The keys cannot be used by other apps or for server-side access.

### Step 5: Validate and Build

Validate your brand first, then build. `validateBrands` also runs automatically in CI (as part of `check`) and before the Google Services tasks, so catching issues locally saves a round-trip:

```bash
./gradlew validateBrands
./gradlew assembleMybrandGoogleDebug
```

## Configuration Reference

### Multi-Region Configuration (like `agencyX.gradle`)

```groovy
buildConfigField "boolean", "USE_FIXED_REGION", "false"
// All FIXED_REGION_* fields should be null or placeholder values
```

### Fixed-Region Configuration (like `agencyY.gradle`)

```groovy
buildConfigField "boolean", "USE_FIXED_REGION", "true"
buildConfigField "String", "FIXED_REGION_NAME", "\"Your Region\""
buildConfigField "String", "FIXED_REGION_OBA_BASE_URL", "\"https://api.example.com/api\""
// ... configure all region bounds and features
```

## Benefits of This Architecture

1. **Isolation** - Each brand's config is self-contained
2. **Maintainability** - Easy to review PRs that add new brands
3. **Scalability** - build.gradle stays clean regardless of brand count
4. **Discoverability** - Clear pattern for new white-labelers to follow

## Troubleshooting

### Gradle build fails after adding a new flavor file

**Symptom:** Build fails with syntax errors or "Could not find method" errors.

**Cause:** The flavor `.gradle` file has a syntax error or incorrect structure.

**Solution:**
1. Verify the file uses `android.productFlavors { }` block (not just `productFlavors { }`)
2. Check for missing quotes, brackets, or commas
3. Ensure all `buildConfigField` values are properly quoted
4. Compare your file against a working example like `agencyX.gradle`

### String shows literal `%1$s` instead of the app name

**Symptom:** User sees text like "Welcome to %1$s!" instead of "Welcome to MyBrand!"

**Cause:** The string is being displayed without passing the format argument.

**Solution:**
1. Find where the string is used in Java/Kotlin code
2. Change `getString(R.string.my_string)` to `getString(R.string.my_string, getString(R.string.app_name))`
3. If the string is referenced in XML layout (`android:text="@string/..."`), you must set it programmatically instead:
   ```java
   TextView tv = findViewById(R.id.my_text_view);
   tv.setText(getString(R.string.my_string, getString(R.string.app_name)));
   ```

### App crashes with "Format string has wrong number of arguments"

**Symptom:** App crashes when displaying a string, with a `MissingFormatArgumentException`.

**Cause:** A translated string is missing the `%1$s` placeholder that exists in the English version.

**Solution:**
1. Check the translation file (`values-XX/strings.xml`) for the affected string
2. Ensure it has the same `%1$s` placeholder as the English version in `values/strings.xml`
3. Run `./gradlew lint` to check for `StringFormatInvalid` warnings

### New flavor doesn't appear in Build Variants

**Symptom:** After adding a new flavor file, it doesn't show up in Build Variants.

**Solution:**
1. Sync Gradle: File → Sync Project with Gradle Files
2. If that doesn't work, try: File → Invalidate Caches and Restart
3. Verify the flavor file is in the `flavors/` directory and ends with `.gradle`
4. Confirm the brand is registered and see the variant names it should produce: `./gradlew brandReport`
5. Check that variants aren't being filtered out: a `-PbrandFilter=` value (on the command line or in `gradle.properties`) hides every brand not listed. Remove it to see all brands again.
