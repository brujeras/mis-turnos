package app.misturnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val ES: Locale = Locale.forLanguageTag("es-ES")
fun cap(s: String) = s.replaceFirstChar { it.uppercase(ES) }
fun LocalDate.f(p: String): String = format(DateTimeFormatter.ofPattern(p, ES)).replace(".", "")
fun LocalDate.long() = cap(f("EEEE, d 'de' MMMM"))
val YearMonth.name get() = atDay(1).f("LLLL")
val YearMonth.title get() = cap(name) + " " + year
fun eur(n: Double): String = NumberFormat.getCurrencyInstance(ES).format(n)
fun dec(n: Double): String = NumberFormat.getNumberInstance(ES).apply { maximumFractionDigits = 2 }.format(n)
fun hf(h: Double) = dec(h) + " h"
fun hm(h: Double): String { val m = (h * 60).roundToInt(); return if (m % 60 == 0) "${m / 60} h" else (if (m >= 60) "${m / 60} h " else "") + "${m % 60} min" }
fun left(m: Long) = if (m >= 1440) "${m / 1440} d ${m % 1440 / 60} h" else if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
/** Tamaño de letra que crece con los ajustes del móvil solo hasta [max] veces, para sitios sin espacio. */
@Composable fun fit(size: Float, max: Float = 1f): TextUnit = LocalDensity.current.fontScale.let { (size * minOf(it, max) / it).sp }
fun differs(a: Double, b: Double) = abs(a - b) > .01

val W4 = FontWeight.Normal; val W6 = FontWeight.SemiBold; val W8 = FontWeight.ExtraBold; val W9 = FontWeight.Black

@Composable
fun T(s: String, m: Modifier = Modifier, size: TextUnit = 16.sp, w: FontWeight = W4, color: Color = LocalContentColor.current, align: TextAlign? = null, line: TextUnit = 1.35.em, deco: TextDecoration? = null, maxLines: Int = Int.MAX_VALUE, nums: Boolean = false) =
    Text(s, m, color = color, fontSize = size, fontWeight = w, textAlign = align, lineHeight = line, textDecoration = deco, maxLines = maxLines,
        letterSpacing = if (size.value >= 26) (-.02).em else TextUnit.Unspecified, style = if (nums) TextStyle(fontFamily = androidx.compose.material3.LocalTextStyle.current.fontFamily, fontFeatureSettings = "tnum") else androidx.compose.material3.LocalTextStyle.current)
@Composable fun H1(s: String, m: Modifier = Modifier, size: TextUnit = 32.sp, align: TextAlign? = null) = T(s, m.semantics { heading() }, size, W9, align = align, line = 1.08.em)
@Composable fun H2(s: String, m: Modifier = Modifier) = T(s, m.semantics { heading() }, 18.sp, W8)
@Composable fun Mute(s: String, m: Modifier = Modifier, size: TextUnit = 14.sp) = T(s, m, size, color = C.mute)

fun Modifier.press(r: Dp = 12.dp, label: String? = null, f: () -> Unit) = clip(RoundedCornerShape(r)).clickable(onClickLabel = label, role = Role.Button, onClick = f)
fun Modifier.tone(t: Tone, r: Dp, stripe: Color): Modifier = clip(RoundedCornerShape(r)).background(t.bg).then(if (!t.striped) Modifier else Modifier.drawBehind {
    val u = 6.dp.toPx()
    drawRect(Brush.linearGradient(0f to Color.Transparent, .62f to Color.Transparent, .62f to stripe, 1f to stripe, start = Offset.Zero, end = Offset(u, u), tileMode = TileMode.Repeated))
})

@Composable
fun Toned(t: Tone, r: Dp, m: Modifier = Modifier, align: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit) =
    CompositionLocalProvider(LocalContentColor provides t.on) { Box(m.tone(t, r, C.line), align, content = content) }

@Composable
fun Big(s: String, m: Modifier = Modifier, alt: Boolean = false, bg: Color = if (alt) C.soft else C.ink, on: Color = if (alt) C.ink else C.bg, f: () -> Unit) =
    Box(m.fillMaxWidth().press(16.dp, f = f).background(bg).heightIn(min = 54.dp).padding(18.dp, 10.dp), Alignment.Center) { T(s, w = W8, color = on, align = TextAlign.Center) }
@Composable
fun Link(s: String, m: Modifier = Modifier, f: () -> Unit) =
    Box(m.press(f = f).heightIn(min = 48.dp).padding(horizontal = 6.dp), Alignment.Center) { T(s, w = W8, deco = TextDecoration.Underline) }
@Composable
fun IconBtn(i: ImageVector, label: String, f: () -> Unit) = Box(Modifier.size(48.dp).press(14.dp, f = f), Alignment.Center) { Ico(i, label) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <X> Choices(all: List<Pair<X, String>>, on: X?, f: (X) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    for ((v, l) in all) Box(Modifier.press(12.dp) { f(v) }.background(if (v == on) C.ink else C.soft).heightIn(min = 48.dp).padding(14.dp, 6.dp), Alignment.Center) {
        T(l, w = W6, color = if (v == on) C.bg else C.ink, align = TextAlign.Center)
    }
}
@Composable
fun Note(s: String, m: Modifier = Modifier) = T(s, m.clip(RoundedCornerShape(10.dp)).background(Yellow).padding(12.dp, 7.dp), 14.sp, color = Ink)
@Composable
fun Line(m: Modifier = Modifier, thick: Dp = 1.dp, color: Color = C.line) = Box(m.fillMaxWidth().height(thick).background(color))
@Composable
fun SheetTop(s: String, close: () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { H1(s, Modifier.weight(1f), 26.sp); IconBtn(Icons.close, "Cerrar", close) }
@Composable
fun DayBox(d: LocalDate, t: Tone) = Toned(t, 15.dp, Modifier.size(50.dp, 54.dp), Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) { T(d.f("EEE").take(3), size = 13.sp, line = 1.1.em); T("${d.dayOfMonth}", size = 21.sp, w = W9, line = 1.1.em) }
}
