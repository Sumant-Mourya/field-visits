package com.ganakya.fieldvisits.update

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi

/** Has [memory] remember when the app crashes, so that the next update is compulsory on this phone. */
fun Context.watchForCrashes(memory: UpdateMemory) {
    val androidsOwn = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        runCatching { memory.rememberCrash() }
        androidsOwn?.uncaughtException(thread, error) // closes the app, as it would have
    }
    // A freeze, or a crash in native code, ends the app without coming past here. Since Android 11
    // the phone can tell about those afterwards.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !memory.hasCrashed) {
        runCatching { if (hasCrashedSinceInstall()) memory.rememberCrash() }
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private fun Context.hasCrashedSinceInstall(): Boolean {
    val installedAt = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
    return getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(packageName, 0, 0).any {
        it.timestamp >= installedAt && it.reason in CRASHES
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private val CRASHES = setOf(
    ApplicationExitInfo.REASON_CRASH,
    ApplicationExitInfo.REASON_CRASH_NATIVE,
    ApplicationExitInfo.REASON_ANR,
)
