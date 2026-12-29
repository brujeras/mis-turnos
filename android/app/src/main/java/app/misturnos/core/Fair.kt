package app.misturnos.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

/** Lo que se compara. En todos, cuanto más alto, peor. */
enum class Metric(val label: String, val about: String, val short: String) {
    WEEKENDS("Findes trabajados", "días de fin de semana trabajados", "findes"),
    CLOSES("Turnos de cierre", "turnos acaban a medianoche o después", "cierres"),
    SPLITS("Turnos partidos", "turnos son partidos", "partidos"),
    LOOSE("Libres sueltos", "días libres van sueltos, entre dos días de trabajo", "días libres sueltos"),
}
/** Una comparación. No lleva nombres: es lo único de los compañeros que puede salir del móvil, y [others] ni eso. */
@Serializable
data class FairRow(val metric: Metric, val part: Int, val of: Int, val normal: Double, val place: Int, val people: Int, @Transient val others: List<Double> = emptyList()) {
    val me get() = part.toDouble() / of
    /** Lo que serían con el porcentaje normal del grupo. */
    val usual get() = (normal * of).roundToInt()
    val worse get() = me > normal + .02
}
@Serializable
data class Fairness(val weeks: Int, val similar: Boolean, val rows: List<FairRow>) {
    /** Lo más llamativo: donde más se aleja de lo normal, si además está entre los que peor lo tienen. */
    val headline get() = rows.filter { it.me - it.normal >= .05 && it.place - 1 < .4 * (it.people - 1) }.maxByOrNull { it.me - it.normal }
}
/** Las cuentas de una persona. Cada dato es «tantos de tantos»: así se puede comparar a quien trabaja más días con quien trabaja menos. */
class Folk(val name: String, days: Map<LocalDate, Day>) {
    val weeks = days.keys.map(::monday).toSet().size
    private val away = setOf(Type.VAC, Type.SICK)
    private val work = days.filterValues { it.type == Type.WORK }
    /** Horas a la semana, sin contar los días de vacaciones o de baja. */
    val hours = days.values.count { it.type !in away }.let { n -> if (n == 0) 0.0 else work.values.sumOf { it.hours } / n * 7 }
    private val weekend = days.filter { (d, v) -> d.dayOfWeek >= DayOfWeek.SATURDAY && v.type !in away }
    private val sats = weekend.keys.filter { it.dayOfWeek == DayOfWeek.SATURDAY && it.plusDays(1) in weekend }
    /** Fines de semana enteros sin trabajar, y cuántos ha habido. */
    val freeWeekends = sats.count { it !in work && it.plusDays(1) !in work } to sats.size
    private val off = days.filterValues { it.type in setOf(Type.OFF, Type.FEST, Type.NONE) }.keys
    val counts = mapOf(
        Metric.WEEKENDS to (weekend.keys.count { it in work } to weekend.size),
        Metric.CLOSES to (work.values.count { it.shifts.last().until >= DAY } to work.size),
        Metric.SPLITS to (work.values.count { it.shifts.size > 1 } to work.size),
        Metric.LOOSE to (off.count { it.minusDays(1) in work && it.plusDays(1) in work } to off.size),
    )
    fun value(m: Metric) = counts.getValue(m).let { (a, b) -> if (b == 0) null else a.toDouble() / b }
}

/** Cómo se reparten los turnos según el último PDF de cada día, también para la persona elegida: lo que cambió después a mano no lo repartió nadie.
 *  @param last solo las últimas semanas; null, todas. @param all con todo el equipo y no solo con quien hace una jornada parecida. */
class Fair(s: State, last: Int? = null, all: Boolean = false) {
    private val mondays = s.weeks.keys.sorted().let { if (last == null) it else it.takeLast(last) }
    private val folks: Map<String, Folk>
    init {
        val b = Book(s); val by = HashMap<String, MutableMap<LocalDate, Day>>()
        for (m in mondays) for (i in 0L..6L) for ((n, d) in b.roster(m.plusDays(i)).orEmpty()) if (d.type != Type.EMPTY) by.getOrPut(n) { mutableMapOf() }[m.plusDays(i)] = d
        folks = by.mapValues { (n, d) -> Folk(n, d) }
    }
    val me = folks[s.me]?.takeIf { it.hours > 0 }
    /** Quien ha estado pocas semanas no cuenta: con tan poco, cualquier porcentaje engaña. */
    val everyone = if (me == null) emptyList() else folks.values.filter { it !== me && it.hours > 0 && it.weeks >= me.weeks * .6 }.sortedBy { it.name }
    private val alike = if (me == null) emptyList() else everyone.filter { it.hours in me.hours * .7..me.hours * 1.4 }
    val similar = !all && alike.size >= 2
    val group = if (similar) alike else everyone

    /** Null si no hay con quién comparar. */
    val result: Fairness? = if (me == null || group.size < 2) null else Fairness(mondays.size, similar, Metric.entries.mapNotNull { m ->
        val v = me.value(m) ?: return@mapNotNull null
        val o = group.mapNotNull { it.value(m) }.sorted(); if (o.isEmpty()) return@mapNotNull null
        val (part, of) = me.counts.getValue(m)
        FairRow(m, part, of, (o[(o.size - 1) / 2] + o[o.size / 2]) / 2, 1 + o.count { it > v + 1e-9 }, o.size + 1, o)
    })
    fun find(name: String) = folks[name]
}
