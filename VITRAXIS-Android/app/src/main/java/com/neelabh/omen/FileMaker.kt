package com.neelabh.omen

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Lets VITRAXIS make PDFs, Word documents, PowerPoint presentations and Excel sheets on the phone, with no extra libraries. */
object FileMaker {
    class Req(val kind: String, val topic: String, val paper: Boolean)
    class Block(val kind: String, val text: String)
    class Doc(val title: String, val blocks: List<Block>)
    class Slide(val title: String, val bullets: List<String>)
    class Sheet(val name: String, val columns: List<String>, val rows: List<List<Any>>)
    class Result(val title: String, val path: String?, val summary: String, val speak: String)

    // ---------------------------------------------------------------- understanding the request
    private val VERB = Regex("^(?:(?:please|kindly|vitraxis|hey vitraxis|can you|could you|would you|will you|i want you to|i need you to)[ ,]+)*(?:make|create|generate|build|prepare|draft|write|produce|export|convert|save|turn|put|give|i need|i want|need|want)\\b")
    private val KINDS = listOf(
        "pdf" to Regex("\\bpdf\\b"),
        "pptx" to Regex("\\b(?:pptx?|ppts|powerpoint|power point|presentations?|slides?|slide deck)\\b"),
        "xlsx" to Regex("\\b(?:xlsx?|excel|spreadsheets?|worksheets?|(?:data|marks|attendance|budget|expense|study|time ?table) sheets?|a sheet|sheet of)\\b"),
        "docx" to Regex("\\b(?:docx?|word document|word file|word doc|ms word|microsoft word|documents?)\\b"))
    private val PAPER = Regex("\\b(?:research paper|review paper|review article|research article|literature review|term paper|scientific paper|journal paper)\\b")
    private val PREP = Regex("\\b(?:on|about|of|for|regarding|covering|explaining|describing|containing|showing|comparing)\\s+(.+)\$")
    private val THIS = Regex("^(?:this|it|that|these|those|the above|above|previous|the previous answer|previous answer|the answer|your answer|last answer|the last answer|our chat|this chat|the chat|this answer|that answer|this content|the content)\\b.*\$")
    private val TRAIL = Regex("(?:[ ,]+(?:and|as|in|into|to)?[ ,]*(?:an?[ ]+)?)(?:pdf|docx?|pptx?|powerpoint|presentation|excel|xlsx|spreadsheet|word(?: document| file| doc)?|ms word|microsoft word)(?:[ ]+(?:file|format|document))?[ .!?]*\$", RegexOption.IGNORE_CASE)

    fun stripFormat(t: String): String = TRAIL.replace(t.trim(), "").trim()

    fun wantsPdf(q: String): Boolean = Regex("\\bpdf\\b").containsMatchIn(q.lowercase())

    fun label(kind: String): String = when (kind) {
        "pdf" -> "PDF"
        "docx" -> "Word document"
        "pptx" -> "presentation"
        else -> "Excel sheet"
    }

    /** Returns what file the person wants, or null when the sentence is not a request to make one. */
    fun parse(q: String): Req? {
        val orig = q.trim()
        val s = orig.lowercase()
        if (s.length < 6 || s.length > 600 || !VERB.containsMatchIn(s)) return null
        var kind = ""
        var kindEnd = 0
        for ((k, rx) in KINDS) {
            val m = rx.find(s)
            if (m != null) { kind = k; kindEnd = m.range.last + 1; break }
        }
        if (kind.isEmpty()) return null
        val pm = PAPER.find(s)
        val isPaper = pm != null && (kind == "pdf" || kind == "docx")
        val from = if (isPaper && pm != null) pm.range.last + 1 else kindEnd
        val start = minOf(from, s.length)
        var topic = ""
        val m2 = PREP.find(s.substring(start))
        if (m2 != null) {
            val g = m2.groups[1]
            if (g != null) topic = if (orig.length == s.length) orig.substring(start + g.range.first, start + g.range.last + 1) else g.value
        }
        topic = stripFormat(topic).trim().trimEnd('.', '?', '!').trim()
        if (THIS.matches(topic.lowercase())) topic = ""
        if (isPaper && topic.isBlank()) return null
        return Req(kind, topic, isPaper)
    }

    // ---------------------------------------------------------------- making the content
    private const val DOC_SYS = "You write complete, accurate, well-structured documents. Return ONLY a JSON object, with no markdown fences and no commentary, in exactly this shape: {\"title\":\"...\",\"sections\":[{\"heading\":\"...\",\"paragraphs\":[\"...\"],\"bullets\":[\"...\"]}]}. Write 4 to 8 sections; each has 1 to 3 paragraphs of 2 to 4 sentences, and bullets only where a list helps. Plain text inside the strings, no markdown symbols. Never invent statistics, citations, quotations or clinical doses. Reply in the user's language (English or Hinglish)."
    private const val SLIDE_SYS = "You design clear presentations. Return ONLY a JSON object, with no markdown fences and no commentary, in exactly this shape: {\"title\":\"...\",\"subtitle\":\"...\",\"slides\":[{\"title\":\"...\",\"bullets\":[\"...\"]}]}. Make 6 to 9 slides after the title slide; each slide has 3 to 5 bullets of at most 14 words and a short title; end with a Summary slide. Plain text only, no markdown symbols. Never invent statistics, citations or clinical doses. Reply in the user's language (English or Hinglish)."
    private const val SHEET_SYS = "You build useful spreadsheets. Return ONLY a JSON object, with no markdown fences and no commentary, in exactly this shape: {\"title\":\"...\",\"sheets\":[{\"name\":\"...\",\"columns\":[\"...\"],\"rows\":[[\"...\",1,2]]}]}. Use JSON numbers for numeric values and put units in the column name. For totals or calculated columns use Excel formulas written as strings, for example \"=SUM(B2:B6)\" or \"=B2*C2\" (row 1 is the header row). At most 40 rows and 12 columns. Use only real, accurate values; if you do not know real data, build a clear template with example rows labelled Example. Never invent clinical doses."

    private fun askJson(key: String, system: String, user: String, maxTokens: Int): JSONObject {
        var wait = 12000L
        for (attempt in 0 until 4) {
            try {
                val msgs = JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", if (attempt % 2 == 0) user else user + "\n\nReturn ONLY valid JSON. No markdown fences, no commentary."))
                val reply = Brain.txt(Brain.chat(key, msgs, null, maxTokens))
                val a = reply.indexOf('{')
                val b = reply.lastIndexOf('}')
                if (a >= 0 && b > a) return JSONObject(reply.substring(a, b + 1))
            } catch (e: org.json.JSONException) {
                // the model sent broken JSON: ask again
            } catch (e: Exception) {
                if (!Regex("rate limit|too large|try again|429", RegexOption.IGNORE_CASE).containsMatchIn(e.message ?: "")) throw e
                Thread.sleep(wait)
                wait = minOf(45000L, wait * 2)
            }
        }
        throw Exception("I could not build that file this time. Please try again")
    }

    private fun titleFrom(q: String, a: String): String {
        val t = q.trim().ifEmpty { a.lines().firstOrNull { it.isNotBlank() } ?: "Document" }
        return t.take(80).replaceFirstChar { it.uppercase() }
    }

    private val HEAD = Regex("^(?:\\d+(?:\\.\\d+)*[.)]?\\s+)?[A-Z][A-Z0-9 ,&/()'’:-]{3,80}\$")
    private val BUL = Regex("^(?:[-•*]\\s+|\\d{1,2}[.)]\\s+)(.+)\$")

    /** Turns an existing answer into a document without asking the AI again. */
    fun docFromText(title: String, text: String): Doc {
        val blocks = mutableListOf<Block>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line == "---") continue
            if (blocks.isEmpty() && line.equals(title, ignoreCase = true)) continue
            val bm = BUL.find(line)
            if (HEAD.matches(line) && line.any { it.isLetter() }) blocks.add(Block("h1", line))
            else if (bm != null) blocks.add(Block("bullet", bm.groupValues[1].trim()))
            else blocks.add(Block("p", line))
        }
        if (blocks.isEmpty()) throw Exception("there is no earlier answer to turn into a file")
        return Doc(title, blocks)
    }

    fun pdfFromText(c: Context, title: String, text: String): String? = try { savePdf(c, docFromText(title, text)) } catch (e: Exception) { null }

    private fun docFromJson(j: JSONObject, topic: String): Doc {
        val title = j.optString("title", topic).ifBlank { topic }
        val blocks = mutableListOf<Block>()
        val secs = j.optJSONArray("sections") ?: JSONArray()
        for (i in 0 until secs.length()) {
            val s = secs.optJSONObject(i) ?: continue
            val h = s.optString("heading", "").trim()
            if (h.isNotEmpty()) blocks.add(Block("h1", h))
            val ps = s.optJSONArray("paragraphs")
            if (ps != null) for (k in 0 until ps.length()) { val t = ps.optString(k, "").trim(); if (t.isNotEmpty()) blocks.add(Block("p", t)) }
            val bs = s.optJSONArray("bullets")
            if (bs != null) for (k in 0 until bs.length()) { val t = bs.optString(k, "").trim(); if (t.isNotEmpty()) blocks.add(Block("bullet", t)) }
        }
        if (blocks.isEmpty()) throw Exception("the document came back empty, please try again")
        blocks.add(Block("note", "Prepared with VITRAXIS. AI-assisted content: please verify facts before use."))
        return Doc(title.take(120), blocks)
    }

    private fun slidesFromJson(j: JSONObject, topic: String): Triple<String, String, List<Slide>> {
        val title = j.optString("title", topic).ifBlank { topic }.take(90)
        val subtitle = j.optString("subtitle", "").trim().take(120)
        val out = mutableListOf<Slide>()
        val arr = j.optJSONArray("slides") ?: JSONArray()
        for (i in 0 until minOf(arr.length(), 12)) {
            val s = arr.optJSONObject(i) ?: continue
            val bj = s.optJSONArray("bullets") ?: JSONArray()
            val bullets = (0 until minOf(bj.length(), 8)).map { bj.optString(it, "").trim().trimStart('•', '-', '*', ' ').take(220) }.filter { it.isNotEmpty() }
            val t = s.optString("title", "").trim().take(90)
            if (t.isNotEmpty() || bullets.isNotEmpty()) out.add(Slide(t.ifEmpty { "Slide " + (i + 1) }, bullets))
        }
        if (out.isEmpty()) throw Exception("the presentation came back empty, please try again")
        return Triple(title, subtitle.ifEmpty { "Prepared with VITRAXIS" }, out)
    }

    private val NUM = Regex("^-?(?:0|[1-9]\\d{0,14})(?:\\.\\d+)?\$")

    private fun cellValue(v: Any?): Any {
        if (v == null || v == JSONObject.NULL) return ""
        if (v is Number) return v.toDouble()
        if (v is Boolean) return if (v) "Yes" else "No"
        val s = v.toString().trim()
        return if (NUM.matches(s)) s.toDouble() else s
    }

    private fun sheetName(raw: String, used: MutableSet<String>): String {
        val base = raw.replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().take(31).ifEmpty { "Sheet" }
        var n = base
        var k = 2
        while (!used.add(n.lowercase())) { val suf = " $k"; n = base.take(31 - suf.length) + suf; k++ }
        return n
    }

    private fun sheetsFromJson(j: JSONObject): Pair<String, List<Sheet>> {
        val out = mutableListOf<Sheet>()
        val used = HashSet<String>()
        val arr = j.optJSONArray("sheets") ?: JSONArray()
        for (i in 0 until minOf(arr.length(), 6)) {
            val s = arr.optJSONObject(i) ?: continue
            val colsJ = s.optJSONArray("columns") ?: continue
            val cols = (0 until minOf(colsJ.length(), 20)).map { colsJ.optString(it, "").ifBlank { "Column " + (it + 1) } }
            val rowsJ = s.optJSONArray("rows") ?: JSONArray()
            val rows = mutableListOf<List<Any>>()
            for (r in 0 until minOf(rowsJ.length(), 300)) {
                val rj = rowsJ.optJSONArray(r) ?: continue
                rows.add((0 until minOf(rj.length(), cols.size)).map { cellValue(rj.opt(it)) })
            }
            out.add(Sheet(sheetName(s.optString("name", "Sheet " + (i + 1)), used), cols, rows))
        }
        if (out.isEmpty()) throw Exception("the sheet came back empty, please try again")
        return Pair(j.optString("title", "Spreadsheet").ifBlank { "Spreadsheet" }.take(80), out)
    }

    fun create(c: Context, key: String, req: Req, last: Pair<String, String>?, onProgress: (String) -> Unit): Result {
        val label = label(req.kind)
        val topic = req.topic
        if (topic.isBlank() && last == null) throw Exception("tell me what the $label should be about, for example: make a presentation on antibiotics")
        val srcQ = last?.first ?: ""
        val srcA = last?.second ?: ""
        val material = if (topic.isNotBlank()) "about: $topic" else "from this text:\n" + srcA.take(6000)
        return when (req.kind) {
            "pdf", "docx" -> {
                val doc = if (topic.isBlank()) docFromText(titleFrom(srcQ, srcA), srcA) else {
                    onProgress("Writing the content")
                    docFromJson(askJson(key, DOC_SYS, "Write a document $material", 2200), topic)
                }
                onProgress("Building the file")
                val path = (if (req.kind == "pdf") savePdf(c, doc) else saveDocx(c, doc)) ?: throw Exception("I could not save the file on this phone")
                val n = doc.blocks.count { it.kind == "h1" }
                Result(doc.title, path, "File ready: " + doc.title + " (" + n + " sections). Open it, share it or save it to Downloads from the card below.", "Your $label is ready.")
            }
            "pptx" -> {
                onProgress("Designing the slides")
                val (title, subtitle, slides) = slidesFromJson(askJson(key, SLIDE_SYS, "Make a presentation $material", 1800), topic.ifBlank { titleFrom(srcQ, srcA) })
                onProgress("Building the file")
                val path = savePptx(c, title, subtitle, slides) ?: throw Exception("I could not save the file on this phone")
                Result(title, path, "File ready: " + title + " (" + (slides.size + 1) + " slides). Open it, share it or save it to Downloads from the card below.", "Your $label is ready.")
            }
            else -> {
                onProgress("Building the table")
                val (title, sheets) = sheetsFromJson(askJson(key, SHEET_SYS, "Make a spreadsheet $material", 2000))
                val path = saveXlsx(c, sheets) ?: throw Exception("I could not save the file on this phone")
                val rows = sheets.sumOf { it.rows.size }
                Result(title, path, "File ready: " + title + " (" + sheets.size + " sheet" + (if (sheets.size > 1) "s" else "") + ", " + rows + " rows). Open it, share it or save it to Downloads from the card below.", "Your $label is ready.")
            }
        }
    }

    // ---------------------------------------------------------------- shared helpers
    private const val XMLH = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006/relationships"
    private val BAD = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")

    private fun esc(s: String) = BAD.replace(s, "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun asset(c: Context, name: String): String = c.assets.open("office/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun outFile(c: Context, title: String, ext: String): File {
        val dir = File(c.filesDir, "papers"); dir.mkdirs()
        val slug = title.replace(Regex("[^A-Za-z0-9 ]"), "").trim().take(40).replace(" ", "_").ifEmpty { "vitraxis_file" }
        return File(dir, slug + "_" + (System.currentTimeMillis() % 100000) + "." + ext)
    }

    // ---------------------------------------------------------------- Word (.docx)
    private fun docPar(kind: String, text0: String): String {
        var size = 24; var bold = false; var jc = "both"; var after = 120; var ind = ""; var text = text0
        when (kind) {
            "title" -> { size = 40; bold = true; jc = "center"; after = 240 }
            "h1" -> { size = 28; bold = true; jc = "left" }
            "h2" -> { size = 24; bold = true; jc = "left"; after = 80 }
            "note" -> { size = 18; jc = "left" }
            "bullet" -> { jc = "left"; after = 60; ind = "<w:ind w:left=\"540\" w:hanging=\"270\"/>"; text = "\u2022\u00A0\u00A0" + text0 }
        }
        return "<w:p><w:pPr><w:spacing w:after=\"$after\" w:line=\"300\" w:lineRule=\"auto\"/>$ind<w:jc w:val=\"$jc\"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii=\"Times New Roman\" w:hAnsi=\"Times New Roman\"/>" +
            (if (bold) "<w:b/>" else "") + "<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">" + esc(text) + "</w:t></w:r></w:p>"
    }

    private fun saveDocx(c: Context, doc: Doc): String? = try {
        val f = outFile(c, doc.title, "docx")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", XMLH + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>")
            put("_rels/.rels", XMLH + "<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
            put("word/document.xml", XMLH + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" + docPar("title", doc.title) + doc.blocks.joinToString("") { docPar(it.kind, it.text) } +
                "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>")
        }
        f.path
    } catch (e: Exception) { null }

    // ---------------------------------------------------------------- PDF (Android's own PdfDocument)
    private const val PW = 595
    private const val PH = 842
    private const val PM = 56

    private class PdfCtx(val pdf: PdfDocument) {
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f
        var n = 0
    }

    private fun newPage(x: PdfCtx) {
        x.page?.let { x.pdf.finishPage(it) }
        x.n += 1
        val p = x.pdf.startPage(PdfDocument.PageInfo.Builder(PW, PH, x.n).create())
        x.page = p
        x.canvas = p.canvas
        x.y = PM.toFloat()
    }

    private fun tp(size: Float, bold: Boolean, color: Int): TextPaint {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = size
        p.color = color
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        return p
    }

    private fun drawText(x: PdfCtx, text: CharSequence, paint: TextPaint, width: Int, before: Float, after: Float) {
        val lay = StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setLineSpacing(2f, 1f).build()
        if (x.y > PM + 1f) x.y += before
        var start = 0
        while (start < lay.lineCount) {
            val avail = PH - PM - x.y
            var end = start
            while (end < lay.lineCount && lay.getLineBottom(end) - lay.getLineTop(start) <= avail) end++
            if (end == start) {
                if (x.y <= PM + 1f) end = start + 1 else { newPage(x); continue }
            }
            val cv = x.canvas ?: return
            val top = lay.getLineTop(start).toFloat()
            val bottom = lay.getLineBottom(end - 1).toFloat()
            cv.save()
            cv.translate(PM.toFloat(), x.y - top)
            cv.clipRect(0f, top, lay.width.toFloat(), bottom)
            lay.draw(cv)
            cv.restore()
            x.y += bottom - top
            start = end
            if (start < lay.lineCount) newPage(x)
        }
        x.y += after
    }

    private fun savePdf(c: Context, doc: Doc): String? = try {
        val pdf = PdfDocument()
        val x = PdfCtx(pdf)
        newPage(x)
        val width = PW - 2 * PM
        val ink = 0xFF14142B.toInt()
        drawText(x, doc.title, tp(22f, true, ink), width, 0f, 6f)
        val rule = Paint()
        rule.color = 0xFF6C7BD8.toInt()
        x.canvas?.drawRect(PM.toFloat(), x.y, PM + 60f, x.y + 3f, rule)
        x.y += 16f
        for (b in doc.blocks) {
            when (b.kind) {
                "h1" -> { if (x.y > PH - PM - 90) newPage(x); drawText(x, b.text, tp(15f, true, ink), width, 12f, 5f) }
                "h2" -> { if (x.y > PH - PM - 90) newPage(x); drawText(x, b.text, tp(12.5f, true, ink), width, 8f, 4f) }
                "bullet" -> {
                    val sp = SpannableString("\u2022  " + b.text)
                    sp.setSpan(LeadingMarginSpan.Standard(0, 14), 0, sp.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    drawText(x, sp, tp(11f, false, 0xFF222233.toInt()), width, 0f, 4f)
                }
                "note" -> drawText(x, b.text, tp(9f, false, 0xFF777777.toInt()), width, 10f, 2f)
                else -> drawText(x, b.text, tp(11f, false, 0xFF222233.toInt()), width, 0f, 7f)
            }
        }
        x.page?.let { pdf.finishPage(it) }
        val f = outFile(c, doc.title, "pdf")
        FileOutputStream(f).use { pdf.writeTo(it) }
        pdf.close()
        f.path
    } catch (e: Exception) { null }

    // ---------------------------------------------------------------- PowerPoint (.pptx)
    private const val NS = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
    private const val GRP = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>"

    private fun pRun(text: String, size: Int, bold: Boolean, color: String): String =
        "<a:r><a:rPr lang=\"en-US\" sz=\"$size\"" + (if (bold) " b=\"1\"" else "") + " dirty=\"0\"><a:solidFill><a:srgbClr val=\"$color\"/></a:solidFill></a:rPr><a:t>" + esc(text) + "</a:t></a:r>"

    private fun pPara(text: String, size: Int, bold: Boolean, color: String, bullet: Boolean, algn: String): String =
        if (bullet) "<a:p><a:pPr marL=\"342900\" indent=\"-342900\" algn=\"$algn\"><a:spcBef><a:spcPts val=\"1000\"/></a:spcBef><a:buClr><a:srgbClr val=\"6C7BD8\"/></a:buClr><a:buFont typeface=\"Arial\"/><a:buChar char=\"&#8226;\"/></a:pPr>" + pRun(text, size, bold, color) + "</a:p>"
        else "<a:p><a:pPr algn=\"$algn\"><a:buNone/></a:pPr>" + pRun(text, size, bold, color) + "</a:p>"

    private fun textBox(id: Int, name: String, x: Int, y: Int, w: Int, h: Int, anchor: String, paras: String): String =
        "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$name\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr><p:txBody><a:bodyPr wrap=\"square\" lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\" anchor=\"$anchor\"><a:normAutofit/></a:bodyPr><a:lstStyle/>$paras</p:txBody></p:sp>"

    private fun rectShape(id: Int, name: String, x: Int, y: Int, w: Int, h: Int, color: String): String =
        "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$name\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:solidFill><a:srgbClr val=\"$color\"/></a:solidFill><a:ln><a:noFill/></a:ln></p:spPr><p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></p:txBody></p:sp>"

    private fun slideXml(bg: String, shapes: String): String =
        XMLH + "<p:sld $NS><p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val=\"$bg\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree>$GRP$shapes</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"

    private fun titleSlide(title: String, subtitle: String): String {
        var s = rectShape(2, "Accent", 914400, 2286000, 1143000, 76200, "6C7BD8")
        s += textBox(3, "Title", 914400, 2500000, 10363200, 1500000, "t", pPara(title, 4400, true, "FFFFFF", false, "l"))
        s += textBox(4, "Subtitle", 914400, 4100000, 10363200, 800000, "t", pPara(subtitle, 2000, false, "A8B8FF", false, "l"))
        s += textBox(5, "Footer", 914400, 6200000, 6000000, 300000, "t", pPara("Made with VITRAXIS", 1200, false, "8A8AA0", false, "l"))
        return slideXml("0E0E1F", s)
    }

    private fun contentSlide(n: Int, title: String, bullets: List<String>): String {
        val total = bullets.sumOf { it.length }
        val sz = if (total > 650 || bullets.size > 7) 1800 else if (total > 420) 2000 else 2400
        var s = rectShape(2, "Bar", 0, 0, 228600, 6858000, "6C7BD8")
        s += textBox(3, "Title", 685800, 457200, 10820400, 1000000, "ctr", pPara(title, 3600, true, "14142B", false, "l"))
        s += textBox(4, "Body", 685800, 1700000, 10820400, 4400000, "t", bullets.joinToString("") { pPara(it, sz, false, "2B2B3C", true, "l") })
        s += textBox(5, "Number", 10800000, 6350000, 800000, 300000, "t", pPara(n.toString(), 1200, false, "8A8AA0", false, "r"))
        return slideXml("F7F7FB", s)
    }

    private fun savePptx(c: Context, title: String, subtitle: String, slides: List<Slide>): String? = try {
        val f = outFile(c, title, "pptx")
        val total = slides.size + 1
        ZipOutputStream(FileOutputStream(f)).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val rels = "<Relationships xmlns=\"$PKG\">"
            val ct = StringBuilder(XMLH + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/><Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/><Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/><Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>")
            for (i in 1..total) ct.append("<Override PartName=\"/ppt/slides/slide$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
            put("[Content_Types].xml", ct.append("</Types>").toString())
            put("_rels/.rels", XMLH + rels + "<Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"ppt/presentation.xml\"/></Relationships>")
            val ids = (1..total).joinToString("") { "<p:sldId id=\"${255 + it}\" r:id=\"rId${it + 1}\"/>" }
            put("ppt/presentation.xml", XMLH + "<p:presentation $NS saveSubsetFonts=\"1\"><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>$ids</p:sldIdLst><p:sldSz cx=\"12192000\" cy=\"6858000\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>")
            val pr = StringBuilder("<Relationship Id=\"rId1\" Type=\"$REL/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/>")
            for (i in 1..total) pr.append("<Relationship Id=\"rId${i + 1}\" Type=\"$REL/slide\" Target=\"slides/slide$i.xml\"/>")
            pr.append("<Relationship Id=\"rId${total + 2}\" Type=\"$REL/theme\" Target=\"theme/theme1.xml\"/>")
            put("ppt/_rels/presentation.xml.rels", XMLH + rels + pr.toString() + "</Relationships>")
            put("ppt/slideMasters/slideMaster1.xml", asset(c, "pptx/slideMaster1.xml"))
            put("ppt/slideMasters/_rels/slideMaster1.xml.rels", XMLH + rels + "<Relationship Id=\"rId1\" Type=\"$REL/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/><Relationship Id=\"rId2\" Type=\"$REL/theme\" Target=\"../theme/theme1.xml\"/></Relationships>")
            put("ppt/slideLayouts/slideLayout1.xml", asset(c, "pptx/slideLayout1.xml"))
            put("ppt/slideLayouts/_rels/slideLayout1.xml.rels", XMLH + rels + "<Relationship Id=\"rId1\" Type=\"$REL/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/></Relationships>")
            put("ppt/theme/theme1.xml", asset(c, "pptx/theme1.xml"))
            val slideRel = XMLH + rels + "<Relationship Id=\"rId1\" Type=\"$REL/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/></Relationships>"
            put("ppt/slides/slide1.xml", titleSlide(title, subtitle))
            put("ppt/slides/_rels/slide1.xml.rels", slideRel)
            slides.forEachIndexed { idx, s ->
                val n = idx + 2
                put("ppt/slides/slide$n.xml", contentSlide(n, s.title, s.bullets))
                put("ppt/slides/_rels/slide$n.xml.rels", slideRel)
            }
        }
        f.path
    } catch (e: Exception) { null }

    // ---------------------------------------------------------------- Excel (.xlsx)
    private val FORMULA_OK = Regex("^=\\s*(?:[A-Za-z]+\\(|\\\$?[A-Z]{1,3}\\\$?\\d+)[A-Za-z0-9_+\\-*/(),.:\$ <>=&\"%]*\$")

    private fun colLetter(index: Int): String {
        var i = index + 1
        val sb = StringBuilder()
        while (i > 0) { val r = (i - 1) % 26; sb.insert(0, 'A' + r); i = (i - 1) / 26 }
        return sb.toString()
    }

    private fun fmtNum(d: Double): String = if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()

    private fun cell(ref: String, v: Any, style: Int): String {
        val st = if (style != 0) " s=\"$style\"" else ""
        if (v is Double) return "<c r=\"$ref\"$st><v>${fmtNum(v)}</v></c>"
        val s = v.toString()
        if (style == 0 && FORMULA_OK.matches(s)) return "<c r=\"$ref\"><f>${esc(s.substring(1))}</f></c>"
        return "<c r=\"$ref\"$st t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(s)}</t></is></c>"
    }

    private fun sheetXml(sh: Sheet, note: String): String {
        val cols = StringBuilder()
        sh.columns.forEachIndexed { ci, name ->
            var mx = name.length
            for (r in sh.rows) if (ci < r.size) { val v = r[ci]; mx = maxOf(mx, if (v is Double) fmtNum(v).length else v.toString().length) }
            val w = maxOf(10, minOf(50, mx + 3))
            cols.append("<col min=\"${ci + 1}\" max=\"${ci + 1}\" width=\"$w\" customWidth=\"1\"/>")
        }
        val data = StringBuilder("<row r=\"1\">")
        sh.columns.forEachIndexed { i, n -> data.append(cell(colLetter(i) + "1", n, 1)) }
        data.append("</row>")
        sh.rows.forEachIndexed { ri, r ->
            val rn = ri + 2
            data.append("<row r=\"$rn\">")
            r.forEachIndexed { ci, v -> data.append(cell(colLetter(ci) + rn, v, 0)) }
            data.append("</row>")
        }
        if (note.isNotEmpty()) {
            val nr = sh.rows.size + 3
            data.append("<row r=\"$nr\">").append(cell("A$nr", note, 2)).append("</row>")
        }
        return XMLH + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetViews><sheetView workbookViewId=\"0\"><pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/></sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/><cols>$cols</cols><sheetData>$data</sheetData></worksheet>"
    }

    private fun saveXlsx(c: Context, sheets: List<Sheet>): String? = try {
        val f = outFile(c, sheets[0].name, "xlsx")
        ZipOutputStream(FileOutputStream(f)).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val ct = StringBuilder(XMLH + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
            for (i in 1..sheets.size) ct.append("<Override PartName=\"/xl/worksheets/sheet$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            put("[Content_Types].xml", ct.append("</Types>").toString())
            put("_rels/.rels", XMLH + "<Relationships xmlns=\"$PKG\"><Relationship Id=\"rId1\" Type=\"$REL/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            val sh = sheets.mapIndexed { i, s -> "<sheet name=\"${esc(s.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("")
            put("xl/workbook.xml", XMLH + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"$REL\"><sheets>$sh</sheets></workbook>")
            val rl = StringBuilder()
            for (i in 1..sheets.size) rl.append("<Relationship Id=\"rId$i\" Type=\"$REL/worksheet\" Target=\"worksheets/sheet$i.xml\"/>")
            rl.append("<Relationship Id=\"rId${sheets.size + 1}\" Type=\"$REL/styles\" Target=\"styles.xml\"/>")
            put("xl/_rels/workbook.xml.rels", XMLH + "<Relationships xmlns=\"$PKG\">" + rl.toString() + "</Relationships>")
            put("xl/styles.xml", asset(c, "xlsx/styles.xml"))
            sheets.forEachIndexed { i, s -> put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s, if (i == 0) "Prepared with VITRAXIS (AI-assisted). Verify values before use." else "")) }
        }
        f.path
    } catch (e: Exception) { null }
}
