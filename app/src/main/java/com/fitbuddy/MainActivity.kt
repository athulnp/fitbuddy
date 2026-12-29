package com.fitbuddy

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import com.fitbuddy.app.navigation.FitBuddyApp
import com.fitbuddy.core.notification.AppVisibility
import com.fitbuddy.core.designsystem.theme.FitBuddyTheme
import com.fitbuddy.feature.share.WorkoutShareSheet

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is dark-only, so system bar icons stay light regardless of the system theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // After recreation the import screen is already on the back stack.
        if (savedInstanceState == null) receiveSharedWorkout(intent)
        setContent {
            FitBuddyTheme {
                // Test tags double as resource ids, so the Macrobenchmark journeys can find
                // screens and controls without depending on (translatable) text.
                Box(Modifier.semantics { testTagsAsResourceId = true }) {
                    FitBuddyApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveSharedWorkout(intent)
    }

    private fun receiveSharedWorkout(intent: Intent?) {
        val uri = WorkoutShareSheet.incomingUri(intent) ?: return
        (application as FitBuddyApplication).container.incomingSharedWorkout.value = uri
    }

    override fun onStart() {
        super.onStart()
        AppVisibility.isForeground = true
    }

    override fun onStop() {
        AppVisibility.isForeground = false
        super.onStop()
    }
}
