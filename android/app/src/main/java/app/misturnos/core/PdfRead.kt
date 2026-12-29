package app.misturnos.core

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.InputStream
import java.io.Writer
import kotlin.math.abs

/** Lee el PDF en el propio móvil. No se envía a ningún sitio. */
fun readPdf(input: InputStream, file: String): Doc {
    val pages = try {
        PDDocument.load(input).use { doc -> (1..doc.numberOfPages).map { Glyphs().page(doc, it) } }
    } catch (e: Exception) { throw PdfError("No se puede leer «$file».") }
    return parseDoc(pages, file)
}

private class Glyphs : PDFTextStripper() {
    private val out = mutableListOf<Item>()
    private val sb = StringBuilder()
    private var x = 0f; private var y = 0f; private var end = 0f

    fun page(doc: PDDocument, n: Int): List<Item> {
        startPage = n; endPage = n
        writeText(doc, object : Writer() {
            override fun write(c: CharArray, o: Int, l: Int) {}
            override fun flush() {}
            override fun close() {}
        })
        flush()
        return out.toList()
    }

    /** Junta letras seguidas de la misma línea; un hueco grande empieza otro texto. */
    override fun processTextPosition(p: TextPosition) {
        val m = p.textMatrix
        if (abs(m.shearX) > .01f || abs(m.shearY) > .01f) return // marcas de agua giradas
        val s = p.unicode ?: return
        val em = p.fontSizeInPt.coerceAtLeast(1f)
        val gap = p.xDirAdj - end
        if (sb.isNotEmpty() && (abs(p.yDirAdj - y) > 1f || gap > em * .5f || gap < -em * .5f)) flush()
        if (sb.isEmpty()) { x = p.xDirAdj; y = p.yDirAdj } else if (gap > em * .15f && !sb.endsWith(" ") && s != " ") sb.append(' ')
        sb.append(s); end = p.xDirAdj + p.widthDirAdj
    }
    private fun flush() { if (sb.isNotBlank()) out += Item(sb.toString(), x, y, end - x); sb.clear() }
}
