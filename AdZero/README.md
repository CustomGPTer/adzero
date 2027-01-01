# AdZero 1.0.8

Android 10+ on-device DNS filtering with encrypted resolvers, TTL-aware memory
cache, live local activity, category statistics, configurable blocklists,
Private DNS setup mode, three widgets, scheduled background updates and an
optional app lock. The five main tabs are written in Jetpack Compose.

For Android integration tests use a fresh emulator/test installation, not a
production installation: `./gradlew assembleDebugAndroidTest`. Install the
debug app and its debug androidTest APK, then run
`adb shell am instrument -w uk.jj.adzero.test/uk.jj.adzero.AdZeroDeviceTests`.
The runner checks app startup and welcome rendering plus backup and core
integration behavior. It does not grant VPN consent or test live network traffic.

Developed by Jonathan Jackson. Privacy by design.

## Build

Use JDK 21, SDK Platform 35 and Build Tools 37.0.0. Set `ANDROID_HOME`, then run
`./gradlew :app:assembleRelease`. Gradle resolves the pinned Compose and AndroidX
dependencies from its standard repositories. Use `./gradlew lintRelease` to run
the full Android lint check.

The release signing key is not in this repository. Without it the build is
unsigned. Official updates are signed with the original key, which is kept
private.
