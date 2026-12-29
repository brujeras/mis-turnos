package app.misturnos.ui

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.misturnos.*
import app.misturnos.core.Perms
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun ShareSettings(ctl: Controller) {
    val s = ctl.sync ?: return
    if (!s.available) return
    H2("Compartir con otro móvil", Modifier.padding(top = 10.dp))
    if (s.link == null) {
        Mute("El otro móvil verá tus turnos y los cambios, pero no podrá tocarlos.")
        Big(if (s.busy) "Preparando…" else "Compartir mis turnos", alt = true) { s.pair() }
        Link("Ver los turnos de otro móvil") { ctl.sheet = Sheet.Join }
        return
    }
    if (s.devices.isEmpty()) Mute("Aún no hay ningún móvil emparejado.") else Mute("Toca un móvil para elegir qué puede ver.")
    for (d in s.devices) Row(Modifier.fillMaxWidth().press(16.dp) { ctl.sheet = Sheet.Device(d.share.space, d.who.id) }.background(C.soft).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(d.who.name, w = W8); Mute("Ve " + seen(d.share.can)) }
        T("Permisos", w = W8, deco = TextDecoration.Underline)
    }
    Big(if (s.busy) "Un momento…" else "Añadir otro móvil", alt = true) { s.pair() }
    Link(if (s.devices.size > 1) "Dejar de compartir con todos" else "Dejar de compartir") { s.stop() }
}
private fun seen(p: Perms) = listOfNotNull("hoy", "mes".takeIf { p.month }, "año".takeIf { p.year }, "reparto".takeIf { p.fair }, "nómina".takeIf { p.pay }).let { if (it.size == 1) "solo hoy" else it.dropLast(1).joinToString(", ") + " y " + it.last() }

/** Lo que el dueño deja ver en un móvil. Cada cambio llega al momento. */
@Composable
fun DeviceSheet(ctl: Controller, x: Sheet.Device) {
    val s = ctl.sync ?: return
    val d = s.devices.find { it.share.space == x.space && it.who.id == x.id }
    SheetTop(d?.who?.name ?: "Móvil") { ctl.sheet = Sheet.Settings }
    if (d == null) { T("Este móvil ya no está emparejado."); return }
    val p = d.share.can
    T("Qué puede ver. Nunca podrá cambiar nada.")
    @Composable fun option(t: String, x: String, on: Boolean, f: ((Boolean) -> Unit)?) {
        Row(Modifier.fillMaxWidth().then(if (f != null) Modifier.toggleable(on, role = Role.Switch, onValueChange = f) else Modifier).padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(t, w = W8); Mute(x) }
            if (f != null) Switch(on, null) else T("Siempre", w = W6, color = C.mute)
        }
        Line()
    }
    option("Hoy", "Lo que te toca hoy y los 6 días siguientes", true, null)
    option("Mes", "El calendario del mes", p.month) { s.allow(x.space, p.copy(month = it)) }
    option("Año", "Horas trabajadas, complementarias y nocturnas, sin euros", p.year) { s.allow(x.space, p.copy(year = it)) }
    option("Reparto", "En qué puesto quedas frente a tus compañeros, sin nombres", p.fair) { s.allow(x.space, p.copy(fair = it)) }
    option("Nómina", "Lo que cobras, con todo el desglose", p.pay) { s.allow(x.space, p.copy(pay = it)) }
    var sure by remember { mutableStateOf(false) }
    Big(if (s.busy) "Un momento…" else if (sure) "Toca otra vez para quitarlo" else "Quitar este móvil", Modifier.padding(top = 8.dp), alt = true) { if (sure) s.remove(d) else sure = true }
}

@Composable
fun ViewerSettings(ctl: Controller) {
    H2("Este móvil solo mira"); T("Ves los turnos de ${nice(ctl.state.me.orEmpty())}. Los cambios llegan solos.")
    Mute("Qué pantallas ves se decide en el otro móvil: Ajustes, y tocar este móvil en la lista.")
    Big(if (ctl.sync?.busy == true) "Un momento…" else "Dejar de verlos", alt = true) { ctl.sync?.stop() }
    Mute("Si tenías turnos guardados en este móvil, volverán a aparecer.")
}

@Composable
fun PairSheet(ctl: Controller) {
    val i = ctl.sync?.invite; val ctx = LocalContext.current
    SheetTop("Emparejar") { ctl.sync?.closePair(); ctl.sheet = null }
    if (i == null) return
    T("En el otro móvil, abre Mis turnos, toca «Ver los turnos de otro móvil» y escanea este código.")
    Qr(i.toString(), Modifier.align240())
    Mute("Vale una hora y para un solo móvil. No lo cierres hasta que se empareje.")
    Big("Enviar el código por mensaje", alt = true) {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Para ver mis turnos, copia este mensaje y pégalo en la app Mis turnos:\n$i"), null))
    }
}
private fun Modifier.align240() = fillMaxWidth().wrapContentWidth().size(250.dp)

@Composable
private fun Qr(text: String, m: Modifier) {
    val q = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    Canvas(m.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(18.dp).semantics { contentDescription = "Código QR para emparejar" }) {
        val u = size.width / q.width
        for (y in 0 until q.height) for (x in 0 until q.width) if (q[x, y]) drawRect(Ink, Offset(x * u, y * u), Size(u + .5f, u + .5f))
    }
}

@Composable
fun JoinSheet(ctl: Controller) {
    val ctx = LocalContext.current; var t by remember { mutableStateOf("") }; val s = ctl.sync ?: return
    SheetTop("Ver otro móvil") { ctl.sheet = null }
    T("En el móvil que añade los turnos: Ajustes, «Compartir mis turnos». Después escanea su código.")
    Big(if (s.busy) "Emparejando…" else "Escanear código") {
        val o = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(ctx, o).startScan().addOnSuccessListener { s.join(it.rawValue.orEmpty()) }
            .addOnFailureListener { ctl.notice = Notice("No se puede abrir la cámara. Pega el código del mensaje.") }
    }
    Field(t, "O pega aquí el mensaje") { t = it }
    if (t.isNotBlank()) Big("Emparejar", alt = true) { s.join(t) }
}
