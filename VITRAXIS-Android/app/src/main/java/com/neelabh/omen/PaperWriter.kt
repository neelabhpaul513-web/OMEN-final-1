package com.neelabh.omen

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a complete research / review paper on any topic.
 * Sources: PubMed (several targeted queries), ClinicalTrials.gov, openFDA, DailyMed, PubChem and ChEMBL.
 * Each section is written separately from numbered sources, then checked for citations and saved as an editable Word file.
 */
object PaperWriter {
    const val MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    class Result(val title: String, val text: String, val refs: List<Pair<String, String>>, val docx: String?, val abstractText: String, val sections: Int)
    private class B(val kind: String, val text: String)

    private val REQ = Regex("^(?:please\\s+)?(?:write|make|create|generate|draft|prepare|compose)\\s+(?:me\\s+)?(?:a\\s+|an\\s+|the\\s+)?(?:(?:full|complete|detailed|proper|short|brief|long|comprehensive|scientific|academic)\\s+)*(?:research\\s+paper|review\\s+paper|review\\s+article|research\\s+article|literature\\s+review|term\\s+paper|scientific\\s+paper|journal\\s+paper|paper)\\s+(?:on|about|of|for|regarding)\\s+(.+)")

    fun isRequest(l: String): Boolean = REQ.containsMatchIn(l.trim())

    fun topicOf(q: String): String? {
        val s = q.trim(); val m = REQ.find(s.lowercase()) ?: return null
        val g = m.groups[1] ?: return null
        return s.substring(g.range.first, minOf(s.length, g.range.last + 1)).trim().trimEnd('.', '?', '!')
    }

    fun scaleFor(q: String): Double = if (Regex("detailed|long|comprehensive|complete|full").containsMatchIn(q.lowercase())) 1.4 else if (Regex("short|brief").containsMatchIn(q.lowercase())) 0.7 else 1.0

    private const val SYS = "You are an academic writer producing one section of a scientific research paper for a B.Pharm student. Use formal third-person academic prose in full paragraphs, with no bullet lists and no markdown symbols. Use ONLY the numbered SOURCES for factual statements and end every such sentence with a citation like [3] or [2][5]. Never invent data, numbers, studies, doses or quotations. If the sources are thin on something, say so plainly instead of guessing."

    private fun ask(key: String, user: String, maxTokens: Int): String {
        var wait = 15000L
        for (i in 0 until 5) {
            try {
                val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", SYS)).put(JSONObject().put("role", "user").put("content", user))
                val out = Brain.clean(Brain.txt(Brain.chat(key, msgs, null, maxTokens)))
                Thread.sleep(2500)
                return out
            } catch (e: Exception) {
                if (!Regex("rate limit|too large|try again|tokens|413|429", RegexOption.IGNORE_CASE).containsMatchIn(e.message ?: "")) throw e
                Thread.sleep(wait); wait = minOf(60000L, wait * 2)
            }
        }
        throw Exception("AI service rate limit reached. Please try again in a few minutes")
    }

    fun write(c: Context, key: String, topic: String, scale: Double, onProgress: (String) -> Unit): Result {
        val date = Pharma.today()
        onProgress("Collecting sources")
        val g = Pharma.gather(key, topic) { name, _ -> onProgress("Collected $name") }
        onProgress("Finding more papers")
        val extra = try { Pharma.morePapers(topic, g.pq, g.papers) } catch (e: Exception) { emptyList() }
        val ev = Pharma.evidence(g, extra, 420, 1500)
        if (ev.isEmpty()) throw Exception("no sources could be retrieved for this topic. Check your internet connection and try again")
        val n = ev.size
        val papers = g.papers + extra.filter { e -> g.papers.none { it.pmid == e.pmid } }

        fun pick(vararg kinds: String, limit: Int = 8, chars: Int = 6500): String {
            val sb = StringBuilder(); var k = 0
            for (e in ev) {
                if (e.kind in kinds && k < limit) {
                    val t = "[" + e.n + "] " + e.text + "\n\n"
                    if (sb.length + t.length > chars) break
                    sb.append(t); k++
                }
            }
            return sb.toString()
        }
        val words = { w: Int -> (w * scale).toInt() }
        val parts = LinkedHashMap<String, String>()
        var step = 0
        fun section(heading: String, instruction: String, ctx: String, w: Int) {
            step++; onProgress("Writing section $step of 8: " + heading.substringAfter(" "))
            parts[heading] = try {
                val text = ask(key, "TOPIC: $topic\nSECTION: $heading\nINSTRUCTION: $instruction Write about ${words(w)} words.\n\nSOURCES:\n$ctx\nWrite the section now. Do not repeat the heading.", (words(w) * 2 + 120).coerceAtMost(1500))
                Pharma.checkCitations(text, n).first
            } catch (e: Exception) { "[This section could not be written: " + (e.message ?: "error") + "]" }
        }
        section("1. INTRODUCTION", "Introduce the topic, why it matters clinically and pharmaceutically, the knowledge gap, and the aim of this review.", pick("paper", "label", "mol", limit = 6), 280)
        section("2. BACKGROUND AND PHARMACOLOGY", "Describe the chemistry, pharmacology, mechanism, targets and pharmacokinetic or ADMET characteristics that the sources support.", pick("mol", "chembl", "label", "paper", limit = 5), 280)
        section("4.1 CLINICAL AND EXPERIMENTAL EVIDENCE", "Summarise the key studies, grouped by theme: design, population, interventions and main outcomes, noting the study type of each.", pick("paper", limit = 14, chars = 8500), 380)
        section("4.2 CLINICAL TRIAL LANDSCAPE", "Describe the registered trials: phases, status, enrolment, sponsors and any posted results.", pick("trial"), 220)
        section("4.3 SAFETY, LABELLING AND REGULATORY STATUS", "Summarise indications, contraindications, warnings, adverse reactions and interactions from the labelling, and note the official label sources.", pick("label", "dm"), 250)
        section("5. DISCUSSION", "Integrate the findings, discuss clinical significance and consistency across studies, mechanisms, and implications for pharmacy practice.", pick("paper", "trial", "label", limit = 14, chars = 7000), 350)
        section("6. LIMITATIONS AND FUTURE DIRECTIONS", "State the limitations of this review (abstracts only, limited databases, no meta-analysis) and the evidence gaps and research directions suggested by the sources.", ev.joinToString("\n") { "[" + it.n + "] " + it.label.take(110) }, 180)
        val brief = parts.entries.joinToString("\n\n") { it.key + "\n" + it.value.take(350) }
        section("7. CONCLUSION", "Give a concise, well-supported conclusion and one practical recommendation, without introducing new facts.", brief, 150)

        onProgress("Writing the abstract")
        val abstractText = try {
            ask(key, "TOPIC: $topic\nWrite a structured abstract (Background, Objective, Methods, Results, Conclusion) of about ${words(200)} words for this paper. Methods: literature review of PubMed (${papers.size} records), ClinicalTrials.gov (${g.trials.size} studies), drug labels, PubChem and ChEMBL. Use only facts from the section extracts below and cite sources with [n].\n\nEXTRACTS:\n" + brief, 500)
        } catch (e: Exception) { "[The abstract could not be written: " + (e.message ?: "error") + "]" }
        onProgress("Choosing a title")
        var title = topic.replaceFirstChar { it.uppercase() } + ": a literature review"; var keywords = topic
        try {
            val r = ask(key, "Write a formal journal-style title (maximum 18 words) and 5 keywords for a paper with this abstract. Format exactly:\nTITLE: ...\nKEYWORDS: a, b, c, d, e\n\nABSTRACT:\n" + abstractText.take(900), 120)
            Regex("TITLE:\\s*(.+)").find(r)?.groupValues?.get(1)?.trim()?.replace("\"", "")?.let { if (it.length > 10) title = it }
            Regex("KEYWORDS:\\s*(.+)").find(r)?.groupValues?.get(1)?.trim()?.let { if (it.isNotBlank()) keywords = it }
        } catch (e: Exception) { }

        val methods = "A structured literature review was carried out on $date. PubMed was searched with the query \"${g.pq}\" combined with an evidence filter (randomised controlled trials, meta-analyses, systematic reviews and clinical trials), and with additional queries on mechanism, efficacy, safety and reviews. ${papers.size} PubMed records were retrieved and screened by title and abstract (" + Pharma.mixOf(papers) + "). ClinicalTrials.gov was searched for registered studies (${g.trials.size} retained), the openFDA label API and DailyMed were queried for labelling (" + (if (g.label != null) "a label was found" else "no label was found") + "), and PubChem and ChEMBL were used for chemical structure, targets and potency data. Only titles, abstracts and database records were analysed; full texts were not read, and no meta-analysis was attempted."
        val table1 = papers.joinToString("\n") { "PMID " + it.pmid + " | " + Pharma.evidenceLevel(it) + " | " + it.year + " | " + it.journal.take(40) }
        val table2 = g.trials.joinToString("\n") { it.nct + " | " + it.phase.ifBlank { "n/a" } + " | " + it.status + " | enrolment " + it.enroll + " | " + it.sponsor.take(30) }
        val declaration = "This paper was generated by an AI assistant from retrieved database records and was not peer reviewed. Verify every statement against the original sources before using it for academic work."

        val blocks = mutableListOf<B>(); val sb = StringBuilder()
        fun head(kind: String, t: String) { blocks.add(B(kind, t)); sb.append(t).append("\n\n") }
        fun body(t: String) { t.split(Regex("\\n\\s*\\n|\\n")).filter { it.isNotBlank() }.forEach { blocks.add(B("p", it.trim())) }; sb.append(t.trim()).append("\n\n") }
        head("title", title.uppercase()); blocks.add(B("note", "Literature review prepared with VITRAXIS on $date")); sb.append("Literature review prepared with VITRAXIS on $date\n\n")
        head("h1", "ABSTRACT"); body(abstractText); blocks.add(B("p", "Keywords: $keywords")); sb.append("Keywords: $keywords\n\n")
        for (k in listOf("1. INTRODUCTION", "2. BACKGROUND AND PHARMACOLOGY")) { head("h1", k); body(parts[k] ?: "") }
        head("h1", "3. METHODS"); body(methods)
        head("h1", "4. RESULTS")
        for (k in listOf("4.1 CLINICAL AND EXPERIMENTAL EVIDENCE", "4.2 CLINICAL TRIAL LANDSCAPE", "4.3 SAFETY, LABELLING AND REGULATORY STATUS")) { head("h2", k); body(parts[k] ?: "") }
        if (table1.isNotBlank()) { head("h2", "Table 1. Included PubMed records"); body(table1) }
        if (table2.isNotBlank()) { head("h2", "Table 2. Registered clinical trials"); body(table2) }
        for (k in listOf("5. DISCUSSION", "6. LIMITATIONS AND FUTURE DIRECTIONS", "7. CONCLUSION")) { head("h1", k); body(parts[k] ?: "") }
        val refs = ev.map { it.label to it.url } + listOf("PubMed search used: ${g.pq} · retrieved $date" to "https://pubmed.ncbi.nlm.nih.gov/?term=" + java.net.URLEncoder.encode(g.pq, "UTF-8"))
        head("h1", "REFERENCES")
        refs.forEachIndexed { i, r -> val line = "[" + (i + 1) + "] " + r.first + " " + r.second; blocks.add(B("ref", line)); sb.append(line).append("\n") }
        sb.append("\n")
        val all = parts.values.joinToString("\n")
        val unver = Regex("\\[unverified]").findAll(all).count(); val cites = Regex("\\[\\d{1,2}]").findAll(all).count()
        val note = "CITATION CHECK: $cites citations to $n sources" + (if (unver > 0) "; $unver statements marked [unverified], treat them with caution" else "; no uncited statements found") + "."
        head("note", note); head("note", declaration)
        val path = saveDocx(c, title, blocks)
        return Result(title, sb.toString().trim(), refs, path, abstractText, parts.size)
    }

    // ---------------- Word (.docx) writer: valid minimal package, opens in Word and Google Docs ----------------
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun paragraph(b: B): String {
        val size: Int; val bold: Boolean; val jc: String; val after: Int
        when (b.kind) {
            "title" -> { size = 36; bold = true; jc = "center"; after = 240 }
            "h1" -> { size = 28; bold = true; jc = "left"; after = 120 }
            "h2" -> { size = 24; bold = true; jc = "left"; after = 80 }
            "ref" -> { size = 20; bold = false; jc = "left"; after = 60 }
            "note" -> { size = 20; bold = false; jc = "left"; after = 120 }
            else -> { size = 24; bold = false; jc = "both"; after = 120 }
        }
        return "<w:p><w:pPr><w:spacing w:after=\"$after\" w:line=\"300\" w:lineRule=\"auto\"/><w:jc w:val=\"$jc\"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii=\"Times New Roman\" w:hAnsi=\"Times New Roman\"/>" +
            (if (bold) "<w:b/>" else "") + "<w:sz w:val=\"$size\"/></w:rPr><w:t xml:space=\"preserve\">" + esc(b.text) + "</w:t></w:r></w:p>"
    }

    private fun saveDocx(c: Context, title: String, blocks: List<B>): String? = try {
        val dir = File(c.filesDir, "papers"); dir.mkdirs()
        val name = title.replace(Regex("[^A-Za-z0-9 ]"), "").trim().take(50).replace(" ", "_").ifEmpty { "research_paper" } + "_" + (System.currentTimeMillis() % 100000) + ".docx"
        val f = File(dir, name)
        ZipOutputStream(f.outputStream()).use { z ->
            fun put(entry: String, text: String) { z.putNextEntry(ZipEntry(entry)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val xml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            put("[Content_Types].xml", xml + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>")
            put("_rels/.rels", xml + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>")
            put("word/document.xml", xml + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" + blocks.joinToString("") { paragraph(it) } +
                "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>")
        }
        f.path
    } catch (e: Exception) { null }

    fun mimeOf(p: String): String = when (p.substringAfterLast('.').lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        else -> MIME
    }

    /** Copies a made file into the phone's Downloads/VITRAXIS folder so it can be found in any file manager. */
    fun saveToDownloads(c: Context, path: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val f = File(path)
            val v = ContentValues()
            v.put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            v.put(MediaStore.Downloads.MIME_TYPE, mimeOf(path))
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/VITRAXIS")
            val uri = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            val out = c.contentResolver.openOutputStream(uri) ?: return false
            out.use { o -> f.inputStream().use { i -> i.copyTo(o) } }
            true
        } catch (e: Exception) { false }
    }

    fun open(c: Context, path: String) {
        try {
            val uri = FileProvider.getUriForFile(c, c.packageName + ".fileprovider", File(path))
            c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(path)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { Toast.makeText(c, "No app can open this file. Use Share and open it in a compatible app.", Toast.LENGTH_LONG).show() }
    }

    fun share(c: Context, path: String) {
        try {
            val uri = FileProvider.getUriForFile(c, c.packageName + ".fileprovider", File(path))
            c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mimeOf(path)).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share paper").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { Toast.makeText(c, "Could not share the paper", Toast.LENGTH_LONG).show() }
    }
}
