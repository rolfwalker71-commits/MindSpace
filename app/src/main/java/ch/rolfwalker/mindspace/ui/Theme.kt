package ch.rolfwalker.mindspace.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.Composable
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
    "Wissen" -> Color(0xFF3C3489)
    "Beleg" -> Coral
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
    else -> Icons.Default.Inbox
}

val WarningIcon = Icons.Default.Warning

@Composable
fun MindSpaceTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFFAFA9EC), secondary = Color(0xFF5DCAA5))
    } else {
        lightColorScheme(primary = Purple, secondary = Teal)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
