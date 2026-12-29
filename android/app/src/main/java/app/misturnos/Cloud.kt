package app.misturnos

import app.misturnos.core.Invite
import app.misturnos.core.Member
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom

class Ended : Exception()

interface Cloud {
    suspend fun create(data: String): String
    /** Se puede llamar sin conexión: se envía al volver. */
    fun push(space: String, data: String, failed: (Exception) -> Unit)
    suspend fun invite(space: String): Invite
    suspend fun cancel(i: Invite)
    fun members(space: String): Flow<List<Member>>
    suspend fun remove(space: String, id: String)
    suspend fun join(i: Invite, name: String)
    /** Cada cambio del otro móvil. Lanza [Ended] si se ha dejado de compartir. */
    fun watch(space: String): Flow<String>
    suspend fun leave(space: String)
    fun forget()
    suspend fun destroy(space: String)
}

/** Firestore con cuentas anónimas: nadie tiene que registrarse. */
class FireCloud(private val auth: FirebaseAuth, private val db: FirebaseFirestore) : Cloud {
    private suspend fun <T> online(f: suspend () -> T): T = withTimeout(20_000) { f() }
    private suspend fun uid() = (auth.currentUser ?: auth.signInAnonymously().await().user!!).uid
    private fun space(s: String) = db.collection("spaces").document(s)
    private fun body(data: String) = mapOf("owner" to auth.currentUser!!.uid, "data" to data, "at" to FieldValue.serverTimestamp())

    override suspend fun create(data: String) = online { uid(); db.collection("spaces").document().also { it.set(body(data)).await() }.id }
    override fun push(space: String, data: String, failed: (Exception) -> Unit) {
        if (auth.currentUser == null) return failed(IllegalStateException("sin cuenta"))
        space(space).update(body(data)).addOnFailureListener(failed)
    }
    override suspend fun invite(space: String) = online {
        val abc = ('a'..'z') + ('0'..'9'); val r = SecureRandom()
        val i = Invite(space, String(CharArray(26) { abc[r.nextInt(abc.size)] }))
        space(space).collection("invites").document(i.code).set(mapOf("expires" to Timestamp(System.currentTimeMillis() / 1000 + 3600, 0))).await()
        i
    }
    override suspend fun cancel(i: Invite) { online { space(i.space).collection("invites").document(i.code).delete().await() } }
    override fun members(space: String) = callbackFlow {
        val r = space(space).collection("members").addSnapshotListener { s, e ->
            if (e != null) close(e) else trySend(s!!.documents.map { Member(it.id, it.getString("name").orEmpty()) })
        }
        awaitClose { r.remove() }
    }
    override suspend fun remove(space: String, id: String) { 
        online { db.batch().update(space(space), mapOf("blocked" to FieldValue.arrayUnion(id), "at" to FieldValue.serverTimestamp()))
            .delete(space(space).collection("members").document(id)).commit().await() }
    }
    override suspend fun join(i: Invite, name: String) {
        online { space(i.space).collection("members").document(uid()).set(mapOf("name" to name.take(60), "code" to i.code, "at" to FieldValue.serverTimestamp())).await() }
    }
    override fun watch(space: String) = callbackFlow {
        fun ended(e: FirebaseFirestoreException) = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED || e.code == FirebaseFirestoreException.Code.NOT_FOUND) Ended() else e
        val me = space(space).collection("members").document(uid()).addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            if (e != null) close(ended(e)) else if (!s!!.exists() && !s.metadata.isFromCache) close(Ended())
        }
        val r = space(space).addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            when {
                e != null -> close(ended(e))
                s!!.exists() -> trySend(s.getString("data")!!)
                !s.metadata.isFromCache -> close(Ended())
            }
        }
        awaitClose { r.remove(); me.remove() }
    }
    /** Una cuenta nueva la próxima vez: la anterior puede estar bloqueada. */
    override fun forget() = auth.signOut()
    override suspend fun leave(space: String) { online { space(space).collection("members").document(uid()).delete().await() } }
    override suspend fun destroy(space: String) {
        online {
            for (d in space(space).collection("members").get().await().documents) d.reference.delete().await()
            space(space).delete().await()
        }
    }
}
