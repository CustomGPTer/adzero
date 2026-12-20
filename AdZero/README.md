# AdZero 1.0.4

Android 10+ on-device DNS filtering with encrypted resolvers, TTL-aware memory
cache, live local activity, category statistics, configurable blocklists,
Private DNS setup mode, three widgets, scheduled background updates and an
optional app lock. The five main tabs are written in Jetpack Compose.
Revision 4 adds protection health checks, temporary end-to-end DNS tests,
controlled VPN replacement, safer rollback, active-rule reporting, cancellable
progress, import reports, resolver and TCP reliability, and improved widgets.

For Android integration tests use a fresh emulator/test installation, not a
production installation: `./gradlew assembleDebugAndroidTest`. Install the
debug app and its debug androidTest APK, then run
`adb shell am instrument -w uk.jj.adzero.test/uk.jj.adzero.AdZeroDeviceTests`.
The runner checks app startup and welcome rendering plus backup and core
integration behavior. It does not grant VPN consent or test live network traffic.
Revision 3 adds prominent Private DNS limitations, a guided Local VPN mode
switch, clearer inactive filter settings, an advert troubleshooting guide and
an explicit, user-initiated Private DNS advertising-domain diagnostic.
Revision 2 adds independent Wi-Fi/mobile profiles, multiple custom lists,
optional CNAME filtering, cancellable updates, resolver health, streaming
authenticated backups, protected external controls and offline troubleshooting.

Developed by Jonathan Jackson. Privacy by design.

## Build

Use JDK 17 or 21, SDK Platform 35 and Build Tools 37.0.0. Set `ANDROID_HOME`.
The release keystore is in the project root. Run `./gradlew assembleRelease`.
Gradle resolves the pinned Compose and AndroidX dependencies from its standard
repositories. Use `./gradlew lintRelease` to run the full Android lint check.
See `handover.txt` for signing credentials, permission and licence details,
validation results, known limitations and device acceptance checks.

This source archive is private because it contains release signing material.
Only publish the signed APK. Preserve the signing key for future updates.
