package app.wikitoons.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Canvas = Color(0xFFF7F7FA)
val Ink = Color(0xFF1C1B20)
val MutedInk = Color(0xFF77727D)
val Rose = Color(0xFFC96582)
val SoftRose = Color(0xFFF9E8ED)
val SoftCyan = Color(0xFFE4F3F5)
val Line = Color(0xFFE9E6EB)

private val colors = lightColorScheme(
    primary = Rose,
    secondary = Color(0xFF648D96),
    background = Canvas,
    surface = Color.White,
    surfaceVariant = Color(0xFFF0EDF1),
    onBackground = Ink,
    onSurface = Ink,
    onSurfaceVariant = MutedInk,
    outline = Line,
)

@Composable
fun WikiToonsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
