package app.misturnos

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Compartir un PDF real con la app, guardarlo y volver a abrirla. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w360dp-h780dp-xhdpi")
class ShareTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test fun compartirGuardarYReabrir() {
        val dir = System.getProperty("pdfs").orEmpty(); assumeTrue(dir.isNotEmpty())
        val pdf = File(dir).listFiles { f -> f.name.contains("semana", true) }!!.minBy { it.name.lowercase() }
        val me = System.getProperty("yo")!!
        val uri = Uri.parse("content://whatsapp/turnos.pdf")
        shadowOf(ctx.contentResolver).registerInputStreamSupplier(uri) { pdf.inputStream() }
        val send = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
        ActivityScenario.launch<MainActivity>(send).use {
            rule.waitUntil(20_000) { rule.onAllNodesWithText("¿Quién eres?").fetchSemanticsNodes().isNotEmpty() }
            rule.onNode(hasSetTextAction()).performTextInput(me)
            rule.onAllNodesWithText(nice(me)).onFirst().performClick()
            rule.onNodeWithText("Guardar mis turnos").performClick()
            rule.onNodeWithText("Mes").assertIsDisplayed()
        }
        val f = File(ctx.filesDir, "turnos.json")
        rule.waitUntil(5_000) { f.exists() && f.length() > 100 }
        val s = Store(f).read()
        assertEquals(me, s.me); assertEquals(1, s.weeks.size)
        ActivityScenario.launch(MainActivity::class.java).use { rule.onNodeWithText("Hola, ${nice(me).substringBefore(' ')}").assertExists() }
    }
}
