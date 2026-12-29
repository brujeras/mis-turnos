package app.misturnos

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.misturnos.core.*
import app.misturnos.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Recorre la app como lo haría una persona. Con TURNOS_SHOTS guarda capturas. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi", application = android.app.Application::class)
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val saved = mutableListOf<State>()
    private var at = LocalDateTime.of(2026, 12, 16, 18, 20)
    private val ctl = Controller(State(), saved::add) { at }
    private var dark by mutableStateOf(false)
    private var alone by mutableStateOf<Sheet?>(null)

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = System.getProperty("shots").orEmpty(); if (dir.isEmpty()) return
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
    }
    private fun tap(t: String) { val n = rule.onAllNodesWithText(t).onFirst(); runCatching { n.performScrollTo() }; n.performClick() }
    private fun start() = rule.setContent { TurnosTheme(dark) { alone?.let { s -> Box(Modifier.fillMaxSize().background(C.bg)) { SheetBody(s, ctl) {} } } ?: App(ctl) {} } }
    private fun example() { tap("Probar con un ejemplo"); tap("Lucia Ejemplo"); tap("Guardar mis turnos") }
    private fun sheet(s: Sheet, name: String) { alone = s; shot(name); alone = null }

    @Test fun recorrido() {
        start(); shot("01-inicio")
        tap("Probar con un ejemplo"); shot("02-quien")
        tap("Lucia Ejemplo"); shot("03-revisar")
        tap("Guardar mis turnos"); ctl.notice = null; shot("04-hoy")
        assertEquals("LUCIA EJEMPLO", saved.last().me)
        rule.onNodeWithText("Semana").assertDoesNotExist()
        tap("Mes"); shot("06-mes")
        rule.onNodeWithContentDescription("Siguiente").performClick(); rule.waitForIdle()
        assertEquals(YearMonth.of(2027, 1), YearMonth.from(ctl.ref)); rule.onAllNodesWithText("Enero 2027").onFirst().assertIsDisplayed()
        tap("Mes"); rule.waitForIdle(); assertEquals(ctl.today, ctl.ref)
        tap("Nómina"); shot("07-nomina-vacia")
        ctl.savePay(YearMonth.of(2026, 12), Pay(450.0, 75.0, 15.0, 6.5, 9.5, .48, 2.4), null); ctl.notice = null; shot("08-nomina")
        tap("Mes"); shot("09-mes-sueldo")
        dark = true; shot("10-mes-oscuro"); tap("Hoy"); shot("11-hoy-oscuro"); tap("Nómina"); shot("12-nomina-oscuro"); dark = false
        val d = LocalDate.of(2026, 12, 15)
        ctl.saveDay(d, Day(Type.WORK, listOf(Shift(1200, 60))), false); ctl.update { it.setReal(d, 330) }
        sheet(Sheet.DayInfo(d), "13-dia"); sheet(Sheet.Edit(LocalDate.of(2026, 12, 18)), "14-editar"); sheet(Sheet.PayForm(YearMonth.of(2026, 12)), "15-sueldo"); sheet(Sheet.Settings, "16-ajustes"); sheet(Sheet.Plus, "17-mas")
    }
    @Test fun fechasYComprobacion() {
        start(); example(); val dec = YearMonth.of(2026, 12); fun d(x: Int) = LocalDate.of(2026, 12, x)
        rule.runOnIdle { ctl.savePay(dec, Pay(450.0, 75.0, 15.0, 6.5, 9.5, .48, 2.4), null); ctl.notice = null }
        rule.onNodeWithText("Horas del 1 dic al 31 dic").assertIsDisplayed(); rule.onNodeWithText("Cambiar").assertDoesNotExist(); shot("50-nomina-fechas")
        // tocar el mes cambia las fechas; el resumen del año solo se abre desde Mes, que no enseña la nómina
        tap("Diciembre 2026"); assertEquals(Sheet.Dates(dec), ctl.sheet); assertNull(ctl.year); rule.runOnIdle { ctl.sheet = null }
        tap("Mes"); rule.onAllNodesWithText("€", substring = true).assertCountEquals(0); tap("Nómina")
        alone = Sheet.Dates(dec); shot("51-fechas")
        fun day(t: String) = rule.onAllNodesWithContentDescription(t, substring = true).onFirst().performScrollTo().performClick()
        fun btn(t: String) = rule.onNodeWithContentDescription(t).performScrollTo().performClick()
        // cualquier mes de cualquier año: de octubre de 2025 a marzo de 2027
        tap("Diciembre 2026"); btn("Año anterior"); shot("60-elegir-mes"); tap("Octubre"); day("6 de octubre de 2025")
        tap("Octubre 2025"); btn("Año siguiente"); btn("Año siguiente"); tap("Marzo"); day("14 de marzo de 2027"); shot("61-varios-anios")
        tap("Guardar estas fechas"); assertEquals(Span(LocalDate.of(2025, 10, 6), LocalDate.of(2027, 3, 14)), ctl.book.span(dec)); alone = null; ctl.notice = null; shot("62-nomina-anios")
        rule.runOnIdle { ctl.saveSpan(dec, ctl.book.natural(dec)); ctl.notice = null }; alone = Sheet.Dates(dec); rule.waitForIdle()
        // una primera fecha posterior a la última obliga a elegir otra vez la última
        tap("Hasta"); day("10 de diciembre"); tap("Desde"); day("15 de diciembre"); rule.onNodeWithText("Guardar estas fechas").assertDoesNotExist()
        tap("Desde"); btn("Mes siguiente"); btn("Mes anterior"); rule.onAllNodesWithContentDescription("7 de diciembre", substring = true).onFirst().performScrollTo().performClick()
        day("20 de diciembre"); shot("52-fechas-elegidas")
        tap("Guardar estas fechas"); assertEquals(Span(d(7), d(20)), ctl.book.span(dec)); alone = null; ctl.notice = null
        rule.onNodeWithText("Horas del 7 dic al 20 dic").assertExists()
        // llega la nómina: sus fechas mandan y se compara con los horarios
        val reg = (0..13).associate { i -> d(7 + i) to ctl.book.worked(d(7 + i)) }
        fun slip(days: Map<LocalDate, Double>, net: Double) = PaySlip(dec, Slip(net, net / .935, 0.0, 0.0, 0.0, days), ctl.book.pay(dec)!!, 0.0, "")
        val net = ctl.book.estimate(dec)!!.net
        rule.runOnIdle { ctl.savePay(dec, ctl.book.pay(dec)!!, slip(reg, net)); ctl.notice = null }
        rule.onNodeWithText("Sí. Por tus horarios", substring = true).assertExists(); shot("53-cuadra")
        val k = reg.entries.first { it.value > 0 }.key
        rule.runOnIdle { ctl.savePay(dec, ctl.book.pay(dec)!!, slip(reg + (k to 0.0), net - 40)); ctl.notice = null }
        rule.onNodeWithText("menos de lo que sale", substring = true).assertExists(); shot("54-no-cuadra")
        rule.onNodeWithText("Días que no coinciden").performScrollTo(); shot("55-dias")
        rule.runOnIdle { ctl.saveSpan(dec, Span(d(1), d(31))); ctl.notice = null }; tap("Usar las fechas de la nómina"); assertEquals(Span(d(7), d(20)), ctl.book.span(dec))
        dark = true; ctl.notice = null; shot("56-oscuro"); alone = Sheet.Dates(dec); shot("57-fechas-oscuro")
    }
    @Test @Config(fontScale = 1.5f, qualifiers = "w320dp-h700dp-xhdpi") fun fechasLetraGrande() {
        start(); example(); val dec = YearMonth.of(2026, 12); val days = (7..20).associate { LocalDate.of(2026, 12, it) to 5.0 }
        rule.runOnIdle { val p = Pay(450.0, 75.0, 15.0, 6.5, 9.5, .48, 2.4); ctl.savePay(dec, p, PaySlip(dec, Slip(600.0, 641.7, 3.0, 2.0, 2.0, days), p, 0.0, "")); ctl.notice = null }
        rule.onAllNodesWithText("Nocturnidad 2").onFirst().performScrollTo(); shot("58-comprobar-grande"); rule.onAllNodesWithText("Diciembre 2026").onFirst().performScrollTo(); shot("63-cabecera-grande"); alone = Sheet.Dates(dec); shot("59-fechas-grande")
    }
    @Test fun resumenDelAnio() {
        start(); example(); tap("Mes"); tap("Diciembre 2026"); shot("40-anio-sin-sueldo")
        rule.onAllNodesWithContentDescription("complementarias", substring = true).assertCountEquals(0)
        rule.runOnIdle { ctl.savePay(YearMonth.of(2026, 12), Pay(450.0, 75.0, 15.0, 6.5, 9.5, .48, 2.4), null); ctl.notice = null }
        for (i in 0L..310L) { val d = LocalDate.of(2026, 1, 5).plusDays(i); if (i % 7 < 4) ctl.saveDay(d, Day(Type.WORK, listOf(if (i % 3 == 0L) Shift(1215, 105) else Shift(600, 915))), false) }
        ctl.notice = null
        tap("Mes"); tap("Diciembre 2026"); shot("41-anio"); rule.onAllNodesWithContentDescription("complementarias", substring = true).onFirst().assertExists(); rule.onNodeWithText("Horas trabajadas").assertDoesNotExist()
        rule.onNodeWithContentDescription("Octubre", substring = true).performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(Tab.MONTH, ctl.tab); assertEquals(YearMonth.of(2026, 10), YearMonth.from(ctl.ref)); assertNull(ctl.year); rule.onAllNodesWithText("Octubre 2026").onFirst().assertIsDisplayed()
        tap("Octubre 2026"); rule.onNodeWithContentDescription("Siguiente").performClick(); rule.waitForIdle()
        assertEquals(2027, ctl.year); rule.onNodeWithContentDescription("Enero", substring = true).performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(Tab.MONTH, ctl.tab); assertEquals(LocalDate.of(2027, 1, 1), ctl.ref)
        tap("Enero 2027"); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle()
        assertNull(ctl.year); assertEquals(LocalDate.of(2027, 1, 1), ctl.ref)
        dark = true; tap("Enero 2027"); rule.onNodeWithContentDescription("Anterior").performClick(); shot("42-anio-oscuro")
    }
    @Test @Config(fontScale = 1.5f, qualifiers = "w320dp-h700dp-xhdpi") fun anioLetraGrande() { start(); example(); ctl.notice = null; tap("Mes"); tap("Diciembre 2026"); shot("43-anio-grande") }
    @Test fun cambiarUnDiaYDeshacer() {
        start(); example(); val d = LocalDate.of(2026, 12, 18); val before = ctl.book[d]
        tap("Mes"); rule.onNodeWithContentDescription("18 de diciembre", substring = true).performScrollTo().performClick()
        tap("Cambiar horario"); tap("Vacaciones"); tap("Guardar")
        assertEquals(Type.VAC, ctl.book[d]!!.type)
        tap("Deshacer"); assertEquals(before, ctl.book[d]); assertEquals(ctl.state, saved.last())
    }
    @Test fun conQuienCoincido() {
        start(); example(); ctl.notice = null
        rule.onNodeWithText("Con Marcos").assertIsDisplayed(); shot("50-hoy-companeros")
        tap("Con Marcos"); rule.waitForIdle(); assertEquals(Sheet.DayInfo(ctl.today), ctl.sheet); rule.onNodeWithText("Con quién coincides").assertExists(); ctl.sheet = null
        val d = ctl.today; val w = { t: String -> Day(Type.WORK, t.split("+").map { Shift(minutes(it.take(5)), minutes(it.takeLast(5))) }) }
        val more = listOf("ANA RUIZ" to "16:00-01:30", "ANA GIL" to "18:00-20:30", "LEO" to "14:00-17:00", "NOA MARIA DE LOS ANGELES FERNANDEZ" to "20:00-01:00", "IVAN" to "15:00-21:00")
        rule.runOnIdle { ctl.update { s -> val m = monday(d); s.copy(weeks = s.weeks + (m to s.weeks.getValue(m).map { it.copy(people = it.people + more.associate { (n, t) -> n to mapOf(d to w(t)) }) })) } }
        shot("51-hoy-muchos"); sheet(Sheet.DayInfo(d), "52-dia-partido"); 
        val e = LocalDate.of(2026, 12, 19); rule.runOnIdle { ctl.update { s -> val m = monday(e); s.copy(weeks = s.weeks + (m to s.weeks.getValue(m).map { it.copy(people = it.people + listOf("ENRIQUE ESCUDERO" to "09:00-15:00", "ENRIQUE GIL" to "09:00-13:00", "SUSANA" to "11:00-19:00", "LEO" to "07:00-10:00").associate { (n, x) -> n to mapOf(e to w(x)) }) })) } }
        dark = false; sheet(Sheet.DayInfo(e), "55-dia-seguido"); dark = true; sheet(Sheet.DayInfo(e), "56-dia-oscuro"); dark = false
        dark = true; sheet(Sheet.DayInfo(d.plusDays(1)), "53-dia-oscuro"); dark = false
        alone = Sheet.DayInfo(d); rule.waitForIdle(); rule.onNodeWithText("Ana Gil").assertExists(); rule.onNodeWithText("Noa").assertExists(); alone = null
    }
    @Test fun cabeceraSoloDeHoy() {
        start(); example(); ctl.notice = null
        fun at(d: Int, h: Int, m: Int) = rule.runOnIdle { at = LocalDateTime.of(2026, 12, d, h, m); ctl.tick() }
        fun sees(vararg t: String) { rule.waitForIdle(); for (x in t) rule.onAllNodesWithText(x, substring = true).onFirst().assertExists() }
        at(16, 13, 0); sees("Miércoles, 16", "14:00", "Entras en 1 h 0 min y sales a las 18:00", "Hoy: 14:00")
        at(16, 15, 0); sees("18:00", "Estás trabajando")
        at(16, 23, 30); sees("Turno terminado", "Ver el día"); shot("60-hoy-terminado")
        // de madrugada sigue el cierre de ayer; al acabar, lo de hoy
        at(18, 1, 0); sees("Viernes, 18", "01:30", "Sales en 30 min"); at(18, 2, 0); sees("20:00", "Entras en 18 h 0 min")
        // día libre: no asoma el siguiente turno en la cabecera, y salen justo los seis días que vienen
        at(15, 12, 0); sees("Libre"); rule.onAllNodesWithText("Entras en", substring = true).assertCountEquals(0); shot("61-hoy-libre")
        at(23, 12, 0); sees("Sin horario"); for (d in 24..29) rule.onAllNodesWithText("$d").assertCountEquals(1); rule.onAllNodesWithText("23").assertCountEquals(0); rule.onAllNodesWithText("30").assertCountEquals(0)
        at(28, 12, 0); sees("Sin horario", "Añade el PDF"); shot("62-hoy-vacio")
        tap("Ver el día"); rule.waitForIdle(); assertEquals(Sheet.DayInfo(ctl.today), ctl.sheet); ctl.sheet = null
        rule.onAllNodesWithText("30").onFirst().performScrollTo().performClick(); rule.waitForIdle(); assertEquals(Sheet.Edit(LocalDate.of(2026, 12, 30)), ctl.sheet)
    }
    /** Doce compañeros inventados, ocho semanas. */
    private fun crowd(s: State): State {
        val m0 = monday(LocalDate.of(2026, 12, 14)).minusWeeks(7); fun w(vararg t: Shift) = Day(Type.WORK, t.toList())
        val off = Day(Type.OFF)
        val m = w(Shift(540, 900)); val c = w(Shift(1200, 90)); val p = w(Shift(720, 900), Shift(1200, 1380))
        val names = listOf("LUCIA EJEMPLO", "HUGO SANZ", "VERA GIL", "NOA MARIA DE LOS ANGELES FERNANDEZ", "ENRIQUE ESCUDERO", "ENRIQUE GIL", "SARA RUIZ", "LEO MAS", "PABLO REY", "MARCOS SOL", "EVA PAZ", "ROCIO LUZ", "DANI MAR")
        val weeks = (0L..7L).map { k -> val days = (0L..6L).map { m0.plusWeeks(k).plusDays(it) }
            Week(days, days[0].minusDays(5), names.withIndex().associate { (n, who) -> who to days.withIndex().associate { (i, d) ->
                val works = if (n == 0) i in 4..6 || (i == 0 && k % 3 == 0L) else (i + n + (if (n % 3 == 0) k.toInt() else 0)) % 7 < 4
                d to if (!works) off else if (n == 0) (if (i == 5 && k % 2 == 0L) p else if (i % 2 == 0) c else m) else if ((i + n * 3 + k) % 11 == 0L) p else if ((i * n + k) % 12 < n) c else m } }) }
        return Import(weeks).accept(s.copy(me = "LUCIA EJEMPLO", weeks = emptyMap()), emptySet(), 1)
    }
    @Test fun reparto() {
        start(); example(); ctl.notice = null; rule.runOnIdle { ctl.update { crowd(it) }; ctl.notice = null }
        tap("Reparto"); shot("70-reparto"); rule.onNodeWithText("Los findes te tocan a ti").assertIsDisplayed()
        rule.onNodeWithText("Cara a cara con alguien").performScrollTo(); shot("71-reparto-abajo")
        rule.onNodeWithText("Turnos de cierre").performScrollTo().performClick(); rule.waitForIdle(); assertEquals(Sheet.FairList(Metric.CLOSES), ctl.sheet)
        sheet(Sheet.FairList(Metric.WEEKENDS), "72-reparto-lista"); sheet(Sheet.Versus("ENRIQUE GIL"), "73-cara-a-cara"); sheet(Sheet.Versus(null), "74-con-quien"); sheet(Sheet.FairFilter, "75-comparar")
        alone = Sheet.FairList(Metric.WEEKENDS); rule.waitForIdle(); rule.onAllNodesWithContentDescription("Hugo", substring = true).onFirst().performScrollTo().performClick(); assertEquals(Sheet.Versus("HUGO SANZ"), ctl.sheet)
        alone = Sheet.FairFilter; rule.waitForIdle(); tap("4 semanas"); tap("Todo el equipo"); assertEquals(4, ctl.fairness!!.weeks); assertFalse(ctl.fairness!!.similar); alone = null; ctl.sheet = null
        rule.onNodeWithText("4 semanas, todo el equipo").performScrollTo().assertIsDisplayed()
        dark = true; shot("76-reparto-oscuro"); sheet(Sheet.Versus("HUGO SANZ"), "77-cara-oscuro"); dark = false
        rule.runOnIdle { ctl.update { s -> s.copy(weeks = s.weeks.mapValues { (_, v) -> v.map { it.copy(people = it.people.filterKeys { n -> n == s.me }) } }) }; ctl.notice = null }
        shot("78-reparto-vacio"); rule.onNodeWithText("Hace falta un PDF", substring = true).assertIsDisplayed()
    }
    @Test @Config(fontScale = 1.5f, qualifiers = "w320dp-h700dp-xhdpi") fun repartoLetraGrande() {
        start(); example(); rule.runOnIdle { ctl.update { crowd(it) }; ctl.notice = null }; tap("Reparto"); shot("80-reparto-grande"); sheet(Sheet.FairList(Metric.CLOSES), "81-lista-grande"); sheet(Sheet.Versus("ENRIQUE GIL"), "82-cara-grande")
    }
    @Test fun cancelarNoGuarda() {
        start(); tap("Probar con un ejemplo"); tap("Lucia Ejemplo"); rule.onNodeWithContentDescription("Cancelar").performClick()
        assertEquals(State(), ctl.state); assertTrue(saved.isEmpty())
    }
    @Test fun empezarAMano() {
        start(); tap("Ponerlos a mano"); rule.onNode(hasSetTextAction()).performTextInput("Ana"); tap("Empezar"); tap("Guardar")
        assertEquals("ANA", ctl.state.me); assertEquals(6.0, ctl.book.worked(ctl.today), 0.0)
    }
    @Test @Config(fontScale = 1.5f, qualifiers = "w320dp-h700dp-xhdpi") fun letraGrande() {
        start(); example(); ctl.notice = null; shot("20-hoy-grande"); sheet(Sheet.DayInfo(ctl.today), "54-dia-grande"); tap("Mes"); shot("21-mes-grande")
    }

    /** Nube de mentira, para ver las pantallas de emparejar. */
    private class Fake(val data: MutableStateFlow<String?> = MutableStateFlow(null), val who: MutableStateFlow<List<Member>> = MutableStateFlow(emptyList())) : Cloud {
        override suspend fun create(data: String) = "espacio1234567890".also { this.data.value = data }
        override fun push(space: String, data: String, failed: (Exception) -> Unit) { this.data.value = data }
        override suspend fun invite(space: String) = Invite(space, "a".repeat(26))
        override suspend fun cancel(i: Invite) {}
        override fun members(space: String) = who
        override suspend fun remove(space: String, id: String) { who.value = emptyList() }
        override suspend fun join(i: Invite, name: String) { who.value = listOf(Member("x", name)) }
        override fun watch(space: String) = data.filterNotNull()
        override suspend fun leave(space: String) {}
        override fun forget() {}
        override suspend fun destroy(space: String) {}
    }
    private class Mem : LinkStore { var l: Link? = null; var s: Shared? = null
        override fun link() = l; override fun link(l: Link?) { this.l = l }; override fun remote() = s; override fun remote(s: Shared?) { this.s = s } }

    @Test fun emparejarYSoloMirar() {
        val fake = Fake(); val scope = CoroutineScope(Dispatchers.Main.immediate); val clock = { LocalDateTime.of(2026, 12, 16, 18, 20) }
        val her = Controller(State(), {}, Sync(fake, scope, Mem(), "Móvil 1"), clock); val his = Controller(State(), {}, Sync(fake, scope, Mem(), "Pixel 9"), clock)
        her.example(); her.iAm("LUCIA EJEMPLO"); her.accept()
        her.savePay(YearMonth.of(2026, 12), Pay(450.0, 75.0, 15.0, 6.5, 9.5, .48, 2.4), null)
        var shown by mutableStateOf(her); var only by mutableStateOf<Sheet?>(null)
        rule.setContent { TurnosTheme(false) { only?.let { s -> Box(Modifier.fillMaxSize().background(C.bg)) { SheetBody(s, shown) {} } } ?: App(shown) {} } }
        only = Sheet.Settings; shot("30-ajustes")
        rule.runOnIdle { her.sync!!.pair() }; val code = her.sync!!.invite.toString(); only = Sheet.Pair; shot("31-qr")
        shown = his; only = null; shot("32-inicio-lector"); only = Sheet.Join; shot("33-escanear")
        rule.runOnIdle { his.sync!!.join(code) }; only = null; shot("34-hoy-lector"); rule.onNodeWithText("Turnos de Lucia").assertIsDisplayed()
        rule.onAllNodesWithText("Nómina").assertCountEquals(0); rule.onAllNodesWithContentDescription("Añadir turnos").assertCountEquals(0)
        tap("Mes"); shot("35-mes-lector"); rule.onAllNodesWithText("Ver desglose").assertCountEquals(0)
        rule.onAllNodesWithText("OTRA").assertCountEquals(0); assertFalse("MARCOS" in fake.data.value!!)
        only = Sheet.DayInfo(LocalDate.of(2026, 12, 16)); rule.waitForIdle(); rule.onAllNodesWithText("Cambiar horario").assertCountEquals(0)
        shown = her; only = Sheet.Settings; shot("36-ajustes-emparejado"); tap("Permisos"); only = her.sheet; shot("38-permisos")
        fun allow(p: Perms) = rule.runOnIdle { her.sync!!.allow(her.sync.link!!.all[0].space, p) }
        fun tabs(vararg t: String) { shown = his; only = null; rule.waitForIdle(); for (x in listOf("Semana", "Mes", "Año", "Reparto", "Nómina")) if (x in t) rule.onNodeWithText(x).assertExists() else rule.onNodeWithText(x).assertDoesNotExist() }
        tap("Nómina"); assertTrue(her.sync!!.link!!.all[0].can.pay); rule.runOnIdle { his.pickMonth(YearMonth.of(2026, 12)) }; tabs("Mes", "Nómina"); tap("Nómina"); shot("37-nomina-lector")
        // puede curiosear con otras fechas, pero ni le cambian a la dueña ni salen de su móvil
        val dec = YearMonth.of(2026, 12); val cloud = fake.data.value; val first = his.book.estimate(dec)!!.net
        tap("Diciembre 2026"); assertEquals(Sheet.Dates(dec), his.sheet); only = his.sheet; rule.onNodeWithText("Las de Lucia").assertExists(); shot("64-fechas-lector")
        rule.onAllNodesWithContentDescription("7 de diciembre", substring = true).onFirst().performScrollTo().performClick(); rule.onNodeWithContentDescription("20 de diciembre", substring = true).performScrollTo().performClick()
        tap("Ver con estas fechas"); only = null; assertNull(his.sheet); rule.onNodeWithText("Horas del 7 dic al 20 dic, solo en tu móvil").assertExists(); shot("65-nomina-curioseo")
        assertNotEquals(first, his.book.estimate(dec)!!.net, .01); assertEquals(her.book.natural(dec), her.book.span(dec)); assertEquals(cloud, fake.data.value)
        only = Sheet.Dates(dec); tap("Las de Lucia"); tap("Ver con estas fechas"); only = null; assertTrue(his.look.isEmpty()); assertEquals(first, his.book.estimate(dec)!!.net, 1e-9)
        rule.onAllNodesWithText("Cambiar datos del sueldo").assertCountEquals(0)
        allow(Perms(false, true, false)); tabs("Año"); assertEquals(Tab.TODAY, his.tab)
        tap("Año"); rule.onAllNodesWithContentDescription("complementarias", substring = true).onFirst().assertExists(); rule.onNodeWithText("Horas trabajadas").assertDoesNotExist(); shot("39-solo-anio"); assertFalse("450.0" in fake.data.value!! || "9.5" in fake.data.value!!)
        rule.onNodeWithContentDescription("Siguiente").performClick(); rule.waitForIdle(); assertEquals(2027, his.year)
        allow(Perms(false, false, false)); tabs(); assertEquals(Tab.TODAY, his.tab); assertNull(his.year)
        allow(Perms(true, false, false)); tabs("Mes"); tap("Mes"); tap("Diciembre 2026"); assertNull(his.year)
        rule.runOnIdle { her.update { crowd(it) } }; allow(Perms(false, false, false, true)); tabs("Reparto"); tap("Reparto"); shot("79-reparto-lector"); rule.onNodeWithText("Los findes le tocan más").assertIsDisplayed()
        rule.onNodeWithText("Cara a cara con alguien").assertDoesNotExist(); for (x in listOf("HUGO", "ESCUDERO", "MARCOS")) assertFalse(x in fake.data.value!!)
    }
}
