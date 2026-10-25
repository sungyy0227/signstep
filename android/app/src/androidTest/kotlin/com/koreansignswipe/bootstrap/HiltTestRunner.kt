package com.koreansignswipe.bootstrap

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.StrictMode
import android.os.strictmode.Violation
import androidx.annotation.RequiresApi
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication
import java.util.concurrent.CopyOnWriteArrayList

class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, HiltTestApplication::class.java.name, context)

    /** Runs on the main thread before any activity: from here on its disk reads and writes are recorded (QLT-07). */
    override fun callApplicationOnCreate(app: Application) {
        MainThreadDisk.watch()
        super.callApplicationOnCreate(app)
    }
}

/** Disk reads and writes made on the main thread by the app's own code, for the whole instrumented run. */
object MainThreadDisk {
    val violations: MutableList<String> = CopyOnWriteArrayList()

    /** False before API 28, where StrictMode has no listener to record with. */
    val watching: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

    fun watch() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites()
            .penaltyListener(Runnable::run) { violation -> record(violation) }.build())
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun record(violation: Violation) {
        // Blamed on the innermost frame of this project; a test fixture's own file work is not the app's.
        val ours = violation.stackTrace.filter { it.className.startsWith("com.koreansignswipe.") }
        if (ours.isNotEmpty() && !isTestCode(ours.first().className)) {
            violations += "${violation.javaClass.simpleName} at ${ours.take(4).joinToString(" < ")}"
        }
    }

    private fun isTestCode(className: String) = className.substringBefore('$').let {
        it.endsWith("Test") || it.endsWith("TestRunner") || it.contains("FreshDatabaseModule") || it.endsWith("Kt") && ".flow." in it
    }
}
