package ch.rolfwalker.mindspace.system

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import ch.rolfwalker.mindspace.MainActivity
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.ui.DarkScheme
import ch.rolfwalker.mindspace.ui.LightScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Colors = ColorProviders(light = LightScheme, dark = DarkScheme)

/** Home-screen widget "Nächste Termine": the next events of the read calendars; a tap opens the agenda. Local only, no AI. */
class NextEventsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val granted = CalendarAccess.hasPermission(context)
        val events = withContext(Dispatchers.IO) { load(context) }
        provideContent { GlanceTheme(colors = Colors) { Content(context, granted, events) } }
    }

    private fun load(ctx: Context): List<CalendarAccess.Found> {
        if (!CalendarAccess.hasPermission(ctx)) return emptyList()
        val now = System.currentTimeMillis()
        return runCatching { CalendarAccess.eventsBetween(ctx, now, now + 7 * 86_400_000L) }.getOrDefault(emptyList())
            .filter { it.end >= now }.sortedBy { it.start }.take(5)
    }

    @Composable
    private fun Content(ctx: Context, granted: Boolean, events: List<CalendarAccess.Found>) {
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(28.dp).padding(14.dp)
                .clickable(actionStartActivity(
                    Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "agenda")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )),
        ) {
            Text("Nächste Termine", style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 14.sp))
            when {
                !granted -> Text("Kalenderzugriff fehlt", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
                events.isEmpty() -> Text("In den nächsten 7 Tagen nichts geplant.", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp))
                else -> events.forEach { e ->
                    val whenText = if (e.allDay) e.whenText().take(5) + " ganztägig" else CalendarAccess.format(e.start).let { it.take(6) + " " + it.takeLast(5) }
                    Column(GlanceModifier.padding(top = 5.dp)) {
                        Text(e.title.ifBlank { "Termin" }, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Medium, fontSize = 13.sp))
                        Text(whenText, maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp))
                    }
                }
            }
        }
    }
}

class NextEventsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextEventsWidget()
}
