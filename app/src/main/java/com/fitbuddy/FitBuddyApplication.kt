package com.fitbuddy

import android.app.Application
import com.fitbuddy.app.AppContainer

class FitBuddyApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
