package dev.timeblock.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import dev.timeblock.core.Mood
import dev.timeblock.shared.DayModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: DayModel by viewModels()

    // Whatever the answer, alarms are set all the same, and show only with leave to. Left without one, as when the app is
    // opened again over the question, it's asked again the next time the app starts.
    private val askToNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        // It's only launched where there is one to ask.
        @SuppressLint("InlinedApi")
        val isAnswered = isGranted || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        getPreferences(MODE_PRIVATE).edit { putBoolean(ASKED, isAnswered) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // On to the next minute as it comes, so the counter and the current block keep up.
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000 - System.currentTimeMillis() % 60_000)
                    model.tick()
                }
            }
            val settings = model.settings
            val notifies = model.timers.any { it.countdown != null } || settings.notifiesWindDown ||
                settings.notifiesBedtime || settings.templates.any { it.notifies }
            LaunchedEffect(notifies) { if (notifies) askToNotifyOnce() }
            val isDark = isSystemInDarkTheme()
            // Past bedtime the day is dark whatever the system is, and the bars' icons have to show on it.
            val isLight = !isDark && model.snapshot.mood < Mood.UNEASY
            LaunchedEffect(isLight) {
                WindowCompat.getInsetsController(window, window.decorView).run {
                    isAppearanceLightStatusBars = isLight
                    isAppearanceLightNavigationBars = isLight
                }
            }
            DayScreen(model, isDark)
        }
    }

    override fun onResume() {
        super.onResume()
        model.tick()
    }

    /** Asks for leave to notify the first time something would: a countdown, or a reminder that's on. */
    private fun askToNotifyOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) return
        val preferences = getPreferences(MODE_PRIVATE)
        if (preferences.getBoolean(ASKED, false)) return
        preferences.edit { putBoolean(ASKED, true) }
        askToNotify.launch(permission)
    }

    private companion object {
        const val ASKED = "askedToNotify"
    }
}
