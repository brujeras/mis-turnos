@file:OptIn(ExperimentalMaterial3Api::class)
package app.misturnos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import app.misturnos.*
import app.misturnos.core.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun Field(v: String, label: String, m: Modifier = Modifier, type: KeyboardType = KeyboardType.Text, f: (String) -> Unit) =
    OutlinedTextField(v, f, m.fillMaxWidth(), label = { T(label, maxLines = 1) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, keyboardType = type), textStyle = LocalTextStyle.current.copy(fontSize = 17.sp))

@Composable
fun TimeBtn(label: String, v: Int, m: Modifier = Modifier, f: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(m.press(14.dp) { open = true }.border(2.dp, C.line, RoundedCornerShape(14.dp)).heightIn(min = 56.dp).padding(12.dp, 8.dp).semantics { contentDescription = "$label ${clock(v)}" }, Alignment.CenterStart) {
        Column { Mute(label, size = 13.sp); T(clock(v), size = 20.sp, w = W8, nums = true) }
    }
    if (open) {
        val st = rememberTimePickerState(v / 60, v % 60, true)
        AlertDialog({ open = false }, { Link("Aceptar") { f(st.hour * 60 + st.minute); open = false } }, dismissButton = { Link("Cancelar") { open = false } }, title = { H2(label) }, text = { TimePicker(st) })
    }
}

/** Con quién se coincide ese día: una barra por persona sobre el turno propio. */
@Composable
private fun Mates(ctl: Controller, d: LocalDate) {
    val mine = ctl.book[d]?.takeIf { it.type == Type.WORK }?.shifts ?: return
    val ms = ctl.book.mates(d)
    if (ms == null && ctl.viewer) return // los compañeros no salen del móvil de quien añade los turnos
    H2("Con quién coincides", Modifier.padding(top = 10.dp))
    if (ms.isNullOrEmpty()) { Mute(if (ms == null) "Se verá cuando añadas el PDF de esa semana." else "Con nadie, según el PDF."); return }
    val a = mine[0].start; val z = mine.last().until
    fun frac(m: Int) = (m - a).toFloat() / (z - a)
    @Composable fun BoxWithConstraintsScope.bar(x: Int, y: Int, c: Color) = Box(Modifier.offset(x = maxWidth * frac(x)).width(maxWidth * (frac(y) - frac(x))).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(c))
    // con letra grande el nombre va encima: al lado no cabe
    val big = LocalDensity.current.fontScale > 1.25f; val side = if (big) 0.dp else 98.dp
    // en un turno seguido, la hora en punto del medio; en uno partido, los cortes si no se pisan
    val marks = (if (mine.size == 1) listOf(a, (a + z + 60) / 120 * 60, z) else mine.flatMap { listOf(it.start, it.until) }).let { l -> if (big || l.zipWithNext().any { (x, y) -> frac(y) - frac(x) < .2f }) listOf(a, z) else l }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = side).clearAndSetSemantics {}) {
        val w = if (big) 64.dp else 44.dp
        for (m in marks) T(clock(m), Modifier.offset(x = (maxWidth * frac(m) - w / 2).coerceIn(0.dp, maxWidth - w)).width(w), 13.sp, color = C.mute, align = if (m == a) TextAlign.Start else if (m == z) TextAlign.End else TextAlign.Center, maxLines = 1)
    }
    val names = short(ms.map { it.name }).map(::nice)
    ms.forEachIndexed { i, m ->
        @Composable fun line() = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(13.dp)) {
                for (s in mine) bar(s.start, s.until, C.soft)
                for ((x, y) in m.spans) bar(x, y, Lilac)
            }
            Mute(m.text(mine), size = 13.sp)
        }
        if (big) Column(Modifier.semantics(mergeDescendants = true) {}) { T(names[i], w = W8); line() }
        else Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) { T(names[i], Modifier.width(side).padding(end = 10.dp), 15.sp, W8, line = 1.15.em); line() }
    }
}

@Composable
fun DaySheet(ctl: Controller, d: LocalDate) {
    val b = ctl.book; val c = b.current(d); val vs = b.versions(d).reversed(); val h = b.worked(d); val real = b.real(d)
    SheetTop(if (YearMonth.from(d) == YearMonth.from(ctl.today)) cap(d.f("EEEE d")) else d.long()) { ctl.sheet = null }
    Toned(tone(c?.day), 18.dp, Modifier.fillMaxWidth()) { T(c?.day?.text ?: "Sin horario", Modifier.padding(16.dp, 14.dp), 20.sp, W8) }
    if (!c?.day?.note.isNullOrEmpty()) Note("Nota en el PDF: ${c!!.day.note}")
    Mates(ctl, d)
    if (d <= ctl.today && ctl.viewer && (ctl.can.year || ctl.money)) T("Horas hechas: ${hm(h)}", w = W6)
    if (d <= ctl.today && !ctl.viewer) {
        H2("Horas hechas", Modifier.padding(top = 10.dp))
        fun step(n: Int) = ctl.update { it.setReal(d, (h * 60).roundToInt() + n) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (n in listOf(-15, 0, 15)) if (n == 0) Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                T(hm(h), size = 34.sp, w = W9)
                val diff = h - (c?.day?.hours ?: 0.0)
                Mute(if (real == null) "según el horario" else if (abs(diff) > .001) "${hm(abs(diff))} ${if (diff > 0) "más" else "menos"} que el horario" else "confirmadas")
            } else Box(Modifier.size(60.dp).press(18.dp) { step(n) }.background(C.soft).semantics { contentDescription = if (n < 0) "Quitar 15 minutos" else "Sumar 15 minutos" }, Alignment.Center) { T(if (n < 0) "−" else "+", size = 28.sp, w = W8) }
        }
        if (real != null) Link("Volver a las del horario") { ctl.update { it.setReal(d, null) } }
    }
    if (!ctl.viewer) Big(if (c != null) "Cambiar horario" else "Poner horario", Modifier.padding(top = 10.dp), alt = true) { ctl.sheet = Sheet.Edit(d) }
    if (vs.size > 1 || vs.firstOrNull()?.pdf == false) {
        H2("Historial del horario", Modifier.padding(top = 10.dp))
        for (v in vs) {
            Line()
            Row(verticalAlignment = Alignment.CenterVertically) {
                val on = v.at == c?.at
                Column(Modifier.weight(1f)) {
                    T(v.day.text, w = if (on) W8 else W4, color = if (on) C.ink else C.mute, deco = if (on) null else TextDecoration.LineThrough)
                    Mute(if (v.pdf) "PDF del ${v.issued?.f("d MMM") ?: "horario"}" else "A mano, " + Instant.ofEpochMilli(v.at).atZone(ZoneId.systemDefault()).let { it.toLocalDate().f("d MMM") + ", " + clock(it.hour * 60 + it.minute) })
                }
                if (!v.pdf && !ctl.viewer) Link("Quitar") { ctl.update("Quitado del historial") { it.dropEdit(d, v.at) }; ctl.sheet = null }
                if (on) T("Vale este", Modifier.clip(RoundedCornerShape(9.dp)).background(C.ink).padding(10.dp, 4.dp), 14.sp, W8, C.bg) else if (!ctl.viewer) Link("Usar") { ctl.update { it.pick(d, v.at) } }
            }
        }
    }
}

@Composable
fun EditSheet(ctl: Controller, d: LocalDate) {
    val c = ctl.book[d]
    var type by remember { mutableStateOf(c?.type ?: Type.WORK) }
    var shifts by remember { mutableStateOf(c?.shifts?.takeIf { it.isNotEmpty() } ?: listOf(Shift(540, 900))) }
    var error by remember { mutableStateOf<String?>(null) }
    val usual = remember { ctl.book.usual() }
    fun save(next: Boolean) {
        val s = shifts.sortedBy { it.start }
        error = if (type != Type.WORK) null else if (s.any { it.start == it.end }) "La entrada y la salida no pueden ser iguales." else if (s.zipWithNext().any { (x, y) -> x.until > y.start }) "Los tramos se pisan." else null
        if (error == null) ctl.saveDay(d, Day(type, if (type == Type.WORK) s else emptyList()), next)
    }
    SheetTop(d.long()) { ctl.sheet = null }
    Choices((Type.entries - Type.EMPTY).map { it to it.label }, type) { type = it }
    if (type == Type.WORK) {
        shifts.forEachIndexed { i, s ->
            fun set(n: Shift) { shifts = shifts.toMutableList().also { it[i] = n }; error = null }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeBtn("Entrada", s.start, Modifier.weight(1f)) { set(s.copy(start = it)) }
                TimeBtn("Salida", s.end, Modifier.weight(1f)) { set(s.copy(end = it)) }
                if (shifts.size > 1) IconBtn(Icons.close, "Quitar tramo") { shifts = shifts - s }
            }
        }
        if (shifts.size < 3) Link("Añadir otro tramo") { shifts = shifts + Shift(20 * 60, 23 * 60) }
        if (usual.isNotEmpty()) { Mute("Los que más repites"); Choices(usual.map { it to it.joinToString(" y ") }, shifts) { shifts = it } }
    }
    error?.let { Note(it) }
    Big("Guardar") { save(false) }
    Big("Guardar y seguir con el ${d.plusDays(1).f("EEEE")}", alt = true) { save(true) }
}

@Composable
fun PlusSheet(ctl: Controller, pick: () -> Unit) {
    val d = remember { ctl.firstEmpty() }
    SheetTop("Añadir turnos") { ctl.sheet = null }
    Big("Desde un PDF", f = pick)
    Big("A mano, desde el ${d.f("EEEE d")}", alt = true) { ctl.sheet = Sheet.Edit(d) }
    Mute("Para otro día, tócalo en Mes.")
}

@Composable
fun NameSheet(ctl: Controller) {
    var n by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }
    SheetTop("¿Cómo te llamas?") { ctl.sheet = null }
    Field(n, "Tu nombre") { n = it.take(60); bad = false }
    if (bad) Note("Escribe tu nombre para seguir.") else Mute("Si luego añades un PDF, eliges tu nombre de la lista y conservas lo que hayas puesto.")
    Big("Empezar") { if (n.isBlank()) bad = true else ctl.start(n) }
}

private fun number(t: String) = if (t.isBlank()) 0.0 else t.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..99999.0 }
private fun show(v: Double) = if (v == 0.0) "" else (Math.round(v * 1000) / 1000.0).toString().removeSuffix(".0").replace('.', ',')

@Composable
fun SettingsSheet(ctl: Controller, pick: () -> Unit) {
    val ym = YearMonth.from(ctl.today); val has = ctl.book.pay(ym) != null
    SheetTop("Ajustes") { ctl.sheet = null }
    if (ctl.viewer) { ViewerSettings(ctl); return }
    H2("Quién soy"); T(nice(ctl.state.me.orEmpty()))
    Big("Cambiar de persona", alt = true, f = ctl::choosePerson)
    H2("Sueldo", Modifier.padding(top = 10.dp))
    Big("Leer una nómina en PDF", alt = true, f = pick)
    Big(if (has) "Cambiar datos del sueldo" else "Poner los datos a mano", alt = true) { ctl.sheet = Sheet.PayForm(ym) }
    if (!has) {
        var t by remember { mutableStateOf(show(ctl.book.rate(ym) ?: 0.0)) }
        val n = number(t)
        Field(t, "O un precio por hora (€)", type = KeyboardType.Decimal) { v -> t = v; number(v)?.let { r -> ctl.update { s -> s.mine { it.copy(rate = it.rate + (ym to r)) } } } }
        Mute(if (n == null) "Escribe solo el número, por ejemplo 8,50." else "Si cambia, vale desde este mes y los anteriores se quedan igual. No cuenta pluses ni vacaciones pagadas.")
    }
    ShareSettings(ctl)
    H2("Datos", Modifier.padding(top = 10.dp))
    Mute(if (ctl.sync?.link == null) "Todo se guarda solo en este móvil. Si desinstalas la app, se borra." else "Los PDF y los turnos de tus compañeros se quedan en este móvil. Solo se comparten tus turnos y lo que permitas a cada móvil.")
    var sure by remember { mutableStateOf(false) }
    Big(if (sure) "Toca otra vez para borrarlo" else "Borrar todo y empezar de cero", alt = true) { if (sure) ctl.wipe() else sure = true }
}

private class F(val label: String, val get: (Pay) -> Double, val set: (Pay, Double) -> Pay)
private val FIELDS = listOf(
    F("Salario base (€)", { it.base }) { p, v -> p.copy(base = v) }, F("Pagas extra (€)", { it.extra }) { p, v -> p.copy(extra = v) },
    F("Horas/semana", { it.week }) { p, v -> p.copy(week = v) }, F("Descuentos (%)", { it.ded }) { p, v -> p.copy(ded = v) },
    F("Complementaria (€)", { it.comp }) { p, v -> p.copy(comp = v) }, F("Noche 1 (€/h)", { it.n1 }) { p, v -> p.copy(n1 = v) }, F("Noche 2 (€/h)", { it.n2 }) { p, v -> p.copy(n2 = v) },
)

@Composable
fun PaySheet(ctl: Controller, ym: YearMonth, slip: PaySlip?) {
    val start = remember { val old = ctl.book.pay(ym) ?: Pay(); // sin complementarias, el registro no deja saber las horas de contrato
        slip?.pay?.let { it.copy(week = if (slip.slip.comp == 0.0 && old.week > 0) old.week else it.week, s1 = old.s1, s2 = old.s2, e = old.e) } ?: old }
    val texts = remember { FIELDS.map { show(it.get(start)) }.toMutableStateList() }
    var hours by remember { mutableStateOf(start) }
    var error by remember { mutableStateOf<String?>(null) }
    SheetTop(if (slip != null) "Nómina de ${ym.name} de ${ym.year}" else "Datos del sueldo") { ctl.sheet = null }
    if (slip != null) {
        if (ctl.state.hand == null && !slip.mentions(ctl.state.me.orEmpty())) Note("Ojo: en esta nómina no veo el nombre ${nice(ctl.state.me.orEmpty())}.")
        T("Neto cobrado: ${eur(slip.slip.net)}. Revisa lo que he leído.")
        if (abs(slip.unknown) > 1) Note("Hay ${eur(slip.unknown)} en conceptos que no reconozco. No los sumaré a los demás meses.")
    }
    for (r in FIELDS.indices.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (i in r) Field(texts[i], FIELDS[i].label, Modifier.weight(1f), KeyboardType.Decimal) { texts[i] = it; error = null }
        if (r.size == 1) Spacer(Modifier.weight(1f))
    }
    if (slip != null) Mute("Las horas de contrato las he deducido del registro de horas.")
    H2("Horario de la nocturnidad", Modifier.padding(top = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeBtn("La 1 empieza", hours.s1, Modifier.weight(1f)) { hours = hours.copy(s1 = it) }
        TimeBtn("La 2 empieza", hours.s2, Modifier.weight(1f)) { hours = hours.copy(s2 = it) }
        TimeBtn("Termina", hours.e, Modifier.weight(1f)) { hours = hours.copy(e = it) }
    }
    val proof = remember(ctl.state) { ctl.book.nightProof() }
    Mute(if (proof != null) "Comprobadas con tus horarios y tu nómina de ${proof.name}." else "Estas horas son un supuesto si no las has cambiado: la nómina no las dice.")
    error?.let { Note(it) }
    Big("Guardar") {
        var p = hours
        FIELDS.forEachIndexed { i, f ->
            // si no se ha tocado, se conserva el valor exacto que se leyó
            val v = if (texts[i] == show(f.get(start))) f.get(start) else number(texts[i])
            if (v == null) { error = "Revisa «${f.label}»: escribe solo el número."; return@Big }
            p = f.set(p, v)
        }
        if (p.base <= 0) error = "Falta el salario base." else if (p.ded >= 100) error = "Los descuentos no pueden llegar al 100 %." else ctl.savePay(ym, p, slip)
    }
    if (slip != null) Mute("Solo se guardan importes y horas. Ni DNI, ni Seguridad Social, ni cuenta bancaria.")
}
