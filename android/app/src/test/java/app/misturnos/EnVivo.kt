package app.misturnos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.misturnos.core.*
import app.misturnos.core.State
import app.misturnos.ui.App
import app.misturnos.ui.TurnosTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** No es una prueba: enseña la app de verdad en http://127.0.0.1:8095 para tocarla con el ratón (TURNOS_LIVE=1).
 *  Dos móviles ya emparejados con una nube de mentira, en memoria. Nada sale del PC ni se guarda. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w380dp-h800dp-xhdpi", application = android.app.Application::class)
class EnVivo {
    private class Nube : Cloud {
        val data = HashMap<String, MutableStateFlow<String?>>(); val who = HashMap<String, MutableStateFlow<List<Member>>>()
        override suspend fun create(data: String): String { val s = "espacio" + System.nanoTime(); this.data[s] = MutableStateFlow(data); who[s] = MutableStateFlow(emptyList()); return s }
        override fun push(space: String, data: String, failed: (Exception) -> Unit) { this.data[space]?.value = data }
        override suspend fun invite(space: String) = Invite(space, "a".repeat(26))
        override suspend fun cancel(i: Invite) {}
        override fun members(space: String) = who.getValue(space)
        override suspend fun remove(space: String, id: String) { who.getValue(space).value = emptyList() }
        override suspend fun join(i: Invite, name: String) { who.getValue(i.space).value = listOf(Member("m" + System.nanoTime(), name)) }
        override fun watch(space: String) = data.getValue(space).map { it ?: throw Ended() }
        override suspend fun leave(space: String) { who[space]?.value = emptyList() }
        override fun forget() {}
        override suspend fun destroy(space: String) { data[space]?.value = null; who[space]?.value = emptyList() }
    }
    private class Mem : LinkStore { var l: Link? = null; var s: Shared? = null
        override fun link() = l; override fun link(l: Link?) { this.l = l }; override fun remote() = s; override fun remote(s: Shared?) { this.s = s } }

    private val jobs = LinkedBlockingQueue<() -> Unit>()
    private fun <R> main(f: () -> R): R { val r = CompletableFuture<R>(); jobs += { try { r.complete(f()) } catch (e: Throwable) { r.completeExceptionally(e) } }; return r.get() }

    @Test fun abrir() {
        assumeTrue(System.getProperty("live") == "1")
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val nube = Nube(); val scope = CoroutineScope(Dispatchers.Main.immediate)
        fun phone(first: State, name: String) = Controller(first, {}, Sync(nube, scope, Mem(), name))
        val her = phone(loaded(), "Móvil principal"); val his = phone(State(), "Tu móvil")
        if (her.state.ready) { her.sync!!.pair(); his.sync!!.join(her.sync.invite.toString()); her.sheet = null; her.notice = null; his.notice = null }
        var ctl by mutableStateOf(her); var dark by mutableStateOf(false); var pick = false
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { TurnosTheme(dark) { key(ctl) { App(ctl) { pick = true } } } }

        fun windows() = WindowInspector.getGlobalWindowViews().filter { it.isShown && it.width > 0 }
        fun at(v: View, all: List<View>): Pair<Int, Int> { val r = all[0]; return if (v.width == r.width && v.height == r.height) 0 to 0 else (r.width - v.width) / 2 to (r.height - v.height) / 2 }
        fun roots(v: View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
        fun nodes(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::nodes)
        fun field() = windows().flatMap(::roots).flatMap { nodes(it.semanticsOwner.unmergedRootSemanticsNode) }.find { it.config.getOrNull(SemanticsProperties.Focused) == true && SemanticsActions.SetText in it.config }
        var down = 0L; var target: View? = null; var last = ByteArray(0)

        fun handle(path: String, q: Map<String, String>, body: ByteArray): Pair<String, ByteArray> = when (path) {
            "/" -> "text/html; charset=utf-8" to PAGE.encodeToByteArray()
            "/frame" -> main {
                val all = windows(); val b = Bitmap.createBitmap(all[0].width, all[0].height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
                for (v in all) { val (x, y) = at(v, all); c.save(); c.translate(x.toFloat(), y.toFloat()); v.draw(c); c.restore() }
                b
            }.let { b -> "image/jpeg" to ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 92, it); b.recycle() }.toByteArray().let { if (it.contentEquals(last) && q["full"] == null) ByteArray(0) else it.also { last = it } } }
            "/touch" -> "text/plain" to main {
                val all = windows(); val a = q.getValue("a").toInt()
                if (a == MotionEvent.ACTION_DOWN) { target = all.last(); down = SystemClock.uptimeMillis() }
                target?.let { v -> val (x, y) = at(v, all); val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), a, q.getValue("x").toFloat() * all[0].width - x, q.getValue("y").toFloat() * all[0].height - y, 0); v.dispatchTouchEvent(e); e.recycle() }
                if (pick) { pick = false; "pdf" } else ""
            }.encodeToByteArray()
            "/state" -> "text/plain" to main { (if (pick) "pdf" else "").also { pick = false } }.encodeToByteArray()
            "/key" -> "text/plain" to main {
                field()?.let { n -> val t = n.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty(); val k = q.getValue("k")
                    n.config[SemanticsActions.SetText].action!!(AnnotatedString(if (k == "Backspace") t.dropLast(1) else t + k)) }
                ""
            }.encodeToByteArray()
            "/back" -> "text/plain" to main { if (ctl.sheet != null) { if (ctl.sheet == Sheet.Pair) ctl.sync?.closePair(); ctl.sheet = null } else act.onBackPressedDispatcher.onBackPressed(); "" }.encodeToByteArray()
            "/who" -> "text/plain" to main { ctl.sheet = null; ctl = if (q["w"] == "el") his else her; "" }.encodeToByteArray()
            "/dark" -> "text/plain" to main { dark = q["on"] == "1"; "" }.encodeToByteArray()
            "/pdf" -> {
                val docs = mutableListOf<Doc>(); val bad = mutableListOf<String>()
                try { docs += readPdf(ByteArrayInputStream(body), q["name"] ?: "el PDF") } catch (e: PdfError) { bad += e.message!! }
                main { ctl.received(docs, bad) }; "text/plain" to ByteArray(0)
            }
            else -> "text/plain" to ByteArray(0)
        }
        val server = ServerSocket(8095, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { while (true) { val s = server.accept(); thread(isDaemon = true) { runCatching { s.use { serve(it, ::handle) } } } } }
        println("EN VIVO http://127.0.0.1:8095")
        var t = System.nanoTime()
        while (true) {
            val now = System.nanoTime(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofNanos(minOf(now - t, 100_000_000))); t = now
            while (true) (jobs.poll() ?: break)()
            Thread.sleep(8)
        }
    }

    private fun loaded(): State {
        val docs = System.getProperty("pdfs").orEmpty().let { File(it).listFiles { f -> f.extension == "pdf" } }.orEmpty().sorted().map { readPdf(it.inputStream(), it.name) }
        val weeks = docs.filterIsInstance<Schedule>().map { it.week }; if (weeks.isEmpty()) return State()
        val s = Import(weeks).accept(State(me = System.getProperty("yo")), emptySet(), 1000)
        return docs.filterIsInstance<PaySlip>().fold(s) { a, p -> a.mine { it.copy(pay = it.pay + (p.month to p.pay), slips = it.slips + (p.month to p.slip)) } }
    }
    private fun serve(s: Socket, handle: (String, Map<String, String>, ByteArray) -> Pair<String, ByteArray>) {
        val i = DataInputStream(s.getInputStream().buffered())
        fun line(): String { val b = ByteArrayOutputStream(); while (true) { val c = i.read(); if (c < 0 || c == 10) break; if (c != 13) b.write(c) }; return b.toString("UTF-8") }
        val req = line().split(' '); val h = generateSequence { line().ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val mine = setOf("127.0.0.1:8095", "localhost:8095")
        // solo desde esta misma página: ninguna otra web puede leerla ni tocarla
        val ok = h["host"] in mine && (h["origin"]?.substringAfter("//")?.let { it in mine } ?: (req[0] == "GET")) && h["sec-fetch-site"] !in listOf("cross-site", "same-site")
        val body = ByteArray(h["content-length"]?.toInt()?.takeIf { it < 30_000_000 } ?: 0).also { i.readFully(it) }
        val url = req[1]; val q = url.substringAfter('?', "").split('&').filter { '=' in it }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val path = url.substringBefore('?')
        val (type, out) = if (!ok || path !in listOf("/", "/frame") && req[0] != "POST") "text/plain" to "no".encodeToByteArray() else handle(path, q, body)
        s.getOutputStream().run { write("HTTP/1.1 ${if (ok) if (path == "/frame" && out.isEmpty()) "204 X" else "200 OK" else "403 X"}\r\nContent-Type: $type\r\nContent-Length: ${out.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".encodeToByteArray()); write(out); flush() }
    }
}

private const val PAGE = """<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Mis turnos</title>
<style>body{margin:0;background:#e9e5ee;font:600 15px system-ui;display:flex;flex-direction:column;align-items:center;gap:10px;padding:10px;height:100vh;box-sizing:border-box}
nav{display:flex;gap:6px;flex-wrap:wrap;justify-content:center}button{font:inherit;border:0;border-radius:12px;padding:10px 14px;background:#fff;color:#1b1626;cursor:pointer}button[aria-pressed=true]{background:#1b1626;color:#fff}
img{flex:1;min-height:0;max-width:100%;object-fit:contain;border-radius:28px;touch-action:none;user-select:none;outline:none;cursor:pointer}</style>
<nav><button id="ella" aria-pressed="true">Móvil principal</button><button id="el" aria-pressed="false">Tu móvil</button><button id="back">Atrás</button><button id="dark" aria-pressed="false">Oscuro</button></nav>
<img id="s" alt="Pantalla de la app" draggable="false"><input id="f" type="file" accept="application/pdf" multiple hidden>
<script>
const $=i=>document.getElementById(i),s=$('s'),post=(u,b)=>fetch(u,{method:'POST',body:b}).then(r=>r.text());let q=Promise.resolve(),d=false,mv=null
const send=u=>q=q.then(()=>post(u)).then(t=>{if(t=='pdf')$('f').click()}).catch(()=>{})
const at=(e,a)=>{const r=s.getBoundingClientRect(),k=Math.min(r.width/s.naturalWidth,r.height/s.naturalHeight),w=s.naturalWidth*k,h=s.naturalHeight*k;return '/touch?a='+a+'&x='+((e.clientX-r.left-(r.width-w)/2)/w)+'&y='+((e.clientY-r.top-(r.height-h)/2)/h)}
s.onpointerdown=e=>{d=true;try{s.setPointerCapture(e.pointerId)}catch(_){}send(at(e,0));e.preventDefault()}
s.onpointermove=e=>{if(!d)return;const first=!mv;mv=e;if(first)q=q.then(()=>{const m=mv;mv=null;return m&&d?post(at(m,2)):''}).catch(()=>{})}
s.onpointerup=e=>{if(!d)return;d=false;mv=null;send(at(e,1));setTimeout(()=>send('/state'),120)}
s.onpointercancel=e=>{d=false;send(at(e,3))}
let wheel=0;s.onwheel=e=>{e.preventDefault();if(wheel)return;wheel=1;const g=n=>({clientX:e.clientX,clientY:e.clientY-Math.sign(e.deltaY)*n});send(at(e,0));for(let i=1;i<=6;i++)send(at(g(i*18),2));send(at(g(108),2));send(at(g(108),1)).then(()=>wheel=0)}
onkeydown=e=>{if(e.ctrlKey||e.metaKey||e.target.tagName=='BUTTON')return;if(e.key=='Escape')send('/back');else if(e.key.length==1||e.key=='Backspace'){send('/key?k='+encodeURIComponent(e.key));e.preventDefault()}}
onpaste=e=>{send('/key?k='+encodeURIComponent(e.clipboardData.getData('text')))}
$('back').onclick=()=>send('/back');$('dark').onclick=()=>{const o=$('dark').getAttribute('aria-pressed')!='true';$('dark').setAttribute('aria-pressed',o);send('/dark?on='+(o?1:0))}
for(const w of['ella','el'])$(w).onclick=()=>{for(const x of['ella','el'])$(x).setAttribute('aria-pressed',x==w);send('/who?w='+w)}
$('f').onchange=async()=>{for(const f of $('f').files)await post('/pdf?name='+encodeURIComponent(f.name),f);$('f').value=''}
let full='?full=1';(async function loop(){try{const r=await fetch('/frame'+full);full='';if(r.status==200){const u=URL.createObjectURL(await r.blob()),o=s.src;s.src=u;await s.decode();if(o)URL.revokeObjectURL(o)}else await new Promise(r=>setTimeout(r,40))}catch(e){await new Promise(r=>setTimeout(r,800));full='?full=1'}loop()})()
</script></html>"""
