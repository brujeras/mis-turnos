package app.misturnos

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.misturnos.core.*
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Con PDF de verdad, si TURNOS_PDFS apunta a su carpeta. No se guarda ningún dato real en el proyecto. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RealPdfTest {
    @Test fun leeYCuadra() {
        val dir = System.getProperty("pdfs").orEmpty()
        assumeTrue(dir.isNotEmpty())
        val docs = File(dir).listFiles { f -> f.extension == "pdf" }!!.sorted().map { it.name to readPdf(it.inputStream(), it.name) }
        val weeks = docs.mapNotNull { (n, d) -> (d as? Schedule)?.week?.also { w ->
            println("## $n ${w.monday} emitido ${w.issued} personas ${w.people.size}")
        } }
        val out = File(dir, "leido.txt").printWriter()
        for (w in weeks.sortedBy { it.issued }) { out.println("## ${w.monday} ${w.issued}"); for ((p, r) in w.people) out.println("$p: " + r.values.joinToString(" | ") { d ->
            (if (d.type == Type.WORK) d.shifts.joinToString("+") { clock(it.start) + "-" + clock(it.end) } else d.type.name.lowercase()) + (if (d.note.isEmpty()) "" else "[${d.note}]") }) }
        out.close()
        val slips = docs.map { it.second }.filterIsInstance<PaySlip>().sortedBy { it.month }
        var s = Import(weeks).accept(State(me = System.getProperty("yo")), emptySet(), 1000)
        for (x in slips) s = s.mine { it.copy(pay = it.pay + (x.month to x.pay), slips = it.slips + (x.month to x.slip)) }
        val b = Book(s)
        for (x in slips) {
            val m = b.estimate(x.month)!!; val p = b.estimate(x.month, true)!!
            for ((n, e) in listOf("horarios" to m, "pagadas" to p)) println("${x.month} $n ${e.from}..${e.to} h=${e.hours} contrato=${e.contract} compl=${e.comp} n=${e.n1}/${e.n2} faltan=${e.missing} neto=${e.net}")
            println("${x.month} nómina compl=${x.slip.comp} n=${x.slip.n1}/${x.slip.n2} neto=${x.slip.net} contrato=${x.pay.week}")
            // las complementarias de cada nómina salen exactas de su registro
            assertEquals(x.slip.comp, p.comp, 1e-9); assertEquals(15.0, x.pay.week, 0.0)
            // y el neto también, si están los horarios de todos los días pagados
            if (x.slip.days.none { (d, h) -> h > 0 && !b.known(d) }) assertEquals(x.slip.net, p.net, .05)
        }
        // desde el primer día trabajado y con las horas reales apuntadas tiene que salir la nómina
        for (x in slips) if (x.slip.days.none { (d, h) -> h > 0 && !b.known(d) }) {
            val t = Book(x.slip.days.entries.filter { it.value > 0 }.fold(s) { q, (d, h) -> q.setReal(d, (h * 60).toInt()) })
            val e = t.estimate(x.month, on = Span(x.slip.days.filterValues { it > 0 }.keys.min(), x.slip.days.keys.max()))!!
            println("${x.month} desde ${e.from} con horas reales: contrato=${e.contract} compl=${e.comp} neto=${e.net}")
            assertEquals(x.slip.comp, e.comp, 1e-9); assertEquals(x.slip.net, e.net, .05)
        }
        val next = slips.last().month.plusMonths(1); val sug = b.suggested(next)!!
        b.estimate(next, on = sug)!!.let { println("$next $sug h=${it.hours} contrato=${it.contract} compl=${it.comp} faltan=${it.missing} neto=${it.net}") }
        assertEquals(slips.last().month, b.nightProof())
        for (r in Fair(s).result!!.rows) println("reparto ${r.metric} ${r.part}/${r.of} normal=%.2f puesto ${r.place}/${r.people} otros=${r.others.map { (it * 100).toInt() }}".format(r.normal))
        // compañeros: se comprueba minuto a minuto, con otra cuenta hecha desde cero
        var days = 0; var people = 0
        for (d in s.weeks.values.flatMap { it.last().days }) {
            val mine = b[d]?.takeIf { it.type == Type.WORK } ?: continue
            fun mins(x: Day?, k: Int) = x?.takeIf { it.type == Type.WORK }?.shifts.orEmpty().flatMap { (it.start until it.until).map { m -> m + k * DAY } }.toSet()
            val me = mins(mine, 0)
            val want = s.weeks.getValue(monday(d)).last().people.keys.filter { it != s.me }.associateWith { n -> (-1..1).flatMap { k -> val e = d.plusDays(k.toLong()); mins(s.weeks[monday(e)]?.lastOrNull { e in it.days }?.people?.get(n)?.get(e), k) }.toSet().intersect(me).size }.filterValues { it > 0 }
            val got = b.mates(d)!!.associate { it.name to it.minutes }
            assertEquals("$d", want, got.filterKeys { it in want }); days++; people += got.size
        }
        println("compañeros: $days días, media ${people / days.toDouble()}")
    }
}
