package com.example.currency

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Date
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }
    private var rates = mapOf<String, Double>()   // units per 1 USD
    private var codes = listOf("TWD", "USD", "EUR", "CHF", "JPY", "GBP")
    private var loading = false

    private lateinit var amount: EditText
    private lateinit var result: TextView
    private lateinit var fromSpinner: Spinner
    private lateinit var toSpinner: Spinner
    private lateinit var others: LinearLayout
    private lateinit var status: TextView

    private var from get() = prefs.getString("from", "TWD")!!
        set(v) = prefs.edit().putString("from", v).apply()
    private var to get() = prefs.getString("to", "USD")!!
        set(v) = prefs.edit().putString("to", v).apply()
    private var extras: List<String>
        get() = prefs.getString("extras", "EUR,CHF,JPY,GBP")!!.split(",")
        set(v) = prefs.edit().putString("extras", v.joinToString(",")).apply()

    private val card = Color.parseColor("#1F3A54")
    private val gold = Color.parseColor("#F2B441")
    private val muted = Color.parseColor("#AFC0D1")

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        amount = EditText(this).apply {
            id = View.generateViewId()
            hint = "0"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = update()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            requestFocus()
        }
        result = text(30f, bold = true).apply { setTextIsSelectable(true); setSingleLine() }
        amount.typeface = Typeface.DEFAULT_BOLD
        for (v in listOf(amount, result)) {
            v.gravity = Gravity.CENTER
            v.setPadding(dp(4), 0, dp(4), 0)
        }
        fromSpinner = Spinner(this)
        toSpinner = Spinner(this)

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply {
                setImageResource(R.drawable.logo)
                contentDescription = "Tourist by Trade"
                adjustViewBounds = true
            }, LinearLayout.LayoutParams(-2, dp(44)))
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(link("Refresh") { if (!loading) fetch(manual = true) })
            addView(link("Settings") { settings() })
        }
        val swap = text(26f, bold = true).apply {
            text = "⇄"
            contentDescription = "Swap currencies"
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
            setTextColor(Color.parseColor("#14283C"))
            background = rounded(gold, 24)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                val a = from
                val b = to
                from = b
                to = a
                fromSpinner.setSelection(codes.indexOf(b).coerceAtLeast(0))
                toSpinner.setSelection(codes.indexOf(a).coerceAtLeast(0))
                update()
            }
        }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(card, 16)
            setPadding(dp(8), dp(12), dp(8), dp(12))
            addView(column(amount, fromSpinner), LinearLayout.LayoutParams(0, -2, 1f))
            addView(swap, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(column(result, toSpinner), LinearLayout.LayoutParams(0, -2, 1f))
        }
        others = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = text(13f, muted)
        val credit = link("Rates By Exchange Rate API") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.exchangerate-api.com")))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(header)
            addView(top, spaced(16))
            addView(others, spaced(8))
            addView(status, spaced(8))
            addView(credit)
        }
        val calculator = text(17f, Color.parseColor("#14283C"), bold = true).apply {
            text = "Calculator"
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(14))
            background = rounded(gold, 24)
            isClickable = true
            isFocusable = true
            setOnClickListener { openCalculator() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ScrollView(context).apply { addView(root) }, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(calculator, LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(dp(16), dp(8), dp(16), dp(16))
            })
        })
        load(prefs.getString("json", null))
    }

    override fun onResume() {
        super.onResume()
        // Rates update daily, so only fetch when a newer set is due.
        if (!loading && System.currentTimeMillis() / 1000 >= prefs.getLong("next", 0)) fetch()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun text(size: Float, color: Int = Color.WHITE, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun link(label: String, action: () -> Unit) = text(14f, gold).apply {
        text = label
        setPadding(dp(8), dp(14), dp(8), dp(14))
        isClickable = true
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }

    private fun name(code: String) =
        runCatching { Currency.getInstance(code).displayName }.getOrDefault(code)

    private fun column(value: View, picker: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(value, LinearLayout.LayoutParams(-1, dp(64)))
        addView(picker, LinearLayout.LayoutParams(-1, dp(72)))
    }

    // Closed: bold code over its name. Open: code and name side by side.
    private fun adapter() = object : ArrayAdapter<String>(this, 0, codes) {
        override fun getView(pos: Int, old: View?, parent: ViewGroup) =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(text(22f, bold = true).apply { text = codes[pos]; setPadding(0, 0, 0, 0) })
                addView(text(12f, muted).apply {
                    text = name(codes[pos]); gravity = Gravity.CENTER
                    maxLines = 2; setPadding(0, 0, 0, 0)
                })
            }
        override fun getDropDownView(pos: Int, old: View?, parent: ViewGroup) =
            text(16f).apply {
                text = "${codes[pos]}  ${name(codes[pos])}"
                setPadding(dp(16), dp(14), dp(16), dp(14))
            }
    }

    private fun setup(spinner: Spinner, selected: String, save: (String) -> Unit) {
        spinner.adapter = adapter()
        spinner.setSelection(codes.indexOf(selected).coerceAtLeast(0))
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                save(codes[pos]); update()
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
    }

    private fun load(json: String?) {
        if (json != null) {
            val data = JSONObject(json)
            val r = data.getJSONObject("rates")
            rates = r.keys().asSequence().associateWith { r.getDouble(it) }
            codes = rates.keys.sorted()
            val date = Date(data.getLong("time_last_update_unix") * 1000)
            val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            val next = Date(data.getLong("time_next_update_unix") * 1000)
            var info = "Rates from " + format.format(date) + "\nNext update due " + format.format(next)
            val checked = prefs.getLong("checked", 0)
            if (checked > 0) info += "\nLast checked " + format.format(Date(checked))
            status.text = info
        }
        setup(fromSpinner, from) { from = it }
        setup(toSpinner, to) { to = it }
        update()
    }

    private fun fetch(manual: Boolean = false) {
        loading = true
        if (manual) toast("Checking for new rates…")
        if (rates.isEmpty()) status.text = "Getting rates…"
        thread {
            val json = runCatching {
                val c = URL("https://open.er-api.com/v6/latest/USD").openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                val body = c.inputStream.bufferedReader().use { it.readText() }
                check(JSONObject(body).getString("result") == "success")
                body
            }.getOrNull()
            runOnUiThread {
                loading = false
                if (manual) {
                    val old = prefs.getString("json", null)
                    toast(when {
                        json == null -> "Couldn’t connect. Check your internet."
                        old != null && JSONObject(old).getLong("time_last_update_unix") ==
                            JSONObject(json).getLong("time_last_update_unix") -> "You already have the latest rates"
                        else -> "Rates updated"
                    })
                }
                if (json != null) {
                    prefs.edit().putLong("checked", System.currentTimeMillis()).putString("json", json)
                        .putLong("next", JSONObject(json).getLong("time_next_update_unix")).apply()
                    load(json)
                } else if (rates.isEmpty()) {
                    status.text = "Couldn’t get rates. Check your connection, then tap Refresh."
                } else if (!status.text.endsWith("(offline)")) {
                    status.append(" (offline)")
                }
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun openCalculator() {
        val standard = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
        if (runCatching { startActivity(standard.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return

        // Some phones don't register their calculator, so look for it by package name.
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo }
            .filter { it.packageName.contains("calc", ignoreCase = true) }
            .maxByOrNull { it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM }
        val found = app?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
        if (found != null) startActivity(found) else toast("No calculator app found")
    }

    private fun convert(code: String): String {
        val value = amount.text.toString().replace(',', '.').toDoubleOrNull() ?: return "—"
        val a = rates[from] ?: return "—"
        val b = rates[code] ?: return "—"
        val digits = runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrDefault(2)
        return NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = digits.coerceAtLeast(0)
            maximumFractionDigits = digits.coerceAtLeast(0)
        }.format(value / a * b)
    }

    private fun update() {
        if (!::others.isInitialized) return
        result.text = convert(to)
        // One shared size keeps the two main numbers matched, even when one is long.
        val size = when (maxOf(amount.length(), result.length())) {
            in 0..7 -> 30f
            in 8..9 -> 24f
            in 10..12 -> 19f
            else -> 15f
        }
        amount.textSize = size
        result.textSize = size
        others.removeAllViews()
        for (code in extras) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(card, 12)
                setPadding(dp(12), dp(6), dp(12), dp(6))
            }
            val label = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(text(18f, bold = true).apply { text = code })
                addView(text(13f, muted).apply { text = name(code) })
                isBaselineAligned = true
            }
            row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(text(20f).apply { text = convert(code); setTextIsSelectable(true) })
            others.addView(row, spaced(8))
        }
    }

    private fun settings() {
        val list = codes.toTypedArray()
        val labels = codes.map { "$it  ${name(it)}" }.toTypedArray()
        val checked = BooleanArray(list.size) { list[it] in extras }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Select up to 7 currencies")
            .setMultiChoiceItems(labels, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .show()
        // Override the click so an invalid choice keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val picked = list.filterIndexed { i, _ -> checked[i] }
            if (picked.size in 1..7) {
                extras = picked; update(); dialog.dismiss()
            } else {
                Toast.makeText(this, "You have ${picked.size} selected. Pick 1 to 7.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
