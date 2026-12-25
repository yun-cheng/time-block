package dev.timeblock.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.timeblock.core.Mood
import dev.timeblock.core.Track
import dev.timeblock.shared.MoodTheme
import dev.timeblock.shared.symbolIcon
import kotlin.concurrent.thread

/** Picks the view a widget shows, as the Swift widget's Edit sheet: what you did, or what your body did. */
class DayWidgetSettings : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val picked = DayWidget.track(this, id)
        setContent {
            val theme = MoodTheme(Mood.CALM, isSystemInDarkTheme())
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(theme.backgroundTop)
                    .padding(20.dp),
            ) {
                Text("Choose View", color = theme.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                for (track in Track.entries) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(theme.text.copy(alpha = if (track == picked) 0.14f else 0.05f))
                            .selectable(track == picked, role = Role.RadioButton) {
                                DayWidget.setTrack(this@DayWidgetSettings, id, track)
                                val context = applicationContext
                                thread { DayWidget.update(context) }
                                setResult(Activity.RESULT_OK, result)
                                finish()
                            }
                            .padding(14.dp),
                    ) {
                        Icon(symbolIcon(track.symbol), null, tint = theme.text, modifier = Modifier.size(20.dp))
                        Text(track.title, color = theme.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
