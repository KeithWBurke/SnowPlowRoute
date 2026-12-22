# Snow Plow Route

Native Android app for Keith Burke’s snow plow business. It converts the original single-file HTML Snow Plow Route tool into a Kotlin + Jetpack Compose app with local Room storage, proof-of-service photos, day reports, JSON backup import/export, and property snowfall analytics from Environment and Climate Change Canada.

- **Package:** `ca.keithburke.snowplowroute`
- **Min SDK:** 26
- **Target / compile SDK:** 35

## Features

### Customers
- Add, edit, and delete customers (name required)
- Fields: name, address, phone, plow cost, salt cost, notes
- Snowfall badge/shortcut on each customer card

### Daily Route
- Date bar with previous/next day and a native date picker
- Load customers onto the selected day without duplicates
- Running **Day Total** from completed stops only: `(plowCost × plowCount) + (saltCost × saltCount)`
- Stop cards with completion checkbox, plow/salt counts (0–6), reorder, camera/gallery photo, SMS photo share, and remove
- Complete Day & Save Report, email/share/copy/save the report, and delete that day’s photos
- Clear Day Checks

### Snowfall
- Property-tied monthly calendar
- Nearest active ECCC climate station for the customer address (or a location override)
- Three-way comparison: this year, last year same date, historical average for that calendar date
- Cumulative hourly running-total bar chart with tap-to-inspect
- cm / in toggle (default **cm**)
- Room cache for station IDs, daily totals, climatology, and hourly arrays
- Weather source: [MSC GeoMet](https://api.weather.gc.ca) (`climate-stations`, `climate-daily`, `climate-hourly`)
- Attribution: Weather data: Environment and Climate Change Canada (MSC GeoMet)
- Canadian locations only

Daily snow comes from GeoMet `TOTAL_SNOW` (cm). Hourly snowfall is estimated from `PRECIP_AMOUNT` when `TEMP <= 1.0°C` (1 mm precip ≈ 1.0 cm snow) and scaled so the 24-hour cumulative total matches the official daily `TOTAL_SNOW` when that value is available.

### Backup
- **Export Backup** writes JSON compatible with the HTML app’s `snowPlowData_v2` structure
- **Import Backup** reads `snow-plow-backup-*.json` files from the HTML app, including base64 photos

## Open in Android Studio

1. Install [Android Studio](https://developer.android.com/studio) with Android SDK 35.
2. **File → Open** and select this repository.
3. Let Gradle sync, then run the `app` configuration on a device or emulator.

## Build from the command line

```bash
# Debug APK + unit tests
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install it on a phone with USB debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and open it, allowing installs from that source if Android asks.

## CI

`.github/workflows/android-build.yml` runs unit tests, assembles the debug APK, and uploads the APK artifact on push and pull request.

## Notes

- Photos are stored as compressed JPEGs in app-private storage. The database keeps file paths only.
- Camera capture uses `FileProvider`. The camera hardware feature is optional so the app still installs on devices without a camera.
- Snowfall lookups need network access the first time a property/date is loaded. Cached dates can be revisited offline.
