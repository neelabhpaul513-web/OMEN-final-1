package com.neelabh.omen

import android.content.Context

/**
 * FREE SERVICE (no key for new users).
 * After you deploy omen-proxy/worker.js (see omen-proxy/SETUP.txt) paste its address and your token here.
 * If PROXY_URL is empty, users must add their own free Groq key in Settings (the old behaviour).
 * Never put a Groq key in this file: anything inside an APK can be extracted.
 */
object Config {
    const val PROXY_URL = ""
    const val APP_TOKEN = ""
}

object Access {
    const val PROXY_MARK = "omen-free-service"

    /** The user's own key if they entered one, otherwise a marker meaning "use the free service", otherwise blank. */
    fun key(c: Context): String {
        val k = c.getSharedPreferences("omen", Context.MODE_PRIVATE).getString("key", "") ?: ""
        return if (k.isNotBlank()) k else if (Config.PROXY_URL.isNotBlank()) PROXY_MARK else ""
    }
}
