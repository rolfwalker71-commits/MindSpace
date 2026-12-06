package ch.rolfwalker.mindspace

import android.app.Application
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.ui.ThemeState
import androidx.glance.appwidget.updateAll
import ch.rolfwalker.mindspace.system.DailySummary
import ch.rolfwalker.mindspace.system.MindSpaceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ch.rolfwalker.mindspace.system.Notifier
import ch.rolfwalker.mindspace.system.ScreenshotWatch

class MindSpaceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        ch.rolfwalker.mindspace.core.AppLock.init(this)
        ch.rolfwalker.mindspace.core.Collections.init(this)
        ch.rolfwalker.mindspace.core.Rules.init(this)
        Store.onChange = {
            CoroutineScope(Dispatchers.Default).launch { runCatching { MindSpaceWidget().updateAll(this@MindSpaceApp) } }
        }
        ThemeState.mode = Settings.themeMode(this)
        ch.rolfwalker.mindspace.core.uncertainThreshold = Settings.uncertain(this)
        Notifier.ensureChannels(this)
        ScreenshotWatch.schedule(this)
        DailySummary.schedule(this)
        ch.rolfwalker.mindspace.system.WeeklySummary.schedule(this)
    }
}
