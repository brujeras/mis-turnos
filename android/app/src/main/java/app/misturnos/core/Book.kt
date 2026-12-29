package app.misturnos.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Una versión del horario de un día. [issued] solo la tienen las que vienen de un PDF. */
data class Version(val day: Day, val at: Long, val pdf: Boolean, val issued: LocalDate? = null)
data class Next(val date: LocalDate, val shift: Shift, val from: LocalDateTime, val to: LocalDateTime)

/** Consultas sobre los turnos de la persona elegida. */
class Book(val s: State) {
    private val p = s.mine
    private val cache = HashMap<LocalDate, List<Version>>()

    /** Todas las versiones de un día, de la más antigua a la más nueva. */
    fun versions(d: LocalDate): List<Version> = cache.getOrPut(d) {
        val out = mutableListOf<Version>()
        for (w in s.weeks[monday(d)].orEmpty()) {
            val c = w.people[s.me]?.get(d) ?: continue
            if (c.type != Type.EMPTY && !c.same(out.lastOrNull()?.day)) out += Version(c, w.at, true, w.issued)
        }
        p.edits[d]?.forEach { out += Version(it.day, it.at, false) }
        out.sortedBy { it.at }
    }
    /** Vale la versión elegida o, si no hay, la última. */
    fun current(d: LocalDate) = versions(d).let { v -> v.find { it.at == p.picks[d] } ?: v.lastOrNull() }
    operator fun get(d: LocalDate) = current(d)?.day
    fun lastPdf(d: LocalDate) = versions(d).lastOrNull { it.pdf }?.day
    fun real(d: LocalDate) = p.real[d]
    fun worked(d: LocalDate) = real(d)?.let { it / 60.0 } ?: this[d]?.hours ?: 0.0
    fun known(d: LocalDate) = this[d] != null || real(d) != null

    fun upcoming(now: LocalDateTime): Next? {
        for (i in -1L..60L) {
            val d = now.toLocalDate().plusDays(i)
            for (t in this[d]?.takeIf { it.type == Type.WORK }?.shifts.orEmpty()) {
                val z = d.atStartOfDay(); val to = z.plusMinutes(t.until.toLong())
                if (to > now) return Next(d, t, z.plusMinutes(t.start.toLong()), to)
            }
        }
        return null
    }
    /** Lo que queda de hoy: el tramo en marcha, aunque empezara ayer, o el siguiente de hoy. */
    fun todays(now: LocalDateTime) = upcoming(now)?.takeIf { it.from <= now || it.date == now.toLocalDate() }
    fun finished(d: LocalDate, now: LocalDateTime) =
        this[d]?.takeIf { it.type == Type.WORK }?.let { d.atStartOfDay().plusMinutes(it.shifts.last().until.toLong()) <= now } ?: (d < now.toLocalDate())

    /** Último turno acabado, de hoy o de ayer, del que faltan por apuntar las horas. */
    fun toConfirm(now: LocalDateTime) = listOf(0L, 1L).map { now.toLocalDate().minusDays(it) }
        .find { this[it]?.type == Type.WORK && real(it) == null && finished(it, now) }

    /** Los turnos que más se repiten, para ponerlos de un toque. */
    fun usual(): List<List<Shift>> = (s.weeks.values.flatMap { it[0].days } + p.edits.keys).toSet()
        .mapNotNull { d -> this[d]?.takeIf { it.type == Type.WORK }?.shifts }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(4).map { it.key }

    // ---------- compañeros ----------
    /** El horario de todos ese día, según el último PDF que lo trae. */
    fun roster(d: LocalDate) = s.weeks[monday(d)].orEmpty()
        .lastOrNull { w -> w.people.values.any { (it[d]?.type ?: Type.EMPTY) != Type.EMPTY } }?.people?.mapNotNull { (n, days) -> days[d]?.let { n to it } }
    /** Con quién se coincide en [mine] y cuándo; primero, con quien más. Null si ningún PDF trae ese día. */
    fun mates(d: LocalDate, mine: List<Shift> = this[d]?.takeIf { it.type == Type.WORK }?.shifts.orEmpty()): List<Mate>? {
        if (roster(d) == null) return null
        val out = HashMap<String, MutableList<Pair<Int, Int>>>()
        // los días de al lado cuentan por los cierres que pasan de medianoche
        for (k in -1..1) for ((n, day) in roster(d.plusDays(k.toLong())).orEmpty()) if (n != s.me && day.type == Type.WORK) for (o in day.shifts) for (m in mine) {
            val a = max(o.start + k * DAY, m.start); val b = min(o.until + k * DAY, m.until)
            if (b > a) out.getOrPut(n) { mutableListOf() } += a to b
        }
        return out.map { (n, v) -> Mate(n, v.sortedBy { it.first }) }.sortedWith(compareBy({ -it.minutes }, { it.name }))
    }

    // ---------- sueldo ----------
    private fun <T> byMonth(m: Map<YearMonth, T>, ym: YearMonth) = m.keys.filter { it <= ym }.maxOrNull().let { m[it ?: m.keys.minOrNull()] }
    fun pay(ym: YearMonth) = byMonth(p.pay, ym)
    fun rate(ym: YearMonth) = byMonth(p.rate, ym)?.takeIf { it > 0 }
    fun slip(ym: YearMonth) = p.slips[ym]

    /** Horas de cada tramo de nocturnidad. Si se hicieron más o menos que en el horario, en un cierre se mueve la entrada; si no, la salida. */
    fun night(d: LocalDate, c: Pay, h: Double = worked(d)): Pair<Double, Double> {
        val g = this[d]?.takeIf { it.type == Type.WORK } ?: return 0.0 to 0.0
        val sh = g.shifts.map { it.start to it.until }.toMutableList()
        val diff = ((h - g.hours) * 60).roundToInt()
        val (x, y) = sh.last()
        sh[sh.lastIndex] = if (y > DAY) min(y, x - diff) to y else x to max(x, y + diff)
        val a = c.s1
        val b = if (c.s2 <= a) c.s2 + DAY else c.s2
        var e = c.e; while (e <= b) e += DAY
        var n1 = 0; var n2 = 0
        for ((f, t) in sh) for (o in listOf(0, -DAY)) {
            n1 += max(0, min(t, b + o) - max(f, a + o)); n2 += max(0, min(t, e + o) - max(f, b + o))
        }
        return n1 / 60.0 to n2 / 60.0
    }

    /** Las fechas del registro de horas de una nómina subida. */
    fun slipSpan(ym: YearMonth) = slip(ym)?.days?.keys?.takeIf { it.isNotEmpty() }?.let { Span(it.min(), it.max()) }
    fun natural(ym: YearMonth) = Span(ym.atDay(1), ym.atEndOfMonth())
    /** Qué días cuentan: los elegidos a mano, los que traiga la nómina o el mes natural. */
    fun span(ym: YearMonth) = p.spans[ym] ?: slipSpan(ym) ?: natural(ym)
    /** Lo que seguiría a la última nómina con fechas conocidas: hasta el último domingo que no pase del día 25, como en las que se han visto. */
    fun suggested(ym: YearMonth): Span? {
        fun cut(m: YearMonth) = m.atDay(25).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        val last = (p.spans.keys + p.slips.keys).filter { it < ym && (p.spans[it] ?: slipSpan(it)) != null }.maxOrNull() ?: return null
        val end = if (last == ym.minusMonths(1)) span(last).to else cut(ym.minusMonths(1))
        return Span(end.plusDays(1), cut(ym)).takeIf { it.from < it.to }
    }

    /** Nómina de un mes con sus fechas. [asPaid]: con los días y las horas del registro de la nómina subida. */
    fun estimate(ym: YearMonth, asPaid: Boolean = false, on: Span? = null): Estimate? {
        val c = pay(ym) ?: return null
        val s = on ?: (if (asPaid) slipSpan(ym) else null) ?: span(ym)
        return count(c, s.from, s.to, if (asPaid) slip(ym)?.days.orEmpty() else emptyMap())
    }
    /** Horas de un mes natural, para el resumen del año. Vale aunque no se sepa el sueldo. */
    fun month(ym: YearMonth) = count(pay(ym) ?: Pay(), ym.atDay(1), ym.atEndOfMonth(), emptyMap())

    /** Las complementarias se cuentan con el periodo entero: una semana floja resta de una fuerte. */
    private fun count(c: Pay, from: LocalDate, to: LocalDate, paid: Map<LocalDate, Double>): Estimate {
        val r = Estimate(c, from, to)
        var d = from
        while (d <= to) {
            val h = paid[d] ?: worked(d)
            val (n1, n2) = night(d, c, h)
            r.days += DayPay(d, h, n1, n2)
            if (!known(d)) r.missing++
            d = d.plusDays(1)
        }
        val last = r.days.lastOrNull { known(it.date) || it.date in paid }?.date
        for ((m, w) in r.days.groupBy { monday(it.date) }) {
            val away = w.count { this[it.date]?.type in listOf(Type.VAC, Type.SICK) }
            val sum = w.sumOf { it.hours }
            // lo que se trabaja esa semana fuera de las fechas elegidas
            val rest = (0L..6L).map(m::plusDays).filter { it < from || it > to }.sumOf { paid[it] ?: worked(it) }
            // Una semana cortada pide el contrato según las horas que caen dentro, no según los días:
            // si solo se trabaja de viernes a domingo, empezar el lunes o el viernes tiene que dar lo mismo.
            r.due[m] = c.week * when {
                sum + rest > 0 -> sum / (sum + rest) * (7 - away) / 7
                // semana sin trabajar: vacaciones, baja o que no sale en los horarios. No obliga a recuperar horas.
                paid.isNotEmpty() || away > 0 -> 0.0
                last != null && w.last().date < last && w.none { known(it.date) } -> 0.0
                else -> w.size / 7.0
            }
        }
        return r
    }
    /** ¿Alguna nómina, junto con sus horarios, confirma las horas de nocturnidad? */
    fun nightProof() = p.slips.keys.sortedDescending().find { ym ->
        val e = estimate(ym, true) ?: return@find false
        val s = p.slips.getValue(ym)
        e.missing == 0 && e.n1 + e.n2 > 0 && abs(e.n1 - s.n1) < .01 && abs(e.n2 - s.n2) < .01
    }
}
/** Un compañero y los tramos, en minutos del día, en los que se coincide con él. */
class Mate(val name: String, val spans: List<Pair<Int, Int>>) {
    val minutes get() = spans.sumOf { it.second - it.first }
    fun text(mine: List<Shift>): String {
        fun at(m: Int) = (if (m / 60 % 24 == 1) "la " else "las ") + clock(m)
        val (a, b) = spans[0]
        return if (minutes == mine.sumOf { it.until - it.start }) "Todo el turno"
            else if (spans.size == 1 && a == mine[0].start) "Hasta ${at(b)}"
            else if (spans.size == 1 && b == mine.last().until) "Desde ${at(a)}"
            else if (spans.size == 1) "De ${clock(a)} a ${clock(b)}"
            else spans.joinToString(" y ") { "${clock(it.first)}\u00A0–\u00A0${clock(it.second)}" }
    }
}
/** Nombres de pila; si dos se llaman igual, con lo justo para distinguirlos. */
fun short(names: List<String>): List<String> = names.map { n ->
    val w = n.split(' '); (1..w.size).map { w.take(it).joinToString(" ") }.find { p -> names.none { it != n && (it == p || it.startsWith("$p ")) } } ?: n
}
class DayPay(val date: LocalDate, val hours: Double, val n1: Double, val n2: Double)
class Estimate(val c: Pay, val from: LocalDate, val to: LocalDate) {
    val days = mutableListOf<DayPay>()
    var missing = 0
    val hours get() = days.sumOf { it.hours }
    /** Horas de contrato de cada semana, por su lunes. */
    val due = mutableMapOf<LocalDate, Double>()
    val contract get() = due.values.sum()
    val comp get() = max(0.0, hours - contract)
    val n1 get() = days.sumOf { it.n1 }
    val n2 get() = days.sumOf { it.n2 }
    val fixed get() = c.base + c.extra
    val gross get() = fixed + comp * c.comp + n1 * c.n1 + n2 * c.n2
    val net get() = gross * (1 - c.ded / 100)
}

// ---------- cambios: cada uno devuelve un estado nuevo, así deshacer es volver al anterior ----------
fun State.setDay(d: LocalDate, v: Day, now: Long): State {
    val vs = Book(this).versions(d)
    if (Book(this)[d]?.same(v) == true) return this
    vs.find { it.day.same(v) }?.let { o -> return pick(d, o.at) }
    val at = max(now, (vs.lastOrNull()?.at ?: 0) + 1)
    return mine { it.copy(edits = it.edits + (d to it.edits[d].orEmpty() + Edit(v, at)), picks = it.picks - d) }
}
fun State.pick(d: LocalDate, at: Long) = mine { it.copy(picks = it.picks + (d to at)) }
fun State.dropEdit(d: LocalDate, at: Long) = mine { p ->
    val left = p.edits[d].orEmpty().filter { it.at != at }
    p.copy(edits = if (left.isEmpty()) p.edits - d else p.edits + (d to left), picks = if (p.picks[d] == at) p.picks - d else p.picks)
}
fun State.setReal(d: LocalDate, min: Int?) = mine { it.copy(real = if (min == null) it.real - d else it.real + (d to min.coerceIn(0, DAY))) }

/** Cambia de persona. Si el nombre estaba puesto a mano y ahora sale de un PDF, conserva lo apuntado. */
fun State.become(name: String, fromPdf: Boolean): State {
    val h = hand
    if (!fromPdf || h == null || me != h || name == h) return copy(me = name)
    val a = persons[name] ?: Person(); val b = persons[h] ?: Person()
    val both = Person(a.edits + b.edits, a.picks + b.picks, a.real + b.real, a.rate + b.rate, a.pay + b.pay, a.slips + b.slips, a.spans + b.spans)
    return copy(me = name, hand = null, persons = persons - h + (name to both))
}

/** Los PDF leídos, a la espera de que se revisen. */
class Import(weeks: List<Week>) {
    private val all = weeks.sortedBy { it.issued ?: LocalDate.MIN }
    /** La versión más nueva de cada semana; las demás solo van al historial. */
    val weeks = all.associateBy { it.monday }.toSortedMap()
    val people = all.flatMap { it.people.keys }.distinct().sorted()

    fun isOld(s: State, w: Week) = s.weeks[w.monday]?.lastOrNull()?.issued?.let { (w.issued ?: LocalDate.MIN) < it } ?: false
    /** Solo pregunta si el PDF trae algo nuevo ese día y lo que vale ahora lo pusiste tú. */
    fun clashes(s: State, d: LocalDate, c: Day): Boolean {
        val b = Book(s); val e = b.current(d) ?: return false
        return c.type != Type.EMPTY && !e.day.same(c) && !c.same(b.lastPdf(d)) && (!e.pdf || s.mine.picks[d] == e.at)
    }
    fun accept(start: State, usePdf: Set<LocalDate>, now: Long): State {
        var s = start
        all.forEachIndexed { k, w ->
            val had = s.weeks[w.monday].orEmpty()
            val old = isOld(s, w)
            if (!old && weeks[w.monday] === w) for (d in w.days) {
                val c = w.people[s.me]?.get(d) ?: continue
                val b = Book(s)
                if (clashes(s, d, c) && d !in usePdf) s = s.pick(d, b.current(d)!!.at)
                else if (c.type != Type.EMPTY && !c.same(b.lastPdf(d))) s = s.mine { it.copy(picks = it.picks - d) }
            }
            if (had.any { it.issued == w.issued && it.people == w.people }) return@forEachIndexed
            val i = if (old) had.indexOfFirst { (it.issued ?: LocalDate.MIN) > (w.issued ?: LocalDate.MIN) } else had.size
            var at = if (old) had[i].at - 1 else max(now - (all.size - 1 - k), (had.lastOrNull()?.at ?: 0) + 1)
            while (had.any { it.at == at }) at--
            s = s.copy(weeks = s.weeks + (w.monday to had.take(i) + w.copy(at = at) + had.drop(i)))
        }
        return s
    }
}
