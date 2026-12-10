package com.neelabh.omen

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persistent chat transcript plus a separate, long-lived search/query history. */
object ChatLog {
    @Volatile var version = 0
    /** Set by the screen/service just before add(user=true) to tag the next history entry (e.g. "Pharma research"). */
    @Volatile var pendingType = ""
    /** Set by follow-up chips so the next question stays in the same chat. */
    @Volatile var continueNext = false
    /** Set by History's "Ask again": the chat screen sends this question in a fresh chat. */
    @Volatile var pendingReask: String? = null

    @Synchronized
    fun add(c: Context, user: Boolean, text: String) {
        var forced: String? = null
        if (user) {
            val per = c.getSharedPreferences("omen", Context.MODE_PRIVATE).getBoolean("newchat", false)
            val isCommand = pendingType.isEmpty() && HistoryStore.typeOf(ConvStore.plain(text)).let { it == "Command" || it == "File" }
            if (per && !continueNext && !isCommand && ConvStore.hasUserMessage(c)) ConvStore.newChat(c)   // every question gets its own chat
            continueNext = false
            forced = if (pendingType.isNotEmpty()) pendingType else null
        }
        ConvStore.add(c, user, text, forced)
        version++
        if (user) {
            QueryHistory.add(c, if (text.startsWith("\u0001")) text.substringAfter('\u0001').substringAfter('\u0001') else text)
            HistoryStore.addQuery(c, text, forced); pendingType = ""
        } else HistoryStore.setAnswer(c, text)
    }

    /** Messages of the chat that is on screen. */
    @Synchronized fun all(c: Context): List<Pair<Boolean, String>> = ConvStore.messages(c)

    /** "New chat": starts an empty screen. Earlier chats stay saved in History. */
    @Synchronized fun newChat(c: Context) { ConvStore.newChat(c); version++ }
    @Synchronized fun clear(c: Context) = newChat(c)
    @Synchronized fun open(c: Context, id: String) { ConvStore.open(c, id); version++ }
    @Synchronized fun deleteCurrent(c: Context) { ConvStore.currentId(c)?.let { ConvStore.delete(c, it) }; version++ }
}

object QueryHistory {
    private const val MAX = 200

    @Synchronized
    fun add(c: Context, q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        val p = c.getSharedPreferences("omen", Context.MODE_PRIVATE)
        val list = load(p.getString("history", "[]")).filter { !it.equals(t, ignoreCase = true) }.toMutableList()
        list.add(t)
        p.edit().putString("history", JSONArray(list.takeLast(MAX)).toString()).apply()
    }

    /** Newest first. */
    @Synchronized
    fun all(c: Context): List<String> = load(c.getSharedPreferences("omen", Context.MODE_PRIVATE).getString("history", "[]")).reversed()

    @Synchronized
    fun clear(c: Context) { c.getSharedPreferences("omen", Context.MODE_PRIVATE).edit().remove("history").apply() }

    private fun load(s: String?): List<String> = try {
        val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.getString(it) }
    } catch (e: Exception) { emptyList() }
}
