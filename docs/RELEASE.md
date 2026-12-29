# Releasing FitBuddy

How to produce, check and sign a release build. Commands are for the project root; on
Windows use `gradlew.bat`.

## 1. Upload key (once)

Release builds are signed with the key in `keystore.properties`, which Git ignores. Without
that file the build still works, but it is signed with the debug key and prints a warning.
A debug-signed build can be installed for testing but must never be published.

Create the key with the JDK's `keytool` (Android Studio ships one in `jbr/bin`):

```
keytool -genkeypair -v -keystore fitbuddy-upload.jks -alias fitbuddy -keyalg RSA -keysize 4096 -validity 10000
```

Keep the `.jks` file outside the repository, and back it up with its passwords somewhere
safe. With Play App Signing, Google holds the real app-signing key and this is only the
upload key, which Play support can reset if it is lost.

Then create `keystore.properties` in the project root:

```
storeFile=C:/path/outside/the/repo/fitbuddy-upload.jks
storePassword=...
keyAlias=fitbuddy
keyPassword=...
```

## 2. Version

In `app/build.gradle.kts`, raise `versionCode` for every upload, and set `versionName` to
what users should see (currently `1.0.0-rc.1`).

## 3. Checks before every release

1. `./gradlew :app:testDebugUnitTest :domain:test`: unit tests.
2. `./gradlew :app:connectedDebugAndroidTest`, on an emulator or phone. This includes
   `MigrationChainTest`, which upgrades a version 1 database with user data through every
   migration. Check the result XML in `app/build/outputs/androidTest-results/connected/`,
   because Gradle can report success when the device dropped and no tests ran.
3. When the database schema changed: a new `app/schemas/.../N.json`, a migration and a
   migration test exist, and `MigrationChainTest` still passes.
4. Regenerate the Baseline Profile after larger UI changes (section 4) and commit
   `app/src/release/generated/baselineProfiles/`.
5. `./gradlew :app:bundleRelease :app:assembleRelease`.
6. Install the release APK on a phone and walk through: onboarding, a full workout,
   Progress, creating a backup and restoring it, and sharing a plan and importing it.
7. Record APK size and startup time in `docs/DEVELOPMENT_CHECKLIST.md`.

## 4. Baseline Profile and benchmarks

The `:baselineprofile` module drives the app through startup and its main screens and
records which code runs. The resulting profile ships in the app, and the code it lists is
compiled ahead of time on install, so first launches do not run in the interpreter.
`profileinstaller` applies it for installs that do not come through Play.

```
./gradlew :app:generateReleaseBaselineProfile
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
```

The second command runs the startup benchmarks (cold start with and without the profile,
and warm start) and the library scrolling benchmark. Results are in
`baselineprofile/build/outputs/connected_android_test_additional_output/`. Emulator results
are only indicative; release figures need a physical mid-range phone.

## 5. Shrinking

R8 (full mode) and resource shrinking are on for release builds. The project needs no
keep rules of its own (see `app/proguard-rules.pro`): Room, Navigation and
kotlinx.serialization ship their own. If you add reflection, say a library that reads
classes by name, add a commented rule and repeat the release walkthrough, because unit
tests do not run the shrunk build.
