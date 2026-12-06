package ch.rolfwalker.mindspace.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import ch.rolfwalker.mindspace.core.EntryDelete
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.SupportNotes
import ch.rolfwalker.mindspace.core.SUPPORT
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.STATUS_FAILED
import ch.rolfwalker.mindspace.core.STATUS_DONE
import ch.rolfwalker.mindspace.core.STATUS_PENDING
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.core.uncertainThreshold
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dateFmt = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onToday: () -> Unit,
    onDuplicates: () -> Unit,
    onReceipts: () -> Unit = {},
    onCollections: () -> Unit = {},
    onAsk: () -> Unit = {},
    onSupport: () -> Unit = {},
    onAgenda: () -> Unit = {},
    onCalendars: () -> Unit = {},
    selectedId: String? = null,
    startAction: String? = null,
    onActionDone: () -> Unit = {},
) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Alle") }
    var showAdd by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }

    // Support entries behind the extra lock are shown masked: no title, text, tags, tasks or image reach the list, search or counters.
    val all = Store.entries.map { e ->
        if (AppLock.hides(ctx, e)) e.copy(
            title = "Support-Eintrag (gesperrt)", summary = "", text = "", tags = emptyList(), imageFile = null, pages = emptyList(),
            tasks = emptyList(), doneTasks = emptyList(), events = emptyList(), receipt = null, link = null, important = false,
            status = STATUS_DONE, error = null,
        ) else e
    }
    val dayStart = remember {
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val hidden = remember { mutableStateListOf<String>() }
    val q = query.trim().lowercase()
    val filters = listOf("Alle", "Heute", "Mit Termin", "Unsicher") + all.map { it.category }.distinct().sorted()
    val shown = all.filter { e -> e.id !in hidden }.filter { e ->
        val matchesQuery = q.isEmpty() || e.title.lowercase().contains(q) || e.summary.lowercase().contains(q) ||
            e.text.lowercase().contains(q) || e.tags.any { it.lowercase().contains(q) }
        val matchesFilter = when (filter) {
            "Alle" -> true
            "Heute" -> e.createdAt >= dayStart
            "Mit Termin" -> e.events.isNotEmpty()
            "Unsicher" -> e.events.any { it.confidence < uncertainThreshold || it.start == null }
            else -> e.category == filter
        }
        matchesQuery && matchesFilter
    }
    val openTasks = all.sumOf { e -> e.tasks.count { it !in e.doneTasks } }
    val todayCount = all.count { it.createdAt >= dayStart }
    val eventCount = all.sumOf { it.events.size }
    val calOk = CalendarAccess.hasPermission(ctx)
    val receiptEntries = all.filter { it.receipt != null }
    val receiptLine = if (receiptEntries.isEmpty()) "Scannen" else "${receiptEntries.size} · " + Receipts.sums(receiptEntries.filter { Receipts.dateOf(it).let { d -> d.year == java.time.LocalDate.now().year && d.month == java.time.LocalDate.now().month } }).ifBlank { "dieser Monat leer" }

    var menu by remember { mutableStateOf(false) }
    var showVoice by remember { mutableStateOf(false) }
    var showClip by remember { mutableStateOf(false) }
    var moveId by remember { mutableStateOf<String?>(null) }
    // Swiped-away entries stay hidden until the undo snackbar is gone; only then they are deleted for good.
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun swipeDelete(e: Entry) {
        hidden += e.id
        scope.launch {
            val r = snackbar.showSnackbar("«${e.title.ifBlank { "Eintrag" }}» gelöscht", actionLabel = "Rückgängig", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) hidden -= e.id
            else { EntryDelete.delete(ctx, e.id); hidden -= e.id }
        }
    }
    var camFile by remember { mutableStateOf<File?>(null) }
    var camUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Capture.add(ctx, "", uri)
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && Capture.addPdf(ctx, uri) == null) {
            android.widget.Toast.makeText(ctx, "PDF konnte nicht gelesen werden (geschützt oder beschädigt?)", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) camUri?.let { Capture.add(ctx, "", it) }
        camFile?.delete()
    }
    fun takePhoto() {
        val f = File(File(ctx.cacheDir, "photos").apply { mkdirs() }, "${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        camFile = f
        camUri = uri
        camera.launch(uri)
    }
    // Only called from an explicit tap, never in the background.
    fun pasteClipboard() {
        val clip = ctx.getSystemService(ClipboardManager::class.java)?.primaryClip
        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val imageUri = item?.uri?.takeIf { clip.description.hasMimeType("image/*") }
        val text = if (imageUri == null) item?.coerceToText(ctx)?.toString().orEmpty() else ""
        val id = Capture.add(ctx, text, imageUri)
        Toast.makeText(ctx, if (id != null) "Aus der Zwischenablage abgelegt" else "Die Zwischenablage ist leer", Toast.LENGTH_SHORT).show()
    }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val uris = GmsDocumentScanningResult.fromActivityResultIntent(r.data)?.pages?.map { it.imageUri }.orEmpty()
        if (uris.isNotEmpty()) {
            val id = Capture.addScan(ctx, uris)
            Toast.makeText(ctx, if (id != null) "Dokument abgelegt" else "Scan konnte nicht gespeichert werden", Toast.LENGTH_SHORT).show()
        }
    }
    fun scanDocument() {
        var a: android.content.Context = ctx
        while (a is android.content.ContextWrapper && a !is android.app.Activity) a = a.baseContext
        val activity = a as? android.app.Activity ?: return
        val opts = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(10)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(opts).getStartScanIntent(activity)
            .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { Toast.makeText(ctx, "Der Dokumenten-Scanner ist auf diesem Gerät nicht verfügbar", Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(startAction) {
        when (startAction) {
            "scan" -> scanDocument()
            "note" -> showAdd = true
            "photo" -> takePhoto()
            "voice" -> showVoice = true
            "clipboard" -> showClip = true
        }
        if (startAction != null) onActionDone()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(R.drawable.ic_mindspace_logo), contentDescription = null, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Mind Space", fontWeight = FontWeight.Medium)
                    }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Einstellungen") }
                },
            )
        },
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { menu = true }) { Icon(Icons.Default.Add, contentDescription = "Neu") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Notiz") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { menu = false; showAdd = true })
                    DropdownMenuItem(text = { Text("Foto aufnehmen") }, leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                        onClick = { menu = false; takePhoto() })
                    DropdownMenuItem(text = { Text("Dokument scannen") }, leadingIcon = { Icon(Icons.Default.DocumentScanner, null) },
                        onClick = { menu = false; scanDocument() })
                    DropdownMenuItem(text = { Text("Bild wählen") }, leadingIcon = { Icon(Icons.Default.Image, null) },
                        onClick = { menu = false; picker.launch("image/*") })
                    DropdownMenuItem(text = { Text("PDF wählen") }, leadingIcon = { Icon(Icons.Default.PictureAsPdf, null) },
                        onClick = { menu = false; pdfPicker.launch("application/pdf") })
                    DropdownMenuItem(text = { Text("Sprachnotiz") }, leadingIcon = { Icon(Icons.Default.Mic, null) },
                        onClick = { menu = false; showVoice = true })
                    DropdownMenuItem(text = { Text("Aus Zwischenablage") }, leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                        onClick = { menu = false; pasteClipboard() })
                }
            }
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Suchen") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            }
            item {
                // Equal-size areas in one scrollable row: more areas (Belege, Sammlungen, Fragen) just add tiles.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)) {
                    item { AreaTile(Icons.Default.AutoAwesome, Blue, "Fragen", "An den Bestand", onAsk) }
                    item { AreaTile(Icons.Default.ViewAgenda, Teal, "Agenda", "Nächste Tage", onAgenda) }
                    item { AreaTile(Icons.Default.Today, Purple, "Heute", "$todayCount neu · $openTasks offen", onToday) }
                    item { AreaTile(Icons.Default.Event, Coral, "Termine", "$eventCount erkannt") { filter = "Mit Termin" } }
                    item { AreaTile(Icons.Default.SupportAgent, Teal, "Support", "${all.count { it.category == SUPPORT }} Notizen", onSupport) }
                    item { AreaTile(Icons.Default.Receipt, Amber, "Belege", receiptLine, onReceipts) }
                    item { AreaTile(Icons.Default.Folder, Purple, "Sammlungen", "${ch.rolfwalker.mindspace.core.Collections.all.size} Projekte", onCollections) }
                    item { AreaTile(Icons.Default.CalendarMonth, Blue, "Kalender", if (calOk) "Auswahl & KI" else "Zugriff erlauben", onCalendars) }
                    item { AreaTile(Icons.Default.ContentCopy, Teal, "Dubletten", "Bereinigen", onDuplicates) }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) })
                    }
                }
            }
            if (shown.isEmpty()) {
                item { EmptyState(firstUse = all.isEmpty()) }
            }
            items(shown, key = { it.id }) { e ->
                // Swipe either way to delete (with undo); a long press still files the entry into a collection.
                val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                    if (v != SwipeToDismissBoxValue.Settled) { swipeDelete(e); true } else false
                })
                SwipeToDismissBox(
                    state = dismiss,
                    modifier = Modifier.animateItem(),
                    backgroundContent = {
                        Box(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 20.dp),
                            contentAlignment = if (dismiss.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    },
                ) { EntryRow(e, selected = e.id == selectedId, onClick = { onOpen(e.id) }, onLongClick = { moveId = e.id }) }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Neue Notiz") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Text oder Idee") },
                    minLines = 3,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (note.isNotBlank()) {
                        Capture.add(ctx, note, null)
                        note = ""
                        showAdd = false
                    }
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Abbrechen") } },
        )
    }
    if (showVoice) VoiceDialog(onClose = { showVoice = false })
    moveId?.let { CollectionPickerDialog(it) { moveId = null } }
    if (showClip) {
        AlertDialog(
            onDismissRequest = { showClip = false },
            title = { Text("Zwischenablage ablegen") },
            text = { Text("Der aktuelle Inhalt der Zwischenablage wird als neuer Eintrag abgelegt.") },
            confirmButton = { TextButton(onClick = { showClip = false; pasteClipboard() }) { Text("Ablegen") } },
            dismissButton = { TextButton(onClick = { showClip = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun AreaTile(icon: ImageVector, color: Color, label: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .size(width = 118.dp, height = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(tintOf(color)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = onTint(color), modifier = Modifier.size(18.dp))
        }
        Column {
            Text(label, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
            Text(value, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyState(firstUse: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (firstUse) {
            Image(
                painterResource(R.drawable.info_tipp),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.height(12.dp))
            Text("Noch nichts abgelegt", fontWeight = FontWeight.Medium)
            Text(
                "Teile einen Screenshot mit Mind Space oder tippe auf +. Den Rest erledigt die KI.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        } else {
            Text("Keine Treffer", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(e: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else cardTint(e.category))
            .then(
                // Thin edge in the category colour on the left
                run {
                    val edge = onTint(categoryColor(e.category))
                    Modifier.drawBehind { drawRect(edge, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)) }
                },
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 14.dp, top = 10.dp, end = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tintOf(categoryColor(e.category))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(categoryIcon(e.category), contentDescription = null, tint = onTint(categoryColor(e.category)))
        }
        Column(Modifier.weight(1f)) {
            val title = e.title.ifBlank { e.text.lineSequence().firstOrNull().orEmpty().ifBlank { if (e.audioFile != null) "Sprachnotiz" else "Screenshot" } }
            Text((if (e.important) "★ " else "") + title, fontWeight = FontWeight.Medium, maxLines = 2)
            // Category and date on the left; small chip(s) for the collections of this entry far right on the same line
            // (it stays one entry, deleting it removes it everywhere).
            val cols = e.collectionIds.mapNotNull { id -> ch.rolfwalker.mindspace.core.Collections.get(id)?.name }
            // The sparkle icon sits top right in its own column; the chip reaches under it to the card edge (different line).
            val sparkle = e.status == STATUS_DONE && !SupportNotes.localOnly(LocalContext.current, e)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${e.category} · ${dateFmt.format(Date(e.createdAt))}",
                    fontSize = 12.sp, maxLines = 1,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (cols.isNotEmpty()) {
                    Row(
                        Modifier.offset(x = if (sparkle) 34.dp else 0.dp).padding(start = 6.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = "Sammlung", modifier = Modifier.size(10.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Spacer(Modifier.width(3.dp))
                        Text(
                            cols.first() + if (cols.size > 1) " +${cols.size - 1}" else "",
                            fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.widthIn(max = 90.dp),
                        )
                    }
                }
            }
            when (e.status) {
                STATUS_PENDING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Wird analysiert …", fontSize = 12.sp)
                }
                STATUS_FAILED -> Text("Analyse fehlgeschlagen", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        // Analysed by the AI: the three sparkles, top right of the card
        if (e.status == STATUS_DONE && !SupportNotes.localOnly(LocalContext.current, e)) {
            Icon(
                Icons.Default.AutoAwesome, contentDescription = "Von der KI analysiert",
                modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
