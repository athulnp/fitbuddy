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

## Milestone 3 — Exercise library (verified 2026-12-17)
- [x] 70 exercises in versioned `assets/exercises.json`, imported on first use, idempotent (upsert by stable ID)
- [x] Database v2 via `AutoMigration(1, 2)`; migration test keeps v1 user data
- [x] Search (case, punctuation and word-order tolerant) and filters: main muscle, equipment, difficulty, "can be done at" a saved location
- [x] Search under 200 ms: in-memory, JVM test filters 5,000 exercises within budget
- [x] Exercise detail: front/back muscle map (Compose Canvas, no images), movement, difficulty, equipment, where it can be done, steps, mistakes, safety, alternatives
- [x] Library opens from Workouts and from Home; video placeholder names M7
- [x] New dependency: kotlinx-serialization-json 1.9.0 (release APK +0.06 MB); room-testing for tests only
- [x] Unit tests: 52/52 pass (domain 19, app 33), including validation of the real seed file
- [x] Instrumented tests on API 37 emulator: 24/24 pass (adds seed/migration 3, library UI 5)
- [x] Manual release-build walkthrough with screenshots (list, filters, search, detail)
- Known gaps:
  - Exercise content is written for this app and reviewed for safety in wording, but has not been checked by a qualified coach.
  - Search matches names only (not muscles or synonyms like "pullup").
  - Library filters reset if Android kills the app while it is in the background.

## Milestone 4 — Workout planner (verified 2026-12-18)
- [x] Plans with split type (Full body, PPL, Upper/Lower, Bro, A/B, Custom), optional location, default days per split
- [x] Workout days: add, rename, reorder, duplicate, delete (1–7 per plan)
- [x] Exercises per day from the library picker (pre-filtered to the plan's location): add, remove, reorder, sets, rep range, target weight (kg/lb), rest
- [x] Duplicate and delete plans; every change saved immediately
- [x] Duration estimate per day; warning when the plan's location lacks equipment for an exercise
- [x] Weekly schedule on the Plans tab with advice (too many days, no rest day, same muscles back to back)
- [x] Database v3 via `AutoMigration(2, 3)`, migration test; no new dependencies
- [x] Unit tests: 68/68 pass (domain 31, app 37)
- [x] Instrumented tests on API 37 emulator: 34/34 pass (adds plan repository/migration 6, planner UI 4)
- [x] Manual release-build walkthrough with screenshots (new plan, plan editor, picker, day editor, targets dialog, schedule)
- Known gaps:
  - Time-based exercises (plank, wall sit, cardio) use reps for now; a "seconds" target type is needed before M6 logging.
  - Reordering uses up/down buttons, not drag and drop.
  - ~~Spec deviation from M3: muscles/equipment/alternatives are columns, not many-to-many tables.~~ Fixed below.
  - ~~The final Plans-tab spacing tweak was verified by the release build only.~~ Covered by the device run below.

## Spec fix — Exercise join tables (verified 2026-12-18)
- [x] `exercise_muscle` (with PRIMARY/SECONDARY role), `exercise_equipment` (FK to `equipment`), `exercise_alternative` (ordered, self-referencing)
- [x] Database v4 via `AutoMigration(3, 4)` dropping the four list columns; exercise seed version 1 → 2 so upgraded installs refill the links
- [x] Migration test from v3 with a saved plan: plan reference kept, links refilled on first read
- [x] Re-seed test: links replaced without duplicates
- [x] Unit tests: 70/70 pass (adds ExerciseMapper 2)
- [x] Instrumented tests on API 37 emulator: 36/36 pass
- [x] Release APK 1.63 MB (unchanged); no new dependencies
## Milestone 5 — Workout generator (verified 2026-12-18)
- [x] Deterministic rules-based engine in `:domain` (`WorkoutGenerator`, `GeneratorRules`, `GoalTargets`, `WorkoutStructures`); no AI, network or randomness
- [x] Exercise filtering: location equipment (or bodyweight only), avoided movement patterns, excluded exercises, difficulty by experience
- [x] Structure by weekly frequency; muscle balance through slot templates and day muscle regions; focus muscles; goal-specific finishers and warm-ups
- [x] Conservative targets per goal and experience; never a target weight; beginners capped at 4 sessions and 3 sets; always a rest day
- [x] Duration estimate and trimming to the available time; over-time warning when it still cannot fit
- [x] Recovery checks: generated week validated for back-to-back large muscles; recent-training input reorders the week (input tested, history arrives in M6)
- [x] Explanations ("Why this plan") and warnings ("Check before saving"), including gaps such as no biceps exercise at a bodyweight location
- [x] Too few compatible exercises handled with a clear message instead of a broken plan
- [x] Generator screen on the Plans tab: form pre-filled from the profile, preview, exclude exercise, another variation, optional weekly schedule (on by default only when none exists), Save opens the plan editor
- [x] `savePlan(draft, schedule)` writes the plan and schedule in one transaction; no schema change, no new dependencies
- [x] Unit tests: 89/89 pass (domain 43, app 46; adds generator 12, real-catalogue generator 4, generator ViewModel 3)
- [x] Instrumented tests on API 37 emulator: 39/39 pass (adds savePlan 1, generator UI 2)
- [x] Manual release-build walkthrough with screenshots (form, reasons and warnings, day preview, suggested week, saved plan, schedule)
- Fixed during the milestone: the real-catalogue test found Upper/Lower plans loading the back on consecutive days (deadlift on the lower day), and mobility plans counting a full-body stretch as training every muscle. Both fixed and covered by tests.
- Known gaps:
  - No session history until M6, so recovery and "training history" inputs are empty in the app.
  - Bodyweight-only pull days are thin (the catalogue has no bodyweight biceps or rowing exercise); the plan warns and suggests equipment.
  - Generator form choices reset on process death (same as library filters).
  - Time-based exercises (plank, cardio) still get rep targets.
## Milestone 6 — Active workout (verified 2026-12-18)
- [x] Session state machine (not started → in progress ⇄ paused → completed / cancelled) in `:domain`, applied by the repository in transactions
- [x] Set recording: reps or seconds, optional weight and RPE; each set persisted immediately with its completion time; correct or un-complete a set; add and remove (incomplete only) sets
- [x] Rest timer from a stored deadline: survives backgrounding and process death, freezes while paused, +30 s and skip; haptic at the end; background "Rest is over" notification via inexact alarm when permitted
- [x] Exercise substitution: suggested alternatives that fit the location, or any exercise from the library; completed sets stay with the original
- [x] Skip / un-skip exercise, add exercise mid-workout, notes, previous performance ("Last time: 60 kg × 12, …") with prefilled entries
- [x] Pause and resume; finish (with confirmation) or discard; workout summary (duration, exercises, sets, reps, timed work, weight lifted, notes)
- [x] Crash recovery: an active workout reopens on launch; verified on the release build by killing the process with a rest running
- [x] Start from Home (today's scheduled day, quick workout, resume) and from a workout day; full screen, no bottom bar; screen kept on
- [x] Timed exercises: `measure` on exercises and targets; planner, generator, duration estimate and validation use seconds for them
- [x] Database v5 via `AutoMigration(4, 5)` with migration test; exercise seed v3; no new dependencies
- [x] Unit tests: 97/97 pass (domain 51, app 46; adds session rules 8)
- [x] Instrumented tests on API 37 emulator: 50/50 pass (adds session repository 8 incl. migration, active workout UI 3)
- [x] Manual release-build walkthrough with screenshots (entry layout without scrolling, rest + permission prompt, restored after process kill, background notification, paused, summary)
- Fixed during the milestone: a rest left running after the final set (now cleared); UI tests were blocked by the in-context permission dialog (tests now pre-grant it).
- Known gaps:
  - Personal records are not detected yet (M8); the summary says so.
  - Device restart: the workout and timers are restored on next launch, but a pending rest alarm is lost (alarms do not survive reboot); the rest itself is already over by then.
  - Plans saved before v5 keep counting reps for timed exercises until their targets are edited or the exercise re-added.
  - No exercise demonstration media yet (M7); "How to" shows the muscle map, steps and safety notes.
  - Weight lifted is shown without a thousands separator (for example "1440 kg").
## Milestone 7 — Exercise media (verified 2026-12-18)
- [x] Static VectorDrawable illustrations: one per movement pattern, reused by all 70 exercises; list thumbnails, detail picture, "How to" in the workout, offline fallback
- [x] Animated WebP renderer behind `AnimatedImageLoader` (native `ImageDecoder`, API 28+, decoded off the main thread, size-capped); plays only while the screen is active; pause and replay; vector on API 26–27
- [x] CDN media manifest: configurable base URL (none in this build), relative paths, versioned, MIME, size, SHA-256, duration; invalid entries dropped
- [x] On-demand downloads only (detail screen and settings taps), with progress, cancel, retry and clear error messages
- [x] Local media cache: SHA-256 verification, corrupted files removed, separate LRU limits (animations 50 MB, videos 100 MB), clear all, remove individual videos; nothing in Room
- [x] Media fallback hierarchy per spec 8.6; core features never depend on the network
- [x] Optional Media3 video playback: explicit tap, muted loop, pause/replay, paused in background, released on leave; damaged-file vs device-decoder errors handled differently
- [x] INTERNET permission (media only); HTTPS-only release network config; debug allows localhost for tests
- [x] Dependency added: media3-exoplayer 1.11.1 (spec-required). Release APK 1.76 → 2.32 MB
- [x] Unit tests: 110/110 pass (domain 57, app 53; adds media rules 6, media manager 7)
- [x] Instrumented tests on API 37 emulator: 56/56 pass (adds media flow 5 with a local HTTP server, real H.264 clip playback 1)
- [x] Manual check with a local media server and generated sample media: thumbnails, vector fallback, on-demand manifest + animation download, animation playing (frames differ), offline error, settings screen
- Fixed during the milestone: a device decoder failure was reported as a damaged file and deleted (now kept and explained); limits shown as 52.4/104.9 MB because of binary vs decimal units (now 50/100 MB); two older planner UI tests raced a navigation and a dialog on a busy emulator (now wait for them)
- Known gaps:
  - No real media source or content: the shipped build has no base URL, so users see illustrations only. Producing and hosting clips (and choosing a provider) is a separate task.
  - On this emulator image the built-in "goldfish" H.264 decoder fails, so in-app video shows "cannot play on this device"; the same clip decodes with the platform software decoder in a test. Needs a check on a physical phone.
  - Illustrations are per movement pattern, not per exercise (a biceps curl shows the generic pulling figure).
  - Downloads are not resumed after interruption; they restart.
## Follow-up — Built-in exercise animations (verified 2026-12-18)
- [x] Looping stick-figure animation for all 70 exercises, with equipment props, drawn as vectors (no images, no network); generator script and contact-sheet preview in `tools/animations/`
- [x] Shown on the exercise page (pause, replay, "simplified animation" note) and in the workout "How to" dialog; plays only while visible; still frame when system animations are off
- [x] The "media source" note no longer appears when a built-in animation exists; downloaded media still takes priority
- [x] Every sheet reviewed by eye; fixed poses for flat and incline bench, pike push-up, pull-ups, dips, one-arm row, superman, split squat, overhead reach and floor contact
- [x] Unit tests: 114/114 pass (domain 57, app 57; adds animation asset checks 4, extra fallback cases in an existing test); instrumented 56/56 with animations disabled for tests
- [x] Release APK 2.32 → 2.35 MB
- Known gaps: schematic side-view figures, not coach-reviewed; one animation per exercise with no left/right or tempo options; front-view exercises (lateral raise, pull-apart, jumping jack, Russian twist) use a simplified front figure.

## Milestone 8 — History and progress (verified 2026-12-18)
- [x] Workout history: all finished workouts by month, workout detail (date, duration, sets with weight × reps, notes, records), cancelled workouts excluded
- [x] Exercise performance: per-exercise chart, change since last time, every past workout, its records; reachable from records, workout detail and the exercise page
- [x] Personal records: heaviest weight, best set, most reps, longest hold; detected when a workout is finished (first time = baseline); shown on the workout summary, the Progress tab and exercise history
- [x] Body measurements: body weight and six optional measurements, validated ranges, chart, add and delete
- [x] Charts: weekly workouts bar chart, body weight and measurement line charts, exercise progress line chart; single series, tap to read, validated mark colour
- [x] Calendar: month grid with workout days, previous/next month, tap a day for its workouts; month summary
- [x] Weekly summary (this week vs last week) on the Progress tab and Home
- [x] Database v6 via `AutoMigration(5, 6)` with migration test; no new dependencies
- [x] Unit tests: 124/124 pass (domain 64, app 60; adds progress rules 7, progress ViewModels 3)
- [x] Instrumented tests on API 37 emulator: 63/63 pass (adds progress repository 5 incl. migration, progress UI 2)
- [x] Manual release-build walkthrough with screenshots: two workouts (second heavier) set two records on the summary; Progress tab week, chart, calendar, records, body weight
- Fixed during the milestone: short workouts read "0 min" (now rounded up); a single chart point sat at the left edge with stacked identical labels (now centred, one label)
- Known gaps:
  - Measurements are recorded for today only (no back-dating) and lengths are in cm regardless of the weight unit.
  - Records are not recalculated if past data changes (finished workouts cannot be edited today, so this cannot happen yet).
  - Charts show the last 30 measurements; there is no zoom or date-range filter.
  - Workouts finished before this update have no stored records (none exist outside tests).
## Follow-up — More exercises and realistic demonstrations (verified 2026-12-29)
- [x] Catalogue 70 → 329 exercises (EX071–EX329 added, EX001–EX070 unchanged); 16 new equipment items
- [x] 77 exercises with a video of a real person; 295 with video or drawings; the other 34 use the animated figure, redrawn as a clothed body
- [x] Own thumbnails in the library, credit under each demonstration, "Exercise credits" in Profile
- [x] Unit tests pass; instrumented tests on API 37 emulator: 78/78
- [x] Release APK 20.9 MB (most of it the clips and drawings)
- Known gaps: not coach-reviewed; no real footage for 34 exercises; clips not yet checked on a physical phone.

## Milestone 9 — Backup and release

## Measurements log
| Date | Milestone | Debug APK | Release APK | Cold start (median) | Device |
|---|---|---|---|---|---|
| 2026-12-16 | M1 | 13.5 MB | 1.2 MB | ~1.06 s (5 runs: 836–1076 ms, `am start -W`) | API 37 emulator on dev PC, not a reference device |
| 2026-12-16 | M2 | — | 1.52 MB | ~0.84 s (10 runs: 762–972 ms, after onboarding) | same emulator, 8 min after cold boot |
| 2026-12-18 | M4 | — | 1.63 MB | ~0.41 s (10 runs: 284–1786 ms, emulator load < 2) | same emulator; readings while the emulator was busy were 0.75–1.09 s |
| 2026-12-18 | M5 | — | 1.67 MB | ~0.50 s (10 runs: 401–799 ms; load 1.37 before, 2.38 after) | same emulator; startup path unchanged, generator code loads only when its screen opens |
| 2026-12-18 | M6 | — | 1.76 MB | ~0.55 s (10 runs: 469–601 ms; load 1.96 before, 3.26 after) | same emulator; launch now also checks for an active workout, off the main thread after the first frame |
| 2026-12-18 | M7 | — | 2.32 MB | ~0.65 s (9 runs: 548–890 ms; first launch after install 2.5 s excluded; 1-min load 1.84 but 5-min 5.9) | same emulator, fresh install so it opens on the onboarding screen; emulator was still busy from the test run, so not directly comparable with M6 |
| 2026-12-18 | M8 | — | 2.40 MB | ~0.62 s (10 runs: 449–1446 ms; load 1.14 before, 3.96 after) | same emulator, opens on Home with two workouts of history; Home now also reads this week from history after the first frame |
| 2026-12-17 | M3 | 14.7 MB | 1.58 MB | ~0.38 s (10 runs: 263–542 ms); first launch after install 7.8 s | same emulator, long-running session |

Emulator start times are indicative only. Real targets need a physical mid-range phone and Macrobenchmark (M9).
