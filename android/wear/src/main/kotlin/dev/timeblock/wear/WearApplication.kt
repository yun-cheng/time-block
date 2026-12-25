package dev.timeblock.wear

import android.app.Application
import android.content.ComponentName
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import dev.timeblock.shared.DayModel

class WearApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DayModel.onChange = { context ->
            TileService.getUpdater(context).requestUpdate(DayTile::class.java)
            ComplicationDataSourceUpdateRequester
                .create(context, ComponentName(context, DayComplication::class.java))
                .requestUpdateAll()
        }
    }
}
