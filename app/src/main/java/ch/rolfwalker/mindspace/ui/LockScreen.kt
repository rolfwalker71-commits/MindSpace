package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.fragmentActivity

/** Covers the whole app while it is locked. No content is composed behind it. */
@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var asked by remember { mutableStateOf(false) }

    fun ask() {
        val a = ctx.fragmentActivity() ?: return
        if (!AppLock.available(ctx)) {
            // Fingerprint or screen lock was removed from the device: never lock the user out of their own data.
            Settings.setLockEnabled(ctx, false)
            AppLock.locked = false
            return
        }
        AppLock.authenticate(a, "Mind Space entsperren", onOk = { AppLock.locked = false }, onFail = { message = it })
    }

    LaunchedEffect(Unit) { if (!asked) { asked = true; ask() } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(painterResource(R.drawable.ic_mindspace_logo), contentDescription = null, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text("Mind Space ist gesperrt", style = MaterialTheme.typography.titleLarge)
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(24.dp))
            Button(onClick = { message = null; ask() }) {
                Icon(Icons.Default.Fingerprint, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Entsperren")
            }
        }
    }
}
