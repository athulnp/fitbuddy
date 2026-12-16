package com.fitbuddy.app

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.fitbuddy.FitBuddyApplication
import com.fitbuddy.core.database.FitBuddyDatabase
import com.fitbuddy.core.datastore.UserPreferencesDataStore
import com.fitbuddy.data.repository.RoomUserProfileRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository

/**
 * Manual dependency injection. Everything is lazy so nothing is created at
 * startup until a screen actually needs it.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FitBuddyDatabase by lazy { FitBuddyDatabase.build(appContext) }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesDataStore(appContext)
    }

    val userProfileRepository: UserProfileRepository by lazy {
        RoomUserProfileRepository(database.userProfileDao())
    }
}

@Composable
fun appContainer(): AppContainer =
    (LocalContext.current.applicationContext as FitBuddyApplication).container
