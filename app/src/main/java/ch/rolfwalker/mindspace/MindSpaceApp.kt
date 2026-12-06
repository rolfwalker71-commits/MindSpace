package ch.rolfwalker.mindspace

import android.app.Application
import ch.rolfwalker.mindspace.core.Store

class MindSpaceApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
