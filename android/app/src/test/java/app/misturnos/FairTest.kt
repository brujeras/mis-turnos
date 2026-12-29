package app.misturnos

import app.misturnos.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class FairTest {
    private val mon = LocalDate.of(2026, 11, 2)
    /** Una letra por día: M mañana, C cierre, D cierre a las 00:00, P partido, L libre, N no asignado, V vacaciones, B baja, «-» vacío. */
    private fun day(c: Char): Day { fun w(vararg s: Shift) = Day(Type.WORK, s.toList())
        return when (c) { 'M' -> w(Shift(540, 900)); 'C' -> w(Shift(1200, 120)); 'D' -> w(Shift(1080, 0)); 'P' -> w(Shift(600, 780), Shift(1140, 1320)); 'L' -> Day(Type.OFF); 'N' -> Day(Type.NONE); 'V' -> Day(Type.VAC); 'B' -> Day(Type.SICK); else -> Day(Type.EMPTY) } }
    private fun state(vararg p: Pair<String, String>): State {
        val n = p.maxOf { it.second.length } / 7
        return Import((0 until n).map { k -> val days = (0L..6L).map { mon.plusDays(k * 7 + it) }
            Week(days, days[0].minusDays(5), p.filter { it.second.length > k * 7 }.associate { (who, t) -> who to days.withIndex().associate { (i, d) -> d to day(t[k * 7 + i]) } }) }).accept(State(me = "YO"), emptySet(), 1)
    }
    private fun Fairness.row(m: Metric) = rows.single { it.metric == m }

    @Test fun cuentas() {
        val s = state("YO" to "LLLCPMM" + "LMLMLCD", "A" to "MMMMLLL" + "MMMMLLL", "B" to "MMMLLMM" + "CCCLLLL", "D" to "LMLMLMC" + "PLMMLLL")
        val r = Fair(s).result!!
        assertEquals(2, r.weeks); assertTrue(r.similar)
        r.row(Metric.WEEKENDS).let { assertEquals(4 to 4, it.part to it.of); assertEquals(.5, it.normal, 0.0); assertEquals(2, it.usual); assertEquals(1, it.place); assertEquals(4, it.people); assertEquals(listOf(0.0, .5, .5), it.others) }
        r.row(Metric.CLOSES).let { assertEquals(3 to 8, it.part to it.of); assertEquals(1, it.place); assertEquals(listOf(0.0, 1 / 7.0, 3 / 8.0), it.others) } // acabar a las 00:00 también es cerrar; empatada con B
        r.row(Metric.SPLITS).let { assertEquals(1 to 8, it.part to it.of) }
        // sueltos: miércoles y viernes de la segunda semana; el lunes también, entre el domingo y el martes
        r.row(Metric.LOOSE).let { assertEquals(3 to 6, it.part to it.of) }
        assertEquals(Metric.WEEKENDS, r.headline!!.metric)
        val f = Fair(s); assertEquals(0 to 2, f.me!!.freeWeekends); assertEquals(2 to 2, f.find("A")!!.freeWeekends); assertEquals(1 to 2, f.find("B")!!.freeWeekends)
    }
    @Test fun aQuienSeCompara() {
        // vacaciones y baja no abaratan la jornada ni cuentan como finde libre; quien está poco no entra
        val s = state("YO" to "MMMMLLL".repeat(4), "VACA" to "MMMMLLL" + "VVVVVVV" + "BBBBBBB" + "MMMMLLL", "A" to "MMMMLLL".repeat(4), "TODO" to "MMMMMMM".repeat(4), "NUEVA" to "MMMMLLL")
        val f = Fair(s); assertTrue(f.similar); assertEquals(listOf("A", "VACA"), f.group.map { it.name }); assertEquals(24.0, f.me!!.hours, 1e-9); assertEquals(24.0, f.find("VACA")!!.hours, 1e-9)
        assertEquals(0 to 4, f.find("VACA")!!.counts[Metric.WEEKENDS]); assertEquals(2 to 2, f.find("VACA")!!.freeWeekends)
        assertEquals(listOf("A", "TODO", "VACA"), Fair(s, all = true).group.map { it.name }); assertFalse(Fair(s, all = true).similar)
        assertEquals(1, Fair(s, last = 1).result!!.weeks); assertNull(f.result!!.headline)
    }
    @Test fun sinDatosNoInventa() {
        assertNull(Fair(State()).result); assertNull(Fair(state("YO" to "MMMMLLL")).result); assertNull(Fair(state("YO" to "LLLLLLL", "A" to "MMMMLLL", "B" to "MMMMLLL")).result)
        assertNull(Fair(state("YO" to "VVVVVVV", "A" to "MMMMLLL", "B" to "MMMMLLL")).result)
    }
    /** Lo cambiado a mano no es reparto. */
    @Test fun aManoNoCuenta() {
        val s = state("YO" to "MMMMLLL", "A" to "MMMMLLL", "B" to "MMMMLLL")
        assertEquals(Fair(s).result, Fair(s.setDay(mon.plusDays(5), day('C'), 9)).result)
    }
}
