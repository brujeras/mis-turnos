package app.misturnos

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.AtomicFile
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.misturnos.core.*
import app.misturnos.ui.App
import app.misturnos.ui.TurnosTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File

class TurnosApp : Application() {
    val store by lazy { Store(File(filesDir, "turnos.json")) }
    /** Sin google-services.json no hay nube y la app funciona igual, solo en este móvil. */
    val cloud: Cloud? by lazy { if (FirebaseApp.getApps(this).isEmpty()) null else FireCloud(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance()) }
    override fun onCreate() { super.onCreate(); PDFBoxResourceLoader.init(this) }
}

class LinkFiles(private val dir: File) : LinkStore {
    private inline fun <reified T> get(n: String): T? = runCatching { json.decodeFromString<T>(AtomicFile(File(dir, n)).readFully().decodeToString()) }.getOrNull()
    private inline fun <reified T> put(n: String, v: T?) {
        val f = AtomicFile(File(dir, n)); if (v == null) return f.delete()
        val o = f.startWrite(); try { o.write(json.encodeToString(v).encodeToByteArray()); f.finishWrite(o) } catch (e: Exception) { f.failWrite(o); Log.e("Turnos", "No se ha podido guardar", e) }
    }
    override fun link(): Link? = get("enlace.json")
    override fun link(l: Link?) = put("enlace.json", l)
    override fun remote(): Shared? = get("compartido.json")
    override fun remote(s: Shared?) = put("compartido.json", s)
}

/** Guarda todo en un archivo privado de la app. Solo se escribe el último estado. */
class Store(file: File) {
    private val f = AtomicFile(file)
    private val queue = Channel<State>(Channel.CONFLATED)
    init { CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { for (s in queue) runCatching { write(s) }.onFailure { Log.e("Turnos", "No se ha podido guardar", it) } } }

    fun read(): State = if (!f.baseFile.exists()) State() else try { json.decodeFromString(f.readFully().decodeToString()) } catch (e: Exception) {
        // no pisar nunca unos datos que no se entienden
        Log.e("Turnos", "Datos ilegibles", e); f.baseFile.copyTo(File(f.baseFile.path + ".roto"), overwrite = true); State()
    }
    fun write(s: State) {
        val o = f.startWrite()
        try { o.write(json.encodeToString(State.serializer(), s).encodeToByteArray()); f.finishWrite(o) } catch (e: Exception) { f.failWrite(o); throw e }
    }
    fun save(s: State) { queue.trySend(s) }
}

class MainModel(private val app: Application) : AndroidViewModel(app) {
    private val store = (app as TurnosApp).store
    val ctl = Controller(store.read(), store::save, sync = Sync((app as TurnosApp).cloud, viewModelScope, LinkFiles(app.filesDir), Build.MODEL ?: "Móvil"))

    fun read(uris: List<Uri>) {
        if (uris.isEmpty() || ctl.reading) return
        ctl.reading = true
        viewModelScope.launch {
            val docs = mutableListOf<Doc>(); val bad = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (u in uris) try {
                    val n = name(u)
                    docs += (app.contentResolver.openInputStream(u) ?: throw PdfError("No se puede abrir «$n».")).use { readPdf(it, n) }
                } catch (e: PdfError) { bad += e.message!! } catch (e: Exception) { Log.w("Turnos", "PDF", e); bad += "No se puede abrir ese archivo." }
            }
            ctl.reading = false
            ctl.received(docs, bad)
        }
    }
    private fun name(u: Uri) = runCatching {
        app.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "el PDF"
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<MainModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incoming(intent)
        setContent {
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { model.read(it) }
            TurnosTheme { App(model.ctl) { picker.launch(arrayOf("application/pdf")) } }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); incoming(intent) }
    override fun onResume() { super.onResume(); model.ctl.tick() }

    /** PDF compartidos desde WhatsApp, el correo o el gestor de archivos. */
    private fun incoming(i: Intent) = model.read(when (i.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        Intent.ACTION_VIEW -> listOfNotNull(i.data)
        else -> emptyList()
    }.filter { it.scheme == "content" })
}
