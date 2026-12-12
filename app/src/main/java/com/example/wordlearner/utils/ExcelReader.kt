package com.example.wordlearner.utils

import com.example.wordlearner.models.Word
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import android.util.Xml

object ExcelReader {
    fun read(input: InputStream): List<Word> {
        val files = mutableMapOf<String, ByteArray>()
        var total = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "xl/sharedStrings.xml" || entry.name == "xl/workbook.xml" ||
                    entry.name == "xl/_rels/workbook.xml.rels" || entry.name.startsWith("xl/worksheets/")) {
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = zip.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= 16 * 1024 * 1024) { "Файл слишком большой" }
                        out.write(buffer, 0, n)
                    }
                    files[entry.name] = out.toByteArray()
                }
                zip.closeEntry()
            }
        }
        fun parse(bytes: ByteArray, event: (XmlPullParser) -> Unit) {
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            p.setInput(bytes.inputStream(), null)
            while (p.eventType != XmlPullParser.END_DOCUMENT) {
                event(p)
                p.next()
            }
        }
        val shared = mutableListOf<String>()
        files["xl/sharedStrings.xml"]?.let { bytes ->
            var value = StringBuilder()
            parse(bytes) { p ->
                if (p.eventType == XmlPullParser.START_TAG && p.name == "si") value = StringBuilder()
                if (p.eventType == XmlPullParser.START_TAG && p.name == "t") value.append(p.nextText())
                if (p.eventType == XmlPullParser.END_TAG && p.name == "si") shared.add(value.toString())
            }
        }
        var sheetId: String? = null
        files["xl/workbook.xml"]?.let { bytes -> parse(bytes) { p ->
            if (sheetId == null && p.eventType == XmlPullParser.START_TAG && p.name == "sheet")
                sheetId = p.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
        } }
        var target: String? = null
        files["xl/_rels/workbook.xml.rels"]?.let { bytes -> parse(bytes) { p ->
            if (p.eventType == XmlPullParser.START_TAG && p.name == "Relationship" && p.getAttributeValue(null, "Id") == sheetId)
                target = p.getAttributeValue(null, "Target")
        } }
        val path = target?.let { if (it.startsWith("/")) it.trimStart('/') else "xl/$it" } ?: "xl/worksheets/sheet1.xml"
        val sheet = files[path] ?: error("Не найден первый лист Excel")
        val result = mutableListOf<Word>()
        var a = ""
        var b = ""
        var column = ""
        var type = ""
        var value = StringBuilder()
        var first = true
        parse(sheet) { p ->
            if (p.eventType == XmlPullParser.START_TAG) when (p.name) {
                "row" -> { a = ""; b = "" }
                "c" -> {
                    column = (p.getAttributeValue(null, "r") ?: "").takeWhile { it.isLetter() }
                    type = p.getAttributeValue(null, "t") ?: ""
                    value = StringBuilder()
                }
                "v", "t" -> value.append(p.nextText())
            }
            if (p.eventType == XmlPullParser.END_TAG) when (p.name) {
                "c" -> {
                    val raw = value.toString()
                    val text = if (type == "s") shared.getOrNull(raw.toIntOrNull() ?: -1) ?: "" else raw
                    if (column == "A") a = text.trim()
                    if (column == "B") b = text.trim()
                }
                "row" -> if (a.isNotBlank() && b.isNotBlank()) {
                    val header = first && a.lowercase() in listOf("english", "английский", "английское слово") &&
                        b.lowercase() in listOf("russian", "русский", "русское слово", "перевод")
                    first = false
                    if (!header) {
                        require(!a.contains("|") && !b.contains("|")) { "Недопустимый символ |" }
                        result.add(Word(a, b))
                    }
                }
            }
        }
        return result
    }
}
