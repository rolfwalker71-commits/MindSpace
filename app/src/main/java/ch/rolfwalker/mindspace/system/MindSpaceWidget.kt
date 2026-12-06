package ch.rolfwalker.mindspace.system

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Box
import androidx.glance.layout.RowScope
import androidx.glance.layout.height
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import ch.rolfwalker.mindspace.MainActivity
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.ui.DarkScheme
import ch.rolfwalker.mindspace.ui.LightScheme

private val WidgetColors = ColorProviders(light = LightScheme, dark = DarkScheme)

/** Home-screen widget: open task count and shortcuts for note, photo, voice note and clipboard. */
class MindSpaceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme(colors = WidgetColors) { Content(context) } }
    }

    private fun capture(ctx: Context, what: String) =
        Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("mindspace://capture/$what"))
            .putExtra(MainActivity.EXTRA_ACTION, what)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    @Composable
    private fun Content(ctx: Context) {
        val open = Store.entries.sumOf { e -> e.tasks.count { it !in e.doneTasks } }
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(24.dp).padding(12.dp),
        ) {
            Column(
                GlanceModifier.fillMaxWidth().clickable(actionStartActivity(Intent(ctx, MainActivity::class.java))),
            ) {
                Text("Mind Space", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Medium, fontSize = 16.sp))
                Text(
                    if (open == 1) "1 offene Aufgabe" else "$open offene Aufgaben",
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                )
            }
            Row(GlanceModifier.fillMaxWidth().padding(top = 10.dp)) {
                Tile("Notiz", ctx, "note")
                Tile("Foto", ctx, "photo")
                Tile("Sprache", ctx, "voice")
                Tile("Ablage", ctx, "clipboard")
            }
        }
    }

    @Composable
    private fun RowScope.Tile(label: String, ctx: Context, what: String) {
        Box(GlanceModifier.defaultWeight().padding(horizontal = 3.dp)) {
            Box(
                GlanceModifier.fillMaxWidth().height(48.dp)
                    .background(GlanceTheme.colors.primaryContainer).cornerRadius(14.dp)
                    .clickable(actionStartActivity(capture(ctx, what))),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontWeight = FontWeight.Medium, fontSize = 13.sp))
            }
        }
    }
}

class MindSpaceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MindSpaceWidget()
}
