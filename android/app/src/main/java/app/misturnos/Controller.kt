package app.misturnos

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.misturnos.core.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

enum class Tab(val label: String) { TODAY("Hoy"), MONTH("Mes"), FAIR("Reparto"), PAY("Nómina") }
enum class Screen { TABS, WHO, REVIEW }
sealed interface Sheet {
    data class DayInfo(val d: LocalDate) : Sheet
    data class Edit(val d: LocalDate) : Sheet
    data class PayForm(val ym: YearMonth, val slip: PaySlip? = null) : Sheet
    data class Dates(val ym: YearMonth) : Sheet
    data object Plus : Sheet
    data object Settings : Sheet
    data object Name : Sheet
    data object Pair : Sheet
    data object Join : Sheet
    data object FairFilter : Sheet
    data class FairList(val m: Metric) : Sheet
    data class Versus(val name: String?) : Sheet
    data class Device(val space: String, val id: String) : Sheet
}
class Notice(val text: String, val undo: State? = null)

/** Todo lo que pasa en la app. Las pantallas solo lo leen y llaman a sus funciones. */
class Controller(first: State, private val save: (State) -> Unit, val sync: Sync? = null, private val clock: () -> LocalDateTime = LocalDateTime::now) {
    /** Lo guardado en este móvil. */
    var own by mutableStateOf(first); private set
    private var remote by mutableStateOf<Shared?>(null)
    /** Este móvil solo mira los turnos de otro. */
    val viewer get() = sync?.viewer == true
    val state get() = if (viewer) (remote?.state ?: State()).let { s -> if (look.isEmpty()) s else s.mine { it.copy(spans = it.spans + look) } } else own
    /** En el móvil que solo mira, fechas de nómina puestas para curiosear: no salen de él ni cambian las del dueño. */
    var look by mutableStateOf(emptyMap<YearMonth, Span>()); private set
    /** Las fechas que ha puesto el dueño. */
    fun ownerSpan(ym: YearMonth) = Book(remote?.state ?: State()).span(ym)
    /** Qué se puede ver: todo en el móvil propio; en el que solo mira, lo que permita el dueño. */
    val can get() = if (viewer) remote?.can ?: Perms() else Perms(true, true, true, true)
    val money get() = can.pay
    /** Sin permiso para el mes, su pestaña enseña directamente el año. */
    val tabs get() = Tab.entries.filter { when (it) { Tab.TODAY -> true; Tab.MONTH -> can.month || can.year; Tab.FAIR -> can.fair; Tab.PAY -> can.pay } }
    val yearly get() = can.year && (year != null || tab == Tab.MONTH && !can.month)
    /** Con cuántas semanas y con quién se compara en Reparto. */
    var fairWeeks by mutableStateOf<Int?>(null)
    var fairAll by mutableStateOf(false)
    val fair by derivedStateOf { Fair(state, fairWeeks, fairAll) }
    val fairness get() = if (viewer) remote?.fair?.takeIf { it.rows.isNotEmpty() } else fair.result
    val book by derivedStateOf { Book(state) }
    var now by mutableStateOf(clock()); private set
    val today: LocalDate get() = now.toLocalDate()
    var tab by mutableStateOf(Tab.TODAY)
    var ref by mutableStateOf(clock().toLocalDate())
    /** Año que se está mirando en el resumen; null si no está abierto. */
    var year by mutableStateOf<Int?>(null)
    var screen by mutableStateOf(Screen.TABS); private set
    var sheet by mutableStateOf<Sheet?>(null)
    var notice by mutableStateOf<Notice?>(null)
    var reading by mutableStateOf(false)
    var import by mutableStateOf<Import?>(null); private set
    var usePdf by mutableStateOf(emptySet<LocalDate>())
    /** Quién es, mientras se revisa un PDF sin guardar. */
    var draft by mutableStateOf(first); private set
    private val slips = ArrayDeque<PaySlip>()

    fun show(s: Shared?) { remote = s; if (s == null) look = emptyMap(); if (tab !in tabs) tab = Tab.TODAY; if (!can.year) year = null }
    private fun ms() = System.currentTimeMillis()
    fun tick() { now = clock() }
    fun update(msg: String? = null, f: (State) -> State) {
        if (viewer) return
        val old = own; own = f(old)
        if (own != old) persist()
        if (msg != null) notice = Notice(msg, old.takeIf { it != own })
    }
    private fun persist() { save(own); sync?.changed(own) }
    fun undo(n: Notice) { n.undo?.let { own = it; persist() }; notice = null }

    // ---------- moverse ----------
    fun open(t: Tab) { if (tab == t && year == null) ref = today; year = null; tab = t }
    fun showMonth(ym: YearMonth) { ref = if (ym == YearMonth.from(today)) today else ym.atDay(1) }
    fun pickMonth(ym: YearMonth) { showMonth(ym); year = null; if (tab == Tab.MONTH && !can.month) tab = Tab.PAY }
    fun openPay(ym: YearMonth) { pickMonth(ym); tab = Tab.PAY }
    fun openDay(d: LocalDate) { sheet = if (!viewer && book[d] == null && book.real(d) == null && d > today) Sheet.Edit(d) else Sheet.DayInfo(d) }
    /** Primer día sin horario: de lo que se está mirando, o desde hoy. */
    fun firstEmpty(): LocalDate {
        val s = if (tab == Tab.MONTH && YearMonth.from(ref) != YearMonth.from(today)) ref.withDayOfMonth(1) else today
        return (0L..60L).map(s::plusDays).find { book[it] == null } ?: s
    }

    // ---------- PDF ----------
    fun received(docs: List<Doc>, errors: List<String>) {
        year = null
        if (viewer) { notice = Notice("Este móvil solo mira los turnos. Añádelos desde el otro."); return }
        slips += docs.filterIsInstance<PaySlip>()
        val weeks = docs.filterIsInstance<Schedule>().map { it.week }
        if (weeks.isNotEmpty()) {
            sheet = null; usePdf = emptySet(); draft = state
            import = Import(weeks).also { i -> screen = if (state.me in i.people) Screen.REVIEW else Screen.WHO }
        } else nextSlip()
        errors.firstOrNull()?.let { notice = Notice(it) }
    }
    private fun nextSlip() {
        val s = slips.removeFirstOrNull() ?: return
        if (!state.ready) { slips.clear(); notice = Notice("Primero añade tu horario o pon tu nombre, y después la nómina."); return }
        sheet = Sheet.PayForm(s.month, s)
    }
    fun example() {
        val w = { t: String -> Day(Type.WORK, t.split("+").map { Shift(minutes(it.take(5)), minutes(it.takeLast(5))) }) }
        val a = w("09:00-15:00"); val b = w("14:00-18:00+20:00-23:00"); val c = w("20:00-01:30"); val e = w("16:00-22:00"); val o = Day(Type.OFF)
        val people = mapOf("LUCIA EJEMPLO" to listOf(a, a, o, o, b, c, c), "MARCOS EJEMPLO" to listOf(o, o, e, c, c, a, Day(Type.NONE)), "SARA EJEMPLO" to listOf(c, b, a, a, o, o, e))
        received(listOf(-1L, 0L, 1L).mapIndexed { j, k ->
            val m = monday(today).plusWeeks(k); val days = (0L..6L).map(m::plusDays)
            Schedule(Week(days, m.minusDays(5), people.mapValues { (_, v) -> days.withIndex().associate { (i, d) -> d to v[(i + j * 2) % 7] } }))
        }, emptyList())
    }
    fun choosePerson() { sheet = null; draft = state; screen = Screen.WHO }
    fun iAm(name: String) {
        if (import != null) { draft = state.become(name, true); usePdf = emptySet(); screen = Screen.REVIEW }
        else { update("Ahora ves los turnos de ${nice(name)}") { it.become(name, false) }; screen = Screen.TABS }
    }
    fun accept() {
        val i = import ?: return
        val s = draft
        update("Turnos guardados") { i.accept(s, usePdf, ms()) }
        val current = monday(today) in i.weeks.keys
        ref = if (current) today else i.weeks.lastKey(); tab = if (current) Tab.TODAY else Tab.MONTH
        import = null; screen = Screen.TABS; nextSlip()
    }
    fun cancel() { import = null; slips.clear(); screen = Screen.TABS }

    // ---------- a mano ----------
    fun start(name: String) {
        val n = name.trim().uppercase()
        update { it.copy(me = n, hand = n) }; tab = Tab.MONTH; ref = today; sheet = Sheet.Edit(today)
    }
    fun saveDay(d: LocalDate, v: Day, next: Boolean) {
        update("Día guardado".takeIf { !next }) { it.setDay(d, v, ms()) }
        if (next) { ref = d.plusDays(1); sheet = Sheet.Edit(d.plusDays(1)) } else sheet = null
    }
    fun savePay(ym: YearMonth, p: Pay, slip: PaySlip?) {
        update(if (slip != null) "Nómina guardada" else "Datos guardados") { s -> s.mine { it.copy(pay = it.pay + (ym to p), slips = if (slip != null) it.slips + (ym to slip.slip) else it.slips,
            // la nómina dice qué días cuenta: mandan sobre los que se hubieran puesto antes
            spans = if (slip?.slip?.days?.isNotEmpty() == true) it.spans - ym else it.spans) } }
        sheet = null; year = null; openPay(ym)
        nextSlip()
    }
    fun saveSpan(ym: YearMonth, x: Span) {
        if (viewer) { look = if (x == ownerSpan(ym)) look - ym else look + (ym to x); sheet = null; return }
        update("Fechas guardadas") { s -> s.mine { it.copy(spans = if (x == (book.slipSpan(ym) ?: book.natural(ym))) it.spans - ym else it.spans + (ym to x)) } }
        sheet = null
    }
    init { sync?.attach(this) }
    fun wipe() { update { State() }; sheet = null; notice = null; tab = Tab.TODAY; ref = today; screen = Screen.TABS }
}

private val WORD = Regex("(^|\\s)\\p{L}")
fun nice(n: String) = n.lowercase().replace(WORD) { it.value.uppercase() }
