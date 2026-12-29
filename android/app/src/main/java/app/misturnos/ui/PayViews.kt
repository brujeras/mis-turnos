package app.misturnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.misturnos.*
import app.misturnos.core.*
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.max

private fun dm(d: LocalDate) = d.f("d MMM")
private fun range(s: Span, ym: YearMonth) = listOf(s.from, s.to).joinToString(" al ") { it.f(if (s.from.year == ym.year && s.to.year == ym.year) "d MMM" else "d MMM yyyy") }
private fun signed(h: Double) = (if (h < 0) "−" else "+") + dec(abs(h))
private fun missing(n: Int) = if (n == 1) "Falta 1 día por rellenar" else "Faltan $n días por rellenar"

@Composable
private fun Dark(m: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = CompositionLocalProvider(LocalContentColor provides C.bg) {
    Column(m.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(C.ink).padding(18.dp, 16.dp), content = content)
}
@Composable private fun Sum(s: String, size: Int) = T(s, Modifier.padding(vertical = 4.dp), size.sp, W9, line = 1.05.em, nums = true, maxLines = 1)

/** Sin nómina ni datos del sueldo, lo que sale con un precio por hora. */
@Composable
private fun RateBand(ctl: Controller, ym: YearMonth, rate: Double) = Dark(Modifier.padding(top = 12.dp, bottom = 16.dp)) {
    val b = ctl.book; val days = (1..ym.lengthOfMonth()).map(ym::atDay)
    val (done, todo) = days.partition { it < ctl.today || b.real(it) != null || it == ctl.today && b.finished(it, ctl.now) }.let { (x, y) -> x.sumOf(b::worked) to y.sumOf(b::worked) }
    T("Estimación de ${ym.name}"); Sum(eur((done + todo) * rate), 44)
    if (done > 0) T("Hecho: ${hf(done)}, ${eur(done * rate)}")
    if (todo > 0) T("Previsto: ${hf(todo)}, ${eur(todo * rate)}")
    days.count { !b.known(it) }.let { if (it > 0) T(missing(it)) }
}

@Composable
private fun PayLine(t: String, x: String?, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f)) { T(t); if (x != null) Mute(x) }; T(v, w = W8, nums = true) }
    Line()
}

@Composable
fun PayScreen(ctl: Controller, pick: () -> Unit) = MonthPages(ctl) { ym, move ->
    val b = ctl.book; val slip = b.slip(ym)
    val edit = b.pay(ym) != null
    PageHead(ym.title, if (b.pay(ym) != null) "Horas del ${range(b.span(ym), ym)}" + if (ym in ctl.look) ", solo en tu móvil" else "" else "Tu nómina", move, if (edit) "Cambiar las fechas" else "Ir a este mes", edit) { if (edit) ctl.sheet = Sheet.Dates(ym) else ctl.ref = ctl.today }
    val e = b.estimate(ym, slip != null)
    if (e == null) {
        val rate = b.rate(ym)
        if (rate != null) RateBand(ctl, ym, rate) else Dark(Modifier.padding(vertical = 12.dp)) { T("Tu nómina de ${ym.name}"); Sum("¿? €", 54); T("Falta saber cómo cobras.") }
        if (ctl.viewer) return@MonthPages
        T("Para ver el desglose completo, con horas complementarias, nocturnidad y descuentos, sube una nómina tuya. De ahí sale todo.", Modifier.padding(vertical = 8.dp))
        Big("Leer una nómina en PDF", Modifier.padding(vertical = 8.dp), f = pick)
        Big("Poner los datos a mano", alt = true) { ctl.sheet = Sheet.PayForm(ym) }
        return@MonthPages
    }
    val c = e.c
    // en un mes cobrado manda lo que dice la nómina
    val comp = slip?.comp ?: e.comp; val n1 = slip?.n1 ?: e.n1; val n2 = slip?.n2 ?: e.n2; val gross = slip?.gross?.takeIf { it > 0 } ?: e.gross; val net = slip?.net ?: e.net
    val night = n1 * c.n1 + n2 * c.n2; val other = gross - e.fixed - comp * c.comp - night
    Dark(Modifier.padding(top = 12.dp, bottom = 22.dp)) {
        T(if (slip != null) "Neto cobrado" else "Neto estimado"); Sum(eur(net), 54)
        val mix = listOf(Triple("Fijo", e.fixed, Ice), Triple("Complementarias", comp * c.comp, Yellow), Triple("Nocturnidad", night, Coral)).filter { it.second > 0 }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(22.dp).clearAndSetSemantics {}, Arrangement.spacedBy(3.dp)) { for ((_, v, k) in mix) Box(Modifier.weight(max(v / gross, .02).toFloat()).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(k)) }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for ((l, _, k) in mix) Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(11.dp).clip(RoundedCornerShape(4.dp)).background(k)); T(l, Modifier.padding(start = 6.dp), 14.sp, W6) } }
    }
    if (slip != null) Check(ctl, ym, slip, e)
    H2("Lo que suma")
    PayLine("Salario base", "El mes completo, por tus ${hf(c.week)} de contrato a la semana", eur(c.base))
    if (c.extra > 0) PayLine("Pagas extra", "La parte que toca cada mes", eur(c.extra))
    PayLine("Horas complementarias", "${hf(comp)} a ${eur(c.comp)}/h", eur(comp * c.comp))
    PayLine("Nocturnidad 1", "${hf(n1)} a ${eur(c.n1)}/h, de ${clock(c.s1)} a ${clock(c.s2)}", eur(n1 * c.n1))
    PayLine("Nocturnidad 2", "${hf(n2)} a ${eur(c.n2)}/h, de ${clock(c.s2)} a ${clock(c.e)}", eur(n2 * c.n2))
    if (slip != null && other > .005) PayLine("Otros conceptos", null, eur(other))
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), Arrangement.SpaceBetween) { T("Total bruto", w = W8); T(eur(gross), w = W8, nums = true) }
    Line(thick = 3.dp, color = C.ink)
    H2("Lo que resta", Modifier.padding(top = 26.dp))
    PayLine("Seguridad Social e IRPF", if (slip != null) "Lo que pone tu nómina" else "${dec(c.ded)} % del bruto", eur(net - gross))
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), Arrangement.SpaceBetween) { T("Neto", size = 22.sp, w = W9); T(eur(net), size = 22.sp, w = W9, nums = true) }

    H2("Tus horas del mes", Modifier.padding(top = 26.dp))
    Mute((if (slip != null) "Tu nómina registra del ${dm(e.from)} al ${dm(e.to)}: ${hf(e.hours)}." else "Del ${dm(e.from)} al ${dm(e.to)}: ${hf(e.hours)} de trabajo.") + if (c.week <= 0) "" else
        if (e.comp > 0) " Tu contrato pide ${hf(e.contract)} en esas fechas y lo que pasa, ${hf(e.comp)}, son complementarias. Las semanas flojas restan de las fuertes." else " Tu contrato pide ${hf(e.contract)} en esas fechas, así que aún no hay complementarias.", size = 16.sp)
    for ((m, w) in e.days.groupBy { monday(it.date) }) {
        val due = e.due.getValue(m); val sum = w.sumOf { it.hours }; val x = sum - due
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 6.dp), Arrangement.SpaceBetween) { T("${dm(w.first().date)} al ${dm(w.last().date)}", w = W8); T(hf(sum) + if (due > 0 && differs(x, 0.0)) " (${signed(x)})" else "", w = W8) }
        Line(thick = 2.dp, color = C.ink)
        val worked = w.filter { it.hours > 0 }
        if (worked.isEmpty()) Mute("Sin horas de trabajo.", Modifier.padding(vertical = 9.dp))
        for (d in worked) {
            Row(Modifier.fillMaxWidth().press(0.dp) { ctl.openDay(d.date) }.padding(vertical = 9.dp), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    T(cap(d.date.f("EEEE d")))
                    Mute(b[d.date]?.takeIf { it.type == Type.WORK }?.text ?: if (b.real(d.date) != null) "Horas apuntadas" else "Según la nómina")
                    listOfNotNull("${hf(d.n1)} de nocturnidad 1".takeIf { d.n1 > 0 }, "${hf(d.n2)} de nocturnidad 2".takeIf { d.n2 > 0 }).takeIf { it.isNotEmpty() }?.let { Mute(it.joinToString(", ")) }
                }
                T(hf(d.hours), w = W8)
            }
            Line()
        }
    }
    if (e.missing > 0 && slip == null) Note("${missing(e.missing)} en estas fechas. Si estabas de vacaciones, márcalas en esos días: ya van pagadas en el fijo.", Modifier.padding(top = 16.dp))
    if (!ctl.viewer) Big("Cambiar datos del sueldo", Modifier.padding(top = 26.dp), alt = true) { ctl.sheet = Sheet.PayForm(ym) }
    Mute("Es orientativo. No incluye pluses que no salgan en tu nómina, como festivos trabajados.", Modifier.padding(top = 16.dp))
}

/** La nómina cobrada frente a lo que sale por los horarios en las fechas elegidas. [paid]: la misma cuenta con las horas de la nómina. */
@Composable
private fun Check(ctl: Controller, ym: YearMonth, slip: Slip, paid: Estimate) {
    val b = ctl.book; val mine = b.estimate(ym) ?: return
    val reg = b.slipSpan(ym); val same = reg == null || b.span(ym) == reg
    // días que la nómina paga y de los que aquí no hay horario
    val gaps = slip.days.count { (d, h) -> h > 0 && !b.known(d) }
    val diff = slip.net - mine.net
    H2("¿Cuadra con tus horarios?")
    val good = abs(diff) < 1 && gaps == 0
    Toned(if (good) Tone(C.free, C.ink) else Tone(Yellow, Ink), 18.dp, Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        T(if (gaps > 0) (if (gaps == 1) "Falta el horario de 1 día" else "Faltan los horarios de $gaps días") + " que sí salen en la nómina. Hasta que los añadas no se puede comparar bien."
          else if (good) "Sí. Por tus horarios salen ${eur(mine.net)} y has cobrado ${eur(slip.net)}."
          else "Has cobrado ${eur(abs(diff))} ${if (diff < 0) "menos" else "más"} de lo que sale por tus horarios.", Modifier.padding(16.dp, 13.dp), w = W6)
    }
    @Composable fun line(l: String, x: String, y: String, off: Boolean = false, w: FontWeight = W4) {
        // con la letra grande no caben tres columnas: el nombre va encima
        val tall = LocalDensity.current.fontScale > 1.25f
        if (tall && l.isNotEmpty()) T(l, Modifier.padding(top = 7.dp), 15.sp, w)
        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (!tall) T(l, Modifier.weight(1.35f), 15.sp, w)
            for ((v, k) in listOf(x to false, y to off)) T(v, Modifier.weight(1f).then(if (k) Modifier.clip(RoundedCornerShape(8.dp)).background(Yellow) else Modifier).padding(horizontal = 4.dp, vertical = 2.dp), 15.sp, if (w == W4) W8 else w, if (k) Ink else LocalContentColor.current, TextAlign.End, nums = true)
        }
        Line()
    }
    line("", "Horarios", "Nómina", w = W6)
    if (slip.days.isNotEmpty()) slip.days.values.sum().let { line("Horas", hf(mine.hours), hf(it), differs(mine.hours, it)) }
    line("Complementarias", hf(mine.comp), hf(slip.comp), differs(mine.comp, slip.comp))
    line("Nocturnidad 1", hf(mine.n1), hf(slip.n1), differs(mine.n1, slip.n1))
    line("Nocturnidad 2", hf(mine.n2), hf(slip.n2), differs(mine.n2, slip.n2))
    line("Neto", eur(mine.net), eur(slip.net), abs(diff) >= 1, W8)
    if (!same) {
        Note("La nómina cuenta las horas del ${dm(reg!!.from)} al ${dm(reg.to)}, y aquí hay puestas otras fechas.", Modifier.padding(top = 12.dp))
        Link("Usar las fechas de la nómina") { ctl.saveSpan(ym, reg) }
    }
    val off = slip.days.filter { (d, h) -> b.known(d) && differs(b.worked(d), h) }
    if (off.isNotEmpty()) {
        H2("Días que no coinciden", Modifier.padding(top = 20.dp, bottom = 4.dp))
        for ((d, h) in off) {
            Row(Modifier.fillMaxWidth().press(0.dp) { ctl.openDay(d) }.padding(vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { T(cap(d.f("EEEE d 'de' MMMM"))); Mute("${hf(b.worked(d))} apuntadas, ${hf(h)} pagadas") }
                T(signed(h - b.worked(d)) + " h", w = W8, nums = true)
            }
            Line()
        }
        Mute("Si ese día cambió el turno, tócalo y apunta las horas reales. Si no, es lo que hay que reclamar o preguntar.", Modifier.padding(top = 8.dp))
    }
    if (gaps == 0 && abs(paid.net - slip.net) < 1) Mute("La nómina está bien sumada: con las horas que registra salen ${eur(paid.net)}.", Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(24.dp))
}

/** Elegir de qué día a qué día cuentan las horas, en cualquier mes de cualquier año. */
@Composable
fun DatesSheet(ctl: Controller, ym: YearMonth) {
    val b = ctl.book; val now = b.span(ym)
    var from by remember { mutableStateOf(now.from) }; var to by remember { mutableStateOf<LocalDate?>(now.to) }
    var last by remember { mutableStateOf(false) } // qué fecha se está cambiando: la primera o la última
    var shown by remember { mutableStateOf(YearMonth.from(now.from)) }
    var months by remember { mutableStateOf(false) }
    val on = to?.let { Span(from, it) }
    SheetTop("Nómina de ${ym.name}") { ctl.sheet = null }
    val who = nice(ctl.state.me.orEmpty()).substringBefore(' ')
    Mute("Elige qué horas cuentan. El salario base va siempre por el mes completo." + if (ctl.viewer) " Solo cambia lo que ves en tu móvil: las fechas de $who se quedan como están." else "")
    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        for ((l, d, k) in listOf(Triple("Desde", from, false), Triple("Hasta", to, true))) {
            val sel = last == k
            Column(Modifier.weight(1f).fillMaxHeight().press(16.dp, if (k) "Cambiar el último día" else "Cambiar el primer día") { last = k; months = false; shown = YearMonth.from(d ?: from) }
                .background(if (sel) Yellow else C.soft).semantics { selected = sel }.padding(14.dp, 9.dp)) {
                val ink = if (sel) Ink else C.ink
                T(l, size = 14.sp, color = ink); T(d?.f("EEE d MMM") ?: "Elige el día", size = 18.sp, w = W8, color = ink); T(d?.year?.toString().orEmpty(), size = 14.sp, color = ink)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        fun move(n: Long) { shown = if (months) shown.plusYears(n) else shown.plusMonths(n) }
        IconBtn(Icons.prev, if (months) "Año anterior" else "Mes anterior") { move(-1) }
        Row(Modifier.weight(1f).press(12.dp, if (months) "Volver a los días" else "Elegir mes y año") { months = !months }.heightIn(min = 48.dp), Arrangement.Center, Alignment.CenterVertically) {
            T(if (months) "${shown.year}" else shown.title, Modifier.weight(1f, false), 20.sp, W8, align = TextAlign.Center); Ico(Icons.down, null, Modifier.padding(start = 2.dp))
        }
        IconBtn(Icons.next, if (months) "Año siguiente" else "Mes siguiente") { move(1) }
    }
    if (months) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (r in (1..12).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in r) { val m = YearMonth.of(shown.year, n); val sel = m == shown
                Box(Modifier.weight(1f).press(14.dp) { shown = m; months = false }.background(if (sel) C.ink else C.soft).heightIn(min = 60.dp).padding(4.dp), Alignment.Center) { T(cap(m.name), size = fit(15f, 1.1f), w = W8, color = if (sel) C.bg else C.ink, maxLines = 1) } }
        }
    } else Column {
        Row { for (x in "LMXJVSD") T("$x", Modifier.weight(1f).clearAndSetSemantics {}, 13.sp, W6, C.mute, TextAlign.Center) }
        val cells = List(shown.atDay(1).dayOfWeek.value - 1) { null } + (1..shown.lengthOfMonth()).map(shown::atDay)
        // siempre seis filas, para que nada se mueva al cambiar de mes
        for (w in (cells + List(42 - cells.size) { null }).chunked(7)) Row(Modifier.padding(top = 3.dp)) {
            for (d in w) if (d == null) Spacer(Modifier.weight(1f).height(46.dp)) else {
                val end = d == from || d == to; val mid = to?.let { d > from && d < it } == true; val h = b.worked(d)
                val (bg, ink) = if (end) C.ink to C.bg else if (mid) Yellow to Ink else C.bg to C.ink
                Column(Modifier.weight(1f).press(if (end) 12.dp else 4.dp) {
                    if (last && d >= from) to = d else { from = d; if (last || to?.let { it < d } == true) to = null; last = true }
                }.background(bg).heightIn(min = 46.dp).padding(vertical = 3.dp)
                    .semantics(true) { contentDescription = d.f("d 'de' MMMM 'de' yyyy") + (if (h > 0) ", ${hf(h)}" else "") + if (end || mid) ", cuenta" else "" }, Arrangement.Center, Alignment.CenterHorizontally) {
                    T("${d.dayOfMonth}", Modifier.clearAndSetSemantics {}, w = if (h > 0 || end) W9 else W4, color = ink, line = 1.15.em)
                    if (h > 0) T(dec(h), Modifier.clearAndSetSemantics {}, fit(11.5f, 1.2f), W6, ink, line = 1.1.em, nums = true, maxLines = 1)
                }
            }
        }
    }
    val e = remember(on, b) { on?.let { b.estimate(ym, on = it) } }
    if (on == null) Note("Empieza el ${from.f("d MMM yyyy")}. Ahora toca el último día.")
    else if (e != null) Dark { Sum(eur(e.net), 36); T("${e.days.size} días, ${hf(e.hours)}: ${hf(e.comp)} complementarias y ${hf(e.n1 + e.n2)} de noche"); if (e.missing > 0) T(missing(e.missing)) }
    if (on != null) Big(if (ctl.viewer) "Ver con estas fechas" else "Guardar estas fechas") { ctl.saveSpan(ym, on) }
    H2("Atajos", Modifier.padding(top = 8.dp))
    val sug = b.suggested(ym)?.takeIf { b.slipSpan(ym) == null }
    for ((l, s) in listOfNotNull(("Las de $who" to ctl.ownerSpan(ym)).takeIf { ctl.viewer }, b.slipSpan(ym)?.let { "Las de la nómina" to it }, sug?.let { "Desde la última nómina" to it }, "Mes completo" to b.natural(ym)))
        Row(Modifier.fillMaxWidth().press(14.dp) { from = s.from; to = s.to; last = false; months = false; shown = YearMonth.from(s.from) }.background(if (on == s) Yellow else C.soft).heightIn(min = 50.dp).padding(14.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            val k = if (on == s) Ink else C.ink
            Column(Modifier.weight(1f)) { T(l, w = W8, color = k); T(range(s, ym), color = k, size = 15.sp) }
            remember(s, b) { b.estimate(ym, on = s) }?.let { T(eur(it.net), color = k, w = W9, nums = true) }
        }
    if (sug != null) Mute("El último día es aproximado: ajústalo si sabes cuándo cierran.")
}
