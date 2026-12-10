package com.neelabh.omen

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** Every chat is saved here as its own conversation until you delete it. Tap one to reopen it. */
class HistoryActivity : Activity() {
    private val ACC = 0xFFA8B8FF.toInt()
    private val MUT = 0xFF9A9AA2.toInt()
    private val TXT = 0xFFEDEBE6.toInt()
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val TYPES = listOf("All", "Research paper", "Pharma research", "Web search", "Image search", "Image creation", "Photo search", "Photo", "Document", "File", "Chat", "Command")
    private var all = listOf<ConvStore.Conv>()
    private var filterType = "All"
    private var query = ""
    private val rows = mutableListOf<Any>()
    private lateinit var list: ListView
    private lateinit var count: TextView
    private lateinit var empty: TextView
    private lateinit var chips: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)
    private fun pill(fill: Int, stroke: Int, r: Int) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(fill); setStroke(dp(1), stroke) }
    private fun typeColor(t: String) = when (t) {
        "Pharma research" -> 0xFFFF7A90.toInt(); "Research paper" -> 0xFFFFC14D.toInt(); "Web search" -> 0xFF5C8DFF.toInt(); "Image search" -> 0xFF8A6CFF.toInt(); "Image creation" -> 0xFFC76CFF.toInt()
        "Photo search", "Photo" -> 0xFF3CC9A8.toInt(); "Document" -> 0xFFE0A93C.toInt(); "Command" -> 0xFF9A9AA2.toInt(); "File" -> 0xFF4DD0E1.toInt(); else -> 0xFF6C7BD8.toInt()
    }

    private fun dayLabel(t: Long): String {
        if (t == 0L) return "Earlier"
        val now = Calendar.getInstance(); val c = Calendar.getInstance().apply { timeInMillis = t }
        val sameYear = now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
        val diff = now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR)
        return when { sameYear && diff == 0 -> "Today"; sameYear && diff == 1 -> "Yesterday"; else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t)) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = 0xFF0E0E11.toInt(); window.navigationBarColor = 0xFF0E0E11.toInt()
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(34), dp(14), dp(6)) }
        bar.addView(ImageButton(this).apply { setImageResource(R.drawable.ic_back); imageTintList = ColorStateList.valueOf(TXT); background = null; setOnClickListener { finish() } }, lp(dp(48), dp(48)))
        bar.addView(TextView(this).apply { text = "History"; textSize = 24f; setTextColor(TXT) }, lp(0, WRAP).apply { weight = 1f; marginStart = dp(6) })
        count = TextView(this).apply { textSize = 13f; setTextColor(MUT) }
        bar.addView(count, lp(WRAP, WRAP).apply { marginEnd = dp(14) })
        bar.addView(TextView(this).apply {
            text = "Delete all"; textSize = 14f; setTextColor(0xFFFFB3BE.toInt()); setPadding(dp(8), dp(8), dp(8), dp(8)); isClickable = true
            setOnClickListener {
                AlertDialog.Builder(this@HistoryActivity).setTitle("Delete all chats?").setMessage("This deletes every saved chat, question and answer. It cannot be undone.")
                    .setPositiveButton("Delete all") { _, _ -> ConvStore.clearAll(this@HistoryActivity); HistoryStore.clear(this@HistoryActivity); QueryHistory.clear(this@HistoryActivity); ChatLog.version++; load() }
                    .setNegativeButton("Cancel", null).show()
            }
        })
        page.addView(bar)
        page.addView(EditText(this).apply {
            hint = "Search your chats"; setHintTextColor(MUT); setTextColor(TXT); isSingleLine = true; textSize = 16f
            background = pill(0xFF1B1B1F.toInt(), 0x22FFFFFF, 24); setPadding(dp(18), dp(10), dp(18), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { query = s?.toString() ?: ""; applyFilter() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }, lp(MATCH, WRAP).apply { marginStart = dp(16); marginEnd = dp(16); bottomMargin = dp(8) })
        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(dp(12), 0, dp(12), dp(6)) }
        page.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        empty = TextView(this).apply { text = "No saved chats yet. Every question you ask is saved here as its own chat until you delete it."; textSize = 15f; setTextColor(MUT); setPadding(dp(24), dp(30), dp(24), 0) }
        page.addView(empty)
        list = ListView(this).apply { divider = null; dividerHeight = 0; isVerticalScrollBarEnabled = false }
        list.adapter = object : BaseAdapter() {
            override fun getCount() = rows.size
            override fun getItem(position: Int): Any = rows[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getViewTypeCount() = 2
            override fun getItemViewType(position: Int) = if (rows[position] is String) 0 else 1
            override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
                val r = rows[position]
                if (r is String) return TextView(this@HistoryActivity).apply { text = r.uppercase(); textSize = 12f; letterSpacing = 0.15f; setTextColor(MUT); setPadding(dp(20), dp(18), dp(20), dp(6)) }
                val cv = r as ConvStore.Conv
                return LinearLayout(this@HistoryActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8))
                    val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    top.addView(TextView(context).apply { text = cv.type; textSize = 11f; setTextColor(typeColor(cv.type)); setPadding(dp(10), dp(3), dp(10), dp(3)); background = pill(0x11FFFFFF, typeColor(cv.type), 10) })
                    top.addView(TextView(context).apply {
                        text = (if (cv.n > 2) "${cv.n} messages · " else "") + (if (cv.u == 0L) "" else SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(Date(cv.u)))
                        textSize = 12f; setTextColor(MUT); gravity = Gravity.END
                    }, lp(0, WRAP).apply { weight = 1f })
                    addView(top)
                    addView(TextView(context).apply { text = cv.q; textSize = 16f; setTextColor(TXT); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(6), 0, 0) })
                    if (cv.preview.isNotEmpty()) addView(TextView(context).apply { text = cv.preview; textSize = 14f; setTextColor(MUT); maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(4), 0, 0) })
                    val acts = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, 0) }
                    acts.addView(TextView(context).apply {
                        text = "↻  Ask again"; textSize = 13f; setTextColor(ACC); setPadding(0, dp(8), dp(22), dp(8)); isClickable = true; isFocusable = false
                        setOnClickListener { askAgain(cv) }
                    })
                    acts.addView(TextView(context).apply {
                        text = "Delete"; textSize = 13f; setTextColor(0xFFFFB3BE.toInt()); setPadding(0, dp(8), dp(22), dp(8)); isClickable = true; isFocusable = false
                        setOnClickListener { confirmDelete(cv) }
                    })
                    addView(acts)
                }
            }
        }
        list.setOnItemClickListener { _, _, pos, _ -> (rows[pos] as? ConvStore.Conv)?.let { openChat(it.id) } }
        page.addView(list, lp(MATCH, 0).apply { weight = 1f })
        setContentView(Ui.withBackground(this, page))
        buildChips(); load()
    }

    override fun onResume() { super.onResume(); load() }

    private fun buildChips() {
        chips.removeAllViews()
        for (t in TYPES) {
            val sel = t == filterType
            chips.addView(TextView(this).apply {
                text = t; textSize = 13f; setTextColor(if (sel) 0xFF111114.toInt() else TXT); setPadding(dp(14), dp(8), dp(14), dp(8)); isClickable = true
                background = pill(if (sel) ACC else 0xFF1B1B1F.toInt(), if (sel) ACC else 0x22FFFFFF, 18)
                setOnClickListener { filterType = t; buildChips(); applyFilter() }
            }, lp(WRAP, WRAP).apply { marginEnd = dp(8) })
        }
    }

    private fun load() { all = ConvStore.list(this); applyFilter() }

    private fun applyFilter() {
        val q = query.trim().lowercase()
        val f = all.filter { (filterType == "All" || it.type == filterType) && (q.isEmpty() || it.q.lowercase().contains(q) || it.preview.lowercase().contains(q)) }
        rows.clear(); var lastDay = ""
        for (e in f) { val d = dayLabel(e.u); if (d != lastDay) { rows.add(d); lastDay = d }; rows.add(e) }
        count.text = "${f.size} of ${all.size} chats"
        empty.visibility = if (f.isEmpty()) View.VISIBLE else View.GONE
        (list.adapter as? BaseAdapter)?.notifyDataSetChanged()
    }

    private fun goMain() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    private fun openChat(id: String) { ChatLog.open(this, id); goMain() }

    /** Same question again, in a brand-new chat. The old chat stays saved. */
    private fun askAgain(cv: ConvStore.Conv) { ChatLog.pendingReask = cv.q; goMain() }

    private fun confirmDelete(cv: ConvStore.Conv) {
        AlertDialog.Builder(this).setTitle("Delete this chat?").setMessage(cv.q.take(120))
            .setPositiveButton("Delete") { _, _ -> ConvStore.delete(this, cv.id); ChatLog.version++; load() }
            .setNegativeButton("Cancel", null).show()
    }
}
