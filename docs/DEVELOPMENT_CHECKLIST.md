# Development checklist

Legend: [x] done and verified · [~] written but not yet verified · [ ] not started

## Milestone 1 — Project foundation (verified 2026-12-16)
- [x] Gradle project: version catalog, wrapper 9.9.3 (checksum pinned), `:app` + `:domain`
- [x] Kotlin 2.4 (AGP built-in), Compose, Material 3 custom dark theme and design tokens
- [x] Bottom navigation, 5 tabs, type-safe routes, per-tab state restore
- [x] Room database v1 (UserProfile), schema exported to `app/schemas/`, DAO
- [x] DataStore preferences (weight unit, onboarding flag)
- [x] Manual DI (`AppContainer`)
- [x] Units setting persists (first working feature)
- [x] Build verified: `gradlew assembleDebug assembleRelease`
- [x] Unit tests: 7/7 pass (WeightConversion 3, Greeting 3, ProfileViewModel 1)
- [x] Instrumented tests on API 37 emulator: 5/5 pass (Navigation 3, UserProfileDao 2)
- [x] Release build size recorded
- [ ] Interactive check of the kg/lb toggle on a device (covered by the unit test, not yet by a UI test)

## Milestone 2 — Onboarding and profile
- [ ] Onboarding flow (skippable optional steps) gated by DataStore
- [ ] Profile, goals, experience, availability, preferences
- [ ] Locations + per-location equipment (catalogue seeded)

## Milestone 3 — Exercise library
- [ ] Versioned JSON seed, idempotent import
- [ ] Search + filters (muscle, equipment, location, difficulty), under 200 ms
- [ ] Exercise detail, vector illustrations

## Milestone 4 — Workout planner
## Milestone 5 — Workout generator
## Milestone 6 — Active workout
## Milestone 7 — Exercise media
## Milestone 8 — History and progress
## Milestone 9 — Backup and release

## Measurements log
| Date | Milestone | Debug APK | Release APK | Cold start (median) | Device |
|---|---|---|---|---|---|
| 2026-12-16 | M1 | 13.5 MB | 1.2 MB | ~1.06 s (5 runs: 836–1076 ms, `am start -W`) | API 37 emulator on dev PC, not a reference device |

Emulator start times are indicative only. Real targets need a physical mid-range phone and Macrobenchmark (M9).
