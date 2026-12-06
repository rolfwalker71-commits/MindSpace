package ch.rolfwalker.mindspace

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.ui.LockScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ch.rolfwalker.mindspace.ui.AgendaScreen
import ch.rolfwalker.mindspace.ui.AskScreen
import ch.rolfwalker.mindspace.ui.CalendarsScreen
import ch.rolfwalker.mindspace.ui.DetailScreen
import ch.rolfwalker.mindspace.ui.DuplicatesScreen
import ch.rolfwalker.mindspace.ui.HomeScreen
import ch.rolfwalker.mindspace.ui.MindSpaceTheme
import ch.rolfwalker.mindspace.ui.CollectionScreen
import ch.rolfwalker.mindspace.ui.CollectionsScreen
import ch.rolfwalker.mindspace.ui.ReceiptsScreen
import ch.rolfwalker.mindspace.ui.RulesScreen
import ch.rolfwalker.mindspace.ui.SettingsScreen
import ch.rolfwalker.mindspace.ui.SupportScreen
import ch.rolfwalker.mindspace.ui.TodayScreen

class MainActivity : FragmentActivity() {
    companion object {
        /** Entry id to open (from a reminder notification). */
        const val EXTRA_OPEN = "open"
        /** Screen to open (from the daily summary notification). */
        const val EXTRA_SCREEN = "screen"
        /** Capture action from widget or quick tile: note, photo, voice, clipboard. */
        const val EXTRA_ACTION = "capture"
    }

    private var request by mutableStateOf<Pair<String, String>?>(null)
    private var action by mutableStateOf<String?>(null)

    private fun parse(i: Intent?): Pair<String, String>? {
        val id = i?.getStringExtra(EXTRA_OPEN)
        if (id != null) return "detail" to id
        return i?.getStringExtra(EXTRA_SCREEN)?.let { it to "" }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        request = parse(intent)
        if (savedInstanceState == null) action = intent.getStringExtra(EXTRA_ACTION)
        AppLock.applyWindow(this)
        setContent {
            MindSpaceTheme {
                if (AppLock.locked) LockScreen() else App(request, action, { request = null }, { action = null })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.onStart(this)
        AppLock.applyWindow(this)
    }

    override fun onStop() {
        super.onStop()
        AppLock.onStop(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = parse(intent)
        intent.getStringExtra(EXTRA_ACTION)?.let { action = it }
    }
}

/** Width from which list and detail are shown side by side (tablets, unfolded foldables). */
private const val WIDE_DP = 720
/** Single-pane screens (settings, today, ...) don't stretch across a tablet. */
private val CONTENT_MAX = 720.dp

@Composable
private fun App(request: Pair<String, String>?, action: String?, consumed: () -> Unit, actionDone: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf("home") }
    var openId by rememberSaveable { mutableStateOf("") }
    var back by rememberSaveable { mutableStateOf("home") }
    var dupBack by rememberSaveable { mutableStateOf("settings") }
    var colId by rememberSaveable { mutableStateOf("") }
    var calBack by rememberSaveable { mutableStateOf("home") }

    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= WIDE_DP && cfg.screenHeightDp >= 480
    // On a wide window the detail view lives in the right pane of the home screen.
    val current = if (wide && screen == "detail") "home" else screen

    LaunchedEffect(request) {
        request?.let { (s, id) ->
            screen = s; openId = id; back = "home"
            consumed()
        }
    }
    LaunchedEffect(action) { if (action != null) screen = "home" }
    BackHandler(enabled = current != "home") {
        screen = when (screen) {
            "duplicates" -> dupBack
            "collection" -> "collections"
            "rules" -> "settings"
            "calendars" -> calBack
            else -> back
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (current) {
            "detail" -> DetailScreen(id = openId, onBack = { screen = back }, onOpen = { openId = it })
            "settings" -> Centered { SettingsScreen(onBack = { screen = "home" }, onCalendars = { calBack = "settings"; screen = "calendars" }, onRules = { screen = "rules" }) }
            "rules" -> Centered { RulesScreen(onBack = { screen = "settings" }) }
            "collections" -> Centered { CollectionsScreen(onBack = { screen = "home" }, onOpen = { colId = it; screen = "collection" }) }
            "collection" -> Centered {
                CollectionScreen(id = colId, onBack = { screen = "collections" }, onOpenEntry = { openId = it; back = "collection"; screen = "detail" })
            }
            "calendars" -> Centered { CalendarsScreen(onBack = { screen = calBack }, onDuplicates = { dupBack = "calendars"; screen = "duplicates" }) }
            "duplicates" -> Centered { DuplicatesScreen(onBack = { screen = dupBack }) }
            "receipts" -> Centered { ReceiptsScreen(onBack = { screen = "home" }, onOpen = { openId = it; back = "receipts"; screen = "detail" }) }
            "agenda" -> if (wide) Row(Modifier.fillMaxSize()) {
                Box(Modifier.width(420.dp).fillMaxHeight()) { AgendaScreen(onBack = { screen = "home" }, onOpenEntry = { openId = it }, onCalendars = { calBack = "agenda"; screen = "calendars" }) }
                Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (openId.isBlank() || Store.entries.none { it.id == openId }) NoSelection()
                    else Centered { DetailScreen(id = openId, onBack = { openId = "" }, showBack = false, onOpen = { openId = it }) }
                }
            } else Centered { AgendaScreen(onBack = { screen = "home" }, onOpenEntry = { openId = it; back = "agenda"; screen = "detail" }, onCalendars = { calBack = "agenda"; screen = "calendars" }) }
            "support" -> Centered { SupportScreen(onBack = { screen = "home" }, onOpen = { openId = it; back = "support"; screen = "detail" }) }
            "ask" -> Centered { AskScreen(onBack = { screen = "home" }, onOpen = { openId = it; back = "ask"; screen = "detail" }) }
            "today" -> Centered { TodayScreen(onBack = { screen = "home" }, onOpen = { openId = it; back = "today"; screen = "detail" }) }
            else -> {
                val home: @Composable () -> Unit = {
                    HomeScreen(
                        onOpen = { openId = it; back = "home"; screen = if (wide) "home" else "detail" },
                        onSettings = { screen = "settings" },
                        onToday = { screen = "today" },
                        onDuplicates = { dupBack = "home"; screen = "duplicates" },
                        onReceipts = { screen = "receipts" },
                        onCollections = { screen = "collections" },
                        onAsk = { screen = "ask" },
                        onSupport = { screen = "support" },
                        onAgenda = { screen = "agenda" },
                        onCalendars = { calBack = "home"; screen = "calendars" },
                        selectedId = if (wide) openId.ifBlank { null } else null,
                        startAction = action,
                        onActionDone = actionDone,
                    )
                }
                if (!wide) home() else Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(380.dp).fillMaxHeight()) { home() }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (openId.isBlank() || Store.entries.none { it.id == openId }) {
                            NoSelection()
                        } else {
                            Centered { DetailScreen(id = openId, onBack = { openId = "" }, showBack = false, onOpen = { openId = it }) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = CONTENT_MAX).fillMaxHeight()) { content() }
    }
}

@Composable
private fun NoSelection() {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.ic_mindspace_logo), contentDescription = null, modifier = Modifier.size(72.dp), alpha = 0.5f)
        Spacer(Modifier.height(12.dp))
        Text("Eintrag wählen", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
