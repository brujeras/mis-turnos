package app.misturnos.core

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Un trozo de texto del PDF con su posición (origen arriba a la izquierda). */
data class Item(val s: String, val x: Float, val y: Float, val w: Float) { val c get() = x + w / 2 }

class PdfError(message: String) : Exception(message)
sealed interface Doc
data class Schedule(val week: Week) : Doc
class PaySlip(val month: YearMonth, val slip: Slip, val pay: Pay, val unknown: Double, private val text: String) : Doc {
    fun mentions(name: String) = plain(name).split(Regex("\\s+")).all { it in plain(text) }
}

fun plain(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "").lowercase()

fun parseDoc(pages: List<List<Item>>, file: String): Doc {
    if (pages.any { p -> p.any { SLIP.containsMatchIn(it.s) } })
        return parseSlip(pages) ?: throw PdfError("Esta nómina no tiene una tabla que sepa leer. Puedes poner los datos a mano en Ajustes.")
    return parseSchedule(pages)?.let(::Schedule) ?: throw PdfError("No encuentro una tabla de turnos en «$file».")
}

private val SLIP = Regex("L[IÍ]QUIDO A PERCIBIR", RegexOption.IGNORE_CASE)
private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
private val DATE = Regex("(\\d{1,2})\\s+([a-zé]{3})[a-z]*\\.?\\s+(\\d{4})", RegexOption.IGNORE_CASE)
private val WEEKDAY = Regex("^(lun|mar|mi|jue|vie|s.b|dom)", RegexOption.IGNORE_CASE)
private val LETTERS = Regex("\\p{L}{2}")
private val LOWER = Regex("[a-zñáéíóú]")
private val RANGE = Regex("(\\d{2}:\\d{2})\\s*-\\s*(\\d{2}:\\d{2})")
private val KNOWN = Regex("d[ií]as (libres )?festivos|vacaciones|no asignado|enfermedad, accidente\\.?|borrador|\\blibre\\b", RegexOption.IGNORE_CASE)
private fun String.has(re: String) = Regex(re, RegexOption.IGNORE_CASE).containsMatchIn(this)

/** Lee el cuadrante por la posición de cada texto, no por su orden. */
fun parseSchedule(pages: List<List<Item>>): Week? {
    class Head(val d: LocalDate, val c: Float, val y: Float)
    class Row(var name: String, val y0: Float, var y1: Float, n: Int) { val cells = List(n) { mutableListOf<Item>() } }

    val people = linkedMapOf<String, Map<LocalDate, Day>>()
    var days = emptyList<LocalDate>()
    var issued: LocalDate? = null
    for (page in pages) {
        val its = page.filter { it.s.isNotBlank() }.map { it.copy(s = it.s.trim()) }
        val heads = mutableListOf<Head>()
        for (i in its) {
            val m = DATE.find(i.s)?.groupValues ?: continue
            val month = MONTHS.indexOf(m[2].lowercase()) + 1
            if (month == 0) continue
            val d = runCatching { LocalDate.of(m[3].toInt(), month, m[1].toInt()) }.getOrNull() ?: continue
            if (WEEKDAY.containsMatchIn(i.s)) heads += Head(d, i.c, i.y) else if (issued == null) issued = d
        }
        if (heads.size < 2) continue
        heads.sortBy { it.c }
        val cw = (heads.last().c - heads[0].c) / (heads.size - 1)
        val left = heads[0].c - cw / 2
        val hy = heads[0].y
        if (days.isEmpty()) days = heads.map { it.d }
        // los nombres comparten margen (el que más se repite en mayúsculas); los títulos de sección usan otro
        val col0 = its.filter { it.x < left - 4 && it.c < left && it.y > hy + 5 && LETTERS.containsMatchIn(it.s) }
        val caps = col0.filter { !LOWER.containsMatchIn(it.s) }
        val nx = caps.groupingBy { it.x.roundToInt() }.eachCount().maxByOrNull { it.value }?.key?.toFloat() ?: col0.minOfOrNull { it.x } ?: continue
        val names = col0.filter { i -> abs(i.x - nx) < 4 && (i in caps || caps.any { abs(it.x - i.x) < 2 }) }.sortedBy { it.y }
        val rows = mutableListOf<Row>()
        for (n in names) {
            val r = rows.lastOrNull()
            if (r != null && n.y - r.y1 < 14) { r.name += " " + n.s; r.y1 = n.y } else rows += Row(n.s, n.y, n.y, heads.size)
        }
        for (i in its) {
            val col = floor((i.c - left) / cw).toInt()
            if (i.y < hy + 30 || i.c < left || col >= heads.size) continue
            rows.minByOrNull { abs((it.y0 + it.y1) / 2 - i.y) }?.takeIf { abs((it.y0 + it.y1) / 2 - i.y) < 17 }?.cells?.get(col)?.add(i)
        }
        for (r in rows) people[r.name] = r.cells.withIndex().associate { (k, c) -> heads[k].d to cell(c) }
    }
    return if (days.isEmpty() || people.isEmpty()) null else Week(days, issued, people)
}

private fun cell(items: List<Item>): Day {
    val t = lines(items).joinToString(" ") { l -> l.joinToString(" ") { it.s } }
    var shifts = RANGE.findAll(t).map { Shift(minutes(it.groupValues[1]), minutes(it.groupValues[2])) }.toList()
    val rest = t.replace(RANGE, " ").replace(Regex("[^\\p{L}\\p{N}:.,\\- ]"), " ").replace(Regex("\\s+"), " ").trim()
    val sick = rest.has("enfermedad|accidente|\\bbaja\\b")
    if (sick) shifts = emptyList()
    val type = when {
        sick -> Type.SICK
        shifts.isNotEmpty() -> Type.WORK
        rest.has("vacaciones") -> Type.VAC
        rest.has("festivo") -> Type.FEST
        rest.has("no asignado") -> Type.NONE
        rest.has("libre") -> Type.OFF
        else -> Type.EMPTY
    }
    return Day(type, shifts, rest.replace(KNOWN, "").replace(Regex("\\s+"), " ").trim())
}

private fun lines(items: List<Item>): List<List<Item>> {
    val out = mutableListOf<MutableList<Item>>()
    for (i in items.sortedBy { it.y }) (out.lastOrNull()?.takeIf { abs(it[0].y - i.y) < 3 } ?: mutableListOf<Item>().also { out += it }).add(i)
    return out.map { l -> l.sortedBy { it.x } }
}

private val AMOUNT = Regex("\\d[\\d.]*,\\d{2}")
private fun num(t: String) = t.trim().replace(".", "").replace(",", ".").toDouble()
private fun nums(t: String) = AMOUNT.findAll(t).map { num(it.value) }.toList()

/** Lee una nómina. Solo se queda con importes y horas. */
fun parseSlip(pages: List<List<Item>>): PaySlip? {
    class Line(val pg: Int, val its: List<Item>) { val y = its[0].y; val t = its.joinToString(" ") { it.s.trim() }.replace(Regex("\\s+"), " ") }

    val lines = pages.flatMapIndexed { pg, p ->
        lines(p.filter { it.s.isNotBlank() }).map { l ->
            // la negrita viene pintada dos veces
            Line(pg, l.filterIndexed { k, i -> l.take(k).none { it.s == i.s && abs(it.x - i.x) < 2 } })
        }
    }
    fun row(re: String) = lines.find { it.t.has(re) && nums(it.t).isNotEmpty() }
    val all = lines.joinToString("\n") { it.t }
    val m = Regex("De (\\d{2})/(\\d{2})/(\\d{2}) a (\\d{2})/(\\d{2})/(\\d{2})").find(all)?.groupValues ?: return null
    val base = nums((row("^Salario Base") ?: return null).t).last()
    val ym = YearMonth.of(2000 + m[6].toInt(), m[5].toInt())
    fun unit(re: String): Pair<Double, Double> {
        val n = nums((row(re) ?: return 0.0 to 0.0).t)
        return n[0] to if (n[0] > 0) n.last() / n[0] else 0.0
    }
    val extra = lines.filter { it.t.has("^Paga Extra") }.sumOf { nums(it.t).lastOrNull() ?: 0.0 }
    val (ch, cp) = unit("^Horas complementarias")
    val (h1, n1) = unit("^Nocturnidad tramo 1")
    val (h2, n2) = unit("^Nocturnidad tramo 2")
    var ded = lines.filter { it.t.has("^Aporta") }.sumOf { l -> Regex("(\\d+,\\d+)\\s*%").find(l.t)?.let { num(it.groupValues[1]) } ?: 0.0 }
    row("^IRPF.*Dinerarios")?.let { val n = nums(it.t); if (n.size > 1 && n[0] > 0) ded += n.last() / n[0] * 100 }

    // registro diario: cada número cuelga de la fecha que tiene encima
    class Col(val d: LocalDate, val c: Float) { var n = 0.0 }
    val days = sortedMapOf<LocalDate, Double>()
    val dayRe = Regex("^\\d{2}/\\d{2}$")
    val hd = lines.filter { l -> l.its.count { dayRe.matches(it.s.trim()) } >= 7 }
    hd.forEachIndexed { k, h ->
        val cols = h.its.filter { dayRe.matches(it.s.trim()) }.map {
            val (a, b) = it.s.trim().split("/").map(String::toInt)
            Col(LocalDate.of(if (b == 12 && ym.monthValue == 1) ym.year - 1 else ym.year, b, a), it.c)
        }
        val nx = hd.getOrNull(k + 1)?.takeIf { it.pg == h.pg }
        for (l in lines) if (l.pg == h.pg && l.y > h.y + 3 && (nx == null || l.y < nx.y - 3) && !l.t.has("total"))
            for (i in l.its) if (Regex("^\\s*\\d+,\\d{2}\\s*$").matches(i.s)) cols.minBy { abs(it.c - i.c) }.n += num(i.s)
        for (c in cols) days[c.d] = c.n
    }
    // una semana entera sin horas son vacaciones o una baja: no cuenta para sacar el contrato
    val worked = days.entries.groupBy { monday(it.key) }.count { (_, v) -> v.any { it.value > 0 } }
    val week = if (worked == 0) 0.0 else ((days.values.sum() - ch) / worked * 4).roundToInt() / 4.0
    val net = row("L[IÍ]QUIDO A PERCIBIR")?.let { nums(it.t).last() } ?: 0.0
    val known = base + extra + ch * cp + h1 * n1 + h2 * n2
    val gross = lines.filter { Regex("^[\\d.]+,\\d{2} [\\d.]+,\\d{2}$").matches(it.t) }.map { nums(it.t) }
        .filter { abs(it[0] - it[1] - net) < .02 }.maxOfOrNull { it[0] } ?: 0.0
    return PaySlip(ym, Slip(net, max(gross, 0.0), ch, h1, h2, days),
        Pay(base, extra, week, (ded * 1000).roundToInt() / 1000.0, cp, n1, n2), if (gross > 0) gross - known else 0.0, all)
}
