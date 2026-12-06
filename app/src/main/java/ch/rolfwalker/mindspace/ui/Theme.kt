package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

val Purple = Color(0xFF534AB7)
val Teal = Color(0xFF0F6E56)
val Coral = Color(0xFF993C1D)
val Blue = Color(0xFF185FA5)
val Amber = Color(0xFF854F0B)
val StatusGreen = Color(0xFF2E7D32)
val StatusOrange = Color(0xFFE65100)

/** Category colours as in the mockups: solid 600-ramp colours with white content on top (works in light and dark). */
fun categoryColor(category: String): Color = when (category) {
    "Termin" -> Purple
    "Aufgabe" -> Blue
    "Idee" -> Teal
    "Rezept" -> Color(0xFF993556)
    "Einkauf" -> Amber
    "Kontakt" -> Color(0xFF3B6D11)
    "Wissen" -> Color(0xFF8A5A2B)
    "Beleg" -> Coral
    "Support" -> Color(0xFF0F6E7A)
    else -> Color(0xFF5F5E5A)
}

fun categoryIcon(category: String): ImageVector = when (category) {
    "Termin" -> Icons.Default.Event
    "Aufgabe" -> Icons.Default.CheckCircle
    "Idee" -> Icons.Default.Lightbulb
    "Rezept" -> Icons.Default.Restaurant
    "Einkauf" -> Icons.Default.ShoppingCart
    "Kontakt" -> Icons.Default.Person
    "Wissen" -> Icons.Default.Description
    "Beleg" -> Icons.Default.Receipt
    "Support" -> Icons.Default.SupportAgent
    else -> Icons.Default.Inbox
}

val WarningIcon = Icons.Default.Warning

/** "system", "light" or "dark". Held as Compose state so the settings switch takes effect immediately. */
object ThemeState {
    var mode by mutableStateOf("system")
}

internal val LightScheme = lightColorScheme(
    primary = Purple, onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E3FA), onPrimaryContainer = Color(0xFF26216B),
    secondary = Teal, onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3EFE5), onSecondaryContainer = Color(0xFF053D2F),
    background = Color(0xFFF8F7FC), onBackground = Color(0xFF1B1A22),
    surface = Color(0xFFF8F7FC), onSurface = Color(0xFF1B1A22),
    surfaceVariant = Color(0xFFECE9F6), onSurfaceVariant = Color(0xFF5A5767),
    outline = Color(0xFF7D7A8E), outlineVariant = Color(0xFFD9D6E6),
    error = Color(0xFFB3261E),
)

internal val DarkScheme = darkColorScheme(
    primary = Color(0xFFC3BDF7), onPrimary = Color(0xFF2B2575),
    primaryContainer = Color(0xFF3D3794), onPrimaryContainer = Color(0xFFE6E3FA),
    secondary = Color(0xFF7FD9B9), onSecondary = Color(0xFF00382A),
    secondaryContainer = Color(0xFF1F5846), onSecondaryContainer = Color(0xFFD3EFE5),
    background = Color(0xFF1A1823), onBackground = Color(0xFFE9E6F2),
    surface = Color(0xFF1A1823), onSurface = Color(0xFFE9E6F2),
    surfaceVariant = Color(0xFF2E2B3B), onSurfaceVariant = Color(0xFFBDB9CD),
    outline = Color(0xFF8F8BA2), outlineVariant = Color(0xFF454256),
    error = Color(0xFFFFB4AB),
)

@Composable
fun MindSpaceTheme(content: @Composable () -> Unit) {
    val dark = when (ThemeState.mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}

/** Soft tinted container for a category colour, readable in light and dark. */
@Composable
fun tintOf(color: Color): Color = color.copy(alpha = if (isSystemDark()) 0.28f else 0.14f)

/** Card background with a light touch of the category colour (about 12 % light, 18 % dark) over the neutral surface. */
@Composable
fun cardTint(category: String): Color =
    androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surfaceVariant, categoryColor(category), if (isSystemDark()) 0.18f else 0.12f)

@Composable
fun onTint(color: Color): Color = if (isSystemDark()) androidx.compose.ui.graphics.lerp(color, Color.White, 0.55f) else color

@Composable
private fun isSystemDark(): Boolean = when (ThemeState.mode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

/** Illustration banner (16:9 crop, rounded) used on top of secondary screens. */
@Composable
fun Banner(@androidx.annotation.DrawableRes res: Int) {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(res),
        contentDescription = null,
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
    )
}
