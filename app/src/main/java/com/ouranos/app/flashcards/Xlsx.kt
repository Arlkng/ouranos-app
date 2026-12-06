package com.ouranos.app.flashcards

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Une feuille Excel : un paquet. Colonne A = recto, colonne B = verso. */
data class Sheet(val name: String, val rows: List<Pair<String, String>>)

/**
 * Lecture et écriture de fichiers Excel (.xlsx) simples, sans bibliothèque externe.
 * Un fichier .xlsx est une archive zip qui contient des fichiers XML.
 */
object Xlsx {
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val MAX_BYTES = 10L * 1024 * 1024

    // ---------- Écriture ----------

    private fun esc(s: String) = buildString {
        s.forEach { c ->
            when {
                c == '&' -> append("&amp;")
                c == '<' -> append("&lt;")
                c == '>' -> append("&gt;")
                c == '"' -> append("&quot;")
                c == '\n' || c == '\t' || c == '\r' -> append(c)
                c < ' ' -> {} // caractères interdits en XML
                else -> append(c)
            }
        }
    }

    private fun sheetName(raw: String, used: MutableSet<String>): String {
        var base = raw.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().trim('\'').ifBlank { "Paquet" }.take(28)
        var name = base
        var i = 2
        while (!used.add(name.lowercase())) { name = "$base ($i)".takeLast(31); i++ }
        return name
    }

    fun write(sheets: List<Sheet>, out: OutputStream) {
        val used = mutableSetOf<String>()
        val names = sheets.map { sheetName(it.name, used) }
        ZipOutputStream(out).use { zip ->
            fun put(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
""" + sheets.indices.joinToString("") {
                    """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
"""
                } + "</Types>",
            )
            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""",
            )
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                    names.mapIndexed { i, n -> """<sheet name="${esc(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") +
                    "</sheets></workbook>",
            )
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                    sheets.indices.joinToString("") {
                        """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>"""
                    } +
                    """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
                    "</Relationships>",
            )
            put(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf></cellXfs>
</styleSheet>""",
            )
            sheets.forEachIndexed { i, sheet ->
                val sb = StringBuilder()
                sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="2" width="50" customWidth="1"/></cols><sheetData>""")
                fun row(r: Int, a: String, b: String, style: Int) {
                    sb.append("<row r=\"$r\">")
                    listOf("A" to a, "B" to b).forEach { (col, v) ->
                        sb.append("<c r=\"$col$r\" t=\"inlineStr\" s=\"$style\"><is><t xml:space=\"preserve\">")
                            .append(esc(v)).append("</t></is></c>")
                    }
                    sb.append("</row>")
                }
                row(1, "Recto", "Verso", 1)
                sheet.rows.forEachIndexed { j, (a, b) -> row(j + 2, a, b, 2) }
                sb.append("</sheetData></worksheet>")
                put("xl/worksheets/sheet${i + 1}.xml", sb.toString())
            }
        }
    }

    // ---------- Lecture ----------

    class BadFile(message: String) : Exception(message)

    private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(bytes.inputStream(), "UTF-8")
    }

    private fun unzip(input: InputStream): Map<String, ByteArray> {
        val files = mutableMapOf<String, ByteArray>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.trimStart('/')
                if (e.isDirectory || !(name.endsWith(".xml") || name.endsWith(".rels"))) continue
                val buf = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                while (true) {
                    val n = zip.read(chunk)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES * 5) throw BadFile("Fichier trop volumineux.")
                    buf.write(chunk, 0, n)
                }
                files[name] = buf.toByteArray()
            }
        }
        return files
    }

    private fun attr(p: XmlPullParser, name: String): String? {
        for (i in 0 until p.attributeCount) {
            val n = p.getAttributeName(i)
            if (n == name || n.endsWith(":$name")) return p.getAttributeValue(i)
        }
        return null
    }

    private fun local(p: XmlPullParser) = p.name.substringAfter(':')

    private fun sharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val out = mutableListOf<String>()
        val p = parser(bytes)
        var cur: StringBuilder? = null
        var inT = false
        var skip = 0 // texte phonétique (rPh) ignoré
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (local(p)) {
                    "si" -> cur = StringBuilder()
                    "rPh" -> skip++
                    "t" -> inT = true
                }
                XmlPullParser.TEXT -> if (inT && skip == 0) cur?.append(p.text)
                XmlPullParser.END_TAG -> when (local(p)) {
                    "si" -> { out.add(cur?.toString() ?: ""); cur = null }
                    "rPh" -> skip--
                    "t" -> inT = false
                }
            }
        }
        return out
    }

    /** Index de colonne (0 = A) d'une référence comme « B12 ». */
    private fun colIndex(ref: String): Int {
        var n = 0
        for (c in ref) { if (c.isLetter()) n = n * 26 + (c.uppercaseChar() - 'A' + 1) else break }
        return n - 1
    }

    private fun readSheet(bytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val p = parser(bytes)
        var row: MutableMap<Int, String>? = null
        var col = 0
        var type = ""
        var value: StringBuilder? = null
        var inText = false
        var nextCol = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (local(p)) {
                    "row" -> { row = mutableMapOf(); nextCol = 0 }
                    "c" -> {
                        col = attr(p, "r")?.let { colIndex(it) }?.takeIf { it >= 0 } ?: nextCol
                        nextCol = col + 1
                        type = attr(p, "t") ?: ""
                        value = StringBuilder()
                    }
                    "v", "t" -> inText = true
                }
                XmlPullParser.TEXT -> if (inText) value?.append(p.text)
                XmlPullParser.END_TAG -> when (local(p)) {
                    "v", "t" -> inText = false
                    "c" -> {
                        val raw = value?.toString() ?: ""
                        val text = when (type) {
                            "s" -> shared.getOrNull(raw.trim().toIntOrNull() ?: -1) ?: ""
                            "b" -> if (raw.trim() == "1") "VRAI" else "FAUX"
                            "", "n" -> raw.toDoubleOrNull()?.let { d ->
                                if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else raw
                            } ?: raw
                            else -> raw
                        }
                        if (col in 0..1) row?.put(col, text)
                        value = null
                    }
                    "row" -> {
                        row?.let { rows.add(listOf(it[0] ?: "", it[1] ?: "")) }
                        row = null
                    }
                }
            }
        }
        return rows
    }

    private fun isHeader(a: String, b: String): Boolean {
        val words = setOf("recto", "verso", "question", "réponse", "reponse", "front", "back", "answer")
        return a.trim().lowercase() in words || b.trim().lowercase() in words
    }

    /** Lit toutes les feuilles du fichier. Chaque feuille non vide devient un paquet. */
    fun read(input: InputStream): List<Sheet> {
        val files = try { unzip(input) } catch (e: BadFile) { throw e } catch (e: Exception) {
            throw BadFile("Ce fichier n'est pas un fichier Excel (.xlsx) valide.")
        }
        val workbook = files["xl/workbook.xml"] ?: throw BadFile("Ce fichier n'est pas un fichier Excel (.xlsx) valide.")
        val shared = sharedStrings(files["xl/sharedStrings.xml"])

        // Liens id -> chemin de la feuille
        val targets = mutableMapOf<String, String>()
        files["xl/_rels/workbook.xml.rels"]?.let { rels ->
            val p = parser(rels)
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && local(p) == "Relationship") {
                    val id = attr(p, "Id") ?: continue
                    val t = attr(p, "Target") ?: continue
                    targets[id] = if (t.startsWith("/")) t.trimStart('/') else "xl/" + t.removePrefix("./")
                }
            }
        }
        val sheets = mutableListOf<Pair<String, String>>()
        val p = parser(workbook)
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && local(p) == "sheet") {
                val name = attr(p, "name") ?: "Paquet"
                val path = attr(p, "id")?.let { targets[it] } ?: "xl/worksheets/sheet${sheets.size + 1}.xml"
                sheets.add(name to path)
            }
        }
        return sheets.mapNotNull { (name, path) ->
            val bytes = files[path] ?: return@mapNotNull null
            var rows = readSheet(bytes, shared)
                .map { (a, b) -> a.trim() to b.trim() }
                .filter { (a, b) -> a.isNotEmpty() || b.isNotEmpty() }
            if (rows.isNotEmpty() && isHeader(rows[0].first, rows[0].second)) rows = rows.drop(1)
            rows = rows.filter { (a, b) -> a.isNotEmpty() && b.isNotEmpty() }
            if (rows.isEmpty()) null else Sheet(name, rows)
        }
    }

    const val MAX_FILE = MAX_BYTES
}
