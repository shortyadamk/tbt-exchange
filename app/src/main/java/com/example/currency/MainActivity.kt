package com.example.currency

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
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

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        amount = EditText(this).apply {
            id = View.generateViewId()
            hint = "Amount"
            textSize = 28f
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = update()
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
            requestFocus()
        }
        result = text(28f).apply { setTextIsSelectable(true); maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(12, 28, 1, 2) }
        fromSpinner = Spinner(this)
        toSpinner = Spinner(this)

        val top = LinearLayout(this).apply {
            addView(column(amount, fromSpinner), LinearLayout.LayoutParams(0, -2, 1f))
            addView(column(result, toSpinner), LinearLayout.LayoutParams(0, -2, 1f))
        }
        others = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = text(13f)
        val credit = text(13f).apply {
            text = "Rates By Exchange Rate API"
            paint.isUnderlineText = true
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.exchangerate-api.com")))
            }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(top)
            addView(others)
            addView(status)
            addView(credit)
        }
        setContentView(ScrollView(this).apply { addView(root) })
        load(prefs.getString("json", null))
    }

    override fun onResume() {
        super.onResume()
        // Rates update daily, so only fetch when a newer set is due.
        if (!loading && System.currentTimeMillis() / 1000 >= prefs.getLong("next", 0)) fetch()
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun text(size: Float) = TextView(this).apply {
        textSize = size
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun column(value: View, picker: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
        addView(value, LinearLayout.LayoutParams(-1, dp(64)))
        addView(picker, LinearLayout.LayoutParams(-1, dp(56)))
    }

    private fun setup(spinner: Spinner, selected: String, save: (String) -> Unit) {
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, codes)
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
            status.text = "Rates from " + DateFormat.getDateTimeInstance().format(date)
        }
        setup(fromSpinner, from) { from = it }
        setup(toSpinner, to) { to = it }
        update()
    }

    private fun fetch() {
        loading = true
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
                if (json != null) {
                    prefs.edit().putString("json", json)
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
        others.removeAllViews()
        for (code in extras) {
            val row = LinearLayout(this)
            row.addView(text(22f).apply { text = code }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(text(22f).apply { text = convert(code); setTextIsSelectable(true) })
            others.addView(row)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "Settings")
        menu.add(0, 2, 1, "Refresh")
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == 1) settings() else if (item.itemId == 2 && !loading) fetch()
        return true
    }

    private fun settings() {
        val list = codes.toTypedArray()
        val checked = BooleanArray(list.size) { list[it] in extras }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Choose 4 or 5 currencies")
            .setMultiChoiceItems(list, checked) { _, i, on -> checked[i] = on }
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .show()
        // Override the click so an invalid choice keeps the dialog open.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val picked = list.filterIndexed { i, _ -> checked[i] }
            if (picked.size in 4..5) {
                extras = picked; update(); dialog.dismiss()
            } else {
                Toast.makeText(this, "You have ${picked.size} selected. Pick 4 or 5.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
