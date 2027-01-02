# FitBuddy architecture

## 1. Layers and modules

Two Gradle modules. More modules would add build time without real benefit for a single app.

| Module | Type | Contains | May depend on |
|---|---|---|---|
| `:domain` | Pure Kotlin/JVM | Models, enums, repository interfaces, use cases, workout generator | kotlinx-coroutines-core only |
| `:app` | Android application | Compose UI, ViewModels, Room, DataStore, media, backup | `:domain`, AndroidX |

Because `:domain` cannot see Android, Room or Compose types, the generator and business rules stay portable (for a future iOS app via KMP, or a backend) and are tested on the JVM.

Packages inside `:app` (`com.fitbuddy`):

```
app/            AppContainer (manual DI), navigation/
core/
  database/     FitBuddyDatabase, entity/, dao/
  datastore/    UserPreferencesDataStore
  designsystem/ theme/ (colour, type, spacing, shape tokens), component/
data/
  mapper/       entity <-> domain
  repository/   Room/DataStore implementations of domain interfaces
  backup/       (M9) backup file format, validation, BackupManager, WorkoutSharing, SAF file access
feature/<name>/ Screen + ViewModel per feature
media/          (M7) manager/, cache/, manifest/, renderer/
```

Data flow: `Composable -> ViewModel (StateFlow<UiState>) -> domain repository interface -> data implementation -> Room/DataStore`. ViewModels expose immutable UI state and collect it with `collectAsStateWithLifecycle`. Screens are split into a stateful entry point (`ProfileScreen`) and a stateless content composable (`ProfileContent`) so they can be previewed and UI-tested without a ViewModel.

**DI:** `AppContainer` holds lazily created singletons and lives on `FitBuddyApplication`. ViewModels are built with `viewModelFactory { initializer { … } }`. A DI framework (Hilt) can replace this later without touching `:domain`.

## 2. Navigation map

```
Onboarding (M2, shown once; gated by DataStore flag)
  Welcome → Profile → Goals → Experience → Locations → Equipment → Availability → Preferences

Bottom navigation (5 tabs, one back stack each, state saved and restored)
├─ Home
│   ├─ Resume workout, or Start today's workout (from the weekly schedule) → Active Workout (M6)
│   ├─ Quick workout (empty, add exercises as you go) → Active Workout
│   └─ Exercise library shortcut → Exercise Library
├─ Workouts
│   ├─ Workout plans → Plan editor (M4) → Workout day → Exercise picker / sets-reps-rest dialog
│   │   └─ Plan editor → Share (M9) → Android Sharesheet
│   ├─ Import a shared workout (M9) → preview → Save → Plan editor (also opened from other apps)
│   └─ Exercise Library (M3) → Exercise Detail (muscle map, steps, mistakes, safety, alternatives)
├─ Plans
│   ├─ Weekly schedule with advice (M4)
│   └─ Workout Generator (M5): form → preview with reasons → Save → Plan editor (Workouts tab)
├─ Progress (M8)
│   ├─ This week vs last week, workouts per week (8-week bar chart)
│   ├─ Calendar → workouts on a day → Workout detail → Exercise history
│   ├─ Personal records → Exercise history (chart, change since last time, every workout)
│   ├─ Body weight chart → Measurements (all types, add, delete)
│   └─ Recent workouts → All workouts
└─ Profile
    ├─ Fitness profile, goals, experience (M2)
    ├─ Locations → Equipment per location (M2)
    ├─ Units (M1, working), notifications
    ├─ Backup and restore (M9): create file → SAF; choose file → preview → Add to my data / Replace
    └─ Media cache management (M7), About

Active Workout (full screen, no bottom bar; also started from a workout day) → Workout Summary
  └─ Add / replace exercise → library picker
```

Rule: starting a workout takes at most two taps from Home. Active Workout is a top-level destination outside the tabs, so an in-progress session restores straight to it on relaunch.

## 3. Database entity plan

Room is the source of truth. Enum vocabularies (muscle group, movement pattern, difficulty, location type, equipment category) are stored by name. Seeded reference rows use stable string IDs (`EX001`, `EQ_DUMBBELL`) so the seed is idempotent and backups stay portable. User-created rows use auto-generated `Long` IDs.

```
UserProfile (1 row)
 ├─< UserFitnessGoal >── FitnessGoal                      many-to-many
 └─< WorkoutLocation (GYM/HOME/OUTDOOR/CUSTOM)
        └─< UserEquipment >── Equipment                    per-location availability

Exercise (movement pattern, difficulty, steps, mistakes, safety notes)
 ├─< ExerciseMuscle (muscle, role PRIMARY | SECONDARY)               many-to-many with muscle groups
 ├─< ExerciseEquipment >── Equipment                               many-to-many
 └─< ExerciseAlternative (position) >── Exercise                    self many-to-many, ordered

WorkoutPlan (name, split type, location? ON DELETE SET NULL)
 └─< WorkoutDay (name, position)                                  CASCADE
       └─< WorkoutExercise (position, sets, reps min/max,          CASCADE
                            target weight kg?, rest s) ── Exercise
WorkoutSchedule (ISO day of week PK → WorkoutDay)                 CASCADE

WorkoutSession (state, startedAt, endedAt, pausedDuration, notes,
                planNameSnapshot, sourceWorkoutDayId nullable ON DELETE SET NULL)
 └─< WorkoutSessionExercise (order, plannedExerciseId?, performedExerciseId,
                             exerciseNameSnapshot, skipped)
       └─< WorkoutSet (setNumber, targetReps, actualReps, actualWeightKg, rpe?,
                       status, completedAt, note)

PersonalRecord (exerciseId, type: MAX_WEIGHT | MAX_REPS | MAX_VOLUME, value, setId, achievedAt)
ProgressMeasurement (type: BODY_WEIGHT | WAIST | …, value, unit, measuredAt)
```

Implemented so far (M2): `user_profile`, `fitness_goal`, `user_fitness_goal`, `equipment`, `workout_location`, `user_equipment`, `seed_metadata`.
- Profile preferences that are small enum sets (avoided movement patterns, focus muscles) are stored as comma-separated names via a `TypeConverter`. Unknown names are dropped on read, which keeps future backups forward-compatible.
- `equipment` and `fitness_goal` are seeded by `CatalogSeeder` the first time a repository needs them, not at startup. Rows are upserted by stable ID, and the seed version is written in the same transaction.
- Bodyweight is a catalogue item but is never stored per location; `WorkoutLocation.availableEquipmentIds` always includes it.
- Onboarding writes the profile, goals and locations in one transaction, then sets the DataStore completion flag. If the app dies in between, onboarding simply runs again and the transaction replaces the earlier data.

Added in M3 (schema version 2, `AutoMigration(1, 2)`): `exercise`.
- The catalogue lives in `assets/exercises.json` (versioned, 329 exercises) and is imported by `ExerciseSeeder` the first time the library opens, and again only when `ExerciseSeed.VERSION` increases. Rows are upserted by stable ID (`EX001`) and never deleted, so plans and history keep valid references.
- Muscles, equipment and alternatives were list columns in v2; v4 moved them to join tables (see below). Ordered text (steps, mistakes, safety notes) belongs to one exercise and stays in columns. `ExerciseSeedTest` still checks every equipment ID and alternative ID against the real asset, so a bad edit fails the build before the foreign keys would reject it on a device.
- Search and filters run in memory (`ExerciseSearch` in `:domain`) on `Dispatchers.Default`. A JVM test filters 5,000 exercises inside the 200 ms budget; the real catalogue has 329.
- "Can be done at" means every required piece of equipment is available at that location (bodyweight always is).
- The body map (`BodyShapes.kt`, `BodyFigure.kt`, `MuscleMap.kt`) is drawn with Compose `Canvas` from corner points, so it costs no image files and stays sharp at any size. The outline is traced from the 3D presenter of the videos. Finding the muscle under a finger is plain Kotlin and unit tested. It serves the body map screen (`MuscleExplorerScreen`), the "Train a muscle" row on Home and Workouts, the exercise page, the "Muscles this week" card on Progress (`ProgressMath.muscleWeek`), and the focus-muscle choice in the profile and generator. Names beside or below the figure always offer the same choice, for screen readers and large fingers.

Added in M4 (schema version 3, `AutoMigration(2, 3)`): `workout_plan`, `workout_day`, `workout_exercise`, `workout_schedule`.
- A plan is intended training: named, with a split type (Full body, Push/Pull/Legs, Upper/Lower, Bro, A/B, Custom) and an optional location. New plans start with the split's default days, which the user can rename, reorder, duplicate or delete (1–7 days, up to 20 exercises each).
- Every edit is written straight to Room ("saved automatically"), so there is no unsaved draft to lose on process death. Multi-row changes (create, duplicate, reorder) run in one transaction.
- Order is an explicit `position` column, not a unique constraint, so reordering is a simple batch of updates.
- Duplicating a plan deep-copies its days and exercises; the copy is independent. Schedule entries are not copied.
- The schedule maps each weekday to at most one workout day; deleting the day clears that weekday. `ScheduleValidation` (`:domain`) gives advice only: more days than the profile allows, no rest day, and large muscles trained on consecutive days (Sunday wraps to Monday).
- `WorkoutDuration` estimates session length as 3 s per rep plus planned rest between sets plus 60 s between exercises. M5's generator will reuse it.

Changed after M4 (schema version 4, `AutoMigration(3, 4)` with `Migration3To4`): `exercise_muscle`, `exercise_equipment`, `exercise_alternative`; the four list columns on `exercise` are dropped. This brings the M3 work in line with the spec's explicit many-to-many tables.
- The dropped columns held catalogue data only, so the migration does not copy them. `ExerciseSeed.VERSION` went from 1 to 2 with this change, and the seeder refills the join tables before the library or planner reads any exercise. Plans keep their `exercise_id` references because exercise rows are rebuilt with the same IDs.
- The join tables are owned by the seed: a re-seed deletes and re-inserts all their rows in the same transaction as the exercise upsert. The equipment catalogue is seeded first because `exercise_equipment` has a foreign key to `equipment`.
- Reads use one `@Transaction` query with three `@Relation`s; alternatives are returned in `position` order. `muscle` and `equipment_id` are indexed for future queries; the M5 generator works in memory on the loaded catalogue, as search does.

Added in M5 (no schema change): `WorkoutGenerator` in `:domain/generator`, plus `WorkoutPlanRepository.savePlan(draft, schedule)`, which writes a whole plan (and optionally replaces the weekly schedule) in one transaction.
- Deterministic and rules-based, no randomness or network. The same input, catalogue and history give the same plan (a test shuffles the catalogue to prove it). "Try another variation" increments an explicit `variation` counter that rotates among the top three candidates per slot.
- Sequence: clamp inputs → equipment filter (location, or bodyweight only) → drop avoided movement patterns, excluded exercises and unsuitable difficulty → structure from sessions per week (1 Full body; 2 A/B; 3 A/B for beginners, otherwise PPL; 4 Upper/Lower; 5–6 PPL) → day templates of prioritised slots (muscle + movement pattern, with fallbacks) → goal slots (cardio finisher for fat loss and endurance, mobility warm-up and finisher for mobility) and focus-muscle slots → pick → goal targets → trim to the session time → spread over the week.
- Ranking per slot: stay inside the day's muscle region (so a lower-body day does not also load the back trained the day before), suitable difficulty, loaded exercises for strength and muscle goals, variety across the plan, then ID.
- Conservative rules live in `GeneratorRules`: beginners get at most 4 sessions and 3 sets, everyone keeps a rest day (6 sessions max), no target weight is ever set, every rest value is a planner rest option. Trimming removes accessories first, then finishers and warm-ups, then sets, never going below 2 exercises or 2 sets.
- Recovery: large muscles trained in the last 2 days decide which template starts the week. The input exists and is tested, but session history only arrives in M6, so the app passes an empty list for now. Generated weeks are checked with `ScheduleValidation`; mobility and cardio work does not count against recovery.
- Output is structured (`GenerationNote`, `GenerationWarning`), worded and translated in the app. Too few usable exercises (under 4, or an empty day) returns `TooFewExercises` instead of a broken plan; muscles that no available exercise can train are listed with a suggestion to add equipment.
- Generation runs on `Dispatchers.Default`. A JVM test generates a 6-day plan from 2,000 exercises in under 200 ms.

Added in M6 (schema version 5, `AutoMigration(4, 5)`): `workout_session`, `workout_session_exercise`, `workout_set`, plus a `measure` column (`REPS` or `SECONDS`, default `REPS`) on `exercise` and `workout_exercise`. Exercise seed version 3 marks the ten timed exercises (planks, wall sit, farmer's carry, cardio machines, jump rope, battle ropes, hip flexor stretch).
- Session state machine in `:domain/session` (`SessionStateMachine`): no row = not started, then `IN_PROGRESS` ⇄ `PAUSED` → `COMPLETED` or `CANCELLED`. While paused, sets can be corrected but not recorded. The repository applies these transitions inside a transaction, so the rules live in one tested place.
- At most one active session. Starting from a day or a quick start returns the running session instead of creating a second one.
- Snapshots: plan and day names, exercise names, measure and targets are copied in at start. The day and location links are `SET NULL`; a test edits and deletes the plan mid-workout and the session is unchanged.
- Every set is written in its own transaction the moment it is completed, together with the rest deadline. Correcting a set keeps its original completion time and does not restart the rest. After the last set any running rest is cleared.
- Times are stored, never counted in memory: `started_at`, `paused_at`, `paused_millis`, `rest_ends_at`. `SessionClock` derives elapsed time (minus pauses) and rest remaining (frozen while paused; on resume the deadline moves by the pause). The screen only re-reads the clock every 500 ms while visible.
- Replacing an exercise that already has completed sets splits it: completed sets stay with the original exercise, remaining sets move to the replacement, and `planned_exercise_id` keeps what the plan asked for. Switching between reps and seconds resets the amounts.
- Restore: on a cold start the app checks for an active session (off the main thread, after the first frame) and opens it. After process death with saved state the restored back stack already contains it.
- Rest reminder: `AlarmManager.setAndAllowWhileIdle` (inexact, no exact-alarm permission) posts "Rest is over" only if the app is in the background and notifications are allowed. `POST_NOTIFICATIONS` is requested in context, the first time a rest starts. The screen stays on during a workout and gives a haptic tick when rest ends.
- Summary counts only what was done: weight lifted is reps × weight for sets with a weight entered; bodyweight and timed sets are reported separately and never estimated. No calories.

Added in M7 (no schema change; media never goes into Room):
- Bundled illustrations: 10 VectorDrawables, one figure per movement pattern (`ill_*.xml`, about 1 KB each), now only the last fallback, for exercises without a picture of their own. The muscle map (Canvas) stays alongside.
- Media host: `BuildConfig.MEDIA_BASE_URL` from the Gradle property `fitbuddy.mediaBaseUrl`; empty by default, so the shipped app is fully offline and shows "illustrations only". Manifest paths are relative to it, so changing provider is a config change. Release builds allow HTTPS only (explicit `cleartextTrafficPermitted="false"`, which also covers API 26–27); debug builds additionally allow `localhost`, `127.0.0.1` and `10.0.2.2` for tests and development.
- Versioned manifest at `<base>/manifest.json`: per exercise and media type a path, MIME type, size, version, SHA-256 and optional duration. `MediaRules.sanitize` drops unsafe paths (`..`, absolute, other hosts), wrong MIME types, oversized entries (3 MB animation, 8 MB video caps), bad checksums and duplicates, item by item. The last good manifest is kept on disk and stays in use if a refresh fails.
- `ExerciseMediaManager`: the network is used only from `refreshManifest` and `download`, both triggered by a tap. Downloads stream into a `.part` file while hashing, are rejected if size or SHA-256 differ (file deleted, "damaged" shown), then moved into place. Animations live in the cache directory (50 MB), videos in files (100 MB, they are the user's downloads); each is LRU-evicted by last use. Cancelling a download deletes the partial file. The settings screen shows usage, removes single videos and clears everything.
- Built-in animations (added after M7): EX001–EX070 each have a looping figure animation in `assets/exercise_animations.json` (about 30 KB in the APK), generated by `tools/animations/generate_animations.py`. The script holds a small 2D rig with two-bone IK, a few key poses per exercise and props (dumbbells, barbell plate, bench, bar, cables, machines), samples 12 frames per loop and can render PNG contact sheets for review. The app (`ExerciseAnimation.kt`) only interpolates frames and draws lines on a Canvas, advancing only while the screen is resumed and playing, and shows a still frame when the system "Remove animations" setting is on. The figure is drawn as a clothed body, not a stick figure. A unit test checks that every exercise has at least one of clip, drawing or animation, that frames are consistent, joints stay in view and above the floor, and bones keep their length. Instrumented tests run with `testOptions.animationsDisabled` so the endless loop does not keep Compose busy.
- Fallback order (spec 8.6, extended): downloaded animation if the device can decode it, then the bundled clip, the bundled drawings, the animated figure, and last the still vector; downloaded video only after the user taps it; instructions always shown. Lists show the exercise's own thumbnail when it has one.
- Bundled demonstrations (catalogue version 4): `assets/demos` holds muted clips (about 6 s) of FitBuddy's own 3D presenters (640 px; since all 329 exercises are in `tools/exercises/animations.txt`, no clip of a real person ships any more), anatomical drawings and thumbnails, listed in `index.json` and read by `BundledDemoRepository`. `tools/exercises` rebuilds them together with EX071 onwards of the catalogue; edit its tables, not the generated JSON. Clips use Android's software decoder first: they are small, and the emulator's hardware decoder fails after starting. If a clip still cannot play, the drawings or the figure take its place. Sources and licences (CC BY-SA 4.0): `docs/CREDITS.md`.
- Video filter: the library lists only exercises with a clip at first (`LibraryFilters.videoOnly`); a button shows how many more there are and lifts the filter.
- Equipment catalogue version 2 adds 16 items. On upgrade, a gym that had every version 1 item also gets the new ones, so its exercises are not filtered out.
- Animated WebP: `ImageDecoder` on API 28+ (decoded on IO, frames capped at 720 px) behind `AnimatedImageLoader`; API 26–27 shows the vector. It plays only while the screen is resumed, with pause and replay, and is never used in lists.
- Video: ExoPlayer created only when the user plays a downloaded clip, muted and looping, paused when the app leaves the foreground, released when the composable leaves. Decoder fallback is on. Container parse errors mean a damaged file (delete it); other playback errors mean this device cannot decode it (keep it, explain, fall back).
- Android 17 local network protection blocks apps (not the shell) from private-range hosts such as the emulator's `10.0.2.2` without a local-network permission. A real CDN is public, so this only affects development: use `adb reverse tcp:8765 tcp:8765` with `-Pfitbuddy.mediaBaseUrl=http://127.0.0.1:8765`.

Added in M8 (schema version 6, `AutoMigration(5, 6)`): `personal_record`, `progress_measurement`.
- History reads the session tables directly; summaries (sets, exercises, weight lifted, duration) are SQL aggregates over completed sessions only. Cancelled workouts never appear. Names come from the snapshots written when a workout started, so renaming or removing a plan or exercise does not change history.
- Personal records (`:domain/progress/PersonalRecords`): heaviest weight, best single set (reps × weight), most reps without weight, longest hold for timed exercises. When a workout is finished, its sets are compared with all earlier finished workouts of the same exercise in the same transaction, and beaten bests are stored with an exercise-name snapshot. The first time an exercise is done only sets the baseline.
- Exercise history picks its chart from the data: heaviest weight per workout when weights were used, otherwise most reps or longest set; "change since last time" compares the last two workouts.
- Weeks start on Monday and dates use the device time zone (a late-evening workout belongs to that local day).
- Measurements: body weight (kg, shown in the user's unit), body fat (%), waist, chest, hips, upper arm, thigh (cm), each with a plausible range. Values are for the user's own tracking; nothing interprets them.
- Charts (`Charts.kt`) are single-series Canvas drawings: 2 dp line, 8 dp markers with a surface ring, rounded bar ends, three recessive grid lines labelled on one axis, tap to read a value. Marks use `ChartMark` (#3FA35A), checked with the dataviz validator against the dark surface; text stays in text colours. Every chart sits beside a list of the same values.

Key rules:
- **History is immutable in meaning.** Sessions copy the names and targets they need (snapshots). Editing or deleting a plan never cascades into sessions; plan references are `SET NULL`.
- Indexes on every foreign key, plus `WorkoutSession(startedAt)`, `WorkoutSet(completedAt)`, `PersonalRecord(exerciseId, type)`, and unique `(exerciseId, muscleGroup)` / `(locationId, equipmentId)` pairs.
- Multi-row writes (save plan, finish session, restore backup) run in `withTransaction`.
- Weights are always stored in kg; unit conversion happens only in the UI (`WeightConversion`).
- Schema exports go in `app/schemas/`. Since M3 every schema change bumps the version and ships with a migration (an `AutoMigration` where Room can derive it) and a `MigrationTestHelper` test.
- Exercise media is **never** stored in Room, only the manifest metadata. Files live in the cache directory.

## 3b. Backup, restore and sharing (M9)

- **Backup file** (`data/backup/BackupFormat.kt`): versioned JSON (`format: "fitbuddy-backup"`, `formatVersion: 1`). It holds the profile with goals, units, locations with equipment, plans with days and targets, schedule, finished workouts with exercises and sets, personal records and measurements. Ids inside the file are references only; restore assigns new ones. Workouts in progress and cancelled workouts are left out. There are no custom exercises yet, so catalogue ids are used.
- **Validation before anything changes** (`BackupCodec`): file size limit (50 MB backup, 512 KB shared workout), JSON and format marker, version (newer is refused with "update the app"), structure (missing fields or unknown enum values make it damaged), then integrity: unique ids, every reference resolves, exercises and equipment exist in this app's catalogue, and values follow the app's own rules (targets, measurement ranges, profile limits). Each problem maps to one plain-language message.
- **Restore** (`BackupManager`) runs in one Room transaction, so a failure leaves the database unchanged; a test forces a foreign-key failure after the deletes to prove it. *Add to my data* (merge) skips duplicates: workouts with the same start time, plans with identical name, days and targets, measurements with the same type and time, and locations with the same type and name. It keeps the current profile, units and schedule entries. *Replace* deletes user data and restores the backup exactly, including units; it is refused while a workout is in progress.
- **Files** go through the Storage Access Framework (`CreateDocument` / `OpenDocument`), so the user chooses the location: local storage, Drive, a USB stick. FitBuddy has no storage permission and uploads nothing.
- **Shared workouts** (`format: "fitbuddy-workout"`) contain only the plan name, split, days, exercises, sets, rep ranges and rest. They never include target weights, location, schedule, history or profile. Sharing writes the file to `cache/shared/` and hands it to the Sharesheet through a `FileProvider` URI with a one-off read grant. Importing works from the Workouts tab (SAF) or by opening or sharing a `.json` file to FitBuddy (VIEW and SEND intent filters; the activity is `singleTask`). Exercises missing from this app's catalogue are left out, and the preview says so.

## 4. Performance and size strategy

Startup
- Nothing runs in `Application.onCreate`. The DI container, Room and DataStore are lazy, and Room opens its file on the first query.
- The window background matches the theme, so there's no white flash and no splash work.
- No network, media players or manifest refresh at startup.
- A Baseline Profile (M9), generated by the `:baselineprofile` module from startup and the main screens, ships in the app; `profileinstaller` applies it for installs outside Play. Macrobenchmarks in the same module measure cold and warm start, with and without the profile, and library scrolling. See `docs/RELEASE.md`.

Runtime
- Room suspend/Flow APIs keep the database off the main thread. Generation, serialization and backup use `Dispatchers.Default` / `IO`.
- `LazyColumn` with stable keys everywhere. UI state is immutable data classes. Tab switches have no animation.
- Rest timer: store the deadline as epoch millis in Room and derive remaining time from the clock, so it survives process death (M6).

Size
- R8 and resource shrinking are on for release from day one. English-only resources (`resourceConfigurations`).
- No icon library (`material-icons-extended` is large). Navigation icons are hand-made vector drawables.
- System font only. No bundled videos or GIFs. Exercise illustrations are reused vector parts (M3/M7).
- No Firebase, Retrofit, analytics or image-loading library. Media downloads in M7 will use `HttpURLConnection`, plus Media3 ExoPlayer for video only.
- APK/AAB size is recorded in the checklist after each milestone. Targets are budgets to verify, not claims.

## 5. Dependency inventory

| Dependency | Why |
|---|---|
| core-ktx, activity-compose | Compose host activity, edge-to-edge |
| lifecycle-runtime-compose / viewmodel-compose | Lifecycle-aware state collection, ViewModels |
| navigation-compose | Type-safe navigation (uses kotlinx-serialization-core transitively) |
| compose BOM: ui, material3, tooling-preview | UI toolkit (tooling only in debug) |
| room-runtime, room-ktx, room-compiler (KSP) | Local database |
| datastore-preferences | Small key-value preferences |
| kotlinx-serialization-json 1.9.0 (M3) | Parses the bundled exercise seed; reused for backups in M9. The core library was already present via Navigation, so the JSON layer adds roughly 100–200 KB before R8 shrinking. |
| room-testing (M3, tests only) | `MigrationTestHelper` for schema migration tests |
| media3-exoplayer 1.11.1 (M7) | Optional exercise videos; the spec names Media3 ExoPlayer. Only the player core: no `media3-ui` (the controls are Compose) and no `media3-datasource-okhttp`. Release APK grew from 1.76 MB to 2.32 MB in M7, almost all of it this library. |
| kotlinx-coroutines-core (`:domain`) | `Flow` in repository contracts |
| junit, coroutines-test, androidx test, compose ui-test | Tests only, not shipped |

| profileinstaller 1.4.1 (M9) | Applies the bundled Baseline Profile on installs that do not come through Play (sideloads, other stores). Small: its measured cost is in the checklist. |
| benchmark-macro-junit4 1.5.0, baselineprofile Gradle plugin 1.5.0 (M9) | `:baselineprofile` test module only; nothing ships in the app. |

M4, M5, M6 and M8 added no dependencies. Networking for media uses the platform `HttpURLConnection`, not OkHttp or Retrofit.

Versions are pinned in `gradle/libs.versions.toml`: Gradle 9.9.3, AGP 9.5.3 (built-in Kotlin, so no `kotlin-android` plugin), Kotlin 2.4.21, KSP 2.3.14, Compose BOM 2026.11.01, Room 2.8.5, compileSdk 37.1 (Compose 1.13 requires it), targetSdk 37, minSdk 26. All are stable releases at least two weeks old when chosen (2026-12-16). Android Studio's bundled JDK is Java 25, which Gradle 8.x cannot run, so Gradle 9 is required. Take upgrades one milestone at a time and rebuild after each.

## 6. Assumptions (defaults chosen instead of blocking)

1. One local user per device; no accounts.
2. Dark theme only. One accent colour for actions and progress; gold only for personal records. Every screen uses the shared parts in `core/designsystem/component`: one `PrimaryButton` per view, `SecondaryButton` for the rest, `ActionCard` for anything that opens something, `EmptyState` where content is missing. Checked at 1.3x text on a 352 dp wide screen.
3. English only for the MVP; all strings are already in `strings.xml`.
4. Weights stored in kg; default display unit is kg, switchable to lb.
5. Application ID `com.fitbuddy`. Change it before the first Play upload if that ID is taken.
6. Release builds are signed with the upload key from `keystore.properties` (gitignored). Without it they fall back to the debug key with a build warning, for local testing only (`docs/RELEASE.md`).
7. Android auto-backup is disabled in favour of the explicit JSON backup.
8. CDN provider undecided. The media base URL will be a build config value (M7).
9. Reference device for performance targets: to be chosen by the owner (e.g. a recent mid-range Samsung A-series or Pixel "a" phone).
