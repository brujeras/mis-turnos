package app.misturnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.misturnos.Controller
import app.misturnos.Tab
import app.misturnos.core.Estimate
import app.misturnos.core.clock
import java.time.LocalDate
import java.time.YearMonth

/** Los doce meses de un año: horas de cada uno, complementarias y nocturnas. Al tocar uno se va a él. */
@Composable
fun YearScreen(ctl: Controller) = Pages((ctl.year ?: ctl.ref.year) - 2020, { ctl.year = 2020 + it }, 12.dp) { p, move ->
    val year = 2020 + p; val b = ctl.book
    val months = remember(b, year) { (1..12).map { YearMonth.of(year, it) to b.month(YearMonth.of(year, it)) } }
    // sin horas de contrato no se puede saber cuáles son de más
    val contract = months.any { (_, e) -> e.c.week > 0 }
    val only = !ctl.can.month && ctl.tab == Tab.MONTH
    PageHead("$year", if (only && !ctl.can.pay) "Horas de cada mes" else "Toca un mes para verlo", move, if (only) "Ir a este año" else "Volver al mes") { ctl.year = null; if (only) ctl.ref = ctl.today }
    val k = months.last().second.c
    Spacer(Modifier.height(8.dp))
    val columns = if (LocalDensity.current.fontScale > 1.25f) 1 else 2
    for (r in months.chunked(columns)) Row(Modifier.height(IntrinsicSize.Min).padding(top = 6.dp), Arrangement.spacedBy(6.dp)) {
        for ((ym, e) in r) MonthCard(ym, e, contract, ctl.today, ym == YearMonth.from(ctl.ref), Modifier.weight(1f), if (only && !ctl.can.pay) null else { { ctl.pickMonth(ym) } })
    }
    Mute("Cada barra es un día; las claras aún no han llegado. Nocturnas 1: de ${clock(k.s1)} a ${clock(k.s2)}. Nocturnas 2: de ${clock(k.s2)} a ${clock(k.e)}. Las nocturnas también cuentan dentro de las de contrato o las complementarias. Se cuenta del 1 al último día del mes, así que puede no coincidir con las fechas de la nómina." +
        if (contract) "" else " Para ver las complementarias hacen falta las horas de contrato: salen de una nómina o se ponen en Ajustes.".takeIf { !ctl.viewer }.orEmpty(), Modifier.padding(top = 14.dp))
}

@Composable private fun Dot(c: Color) = Box(Modifier.padding(end = 6.dp).size(9.dp).clip(RoundedCornerShape(3.dp)).background(c))

@Composable
private fun MonthCard(ym: YearMonth, e: Estimate, contract: Boolean, today: LocalDate, on: Boolean, m: Modifier, f: (() -> Unit)?) {
    val name = cap(ym.name)
    val say = if (e.hours == 0.0) "$name, sin horas" else "$name, ${hf(e.hours)}" + (if (contract) ", ${hf(e.comp)} complementarias" else "") + ", ${hf(e.n1)} nocturnas 1, ${hf(e.n2)} nocturnas 2"
    Column(m.fillMaxHeight().then(if (on) Modifier.border(2.5.dp, C.ink, RoundedCornerShape(16.dp)) else Modifier).then(if (f != null) Modifier.press(16.dp, f = f) else Modifier.clip(RoundedCornerShape(16.dp))).background(C.soft).semantics { contentDescription = say }.padding(12.dp, 9.dp)) {
        Column(Modifier.clearAndSetSemantics {}) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                T(name, Modifier.weight(1f), w = W8, size = 15.sp, maxLines = 1)
                if (e.hours > 0) T(hf(e.hours), w = W9, size = 15.sp, nums = true, maxLines = 1)
            }
            if (e.hours == 0.0) { Mute("Sin horas", size = 13.sp); return@Column }
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(26.dp), Arrangement.spacedBy(1.dp), Alignment.Bottom) {
                for (d in e.days) Box(Modifier.weight(1f).height(if (d.hours > 0) (26 * (d.hours / 10).coerceIn(.12, 1.0)).dp else 2.dp).clip(RoundedCornerShape(1.5.dp))
                    .background(if (d.hours == 0.0) C.line else if (d.date > today) C.ink.copy(alpha = .35f) else C.ink))
            }
            if (contract) Small("Complement.", e.comp, Yellow)
            Small("Nocturnas 1", e.n1, Coral); Small("Nocturnas 2", e.n2, Lilac)
        }
    }
}
@Composable private fun Small(l: String, h: Double, c: Color) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Dot(c); T(l, Modifier.weight(1f), size = 12.sp, line = 1.35.em, maxLines = 1); T(hf(h), size = 12.sp, w = W8, line = 1.35.em, nums = true, maxLines = 1)
}
