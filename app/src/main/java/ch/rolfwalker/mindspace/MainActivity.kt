package ch.rolfwalker.mindspace

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ch.rolfwalker.mindspace.ui.DetailScreen
import ch.rolfwalker.mindspace.ui.DuplicatesScreen
import ch.rolfwalker.mindspace.ui.HomeScreen
import ch.rolfwalker.mindspace.ui.MindSpaceTheme
import ch.rolfwalker.mindspace.ui.SettingsScreen
import ch.rolfwalker.mindspace.ui.TodayScreen

class MainActivity : ComponentActivity() {
    companion object {
        /** Entry id to open (from a reminder notification). */
        const val EXTRA_OPEN = "open"
        /** Screen to open (from the daily summary notification). */
        const val EXTRA_SCREEN = "screen"
    }

    private var request by mutableStateOf<Pair<String, String>?>(null)

    private fun parse(i: Intent?): Pair<String, String>? {
        val id = i?.getStringExtra(EXTRA_OPEN)
        if (id != null) return "detail" to id
        return i?.getStringExtra(EXTRA_SCREEN)?.let { it to "" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = parse(intent)
        setContent { MindSpaceTheme { App(request) { request = null } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = parse(intent)
    }
}

@Composable
private fun App(request: Pair<String, String>?, consumed: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf("home") }
    var openId by rememberSaveable { mutableStateOf("") }
    var back by rememberSaveable { mutableStateOf("home") }

    LaunchedEffect(request) {
        request?.let { (s, id) ->
            screen = s; openId = id; back = "home"
            consumed()
        }
    }
    BackHandler(enabled = screen != "home") { screen = if (screen == "duplicates") "settings" else back }

    when (screen) {
        "detail" -> DetailScreen(id = openId, onBack = { screen = back })
        "settings" -> SettingsScreen(onBack = { screen = "home" }, onDuplicates = { screen = "duplicates" })
        "duplicates" -> DuplicatesScreen(onBack = { screen = "settings" })
        "today" -> TodayScreen(onBack = { screen = "home" }, onOpen = { openId = it; back = "today"; screen = "detail" })
        else -> HomeScreen(
            onOpen = { openId = it; back = "home"; screen = "detail" },
            onSettings = { screen = "settings" },
            onToday = { screen = "today" },
        )
    }
}
