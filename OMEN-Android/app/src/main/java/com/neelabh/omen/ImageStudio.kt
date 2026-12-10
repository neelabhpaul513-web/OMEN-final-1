package com.neelabh.omen

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Picture creation the way ChatGPT and Gemini do it: the request is rewritten into a rich description,
 * the shape is chosen, several variations can be made, and "make it darker" changes the last picture.
 * Free mode uses the shared Pollinations service; a free Pollinations key unlocks bigger, logo-free pictures and better models.
 */
object ImageStudio {
    data class Plan(val prompt: String, val aspect: String, val title: String, val refuse: String = "")
    class Result(val refused: Boolean, val message: String, val plan: Plan, val paths: List<String>, val meta: JSONObject, val keyed: Boolean)
    private class Got(val path: String, val model: String)
    private class ImgErr(val code: Int, message: String, val retry: Int = 0) : Exception(message)

    // ---------------------------------------------------------------- understanding follow-ups
    private val EDIT = Regex("^(?:please\\s+)?(?:(?:can|could) you\\s+)?(?:another(?: variation| one| version)?|again|try again|redo(?: it)?|new variation|regenerate|retry|make (?:it|them|this|that|the|him|her)\\b|turn (?:it|them|this|that)\\b|change (?:it|them|this|that|the)\\b|add\\b|remove\\b|replace\\b|put\\b|give (?:it|him|her|them)\\b|now (?:make|add|change|remove)\\b|same (?:but|image|picture|thing)\\b|keep\\b|but\\b|more\\b|less\\b|bigger\\b|smaller\\b|darker\\b|brighter\\b|lighter\\b|zoom\\b|wider\\b|landscape\\b|portrait\\b|square\\b|in (?:an? )?[a-z ]{3,24} style\\b|with\\b|without\\b)")
    private val NOT_EDIT = Regex("\\b(?:pdf|docx?|word|pptx?|powerpoint|presentation|slides?|excel|xlsx|spreadsheet)\\b")
    private val AGAIN = Regex("^(?:please\\s+)?(?:another(?: variation| one| version)?|again|try again|redo(?: it)?|new variation|regenerate|retry)\\b")
    private val WIDE = Regex("\\b(?:landscape|wide|widescreen|panorama|panoramic|horizontal|16:9|banner|desktop wallpaper)\\b")
    private val TALL = Regex("\\b(?:portrait|vertical|9:16|phone wallpaper|mobile wallpaper|poster|story|full body)\\b")
    private val SQUARE = Regex("\\b(?:square|1:1|profile picture|avatar|logo|icon|sticker)\\b")
    private val PEOPLE = Regex("\\b(?:person|man|woman|girl|boy|guy|lady|king|queen|knight|warrior|wizard|character|face|portrait|doctor|nurse|student|harry)\\b")
    private val SCENE = Regex("\\b(?:landscape|scenery|city|mountains?|beach|forest|castle|battle|sunset|sunrise|skyline|village|ocean|sea|valley|desert|space|galaxy)\\b")

    fun isEditRequest(q: String): Boolean {
        val s = q.trim().lowercase()
        return s.length in 3..200 && EDIT.containsMatchIn(s) && !NOT_EDIT.containsMatchIn(s)
    }

    /** The tappable ideas shown under a new picture. Each one is understood as a change to that picture. */
    fun chips(aspect: String): String =
        "Make it more realistic|Make it anime style|Make it darker and moodier|" + (if (aspect == "landscape") "Make it portrait" else "Make it landscape")

    private fun explicitAspect(q: String): String? {
        val s = q.lowercase()
        return if (WIDE.containsMatchIn(s)) "landscape" else if (TALL.containsMatchIn(s)) "portrait" else if (SQUARE.containsMatchIn(s)) "square" else null
    }

    private fun guessAspect(q: String): String {
        val s = q.lowercase()
        return explicitAspect(s) ?: if (PEOPLE.containsMatchIn(s)) "portrait" else if (SCENE.containsMatchIn(s)) "landscape" else "square"
    }

    private fun normAspect(a: String): String = when (a.trim().lowercase()) { "portrait", "landscape" -> a.trim().lowercase(); else -> "square" }

    // ---------------------------------------------------------------- the prompt director
    private const val PLAN_SYS = "You are an expert prompt writer for text-to-image models, like the ones behind ChatGPT and Gemini images. Turn the person's request into ONE vivid English prompt of 40 to 90 words: the subject and key details, setting, composition and camera angle, lighting, colour palette, mood, and the medium or style (photorealistic, 3D render, anime, oil painting, illustration and so on). Keep the person's intent. Do not put readable text, words or logos in the picture unless asked. If the request names a real, identifiable person (a celebrity, politician or private individual), do not depict them: describe an original fictional character instead. Refuse (refuse=true, with a short polite reason) requests for sexual content or nudity, anything sexual or unsafe involving minors, graphic gore, hateful symbols, or instructions for weapons. Choose the shape: portrait for people, posters and phone wallpapers; landscape for scenery, scenes, banners and desktop wallpapers; square otherwise. If a PREVIOUS PROMPT is given, the request is a change to it: return the previous prompt with only that change applied and everything else kept. Return ONLY a JSON object, no markdown: {\"refuse\":false,\"reason\":\"\",\"title\":\"3 to 6 words\",\"aspect\":\"square or portrait or landscape\",\"prompt\":\"...\"}"
    private const val QUALITY = ", highly detailed, sharp focus, professional composition and lighting"

    private fun localPlan(request: String, prev: JSONObject?): Plan {
        val r = request.trim()
        return if (prev != null) Plan(prev.optString("p") + ", " + r, prev.optString("a", "square"), prev.optString("t", "Picture"))
        else Plan(r + QUALITY, guessAspect(r), r.take(40).replaceFirstChar { it.uppercase() })
    }

    private fun planWithAi(groqKey: String, request: String, prev: JSONObject?, enhance: Boolean): Plan {
        val local = localPlan(request, prev)
        if (!enhance || groqKey.isBlank()) return local
        val user = (if (prev != null) "PREVIOUS PROMPT: " + prev.optString("p") + "\nPREVIOUS SHAPE: " + prev.optString("a") + "\nREQUEST (a change to the previous picture): " else "REQUEST: ") + request
        return try {
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", PLAN_SYS))
                .put(JSONObject().put("role", "user").put("content", user))
            val reply = Brain.txt(Brain.chat(groqKey, msgs, null, 450))
            val j = JSONObject(reply.substring(reply.indexOf('{'), reply.lastIndexOf('}') + 1))
            if (j.optBoolean("refuse", false)) return Plan("", "square", "", j.optString("reason", "that is not something I can draw"))
            val p = j.optString("prompt", "").trim()
            if (p.length < 8) local else Plan(p.take(700), normAspect(j.optString("aspect", local.aspect)), j.optString("title", local.title).trim().take(60).ifEmpty { local.title })
        } catch (e: Exception) { local }
    }

    // ---------------------------------------------------------------- creating the pictures
    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
    private fun pathEnc(s: String): String = enc(s).replace("+", "%20")

    private fun size(aspect: String, keyed: Boolean): Pair<Int, Int> =
        if (keyed) when (aspect) { "portrait" -> Pair(1024, 1536); "landscape" -> Pair(1536, 1024); else -> Pair(1024, 1024) }
        else when (aspect) { "portrait" -> Pair(576, 768); "landscape" -> Pair(768, 576); else -> Pair(768, 768) }

    private fun errorText(code: Int, body: String, keyed: Boolean): String = when {
        code == 401 || code == 403 -> "Pollinations did not accept the key. Check it in Settings > Image creation."
        code == 402 && keyed -> "Your Pollinations balance is used up, or this model needs more credit. Pick another model in Settings > Image creation, or earn free credit at enter.pollinations.ai."
        code == 402 -> "The free image service allows one picture about every 45 seconds. Try again shortly, or add a free key in Settings > Image creation."
        code in 400..499 -> "The image service could not make that picture" + (if (body.isNotBlank()) ": " + body.take(120) else "")
        else -> "The image service is busy. Try again in a moment."
    }

    private fun fetch(c: Context, url: String, bearer: String?, tag: String, keyed: Boolean): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.setRequestProperty("User-Agent", "OMEN/1.0")
        if (!bearer.isNullOrBlank()) con.setRequestProperty("Authorization", "Bearer $bearer")
        con.connectTimeout = 20000
        con.readTimeout = 150000
        val code = con.responseCode
        val type = con.contentType ?: ""
        if (code in 200..299 && type.startsWith("image")) {
            val dir = File(c.filesDir, "img"); dir.mkdirs()
            val f = File(dir, "gen" + System.currentTimeMillis() + "_" + tag + ".jpg")
            con.inputStream.use { ins -> f.outputStream().use { ins.copyTo(it) } }
            if (f.length() < 5000) { f.delete(); throw ImgErr(0, "The image service returned an empty picture. Please try again.") }
            return f.path
        }
        val retry = con.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0
        val body = try { (con.errorStream ?: con.inputStream).bufferedReader().use { it.readText() } } catch (e: Exception) { "" }
        throw ImgErr(code, errorText(code, body.replace(Regex("[\\r\\n{}\"]"), " ").trim(), keyed), retry)
    }

    private fun fetchFree(c: Context, sp: SharedPreferences, prompt: String, w: Int, h: Int, seed: Int, progress: (String) -> Unit): Got {
        val gap = 46000L - (System.currentTimeMillis() - sp.getLong("img_free_at", 0L))
        if (gap > 0) { progress("Waiting for the free image service (" + (gap / 1000 + 1) + " s)"); Thread.sleep(gap) }
        val url = "https://image.pollinations.ai/prompt/" + pathEnc(prompt) + "?width=$w&height=$h&seed=$seed&safe=true"
        for (attempt in 0 until 2) {
            try {
                sp.edit().putLong("img_free_at", System.currentTimeMillis()).apply()
                return Got(fetch(c, url, null, "f$seed", false), "free")
            } catch (e: ImgErr) {
                if (e.code == 402 && attempt == 0) {
                    val wait = if (e.retry in 1..90) e.retry else 46
                    progress("The free service is busy, retrying in $wait s")
                    Thread.sleep(wait * 1000L + 1500L)
                } else throw e
            }
        }
        throw ImgErr(402, errorText(402, "", false))
    }

    private fun fetchKeyed(c: Context, key: String, prompt: String, model0: String, w: Int, h: Int, seed: Int, progress: (String) -> Unit): Got {
        var model = model0
        for (attempt in 0 until 4) {
            val url = "https://gen.pollinations.ai/image/" + pathEnc(prompt) + "?model=" + enc(model) + "&width=$w&height=$h&seed=$seed&safe=true"
            try {
                return Got(fetch(c, url, key, "k$seed", true), model)
            } catch (e: ImgErr) {
                if ((e.code == 400 || e.code == 404 || e.code == 422) && model != "flux") { model = "flux" }
                else if ((e.code >= 500 || e.code == 429) && attempt < 3) { progress("Retrying…"); Thread.sleep(4000) }
                else throw e
            }
        }
        throw ImgErr(500, errorText(500, "", true))
    }

    /** mode 0 = new picture, 1 = change the last picture (or another variation), 2 = redraw from an edited description. */
    fun create(c: Context, groqKey: String, request: String, mode: Int, prevMeta: String?, progress: (String) -> Unit): Result {
        val sp = c.getSharedPreferences("omen", Context.MODE_PRIVATE)
        val pollKey = sp.getString("pollkey", "") ?: ""
        val keyed = pollKey.isNotBlank()
        val enhance = sp.getBoolean("imgenhance", true)
        val n = if (keyed) sp.getInt("imgn", 2).coerceIn(1, 4) else 1
        val prev: JSONObject? = if (prevMeta == null) null else try { JSONObject(prevMeta) } catch (e: Exception) { null }

        var plan: Plan = when {
            mode == 2 -> Plan(request.trim(), prev?.optString("a", "square") ?: "square", "Custom description")
            mode == 1 && prev != null && AGAIN.containsMatchIn(request.trim().lowercase()) -> Plan(prev.optString("p"), prev.optString("a", "square"), prev.optString("t", "Picture"))
            else -> { progress("Improving your prompt"); planWithAi(groqKey, request, if (mode == 1) prev else null, enhance) }
        }
        if (plan.refuse.isNotEmpty()) return Result(true, "I can't create that picture: " + plan.refuse, plan, emptyList(), JSONObject(), keyed)
        explicitAspect(request)?.let { plan = plan.copy(aspect = it) }

        val (w, h) = size(plan.aspect, keyed)
        val baseSeed = (System.currentTimeMillis() % 1000000).toInt()
        val chosen = sp.getString("imgmodel", "auto") ?: "auto"
        var model = if (!keyed) "free" else if (chosen == "auto") "flux" else chosen
        val paths = mutableListOf<String>()
        for (i in 0 until n) {
            progress(if (n > 1) "Painting image " + (i + 1) + " of " + n else "Painting your image")
            val seed = baseSeed + i * 7919
            try {
                val g = if (keyed) fetchKeyed(c, pollKey, plan.prompt, model, w, h, seed, progress) else fetchFree(c, sp, plan.prompt, w, h, seed, progress)
                paths.add(g.path)
                model = g.model
            } catch (e: ImgErr) {
                if (paths.isEmpty()) throw Exception(e.message)
                break
            }
        }
        val meta = JSONObject().put("p", plan.prompt).put("a", plan.aspect).put("t", plan.title).put("s", baseSeed).put("m", model).put("k", keyed)
        return Result(false, "", plan, paths, meta, keyed)
    }

    /** One picture, used by the Gallery screen. */
    fun quick(c: Context, prompt: String): String {
        val key = c.getSharedPreferences("omen", Context.MODE_PRIVATE).getString("key", "") ?: ""
        val r = create(c, key, prompt, 0, null) { }
        if (r.refused || r.paths.isEmpty()) throw Exception(r.message)
        return r.paths[0]
    }

    // ---------------------------------------------------------------- settings helpers
    fun label(name: String): String = when (name) {
        "auto" -> "Auto (Flux)"
        "flux" -> "flux (sharp, fast)"
        "gptimage" -> "gptimage (ChatGPT-style)"
        "nanobanana" -> "nanobanana (Gemini-style)"
        else -> name
    }

    private fun collect(body: String, out: MutableList<String>) {
        val t = body.trim()
        val arr: JSONArray? = try { if (t.startsWith("[")) JSONArray(t) else { val o = JSONObject(t); o.optJSONArray("models") ?: o.optJSONArray("data") } } catch (e: Exception) { null }
        if (arr == null) return
        for (i in 0 until arr.length()) {
            val v = arr.opt(i)
            val name = if (v is JSONObject) v.optString("name", v.optString("id", "")) else (v?.toString() ?: "")
            if (name.isNotBlank() && name.length < 40 && !out.contains(name)) out.add(name)
        }
    }

    /** Image models offered by Pollinations (cached for a day; a built-in list is used when offline). */
    fun models(c: Context): List<String> {
        val sp = c.getSharedPreferences("omen", Context.MODE_PRIVATE)
        val cached = sp.getString("imgmodels", "") ?: ""
        if (cached.isNotEmpty() && System.currentTimeMillis() - sp.getLong("imgmodels_at", 0L) < 86400000L) return cached.split("|").filter { it.isNotBlank() }
        val out = ArrayList<String>()
        try {
            val con = URL("https://gen.pollinations.ai/image/models").openConnection() as HttpURLConnection
            con.setRequestProperty("User-Agent", "OMEN/1.0"); con.connectTimeout = 15000; con.readTimeout = 20000
            collect(con.inputStream.bufferedReader().use { it.readText() }, out)
        } catch (e: Exception) { }
        if (out.isEmpty()) out.addAll(listOf("flux", "turbo", "gptimage", "kontext", "seedream", "nanobanana"))
        else sp.edit().putString("imgmodels", out.joinToString("|")).putLong("imgmodels_at", System.currentTimeMillis()).apply()
        return out
    }

    fun testKey(k: String): String = try {
        val con = URL("https://gen.pollinations.ai/account/key").openConnection() as HttpURLConnection
        con.setRequestProperty("Authorization", "Bearer $k"); con.setRequestProperty("User-Agent", "OMEN/1.0")
        con.connectTimeout = 15000; con.readTimeout = 20000
        val code = con.responseCode
        if (code in 200..299) "The key works" else if (code == 401 || code == 403) "The key was not accepted" else "Could not check the key (code $code)"
    } catch (e: Exception) { "No connection to the image service" }
}
