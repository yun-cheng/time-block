package dev.timeblock.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import dev.timeblock.shared.DayModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: DayModel by viewModels()
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The day's reminders are on to start with, and the system lets none through until it's asked.
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            // On to the next minute as it comes, so the counter and the current block keep up.
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000 - System.currentTimeMillis() % 60_000)
                    model.tick()
                }
            }
            DayScreen(model)
        }
    }

    override fun onResume() {
        super.onResume()
        model.tick()
    }
}
