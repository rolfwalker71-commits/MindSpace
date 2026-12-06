package ch.rolfwalker.mindspace.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.rolfwalker.mindspace.BuildConfig
import ch.rolfwalker.mindspace.update.Release
import ch.rolfwalker.mindspace.update.Updates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Current : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Loading(val release: Release) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** "App-Update" block of the settings: checks the GitHub releases on tap, loads the APK and hands it to Android. */
@Composable
fun UpdateSection(context: Context) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var progress by remember { mutableFloatStateOf(0f) }

    fun attempt(failure: String, block: suspend () -> Unit) = scope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state = UpdateState.Failed("$failure ${e.message.orEmpty()}".trim())
        }
    }

    fun install(file: File) {
        if (Updates.mayInstall(context)) Updates.install(context, file) else Updates.allowInstall(context)
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("App-Update", fontWeight = FontWeight.Medium)
        Text("Installiert: Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
        when (val current = state) {
            UpdateState.Checking -> Text("Suche …")
            UpdateState.Current -> Text("Du hast die neuste Version.")
            is UpdateState.Available -> {
                val megabytes = String.format(Locale.forLanguageTag("de-CH"), "%.1f", current.release.size / 1_000_000.0)
                Text("Version ${current.release.name} (${current.release.code}) ist verfügbar, $megabytes MB.")
                Button(onClick = {
                    progress = 0f
                    state = UpdateState.Loading(current.release)
                    attempt("Das Laden ging nicht.") {
                        val file = Updates.download(context, current.release) { progress = it }
                        state = UpdateState.Ready(current.release, file)
                        install(file)
                    }
                }) { Text("Laden und installieren") }
            }
            is UpdateState.Loading -> {
                Text("Lade Version ${current.release.name} …")
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.Ready -> {
                Text("Version ${current.release.name} ist geladen. Falls Android fragt: Mind Space das Installieren erlauben, dann nochmals auf «Installieren».")
                Button(onClick = { install(current.file) }) { Text("Installieren") }
            }
            is UpdateState.Failed -> Text(current.message, color = MaterialTheme.colorScheme.error)
            UpdateState.Idle -> Unit
        }
        if (state !is UpdateState.Loading) {
            OutlinedButton(
                enabled = state != UpdateState.Checking,
                onClick = {
                    state = UpdateState.Checking
                    attempt("Die Suche ging nicht.") {
                        state = Updates.newer()?.let { UpdateState.Available(it) } ?: UpdateState.Current
                    }
                },
            ) { Text("Nach Updates suchen") }
        }
    }
}
