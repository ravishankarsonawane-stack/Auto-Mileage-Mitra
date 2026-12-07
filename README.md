# Auto Mileage Mitra — Android starter

Standalone Android app starter. It does not touch VidyarthiMitra.

## Current starter features
- Start/Stop a day-long GPS foreground tracking session.
- Fused high-accuracy location updates; stores accumulated distance locally.
- CNG fill entries (kg, rupees, full-tank flag).
- Full-tank-to-full-tank average: distance since previous fill / kg entered at the next fill.
- Local-only storage; no account or paid backend.

## Important before APK release
This is a first implementation starter, **not a tested release APK**.
1. Build with Android Studio / GitHub Actions using JDK 17 and Android SDK 35.
2. On Samsung, grant precise location and notifications. For screen-off tracking, set App info → Permissions → Location → Allow all the time (where offered), and Battery → Unrestricted.
3. Test a real route against the vehicle odometer / known distance. GPS can under/over-count in dense streets, under flyovers, indoors, and during weak signal.
4. Validate Android 13–15 background-location permission flow and Samsung battery management before production.
5. Add robust persistence/recovery, trip reset per day, CSV/PDF export, and test cases before relying on the totals for money decisions.

## Build
Open this folder in Android Studio and build the `app` module. The project uses Android Gradle Plugin 8.7.3 and Kotlin 2.0.21. Java and Kotlin compilation target JVM 17.


> Build automation is configured in `.github/workflows/build-apk.yml`.
