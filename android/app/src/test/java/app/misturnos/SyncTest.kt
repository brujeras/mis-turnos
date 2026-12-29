package app.misturnos

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.misturnos.core.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Dos móviles de mentira contra el simulador de Firebase, con las reglas de verdad (TURNOS_EMULATOR=1). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class SyncTest {
    private class Mem : LinkStore {
        var l: Link? = null; var s: Shared? = null
        override fun link() = l; override fun link(l: Link?) { this.l = l }
        override fun remote() = s; override fun remote(s: Shared?) { this.s = s }
    }
    private fun until(what: String, f: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (!f()) { if (System.currentTimeMillis() > end) fail("No ha pasado: $what"); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(20) }
    }
    private inner class Phone(name: String, first: State = State()) {
        val app = FirebaseApp.initializeApp(ApplicationProvider.getApplicationContext(), FirebaseOptions.Builder().setApplicationId("1:1:android:1").setApiKey("demo").setProjectId("demo-turnos").build(), name + System.nanoTime())
        val cloud = FireCloud(FirebaseAuth.getInstance(app).apply { useEmulator("127.0.0.1", 9099) }, FirebaseFirestore.getInstance(app).apply { useEmulator("127.0.0.1", 8085) })
        val mem = Mem(); var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val saved = mutableListOf<State>()
        val ctl = Controller(first, saved::add, sync = Sync(cloud, scope, mem, name))
        val sync = ctl.sync!!
    }
    private val mon = LocalDate.of(2026, 12, 14)
    private val a = Day(Type.WORK, listOf(Shift(540, 900))); private val b = Day(Type.WORK, listOf(Shift(1200, 120)))
    private fun data() = Import(listOf(Week(listOf(mon), mon, mapOf("ANA" to mapOf(mon to a), "OTRA PERSONA" to mapOf(mon to b))))).accept(State(me = "ANA"), emptySet(), 1)
        .setReal(mon, 300).mine { it.copy(rate = mapOf(java.time.YearMonth.of(2026, 12) to 9.0)) }

    @Test fun soloSaleLoDeLaPersonaElegida() {
        val t = json.encodeToString(Shared.serializer(), data().toShare(Perms()))
        assertFalse("OTRA" in t); assertFalse("9.0" in t); assertFalse("300" in t); assertTrue("ANA" in t)
        val y = json.encodeToString(Shared.serializer(), data().mine { it.copy(pay = mapOf(java.time.YearMonth.of(2026, 12) to Pay(777.0, 88.0, 15.0, 6.6, 9.9))) }.toShare(Perms(year = true)))
        assertTrue("300" in y && "15.0" in y); for (x in listOf("777", "88.0", "6.6", "9.9", "\"rate\"")) assertFalse(x, x in y)
        assertTrue("9.0" in json.encodeToString(Shared.serializer(), data().toShare(Perms(pay = true))))
    }
    /** Del reparto sale el puesto, nunca un nombre ni el dato de cada compañero. */
    @Test fun soloSaleElPuesto() {
        val people = mapOf("ANA" to mapOf(mon to b), "OTRA PERSONA" to mapOf(mon to a), "NADIE MAS" to mapOf(mon to a))
        val s = Import(listOf(Week(listOf(mon), mon, people))).accept(State(me = "ANA"), emptySet(), 1)
        val t = json.encodeToString(Shared.serializer(), s.toShare(Perms(fair = true)))
        for (x in listOf("OTRA", "NADIE", "others")) assertFalse(x, x in t); assertTrue("CLOSES" in t)
        val back = json.decodeFromString(Shared.serializer(), t); assertTrue(back.can.fair); assertEquals(1, back.fair!!.rows.first { it.metric == Metric.CLOSES }.place)
        assertFalse("CLOSES" in json.encodeToString(Shared.serializer(), s.toShare(Perms(true, true, true))))
        assertTrue(data().toShare(Perms(fair = true)).can.fair)
    }
    /** Quien ya estaba emparejado con la 0.3 sigue igual al actualizar, sin compartir nada nuevo. */
    @Test fun vieneDeLa03() {
        val l = json.decodeFromString(Link.serializer(), """{"space":"abc1234567","owner":true}""")
        assertEquals(listOf(Share("abc1234567", Perms(true, false, false))), l.all)
        assertTrue(json.decodeFromString(Link.serializer(), """{"space":"abc1234567","owner":true,"pay":true}""").all[0].can.pay)
        assertTrue(json.decodeFromString(Link.serializer(), """{"space":"abc1234567","owner":false}""").all.isEmpty())
        val s = json.decodeFromString(Shared.serializer(), """{"state":{"me":"ANA"},"pay":false,"week":false}"""); assertEquals(Perms(true, true, false), s.can)
    }
    @Test fun dosMoviles() {
        assumeTrue(System.getProperty("emulator") == "1")
        val ella = Phone("Ella", data()); val el = Phone("El", State(me = "MIO", hand = "MIO"))
        ella.sync.pair(); until("QR") { ella.sync.invite != null }
        val qr = ella.sync.invite.toString()
        el.sync.join("Pega esto:\n$qr"); until("emparejado") { el.ctl.state.me == "ANA" }
        assertNull(el.ctl.book.mates(mon)?.find { it.name != "ANA" })
        assertEquals(a, el.ctl.book[mon]); assertFalse(el.ctl.money); assertNull(el.ctl.book.real(mon))
        until("ella lo ve") { ella.sync.devices.map { it.who.name } == listOf("El") && ella.sync.invite == null }
        // cambia un turno y llega solo
        ella.ctl.saveDay(mon, b, false); until("cambio") { el.ctl.book[mon] == b }
        // el lector no puede tocar nada
        el.ctl.saveDay(mon, a, false); assertEquals(b, el.ctl.book[mon]); assertTrue(el.saved.isEmpty())
        // compartir sueldo se enciende y se apaga
        fun allow(p: Perms) = ella.sync.allow(ella.sync.devices.first { it.who.name == "El" }.share.space, p)
        allow(Perms(pay = true)); until("horas") { el.ctl.money && el.ctl.book.real(mon) == 300 }
        allow(Perms()); until("sin horas") { !el.ctl.money && el.ctl.book.real(mon) == null }
        // el mismo código no sirve para un tercer móvil
        Thread.sleep(500)
        val otro = Phone("Otro"); otro.sync.join(qr); until("rechazado") { otro.ctl.notice != null }
        assertEquals("Ese código ya no vale. Pide uno nuevo.", otro.ctl.notice!!.text); assertNull(otro.mem.l)
        // un segundo móvil tiene sus propios permisos, y no puede leer la copia del primero
        ella.sync.pair(); until("QR 2") { ella.sync.invite != null }
        otro.sync.join(ella.sync.invite.toString()); until("dos") { otro.ctl.state.me == "ANA" && ella.sync.devices.size == 2 }
        val (de1, de2) = ella.sync.devices.map { it.share.space }; assertNotEquals(de1, de2)
        ella.sync.allow(de2, Perms(month = false, year = true)); until("solo el segundo") { otro.ctl.book.real(mon) == 300 && !otro.ctl.can.month }
        Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle(); assertNull(el.ctl.book.real(mon)); assertTrue(el.ctl.can.month)
        var denied = false; FirebaseFirestore.getInstance(otro.app).document("spaces/$de1").get().addOnFailureListener { denied = true }; until("no lee la otra") { denied }
        // al quitarlo deja de ver y recupera lo suyo
        // un cliente tramposo que solo escucha los turnos también se queda fuera
        val seen = mutableListOf<String>(); var cut = false
        FirebaseFirestore.getInstance(el.app).document("spaces/$de1").addSnapshotListener { d, e -> if (e != null || !d!!.exists()) cut = true else seen += d.getString("data")!! }
        until("escucha") { seen.isNotEmpty() }
        ella.sync.remove(ella.sync.devices.first { it.who.name == "El" })
        until("cortado") { cut }; val n = seen.size
        ella.ctl.saveDay(mon, Day(Type.OFF), false)
        until("quitado") { el.mem.l == null }
        assertEquals("MIO", el.ctl.state.me); assertNull(el.mem.s); assertEquals(n, seen.size)
        until("el otro sigue") { otro.ctl.book[mon]?.type == Type.OFF }
        // y puede volver con un código nuevo
        ella.sync.pair(); until("QR nuevo") { ella.sync.invite != null }
        el.sync.join(ella.sync.invite.toString()); until("vuelve") { el.ctl.state.me == "ANA" && el.ctl.book[mon]?.type == Type.OFF }
        el.sync.stop(); until("se va") { el.mem.l == null && ella.sync.devices.map { it.who.name } == listOf("Otro") }
        ella.sync.stop(); until("borrado") { ella.mem.l == null }
        assertEquals("ANA", ella.ctl.state.me)
        for (p in listOf(ella, el, otro)) p.scope.cancel()
    }
}
