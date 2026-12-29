package app.misturnos

import app.misturnos.core.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class BookTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private fun work(vararg t: String) = Day(Type.WORK, t.map { Shift(minutes(it.take(5)), minutes(it.takeLast(5))) })
    private fun week(issued: Int, vararg d: Day) = Week((0L..6L).map { mon.plusDays(it) }, LocalDate.of(2026, 12, issued),
        mapOf("ANA" to (0..6).associate { mon.plusDays(it.toLong()) to (d.getOrNull(it) ?: Day(Type.OFF)) }))
    private val a = work("09:00-15:00"); private val b = work("20:00-02:00"); private val c = work("10:00-14:00", "19:00-22:00")

    @Test fun historial() {
        var s = Import(listOf(week(1, a))).accept(State(me = "ANA"), emptySet(), 1000)
        val second = Import(listOf(week(5, b)))
        assertFalse(second.clashes(s, mon, b))
        s = second.accept(s, emptySet(), 2000)
        assertEquals(b, Book(s)[mon]); assertEquals(2, Book(s).versions(mon).size)
        // un PDF más antiguo va al historial y no manda
        s = Import(listOf(week(3, c))).accept(s, emptySet(), 3000)
        assertEquals(b, Book(s)[mon]); assertEquals(listOf(a, c, b), Book(s).versions(mon).map { it.day })
        // repetir el mismo PDF no hace nada
        assertEquals(s, second.accept(s, emptySet(), 4000))
    }
    @Test fun loPuestoAManoMandaSalvoQueSeElijaElPdf() {
        var s = Import(listOf(week(1, a))).accept(State(me = "ANA"), emptySet(), 1000).setDay(mon, c, 1500)
        val new = Import(listOf(week(5, b)))
        assertTrue(new.clashes(s, mon, b))
        assertEquals(c, Book(new.accept(s, emptySet(), 2000))[mon])
        assertEquals(b, Book(new.accept(s, setOf(mon), 2000))[mon])
        s = s.setDay(mon, a, 1600) // volver a uno que ya existía no crea otra versión
        assertEquals(2, Book(s).versions(mon).size); assertEquals(a, Book(s)[mon])
    }
    @Test fun tresVersionesEnUnaTanda() {
        val s = Import(listOf(week(5, b), week(1, a), week(3, c))).accept(State(me = "ANA"), emptySet(), 1000)
        val v = Book(s).versions(mon)
        assertEquals(listOf(a, c, b), v.map { it.day }); assertEquals(3, v.map { it.at }.toSet().size)
    }
    @Test fun nombreAManoPasaAlDelPdf() {
        val s = State(me = "YO", hand = "YO").setDay(mon, a, 1).setReal(mon, 300)
        assertEquals(5.0, Book(s.become("ANA", true)).worked(mon), 0.0)
        assertEquals(a, Book(s.become("ANA", true))[mon])
    }
    @Test fun sueldo() {
        val pay = Pay(base = 400.0, week = 15.0, comp = 10.0, n1 = 1.0, n2 = 2.0)
        val ym = YearMonth.of(2026, 12)
        var s = Import(listOf(week(1, a, b, c))).accept(State(me = "ANA"), emptySet(), 1).mine { it.copy(pay = mapOf(ym to pay), spans = mapOf(ym to Span(mon, mon.plusDays(6)))) }
        var e = Book(s).estimate(ym)!!
        assertEquals(19.0, e.hours, 0.0); assertEquals(4.0, e.comp, 0.0); assertEquals(2.0, e.n1, 0.0); assertEquals(2.0, e.n2, 0.0)
        assertEquals(446.0, e.net, 1e-9)
        s = s.setReal(mon.plusDays(1), 180) // cierre más corto: entró más tarde
        e = Book(s).estimate(ym)!!
        assertEquals(1.0, e.n1, 0.0); assertEquals(2.0, e.n2, 0.0); assertEquals(1.0, e.comp, 0.0)
    }
    @Test fun conQuienSeCoincide() {
        val tue = mon.plusDays(1); val on = mapOf<String, Pair<Day, Day>>("ANA" to (c to work("00:30-08:00")), "TODO" to (work("09:00-23:00") to Day(Type.OFF)), "LLEGA" to (work("20:00-02:00") to Day(Type.OFF)),
            "SEVA" to (work("08:00-12:00") to Day(Type.OFF)), "MEDIO" to (work("13:00-20:00") to Day(Type.OFF)), "HUECO" to (work("14:00-19:00") to Day(Type.OFF)), "LIBRE" to (Day(Type.OFF) to a))
        val s = Import(listOf(Week(listOf(mon, tue), mon, on.mapValues { (_, v) -> mapOf(mon to v.first, tue to v.second) }))).accept(State(me = "ANA"), emptySet(), 1); val b = Book(s)
        fun say(d: LocalDate) = b.mates(d)!!.map { it.name to it.text(b[d]!!.shifts) }
        assertEquals(listOf("TODO" to "Todo el turno", "LLEGA" to "Desde las 20:00", "MEDIO" to "13:00\u00A0–\u00A014:00 y 19:00\u00A0–\u00A020:00", "SEVA" to "Hasta las 12:00"), say(mon))
        // el cierre del día anterior sigue dentro después de medianoche
        assertEquals(listOf("LLEGA" to "Hasta las 02:00"), say(tue))
        assertNull(b.mates(mon.plusDays(2))); assertNull(b.mates(mon.plusDays(20)))
        assertEquals(listOf("ANA RUIZ", "ANA GIL", "LEO", "EVA", "EVA MAR"), short(listOf("ANA RUIZ", "ANA GIL", "LEO", "EVA", "EVA MAR")))
        // lo cambiado a mano manda, y sigue comparándose con el PDF
        assertEquals(listOf("LLEGA", "TODO"), Book(s.setDay(mon, work("22:00-23:00"), 5)).mates(mon)!!.map { it.name })
    }
    @Test fun resumenDelMesNoUsaLasFechasDeLaNomina() {
        val nov = YearMonth.of(2026, 11); val oct31 = LocalDate.of(2026, 10, 31)
        val s = State(me = "ANA").setDay(oct31, b, 1).setDay(oct31.plusDays(1), a, 2)
            .mine { it.copy(pay = mapOf(nov to Pay(base = 1.0, week = 5.0)), slips = mapOf(nov to Slip(1.0, 1.0, 0.0, 0.0, 0.0, mapOf(oct31 to 6.0, oct31.plusDays(1) to 4.0)))) }
        assertEquals(10.0, Book(s).estimate(nov, true)!!.hours, 0.0)
        val m = Book(s).month(nov); assertEquals(6.0, m.hours, 0.0); assertEquals(0.0, m.comp, 0.0); assertEquals(30, m.days.size)
        assertEquals(2.0, Book(s).month(YearMonth.of(2026, 10)).n1, 0.0)
    }
    @Test fun lasComplementariasSeCuentanConElPeriodoEntero() {
        val nov = YearMonth.of(2026, 11); val m0 = LocalDate.of(2026, 11, 2)
        val span = Span(m0, m0.plusDays(20)) // tres semanas
        var s = State(me = "ANA").mine { it.copy(pay = mapOf(nov to Pay(base = 1.0, week = 10.0)), spans = mapOf(nov to span)) }
        fun put(i: Long, d: Day) { s = s.setDay(m0.plusDays(i), d, i + 1) }
        put(0, a); put(1, a); put(2, a); put(7, a); put(14, a); put(15, a)
        fun e() = Book(s).estimate(nov)!!
        assertEquals(6.0, e().comp, 1e-9) // 36 h - 30 h, aunque semana a semana saldrían 10
        s = s.setDay(m0.plusDays(7), Day(Type.VAC), 50); assertEquals(10.0, e().comp, 1e-9) // una semana de vacaciones no hay que recuperarla
        s = s.mine { it.copy(edits = it.edits - m0.plusDays(7)) }; assertEquals(10.0, e().comp, 1e-9) // ni una que no sale en los horarios
        s = s.mine { it.copy(edits = it.edits - m0.plusDays(14) - m0.plusDays(15)) }; assertEquals(0.0, e().comp, 1e-9) // las que aún no se han publicado sí cuentan
    }
    @Test fun empezarElLunesOElPrimerDiaDeTrabajoDaLoMismo() {
        val nov = YearMonth.of(2026, 11); val lun = LocalDate.of(2026, 10, 26)
        var s = State(me = "ANA").mine { it.copy(pay = mapOf(nov to Pay(base = 1.0, week = 15.0))) }
        for (w in 0L..3L) for (k in 4L..6L) s = s.setDay(lun.plusDays(w * 7 + k), a, w * 7 + k) // viernes a domingo, 18 h
        val b = Book(s); fun e(x: Long, y: Long) = b.estimate(nov, on = Span(lun.plusDays(x), lun.plusDays(y)))!!
        assertEquals(60.0, e(0, 27).contract, 1e-9); assertEquals(12.0, e(0, 27).comp, 1e-9)
        assertEquals(60.0, e(4, 27).contract, 1e-9); assertEquals(12.0, e(4, 27).comp, 1e-9)
        // terminar en jueves no pide horas de una semana en la que aún no se ha trabajado
        assertEquals(12.0, e(0, 20).comp + e(21, 24).comp + e(25, 27).comp, 1e-9)
        // cortar por medio de un fin de semana reparte el contrato: 1 de 3 días, 5 h de 15
        assertEquals(50.0, e(6, 27).contract, 1e-9)
    }
    @Test fun fechasDeLaNomina() {
        val oct = YearMonth.of(2026, 10); val nov = oct.plusMonths(1); val dec = oct.plusMonths(2); fun d(m: Int, x: Int) = LocalDate.of(2026, m, x)
        val none = Book(State(me = "ANA")); assertEquals(Span(d(12, 1), d(12, 31)), none.span(dec)); assertNull(none.suggested(dec))
        val s = State(me = "ANA").mine { it.copy(slips = mapOf(nov to Slip(1.0, 1.0, 0.0, 0.0, 0.0, mapOf(d(10, 26) to 0.0, d(11, 22) to 4.0)))) }
        assertEquals(Span(d(10, 26), d(11, 22)), Book(s).span(nov)); assertEquals(Span(d(11, 23), d(12, 20)), Book(s).suggested(dec))
        assertEquals(d(12, 21), Book(s).suggested(YearMonth.of(2027, 1))!!.from)
        val own = Span(d(11, 23), d(12, 27)); val t = s.mine { it.copy(spans = mapOf(dec to own)) }
        assertEquals(own, Book(t).span(dec)); assertEquals(d(12, 28), Book(t).suggested(YearMonth.of(2027, 1))!!.from)
        assertEquals(t, json.decodeFromString(State.serializer(), json.encodeToString(State.serializer(), t)))
    }
    @Test fun cadaMesEmpiezaDeCero() {
        val pay = Pay(base = 1.0, week = 15.0); val dec31 = LocalDate.of(2026, 12, 31)
        var s = State(me = "ANA").mine { it.copy(pay = mapOf(YearMonth.of(2026, 12) to pay)) }
        for (i in 0L..2L) s = s.setDay(dec31.plusDays(i), a, i + 1)
        assertEquals(0.0, Book(s).estimate(YearMonth.of(2027, 1))!!.comp, 0.0)
    }
}
