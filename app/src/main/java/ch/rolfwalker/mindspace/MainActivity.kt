package ch.rolfwalker.mindspace

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ch.rolfwalker.mindspace.ui.DetailScreen
import ch.rolfwalker.mindspace.ui.DuplicatesScreen
import ch.rolfwalker.mindspace.ui.HomeScreen
import ch.rolfwalker.mindspace.ui.MindSpaceTheme
import ch.rolfwalker.mindspace.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MindSpaceTheme { App() } }
    }
}

@Composable
private fun App() {
    var screen by rememberSaveable { mutableStateOf("home") }
    var openId by rememberSaveable { mutableStateOf("") }

    BackHandler(enabled = screen != "home") { screen = if (screen == "duplicates") "settings" else "home" }

    when (screen) {
        "detail" -> DetailScreen(id = openId, onBack = { screen = "home" })
        "settings" -> SettingsScreen(onBack = { screen = "home" }, onDuplicates = { screen = "duplicates" })
        "duplicates" -> DuplicatesScreen(onBack = { screen = "settings" })
        else -> HomeScreen(
            onOpen = { openId = it; screen = "detail" },
            onSettings = { screen = "settings" },
        )
    }
}
