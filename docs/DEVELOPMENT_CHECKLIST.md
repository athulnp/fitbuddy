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

## Milestone 2 — Onboarding and profile (verified 2026-12-16)
- [x] 8-step onboarding (welcome + 7 skippable questions) gated by a DataStore flag; "Skip for now" finishes with defaults
- [x] Profile: name, birth year, height, goals, experience, availability, focus muscles, movements to avoid, limitations note
- [x] Validation rules in `:domain` (`ProfileRules`), shared by onboarding and Edit profile
- [x] Equipment catalogue (22 items, 6 categories) seeded lazily and idempotently; fitness goals seeded too
- [x] Locations (gym/home/outdoor/custom) with separate equipment each; suggested presets; add/rename/delete (at least one kept)
- [x] Edit profile screen; Profile tab summary; Home greets by name
- [x] Unit tests: 34/34 pass (domain 17, app 17)
- [x] Instrumented tests on API 37 emulator: 16/16 pass (navigation 3, onboarding flow 4, profile DAO 4, locations/seed/setup 5)
- [x] Manual release-build walkthrough with screenshots; fixed unreadable step titles found there
- Known gaps:
  - Onboarding answers live in memory until Finish; if Android kills the app mid-onboarding, it restarts at Welcome.
  - No UI test yet for the Locations / Edit profile screens (their logic is covered by unit and DAO tests).
  - Profile has no body weight; it will be tracked as a measurement in M8.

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
| 2026-12-16 | M2 | — | 1.52 MB | ~0.84 s (10 runs: 762–972 ms, after onboarding) | same emulator, 8 min after cold boot |

Emulator start times are indicative only. Real targets need a physical mid-range phone and Macrobenchmark (M9).
