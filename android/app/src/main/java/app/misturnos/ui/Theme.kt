package app.misturnos.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.misturnos.R
import app.misturnos.core.Day
import app.misturnos.core.Kind
import app.misturnos.core.Type

val Ink = Color(0xFF1B1626)
val Yellow = Color(0xFFFFC72E); val Coral = Color(0xFFFF7A4D); val Violet = Color(0xFF4A2FA3); val Ice = Color(0xFFCFEEF5)
/** Violeta más claro: el de los cierres no se distingue sobre fondo oscuro. */
val Lilac = Color(0xFF9B7BF0)

@Immutable
class Palette(val dark: Boolean, val bg: Color, val ink: Color, val soft: Color, val mute: Color, val line: Color, val free: Color)
private val Light = Palette(false, Color.White, Ink, Color(0xFFF3F0F6), Color(0xFF655E72), Color(0xFFE3DEE9), Ice)
private val Dark = Palette(true, Color(0xFF15121C), Color(0xFFF6F2FB), Color(0xFF231E2E), Color(0xFFB3AABF), Color(0xFF372F45), Color(0xFF1F4650))
val LocalPalette = staticCompositionLocalOf { Light }
val C: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

/** Un archivo por grosor: con una sola fuente variable, algunos móviles lo pintan todo en el más fino. */
private val Figtree = FontFamily(Font(R.font.figtree_400, FontWeight(400)), Font(R.font.figtree_600, FontWeight(600)), Font(R.font.figtree_700, FontWeight(700)), Font(R.font.figtree_800, FontWeight(800)), Font(R.font.figtree_900, FontWeight(900)))

@Composable
fun TurnosTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val p = if (dark) Dark else Light
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.ink, onPrimary = p.bg, primaryContainer = Yellow, onPrimaryContainer = Ink, secondaryContainer = p.soft, onSecondaryContainer = p.ink,
        tertiaryContainer = Yellow, onTertiaryContainer = Ink,
        background = p.bg, onBackground = p.ink, surface = p.bg, onSurface = p.ink, onSurfaceVariant = p.mute, outline = p.line,
        surfaceContainerLow = p.bg, surfaceContainerHigh = p.bg, surfaceContainerHighest = p.soft,
    )
    val base = TextStyle(fontFamily = Figtree, fontSize = 16.sp, lineHeight = 22.sp)
    val t = MaterialTheme.typography
    MaterialTheme(scheme, typography = t.copy(bodyLarge = base, bodyMedium = base, bodySmall = base.copy(fontSize = 12.sp, lineHeight = 16.sp), labelLarge = base.copy(fontWeight = FontWeight.ExtraBold),
        displayLarge = t.displayLarge.copy(fontFamily = Figtree), labelMedium = t.labelMedium.copy(fontFamily = Figtree), titleMedium = t.titleMedium.copy(fontFamily = Figtree))) {
        CompositionLocalProvider(LocalPalette provides p, LocalContentColor provides p.ink, LocalTextStyle provides base, content = content)
    }
}

/** Fondo y texto de cada tipo de turno. */
class Tone(val bg: Color, val on: Color, val striped: Boolean = false)
@Composable fun tone(k: Kind) = when (k) { Kind.MORNING -> Tone(Yellow, Ink); Kind.EVENING -> Tone(Coral, Ink); Kind.CLOSE -> Tone(Violet, Color.White) }
@Composable fun tone(d: Day?): Tone = when (d?.type) {
    null, Type.EMPTY -> Tone(C.soft, C.ink)
    Type.WORK -> tone(d.shifts[0].kind)
    Type.NONE -> Tone(C.soft, C.ink, true)
    else -> Tone(C.free, C.ink)
}

private fun icon(name: String, vararg d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    for (p in d) addPath(addPathNodes(p), stroke = SolidColor(Color.Black), strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
}.build()
object Icons {
    val today = icon("hoy", "M12 7v5l3 2", "M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z")
    val month = icon("mes", "M6 5h12a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3z", "M3 10h18", "M8 3v4", "M16 3v4")
    val pay = icon("nomina", "M6 3h12v18l-3 -2l-3 2l-3 -2l-3 2z", "M9.5 8h5", "M9.5 12h5")
    val fair = icon("reparto", "M5 20v-7", "M12 20v-16", "M19 20v-11")
    val add = icon("mas", "M12 5v14", "M5 12h14")
    val person = icon("persona", "M12 4a4 4 0 1 1 0 8a4 4 0 1 1 0 -8z", "M4 21c1 -5 4 -7 8 -7s7 2 8 7")
    val prev = icon("anterior", "M15 5l-7 7l7 7")
    val next = icon("siguiente", "M9 5l7 7l-7 7")
    val down = icon("elegir", "M6 9l6 6l6 -6")
    val close = icon("cerrar", "M6 6l12 12", "M18 6l-12 12")
}
@Composable fun Ico(i: ImageVector, label: String?, m: Modifier = Modifier) = Icon(i, label, m.size(24.dp))
