# FitBuddy

Your personal workout companion — anywhere, anytime.

An offline-first Android fitness app (Kotlin, Jetpack Compose, Room). No account, backend or analytics.

## Requirements
- Android Studio (bundles the JDK and Android SDK)
- Android SDK Platform 37.1 (Gradle downloads it on first build)

## Build and test
```
gradlew assembleDebug                 # build
gradlew test                          # JVM unit tests (:domain and :app)
gradlew connectedDebugAndroidTest     # UI and database tests, needs an emulator or device
gradlew assembleRelease               # minified release APK, for size checks
```

## Docs
- [Architecture, navigation map, database plan](docs/ARCHITECTURE.md)
- [Development checklist](docs/DEVELOPMENT_CHECKLIST.md)
