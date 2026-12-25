package dev.timeblock.app

import android.app.Application
import dev.timeblock.app.widget.DayWidget
import dev.timeblock.shared.DayModel

class TimeBlockApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DayModel.onChange = { DayWidget.update(it) }
    }
}
