package ch.rolfwalker.mindspace.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as UnitColorProvider
import ch.rolfwalker.mindspace.MainActivity
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.Store
import ch.rolfwalker.mindspace.ui.DarkScheme
import ch.rolfwalker.mindspace.ui.LightScheme

private val WidgetColors = ColorProviders(light = LightScheme, dark = DarkScheme)

private fun captureIntent(ctx: Context, what: String) =
    Intent(ctx, MainActivity::class.java)
        .setData(Uri.parse("mindspace://capture/$what"))
        .putExtra(MainActivity.EXTRA_ACTION, what)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** Home-screen widget (4x2): logo header with the open-task counter and four illustrated shortcuts. */
class MindSpaceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme(colors = WidgetColors) { Content(context) } }
    }

    @Composable
    private fun Content(ctx: Context) {
        val open = Store.entries.sumOf { e -> e.tasks.count { it !in e.doneTasks } }
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(28.dp).padding(12.dp),
        ) {
            Row(
                GlanceModifier.fillMaxWidth().clickable(actionStartActivity(Intent(ctx, MainActivity::class.java))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    ImageProvider(R.drawable.ic_mindspace_logo), contentDescription = null,
                    modifier = GlanceModifier.size(30.dp),
                )
                Column(GlanceModifier.defaultWeight().padding(start = 10.dp)) {
                    Text("Mind Space", style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp))
                    Text(
                        "Schnell ablegen",
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    )
                }
                Box(
                    GlanceModifier.background(if (open > 0) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.surfaceVariant)
                        .cornerRadius(12.dp).padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        if (open == 1) "1 offen" else "$open offen",
                        style = TextStyle(
                            color = if (open > 0) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant,
                            fontWeight = FontWeight.Medium, fontSize = 12.sp,
                        ),
                    )
                }
            }
            Row(GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 10.dp)) {
                Tile("Notiz", R.drawable.art_note, NoteTint, ctx, "note", 44.dp, 12.sp, 18.dp)
                Tile("Foto", R.drawable.art_photo, PhotoTint, ctx, "photo", 44.dp, 12.sp, 18.dp)
                Tile("Sprache", R.drawable.art_voice, VoiceTint, ctx, "voice", 44.dp, 12.sp, 18.dp)
                Tile("Ablage", R.drawable.art_clip, ClipTint, ctx, "clipboard", 44.dp, 12.sp, 18.dp)
            }
        }
    }
}

/** Compact home-screen widget (4x1): the four illustrated shortcuts in one row; the logo opens the app. */
class MindSpaceCompactWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { GlanceTheme(colors = WidgetColors) { Content(context) } }
    }

    @Composable
    private fun Content(ctx: Context) {
        Row(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.surface).cornerRadius(24.dp).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                GlanceModifier.padding(horizontal = 6.dp).clickable(actionStartActivity(Intent(ctx, MainActivity::class.java))),
                contentAlignment = Alignment.Center,
            ) {
                Image(ImageProvider(R.drawable.ic_mindspace_logo), contentDescription = "Mind Space öffnen", modifier = GlanceModifier.size(30.dp))
            }
            Tile("Notiz", R.drawable.art_note, NoteTint, ctx, "note", 26.dp, 10.sp, 14.dp)
            Tile("Foto", R.drawable.art_photo, PhotoTint, ctx, "photo", 26.dp, 10.sp, 14.dp)
            Tile("Sprache", R.drawable.art_voice, VoiceTint, ctx, "voice", 26.dp, 10.sp, 14.dp)
            Tile("Ablage", R.drawable.art_clip, ClipTint, ctx, "clipboard", 26.dp, 10.sp, 14.dp)
        }
    }
}

/** One shortcut tile: pastel background, illustration, label. Glance's own Button/Spacer render nothing here on API 36. */
@Composable
private fun RowScope.Tile(
    label: String, artRes: Int, tint: Tint, ctx: Context, what: String,
    artSize: Dp, labelSize: TextUnit, radius: Dp,
) {
    Box(GlanceModifier.defaultWeight().fillMaxHeight().padding(horizontal = 3.dp)) {
        Column(
            GlanceModifier.fillMaxSize().background(tint.bg).cornerRadius(radius)
                .clickable(actionStartActivity(captureIntent(ctx, what))),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(ImageProvider(artRes), contentDescription = label, modifier = GlanceModifier.size(artSize))
            Text(
                label,
                modifier = GlanceModifier.padding(top = 2.dp),
                style = TextStyle(color = tint.fg, fontWeight = FontWeight.Medium, fontSize = labelSize),
            )
        }
    }
}

private class Tint(val bg: UnitColorProvider, val fg: UnitColorProvider)

private val NoteTint = Tint(
    ColorProvider(day = Color(0xFFE6E3FA), night = Color(0xFF3D3794)),
    ColorProvider(day = Color(0xFF26216B), night = Color(0xFFE6E3FA)),
)
private val PhotoTint = Tint(
    ColorProvider(day = Color(0xFFD3EFE5), night = Color(0xFF1F5846)),
    ColorProvider(day = Color(0xFF053D2F), night = Color(0xFFD3EFE5)),
)
private val VoiceTint = Tint(
    ColorProvider(day = Color(0xFFFADCD2), night = Color(0xFF5A2A1C)),
    ColorProvider(day = Color(0xFF5A2410), night = Color(0xFFFAD9CC)),
)
private val ClipTint = Tint(
    ColorProvider(day = Color(0xFFD6E6F8), night = Color(0xFF1D3F63)),
    ColorProvider(day = Color(0xFF0E3A66), night = Color(0xFFD2E4F8)),
)

class MindSpaceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MindSpaceWidget()
}

class MindSpaceCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MindSpaceCompactWidget()
}
