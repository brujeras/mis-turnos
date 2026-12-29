package app.misturnos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.misturnos.core.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

interface LinkStore { fun link(): Link?; fun link(l: Link?); fun remote(): Shared?; fun remote(s: Shared?) }

/** Une [Controller] con la nube: envía a cada móvil lo que el dueño le deja ver y trae lo compartido al lector. */
class Sync(private val cloud: Cloud?, private val scope: CoroutineScope, private val store: LinkStore, private val device: String) {
    val available get() = cloud != null
    var link by mutableStateOf(store.link()); private set
    /** Móviles de cada copia; falta la copia mientras no se sepa. */
    private var members by mutableStateOf<Map<String, List<Member>>>(emptyMap())
    val devices get() = link?.all.orEmpty().flatMap { s -> members[s.space].orEmpty().map { Device(s, it) } }
    var invite by mutableStateOf<Invite?>(null); private set
    var busy by mutableStateOf(false); private set
    val viewer get() = link?.owner == false
    private lateinit var ctl: Controller
    private val jobs = HashMap<String, Job>()
    private val sent = HashMap<String, String>()

    fun attach(c: Controller) { ctl = c; if (viewer) c.show(store.remote()); listen() }

    private fun set(l: Link?) { link = l; store.link(l) }
    private fun set(shares: List<Share>) = set(if (shares.isEmpty()) null else Link(owner = true, shares = shares))
    private fun pack(s: State, can: Perms) = json.encodeToString(Shared.serializer(), s.toShare(can))
    /** Cada vez que cambia algo en el móvil que añade turnos. */
    fun changed(s: State) {
        for (c in link?.all.orEmpty()) {
            val data = pack(s, c.can)
            if (data == sent[c.space]) continue
            sent[c.space] = data
            cloud?.push(c.space, data) { if (sent.remove(c.space) != null) ctl.notice = Notice("No se han podido compartir los cambios. Se guardan en este móvil.") }
        }
    }
    private fun listen() {
        val l = link ?: return; val c = cloud ?: return
        if (l.owner) { changed(ctl.own); for (s in l.all) listen(s.space); return }
        jobs.remove(l.space)?.cancel()
        jobs[l.space] = scope.launch { retry { c.watch(l.space).collect { t ->
            val s = json.decodeFromString(Shared.serializer(), t)
            if (s != store.remote()) store.remote(s)
            ctl.show(s)
        } } }
    }
    private fun listen(space: String) {
        val c = cloud ?: return
        jobs.remove(space)?.cancel()
        jobs[space] = scope.launch { retry { c.members(space).collect { m ->
            val old = members[space].orEmpty()
            members = members + (space to m)
            val i = invite?.takeIf { it.space == space }; val new = m.find { x -> old.none { it.id == x.id } }
            if (i != null && new != null) {
                invite = null; scope.launch { runCatching { c.cancel(i) } }
                if (ctl.sheet == Sheet.Pair) ctl.sheet = Sheet.Device(space, new.id)
                ctl.notice = Notice("Listo: ${new.name} ya ve tus turnos")
            }
        } } }
    }
    private fun forget(space: String) {
        jobs.remove(space)?.cancel(); members = members - space; sent -= space
        set(link!!.all.filter { it.space != space })
    }
    private suspend fun retry(f: suspend () -> Unit) {
        while (true) {
            try { f(); return } catch (e: CancellationException) { throw e }
            catch (e: Ended) { stopViewing(); ctl.notice = Notice("Ese móvil ha dejado de compartir sus turnos."); return }
            catch (e: Exception) { delay(30_000) }
        }
    }
    private fun stopViewing() { set(null); store.remote(null); ctl.show(null); cloud?.forget() }

    private fun act(f: suspend (Cloud) -> Unit) {
        val c = cloud ?: return
        if (busy) return
        busy = true
        scope.launch {
            try { f(c) } catch (e: Exception) {
                if (e is CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                ctl.notice = Notice(if (denied) "Ese código ya no vale. Pide uno nuevo." else "No se ha podido conectar. Comprueba internet e inténtalo otra vez.")
            } finally { busy = false }
        }
    }
    /** Prepara un QR. Cada móvil estrena copia, para que tenga sus propios permisos. */
    fun pair() = act { c ->
        invite = null
        val all = link?.all.orEmpty(); val free = all.find { members[it.space]?.isEmpty() == true }
        val space = if (free != null) free.space.also { allow(it, Perms()) }
            else c.create(pack(ctl.own, Perms())).also { set(all + Share(it)); listen(it) }
        invite = c.invite(space); ctl.sheet = Sheet.Pair
    }
    fun closePair() { val i = invite ?: return; invite = null; scope.launch { runCatching { cloud?.cancel(i) } } }
    fun allow(space: String, can: Perms) { set(link!!.all.map { if (it.space == space) it.copy(can = can) else it }); changed(ctl.own) }
    fun remove(d: Device) = act { c ->
        val s = d.share.space
        // una copia antigua puede tener varios móviles: los demás siguen
        if (members[s].orEmpty().size > 1) c.remove(s, d.who.id) else { c.destroy(s); forget(s) }
        if (ctl.sheet is Sheet.Device) ctl.sheet = Sheet.Settings
    }
    fun join(text: String) {
        val i = Invite.parse(text) ?: run { ctl.notice = Notice("Ese código no es de Mis turnos."); return }
        act { c -> c.join(i, device); set(Link(i.space, false)); ctl.sheet = null; ctl.show(null); listen() }
    }
    fun stop() = act { c ->
        val l = link ?: return@act
        if (l.owner) for (s in l.all) { c.destroy(s.space); forget(s.space) }
        else { jobs.remove(l.space)?.cancel(); runCatching { c.leave(l.space) }; stopViewing() }
        ctl.sheet = null
    }
}
