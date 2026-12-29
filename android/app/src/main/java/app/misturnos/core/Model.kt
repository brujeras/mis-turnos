package app.misturnos.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

object DateIso : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("date", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
object MonthIso : KSerializer<YearMonth> {
    override val descriptor = PrimitiveSerialDescriptor("month", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: YearMonth) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): YearMonth = YearMonth.parse(decoder.decodeString())
}
typealias Date = @Serializable(DateIso::class) LocalDate
typealias Month = @Serializable(MonthIso::class) YearMonth

const val DAY = 1440

enum class Kind { MORNING, EVENING, CLOSE }
enum class Type(val label: String) {
    WORK("Trabajo"), OFF("Libre"), VAC("Vacaciones"), FEST("Festivo"), SICK("Baja"), NONE("No asignado"), EMPTY("Sin datos")
}

/** Un tramo de trabajo en minutos desde las 00:00. Si acaba después de medianoche, [end] es menor o igual que [start]. */
@Serializable
data class Shift(val start: Int, val end: Int) {
    val until get() = if (end <= start) end + DAY else end
    val kind get() = if (until >= DAY) Kind.CLOSE else if (start < 720) Kind.MORNING else Kind.EVENING
    override fun toString() = "${clock(start)}\u00A0–\u00A0${clock(end)}" // sin partir el tramo en dos líneas
}
fun clock(m: Int) = "%02d:%02d".format(m / 60 % 24, m % 60)
fun minutes(t: String) = t.substring(0, 2).toInt() * 60 + t.substring(3).toInt()

@Serializable
data class Day(val type: Type, val shifts: List<Shift> = emptyList(), val note: String = "") {
    val hours get() = if (type == Type.WORK) shifts.sumOf { it.until - it.start } / 60.0 else 0.0
    val text get() = if (type == Type.WORK) shifts.joinToString(" y ") else type.label
    /** Mismo horario, aunque cambie la nota. */
    fun same(o: Day?) = o != null && type == o.type && (type != Type.WORK || shifts == o.shifts)
}

/** La semana completa tal como venía en un PDF. */
@Serializable
data class Week(val days: List<Date>, val issued: Date? = null, val people: Map<String, Map<Date, Day>>, val at: Long = 0) {
    val monday get() = monday(days.first())
}
@Serializable data class Edit(val day: Day, val at: Long)
@Serializable
data class Pay(
    val base: Double = 0.0, val extra: Double = 0.0, val week: Double = 0.0, val ded: Double = 0.0,
    val comp: Double = 0.0, val n1: Double = 0.0, val n2: Double = 0.0,
    val s1: Int = 22 * 60, val s2: Int = 0, val e: Int = 6 * 60,
)
/** Lo que se guarda de una nómina: importes y horas, nunca datos personales. */
@Serializable
data class Slip(val net: Double, val gross: Double, val comp: Double, val n1: Double, val n2: Double, val days: Map<Date, Double>)

/** Fechas, incluidas las dos, cuyas horas entran en una nómina. */
@Serializable data class Span(val from: Date, val to: Date)

@Serializable
data class Person(
    val edits: Map<Date, List<Edit>> = emptyMap(),
    val picks: Map<Date, Long> = emptyMap(),
    val real: Map<Date, Int> = emptyMap(),
    val rate: Map<Month, Double> = emptyMap(),
    val pay: Map<Month, Pay> = emptyMap(),
    val slips: Map<Month, Slip> = emptyMap(),
    /** Fechas elegidas a mano para cada nómina. */
    val spans: Map<Month, Span> = emptyMap(),
)
@Serializable
data class State(
    val me: String? = null,
    /** Nombre puesto a mano, antes de tener un PDF. */
    val hand: String? = null,
    val weeks: Map<Date, List<Week>> = emptyMap(),
    val persons: Map<String, Person> = emptyMap(),
) {
    val mine get() = persons[me] ?: Person()
    fun mine(f: (Person) -> Person): State = me?.let { copy(persons = persons + (it to f(mine))) } ?: this
    val ready get() = me != null && (hand != null || weeks.isNotEmpty())
}

fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
