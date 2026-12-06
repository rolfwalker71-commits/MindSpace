package ch.rolfwalker.mindspace

import android.app.Application
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.system.DailySummary
import ch.rolfwalker.mindspace.system.Notifier
import ch.rolfwalker.mindspace.system.ScreenshotWatch

class MindSpaceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Notifier.ensureChannels(this)
        ScreenshotWatch.schedule(this)
        DailySummary.schedule(this)
    }
}
