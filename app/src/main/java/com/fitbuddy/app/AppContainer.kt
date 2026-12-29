package com.fitbuddy.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.fitbuddy.BuildConfig
import com.fitbuddy.FitBuddyApplication
import com.fitbuddy.core.database.CatalogSeeder
import com.fitbuddy.core.database.ExerciseSeeder
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.datastore.UserPreferencesDataStore
import com.fitbuddy.core.media.AnimatedImageLoader
import com.fitbuddy.core.media.ExerciseMediaManager
import com.fitbuddy.core.media.HttpMediaDownloader
import com.fitbuddy.core.media.PlatformAnimatedImageLoader
import com.fitbuddy.core.notification.AndroidRestAlarm
import com.fitbuddy.data.backup.BackupManager
import com.fitbuddy.data.backup.DocumentFiles
import com.fitbuddy.data.backup.WorkoutSharing
import com.fitbuddy.data.repository.RoomExerciseRepository
import com.fitbuddy.data.repository.RoomHistoryRepository
import com.fitbuddy.data.repository.RoomLocationRepository
import com.fitbuddy.data.repository.RoomMeasurementRepository
import com.fitbuddy.data.repository.RoomSetupRepository
import com.fitbuddy.data.repository.RoomUserProfileRepository
import com.fitbuddy.data.repository.RoomWorkoutPlanRepository
import com.fitbuddy.data.repository.RoomWorkoutSessionRepository
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.HistoryRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.MeasurementRepository
import com.fitbuddy.domain.repository.SetupRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import com.fitbuddy.domain.repository.WorkoutPlanRepository
import com.fitbuddy.domain.repository.WorkoutSessionRepository
import com.fitbuddy.feature.library.ExerciseAnimationRepository
import com.fitbuddy.feature.library.ExerciseAnimations
import com.fitbuddy.feature.library.BundledDemoRepository
import com.fitbuddy.feature.workout.RestAlarm
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Manual dependency injection. Everything is lazy so nothing is created at
 * startup until a screen actually needs it.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FitBuddyDatabase by lazy { FitBuddyDatabase.build(appContext) }

    private val catalogSeeder by lazy { CatalogSeeder(database) }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesDataStore(appContext)
    }

    val userProfileRepository: UserProfileRepository by lazy {
        RoomUserProfileRepository(database.userProfileDao(), catalogSeeder)
    }

    val locationRepository: LocationRepository by lazy {
        RoomLocationRepository(database.locationDao(), database.catalogDao(), catalogSeeder)
    }

    private val exerciseSeeder by lazy {
        ExerciseSeeder(database, catalogSeeder) { appContext.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() } }
    }

    val exerciseRepository: ExerciseRepository by lazy {
        RoomExerciseRepository(database.exerciseDao(), exerciseSeeder)
    }

    val workoutPlanRepository: WorkoutPlanRepository by lazy {
        RoomWorkoutPlanRepository(database, exerciseSeeder)
    }

    val workoutSessionRepository: WorkoutSessionRepository by lazy {
        RoomWorkoutSessionRepository(database, exerciseSeeder)
    }

    val historyRepository: HistoryRepository by lazy { RoomHistoryRepository(database.progressDao()) }

    val measurementRepository: MeasurementRepository by lazy { RoomMeasurementRepository(database.progressDao()) }

    val restAlarm: RestAlarm by lazy { AndroidRestAlarm(appContext) }

    /**
     * Instrumented tests point this at a local server; the app itself only uses the
     * build-time `MEDIA_BASE_URL`. Read on every request, so it can change at any time.
     */
    @Volatile
    var mediaBaseUrlOverride: String? = null

    val mediaManager: ExerciseMediaManager by lazy {
        ExerciseMediaManager(
            filesDir = appContext.filesDir,
            cacheDir = appContext.cacheDir,
            baseUrl = { mediaBaseUrlOverride ?: BuildConfig.MEDIA_BASE_URL },
            downloader = HttpMediaDownloader(),
        )
    }

    val animatedImageLoader: AnimatedImageLoader by lazy { PlatformAnimatedImageLoader() }

    val exerciseAnimations: ExerciseAnimationRepository by lazy {
        ExerciseAnimationRepository { appContext.assets.open(ExerciseAnimations.ASSET).bufferedReader().use { it.readText() } }
    }

    val bundledDemos: BundledDemoRepository by lazy { BundledDemoRepository(appContext.assets) }

    val setupRepository: SetupRepository by lazy {
        RoomSetupRepository(database, catalogSeeder, userPreferencesRepository)
    }

    val backupManager: BackupManager by lazy {
        BackupManager(database, catalogSeeder, exerciseSeeder, userPreferencesRepository, BuildConfig.VERSION_NAME)
    }

    val workoutSharing: WorkoutSharing by lazy { WorkoutSharing(database, exerciseSeeder, workoutPlanRepository) }

    val documentFiles: DocumentFiles by lazy { DocumentFiles(appContext.contentResolver) }

    /**
     * A shared workout opened from another app (a chat attachment, a file manager). The
     * main screen shows its import preview once onboarding is done, then clears this.
     */
    val incomingSharedWorkout = MutableStateFlow<Uri?>(null)
}

@Composable
fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as FitBuddyApplication).container
