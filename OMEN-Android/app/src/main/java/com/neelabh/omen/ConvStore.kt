package com.neelabh.omen

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Every chat is its own saved conversation (one file each) and stays until the user deletes it. */
object ConvStore {
    private const val MAX_CHATS = 2000
    private const val MAX_MSGS = 600
    private var migrated = false

    data class Conv(val id: String, val t: Long, val u: Long, val n: Int, val type: String, val q: String, val preview: String)

    private fun dir(c: Context): File { val d = File(c.filesDir, "convs"); d.mkdirs(); return d }
    private fun idxFile(c: Context) = File(dir(c), "index.json")
    private fun convFile(c: Context, id: String) = File(dir(c), "$id.json")
    private fun prefs(c: Context) = c.getSharedPreferences("omen", Context.MODE_PRIVATE)

    private fun readIdx(c: Context): JSONArray {
        val f = idxFile(c)
        return if (f.exists()) try { JSONArray(f.readText()) } catch (e: Exception) { JSONArray() } else JSONArray()
    }
    private fun writeIdx(c: Context, a: JSONArray) { try { idxFile(c).writeText(a.toString()) } catch (e: Exception) { } }
    private fun readMsgs(c: Context, id: String): JSONArray {
        val f = convFile(c, id)
        return if (f.exists()) try { JSONArray(f.readText()) } catch (e: Exception) { JSONArray() } else JSONArray()
    }

    private fun statusLine(t: String) = t == "Searching the web…" || t == "Reading the page…" || t == "Searching images…" ||
        t.startsWith("Creating your image") || t.startsWith("Researching the literature") || t.startsWith("Running the molecular") || t.startsWith("Writing your research paper") || t.startsWith("Making your")

    /** Readable text of a message (photo and document messages become their caption or file names). */
    fun plain(text: String): String {
        if (!text.startsWith("\u0001")) return text.trim()
        val end = text.indexOf('\u0001', 1); if (end < 1) return text.trim()
        val head = text.substring(1, end); val cap = text.substring(end + 1).trim()
        return if (head.startsWith("DOC:")) head.removePrefix("DOC:") + (if (cap.isNotEmpty()) " · $cap" else "") else cap.ifEmpty { "[photo]" }
    }

    /** First start after the update: every earlier question and answer becomes its own saved chat. */
    private fun migrate(c: Context) {
        if (migrated) return
        migrated = true
        val p = prefs(c)
        if (p.getBoolean("conv_migrated", false)) return
        p.edit().putBoolean("conv_migrated", true).apply()
        val ix = JSONArray()
        try {
            val entries = HistoryStore.all(c).reversed()
            for ((k, e) in entries.withIndex()) {
                val id = "m" + e.t + "_" + k
                val msgs = JSONArray().put(JSONObject().put("u", true).put("t", e.q))
                if (e.a.isNotEmpty()) msgs.put(JSONObject().put("u", false).put("t", e.a))
                convFile(c, id).writeText(msgs.toString())
                ix.put(JSONObject().put("id", id).put("t", e.t).put("u", e.t).put("n", msgs.length()).put("ty", e.type).put("q", e.q).put("p", e.a.take(160)))
            }
        } catch (e: Exception) { }
        writeIdx(c, ix)
    }

    @Synchronized fun currentId(c: Context): String? = prefs(c).getString("cur_conv", null)?.takeIf { it.isNotBlank() }

    /** Starts an empty chat. It is saved to History when its first message arrives. */
    @Synchronized
    fun newChat(c: Context): String {
        migrate(c)
        val id = "c" + System.currentTimeMillis()
        prefs(c).edit().putString("cur_conv", id).apply()
        return id
    }

    @Synchronized fun open(c: Context, id: String) { migrate(c); prefs(c).edit().putString("cur_conv", id).apply() }

    @Synchronized
    fun messages(c: Context, id: String? = currentId(c)): List<Pair<Boolean, String>> {
        migrate(c)
        if (id == null) return emptyList()
        val a = readMsgs(c, id)
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optBoolean("u") to o.optString("t") } }
    }

    @Synchronized fun hasUserMessage(c: Context): Boolean = messages(c).any { it.first }

    @Synchronized
    fun add(c: Context, user: Boolean, text: String, type: String?) {
        migrate(c)
        val id = currentId(c) ?: newChat(c)
        val a = readMsgs(c, id)
        a.put(JSONObject().put("u", user).put("t", text))
        val out = if (a.length() > MAX_MSGS) { val o = JSONArray(); for (i in a.length() - MAX_MSGS until a.length()) o.put(a.get(i)); o } else a
        try { convFile(c, id).writeText(out.toString()) } catch (e: Exception) { }
        val ix = readIdx(c)
        var found: JSONObject? = null
        for (i in 0 until ix.length()) if (ix.getJSONObject(i).optString("id") == id) { found = ix.getJSONObject(i); break }
        val now = System.currentTimeMillis()
        val entry: JSONObject = found ?: JSONObject().also { n ->
            n.put("id", id); n.put("t", now); n.put("ty", type ?: "Chat"); n.put("q", ""); n.put("p", "")
            ix.put(n)
        }
        entry.put("u", now); entry.put("n", out.length())
        if (user && entry.optString("q").isEmpty()) {
            val q = plain(text); entry.put("q", q.take(500)); entry.put("ty", type ?: HistoryStore.typeOf(q))
        }
        if (!user && !text.startsWith("\u0002") && !text.startsWith("\u0003") && !text.startsWith("\u0004") && !statusLine(text)) entry.put("p", plain(text).take(160))
        if (ix.length() > MAX_CHATS) {
            val items = (0 until ix.length()).map { ix.getJSONObject(it) }.sortedBy { it.optLong("u") }
            val drop = items.take(items.size - MAX_CHATS)
            drop.forEach { convFile(c, it.optString("id")).delete() }
            val keep = JSONArray(); items.drop(drop.size).forEach { keep.put(it) }
            writeIdx(c, keep)
        } else writeIdx(c, ix)
    }

    /** Saved chats, newest activity first. */
    @Synchronized
    fun list(c: Context): List<Conv> {
        migrate(c)
        val a = readIdx(c)
        return (0 until a.length()).map { a.getJSONObject(it) }
            .map { o -> Conv(o.optString("id"), o.optLong("t"), o.optLong("u", o.optLong("t")), o.optInt("n"), o.optString("ty", "Chat"), o.optString("q"), o.optString("p")) }
            .filter { it.id.isNotEmpty() && it.q.isNotEmpty() }.sortedByDescending { it.u }
    }

    /** The newest question and answer of the open chat, with the full answer text (used to turn an answer into a file). */
    @Synchronized
    fun lastAnswerFull(c: Context): Pair<String, String>? {
        val m = messages(c)
        var i = m.size - 1
        while (i >= 0) {
            val (user, t) = m[i]
            if (!user && t.length > 20 && !t.startsWith("\u0001") && !t.startsWith("\u0002") && !t.startsWith("\u0003") && !t.startsWith("\u0004") && !statusLine(t) && !t.startsWith("File ready:")) {
                var j = i - 1
                var q = ""
                while (j >= 0) { if (m[j].first) { q = plain(m[j].second); break }; j-- }
                return Pair(q, t)
            }
            i--
        }
        return null
    }

    /** Details (prompt, shape, seed, model) of the newest picture made in the open chat. */
    @Synchronized
    fun lastImageMeta(c: Context): String? {
        val m = messages(c)
        for (i in m.indices.reversed()) {
            val t = m[i].second
            if (!m[i].first && t.startsWith("\u0004IMG:")) return t.removePrefix("\u0004IMG:")
        }
        return null
    }

    /** True when the newest answer in this chat is a picture, so "make it darker" means "change that picture". */
    @Synchronized
    fun imageEditContext(c: Context): Boolean {
        val m = messages(c)
        var i = m.size - 1
        if (i >= 0 && m[i].first) i--
        while (i >= 0) {
            val (user, t) = m[i]
            if (user) return false
            if (t.startsWith("\u0002") || statusLine(t)) { i--; continue }
            return t.startsWith("\u0004IMG:")
        }
        return false
    }

    @Synchronized
    fun retag(c: Context, type: String) {
        val id = currentId(c) ?: return
        val ix = readIdx(c)
        for (i in 0 until ix.length()) {
            val o = ix.getJSONObject(i)
            if (o.optString("id") == id) { o.put("ty", type); writeIdx(c, ix); return }
        }
    }

    /** Finished question and answer pairs of the current chat, used as memory for the assistant. */
    @Synchronized
    fun pairs(c: Context): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var q: String? = null
        for ((user, t) in messages(c)) {
            if (user) { q = if (t.startsWith("\u0001")) "[attachment] " + plain(t) else t }
            else if (q != null && !t.startsWith("\u0001") && !t.startsWith("\u0002") && !t.startsWith("\u0003") && !t.startsWith("\u0004") && !statusLine(t)) { out.add(q to t.take(600)); q = null }
        }
        return out.takeLast(8)
    }

    @Synchronized
    fun delete(c: Context, id: String) {
        migrate(c)
        val ix = readIdx(c); val keep = JSONArray(); var created = 0L; var updated = 0L
        for (i in 0 until ix.length()) {
            val o = ix.getJSONObject(i)
            if (o.optString("id") == id) { created = o.optLong("t"); updated = o.optLong("u") } else keep.put(o)
        }
        val msgs = readMsgs(c, id); val qs = HashSet<String>()
        for (i in 0 until msgs.length()) {
            val o = msgs.getJSONObject(i); val t = o.optString("t")
            if (o.optBoolean("u")) qs.add(plain(t).take(500))
            if (t.startsWith("\u0001")) {
                try {
                    val end = t.indexOf('\u0001', 1)
                    if (end > 1) t.substring(1, end).substringAfter(':').split('|').filter { it.isNotBlank() }.forEach { p ->
                        val f = File(p); if (f.exists() && f.absolutePath.startsWith(c.filesDir.absolutePath)) f.delete()
                    }
                } catch (e: Exception) { }
            }
        }
        convFile(c, id).delete(); writeIdx(c, keep)
        if (currentId(c) == id) prefs(c).edit().remove("cur_conv").apply()
        if (qs.isNotEmpty()) HistoryStore.deleteQuestions(c, qs, created - 2000, updated + 10 * 60_000L)
    }

    @Synchronized
    fun clearAll(c: Context) {
        try { dir(c).deleteRecursively() } catch (e: Exception) { }
        prefs(c).edit().remove("cur_conv").remove("chat").putBoolean("conv_migrated", true).apply()
        migrated = true
        try { File(c.filesDir, "img").deleteRecursively(); File(c.filesDir, "chat_images").deleteRecursively() } catch (e: Exception) { }
    }
}
