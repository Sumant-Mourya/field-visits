package com.ganakya.fieldvisits

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.ganakya.fieldvisits.account.Session
import com.ganakya.fieldvisits.ui.AppRoot
import com.ganakya.fieldvisits.ui.theme.FieldVisitsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as FieldVisitsApp).container
        // Keeps the launch screen (the shop icon on green) until it's known who is signed in, so the
        // sign-in screen never flashes past. Not for long: the loading screen explains a slow start.
        val openedAt = SystemClock.elapsedRealtime()
        splash.setKeepOnScreenCondition {
            container.accounts.session.value == Session.Loading && SystemClock.elapsedRealtime() - openedAt < 1_500
        }
        setContent {
            FieldVisitsTheme {
                AppRoot(container)
            }
        }
    }
}
