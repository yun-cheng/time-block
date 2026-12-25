package dev.timeblock.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import dev.timeblock.shared.DayModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: DayModel by viewModels()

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
            DayScreen(model, isSystemInDarkTheme())
        }
    }

    override fun onResume() {
        super.onResume()
        model.tick()
    }
}
