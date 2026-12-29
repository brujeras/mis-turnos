package app.misturnos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.misturnos.Controller
import app.misturnos.Sheet
import app.misturnos.core.*
import app.misturnos.nice
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private fun pc(v: Double) = "${(v * 100).roundToInt()} %"
private fun span(n: Int) = if (n == 1) "1 semana" else "$n semanas"
/** Los que casi siempre son bajos se amplían, para que se distingan los puntos. */
private fun top(m: Metric, vs: List<Double>) = if (m == Metric.WEEKENDS || m == Metric.CLOSES) 1.0 else max(.2, ceil((vs.maxOrNull() ?: 0.0) * 10) / 10)

/** ¿Es justo el reparto? Un dato por fila; cada punto, una persona. */
@Composable
fun FairScreen(ctl: Controller) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp, 12.dp, 20.dp, 24.dp)) {
    val x = ctl.fairness; val mine = !ctl.viewer
    H1("Reparto", Modifier.padding(top = 4.dp))
    if (x == null) {
        T(if (mine) "Aquí verás si los turnos se reparten bien. Hace falta un PDF con los horarios de tus compañeros." else "Aún no hay datos para comparar.", Modifier.padding(top = 12.dp))
        if (mine && (ctl.fairWeeks != null)) Big("Ver todas las semanas", Modifier.padding(top = 16.dp), alt = true) { ctl.fairWeeks = null }
        return@Column
    }
    val who = if (x.similar) "jornada parecida" else "todo el equipo"
    if (mine) Row(Modifier.padding(top = 10.dp).press(14.dp, "Cambiar con quién y cuánto se compara") { ctl.sheet = Sheet.FairFilter }.background(C.soft).heightIn(min = 48.dp).padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
        T("${span(x.weeks)}, $who", Modifier.weight(1f, false), w = W8); Ico(Icons.down, null, Modifier.padding(start = 6.dp))
    } else Mute("${span(x.weeks)}, $who", size = 16.sp)

    val h = x.headline
    Toned(if (h != null) Tone(Coral, Ink) else Tone(C.free, C.ink), 24.dp, Modifier.padding(top = 14.dp).fillMaxWidth().then(if (mine && h != null) Modifier.press(24.dp) { ctl.sheet = Sheet.FairList(h.metric) } else Modifier)) {
        Column(Modifier.padding(18.dp, 16.dp)) {
            if (h == null) { H2("Bastante equilibrado"); T("En nada de esto destaca${if (mine) "s" else ""} para mal frente a ${if (mine) "tu" else "su"} grupo.", Modifier.padding(top = 4.dp)) }
            else {
                H2(when (h.metric) {
                    Metric.WEEKENDS -> if (mine) "Los findes te tocan a ti" else "Los findes le tocan más"
                    Metric.CLOSES -> if (mine) "Cierras más que la mayoría" else "Cierra más que la mayoría"
                    Metric.SPLITS -> if (mine) "Te caen más turnos partidos" else "Le caen más turnos partidos"
                    Metric.LOOSE -> if (mine) "Libras a días sueltos" else "Libra a días sueltos"
                })
                T("${h.part} de ${h.of}", size = fit(52f, 1.2f), w = W9, line = 1.15.em, nums = true, maxLines = 1)
                T("${h.metric.about}. Lo normal en ${if (mine) "tu" else "su"} grupo serían ${h.usual}.")
            }
        }
    }
    Mute(if (mine) "Cada punto es una persona; el naranja eres tú. Cuanto más a la derecha, peor. La raya es lo normal." else "El naranja es su dato y la raya, lo normal. Cuanto más a la derecha, peor.", Modifier.padding(top = 18.dp, bottom = 6.dp))
    val large = LocalDensity.current.fontScale > 1.25f
    for (r in x.rows) {
        val place = if (r.worse) "Puesto ${r.place} de ${r.people}" else if (mine) "Vas bien" else "Va bien"
        Line()
        Column(Modifier.fillMaxWidth().then(if (mine) Modifier.press(0.dp, "Ver a cada persona") { ctl.sheet = Sheet.FairList(r.metric) } else Modifier).semantics(mergeDescendants = true) {}.padding(vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                T(r.metric.label, Modifier.weight(1f), w = W8); if (!large) T(place, w = W8, color = if (r.worse) C.ink else C.mute)
                if (mine) Ico(Icons.next, null, Modifier.padding(start = 4.dp))
            }
            if (large) T(place, w = W6, color = if (r.worse) C.ink else C.mute)
            Dots(r); Mute("${pc(r.me)}; lo normal, ${pc(r.normal)}")
        }
    }
    Line()
    if (mine) Big("Cara a cara con alguien", Modifier.padding(top = 18.dp), alt = true) { ctl.sheet = Sheet.Versus(null) }
    Mute("El puesto 1 es a quien más le toca. Sale de los PDF tal como se publicaron, sin los cambios hechos a mano. El PDF no dice quién tiene contrato de fin de semana o ha pedido un turno, y eso puede explicar parte de la diferencia.", Modifier.padding(top = 16.dp))
}

@Composable
private fun Dots(r: FairRow) {
    val line = C.line; val dot = C.mute.copy(alpha = .45f); val bg = C.bg; val ink = C.ink; val max = top(r.metric, r.others + r.me + r.normal)
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val e = 9.dp.toPx(); val y = size.height / 2
        fun at(v: Double) = e + (size.width - 2 * e) * (v / max).toFloat().coerceIn(0f, 1f)
        drawLine(line, Offset(e, y), Offset(size.width - e, y), 2.dp.toPx())
        for (v in r.others) drawCircle(dot, 5.dp.toPx(), Offset(at(v), y))
        drawLine(ink, Offset(at(r.normal), y - 9.dp.toPx()), Offset(at(r.normal), y + 9.dp.toPx()), 2.dp.toPx())
        drawCircle(bg, 11.dp.toPx(), Offset(at(r.me), y)); drawCircle(Coral, 9.dp.toPx(), Offset(at(r.me), y))
    }
}

@Composable
fun FairFilterSheet(ctl: Controller) {
    SheetTop("Comparar") { ctl.sheet = null }
    H2("Cuánto tiempo"); Choices(listOf(null to "Todo", 13 to "3 meses", 4 to "4 semanas"), ctl.fairWeeks) { ctl.fairWeeks = it }
    H2("Con quién", Modifier.padding(top = 8.dp)); Choices(listOf(false to "Jornada parecida", true to "Todo el equipo"), ctl.fairAll) { ctl.fairAll = it }
    val f = ctl.fair; val me = f.me
    Mute(if (me == null) "Sin horario tuyo en esas semanas." else if (!ctl.fairAll && !f.similar) "No hay bastante gente con una jornada parecida, así que se compara con todo el equipo."
        else "Tú haces unas ${me.hours.roundToInt()} h a la semana. Son ${f.group.size} compañeros" + (if (f.similar) ", de ${(me.hours * .7).roundToInt()} a ${(me.hours * 1.4).roundToInt()} h" else "") + ". No cuenta quien ha estado pocas semanas.")
    Big("Ver", Modifier.padding(top = 8.dp)) { ctl.sheet = null }
}

/** Nombres cortos y sin repetir entre todos los que se pueden ver. */
private fun names(f: Fair): Map<String, String> { val all = (f.everyone + listOfNotNull(f.me)).map { it.name }; return all.zip(short(all).map(::nice)).toMap() }

/** Un dato, persona a persona. */
@Composable
fun FairListSheet(ctl: Controller, m: Metric) {
    SheetTop(m.label) { ctl.sheet = null }
    val f = ctl.fair; val me = f.me ?: return; val r = f.result?.rows?.find { it.metric == m } ?: return
    T("${r.part} de ${r.of} ${m.about}. Lo normal serían ${r.usual}.")
    val n = names(f); val all = (f.group + me).filter { it.value(m) != null }.sortedWith(compareBy({ -it.value(m)!! }, { it.name })); val max = top(m, all.map { it.value(m)!! })
    val big = LocalDensity.current.fontScale > 1.25f
    Column { for (p in all) {
        val v = p.value(m)!!; val mine = p === me; val (a, b) = p.counts.getValue(m)
        Row(Modifier.fillMaxWidth().then(if (mine) Modifier else Modifier.press(8.dp, "Cara a cara") { ctl.sheet = Sheet.Versus(p.name) }).semantics(mergeDescendants = true) { contentDescription = "${n[p.name]}, $a de $b" }.heightIn(min = 44.dp).padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            T(if (mine) "Tú" else n.getValue(p.name), Modifier.width(if (big) 120.dp else 96.dp), 15.sp, if (mine) W9 else W6, line = 1.15.em)
            Box(Modifier.weight(1f)) { Bar(v / max, if (mine) Coral else C.mute.copy(alpha = .45f)) }
            T(pc(v), Modifier.width(with(LocalDensity.current) { 15.sp.toDp() * 4.2f }), 15.sp, if (mine) W9 else W6, align = TextAlign.End, nums = true, maxLines = 1)
        }
    } }
    Mute("Toca a alguien para veros cara a cara.")
}
@Composable
private fun Bar(v: Double, c: Color, left: Boolean = false) = Box(Modifier.fillMaxWidth().height(14.dp), if (left) Alignment.CenterEnd else Alignment.CenterStart) {
    Box(Modifier.fillMaxWidth(v.toFloat().coerceIn(.012f, 1f)).fillMaxHeight().clip(if (left) RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp) else RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp)).background(c))
}

/** Dos personas, dato a dato. */
@Composable
fun VersusSheet(ctl: Controller, name: String?) {
    SheetTop("Cara a cara") { ctl.sheet = null }
    val f = ctl.fair; val me = f.me ?: return; val n = names(f); val o = name?.let(f::find)
    if (o == null || o.name !in n) { T("¿Con quién te comparas?"); Choices(f.everyone.map { it.name to n.getValue(it.name) }, null) { ctl.sheet = Sheet.Versus(it) }; return }
    val his = n.getValue(o.name)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { H1("Tú", size = 24.sp); Mute("${me.hours.roundToInt()} h/semana") }
        Row(Modifier.press(14.dp, "Cambiar de persona") { ctl.sheet = Sheet.Versus(null) }.background(C.soft).padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.widthIn(max = 150.dp), horizontalAlignment = Alignment.End) { T(his, size = 20.sp, w = W9, line = 1.15.em, align = TextAlign.End); Mute("${o.hours.roundToInt()} h/semana") }
            Ico(Icons.down, null, Modifier.padding(start = 6.dp))
        }
    }
    @Composable fun line(t: String, a: Pair<Int, Int>, b: Pair<Int, Int>, max: Double) {
        fun v(p: Pair<Int, Int>) = if (p.second == 0) 0.0 else p.first.toDouble() / p.second
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$t: tú, ${a.first} de ${a.second}; $his, ${b.first} de ${b.second}" }, Arrangement.spacedBy(5.dp)) {
            T(t, Modifier.fillMaxWidth(), w = W6, align = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically) { T(pc(v(a)), Modifier.weight(1f), 20.sp, W9, nums = true); T(pc(v(b)), size = 20.sp, w = W9, nums = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { Box(Modifier.weight(1f)) { Bar(v(a) / max, Coral, true) }; Box(Modifier.weight(1f)) { Bar(v(b) / max, C.mute.copy(alpha = .45f)) } }
            Row { Mute("${a.first} de ${a.second}", Modifier.weight(1f)); Mute("${b.first} de ${b.second}") }
        }
        Line()
    }
    for (m in Metric.entries) line(m.label, me.counts.getValue(m), o.counts.getValue(m), top(m, listOfNotNull(me.value(m), o.value(m))))
    line("Findes libres enteros", me.freeWeekends, o.freeWeekends, 1.0)
    fun gap(m: Metric) = (me.value(m) ?: 0.0) - (o.value(m) ?: 0.0)
    fun list(l: List<Metric>) = l.map { it.short }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " y " + it.last() }
    val worse = Metric.entries.filter { gap(it) > .05 }; val better = Metric.entries.filter { gap(it) < -.05 }
    Toned(Tone(C.free, C.ink), 16.dp, Modifier.fillMaxWidth()) {
        T(listOfNotNull("A ti te toca más en ${list(worse)}.".takeIf { worse.isNotEmpty() }, "A $his, en ${list(better)}.".takeIf { better.isNotEmpty() && worse.isNotEmpty() }, "A $his le toca más en ${list(better)}.".takeIf { better.isNotEmpty() && worse.isEmpty() }).joinToString(" ").ifEmpty { "Vais muy parejos." }, Modifier.padding(16.dp, 12.dp), w = W6)
    }
}
