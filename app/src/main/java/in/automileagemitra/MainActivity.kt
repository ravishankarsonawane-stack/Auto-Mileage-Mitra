package com.automileagemitra

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.*
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {
    private val prefs by lazy { getSharedPreferences("amm", MODE_PRIVATE) }
    private lateinit var status: TextView
    private lateinit var distance: TextView
    private lateinit var dailyDistance: TextView
    private lateinit var gps: TextView
    private lateinit var history: TextView
    private lateinit var speedometer: SpeedometerView
    private lateinit var average: TextView
    private lateinit var topSpeed: TextView
    private val requestCode = 71
    private val uiHandler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() {
            refresh()
            uiHandler.postDelayed(this, 3000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        uiHandler.removeCallbacks(refreshTask)
        uiHandler.post(refreshTask)
    }

    override fun onPause() {
        uiHandler.removeCallbacks(refreshTask)
        super.onPause()
    }

    private fun render() {
        val navy = 0xFF17365D.toInt()
        val blue = 0xFF2476C7.toInt()
        val muted = 0xFF66758A.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 24)
            setBackgroundColor(0xFFF2F6FB.toInt())
        }
        fun label(s: String, size: Float = 16f, color: Int = navy, bold: Boolean = false) = TextView(this).apply {
            text = s; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(4, 5, 4, 5)
        }
        fun card() = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 12)
            setBackgroundColor(0xFFFFFFFF.toInt()); elevation = 3f
        }
        root.addView(label("🚕 Auto Mileage Mitra", 23f, navy, true))
        status = label("● प्रवास बंद आहे", 15f, muted, true); root.addView(status)
        gps = label("GPS तपासणी बाकी", 13f, muted); root.addView(gps)

        val gauge = card()
        gauge.addView(label("सध्याचा वेग", 15f, muted, true).apply { gravity = android.view.Gravity.CENTER })
        speedometer = SpeedometerView(this)
        gauge.addView(speedometer, LinearLayout.LayoutParams(-1, (270 * resources.displayMetrics.density).toInt()))
        root.addView(gauge, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 })

        val stats = card()
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        distance = label("0.0 KM", 23f, navy, true)
        dailyDistance = label("0.0 KM", 23f, navy, true)
        fun metric(caption: String, value: TextView) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(caption, 13f, muted, true)); addView(value)
        }
        r1.addView(metric("एकूण अंतर", distance), LinearLayout.LayoutParams(0, -2, 1f))
        r1.addView(metric("आजचे अंतर", dailyDistance), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(r1)
        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        average = label("0 KM/H", 21f, blue, true)
        topSpeed = label("0 KM/H", 21f, blue, true)
        r2.addView(metric("सरासरी वेग", average), LinearLayout.LayoutParams(0, -2, 1f))
        r2.addView(metric("कमाल वेग", topSpeed), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(r2)
        root.addView(stats, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 12 })

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(Button(this).apply { text = "▶ START"; setOnClickListener { ensurePermissionsAndStart() } }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(Button(this).apply {
            text = "■ STOP"
            setOnClickListener {
                stopService(Intent(this@MainActivity, GpsTrackingService::class.java))
                prefs.edit().putBoolean("tracking", false).putFloat("current_speed_kmh", 0f).remove("tracking_start_ms").apply()
                refresh()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(controls)

        root.addView(label("⛽ CNG Filling नोंद", 19f, navy, true))
        val kg = EditText(this).apply { hint = "भरलेले CNG किलो (उदा. 3.20)"; inputType = 8194 }
        val rupees = EditText(this).apply { hint = "एकूण रुपये (ऐच्छिक)"; inputType = 2 }
        val full = CheckBox(this).apply { text = "टाकी पूर्ण भरली (Full Tank)"; isChecked = true }
        root.addView(kg); root.addView(rupees); root.addView(full)
        root.addView(Button(this).apply {
            text = "Filling सेव्ह करा"
            setOnClickListener {
                val k = kg.text.toString().toDoubleOrNull()
                if (k == null || k <= 0) { toast("कृपया योग्य CNG किलो भरा"); return@setOnClickListener }
                saveFill(k, rupees.text.toString().toDoubleOrNull() ?: 0.0, full.isChecked)
                kg.text.clear(); rupees.text.clear(); refresh(); toast("Filling नोंद सेव्ह झाली")
            }
        })
        root.addView(Button(this).apply { text = "डेटा Backup / Share करा"; setOnClickListener { shareBackup() } })
        root.addView(label("Filling History आणि Average", 18f, navy, true))
        history = label("", 13f, muted); root.addView(history)
        root.addView(Button(this).apply {
            text = "Samsung GPS / Battery Settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        })
        root.addView(label("टीप: अचूक CNG Average साठी सलग दोन Full Tank नोंदी आवश्यक आहेत.", 12f, muted))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun ensurePermissionsAndStart() {
        val needed = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), requestCode)
            return
        }
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            // Start while app is visible; Android may require granting "Allow all the time" in app settings.
            toast("पार्श्वभूमी GPS साठी App permissions मध्ये Location → Allow all the time निवडा.")
        }
        ContextCompat.startForegroundService(this, Intent(this, GpsTrackingService::class.java))
        if (!prefs.getBoolean("tracking", false)) prefs.edit().putLong("tracking_start_ms", System.currentTimeMillis()).apply()
        prefs.edit().putBoolean("tracking", true).apply()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == this.requestCode && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            ensurePermissionsAndStart()
        } else toast("GPS permission आवश्यक आहे.")
    }

    private fun saveFill(kg: Double, rupees: Double, isFull: Boolean) {
        val arr = JSONArray(prefs.getString("fills", "[]"))
        val nowKm = prefs.getFloat("distance_km", 0f).toDouble()
        val previous = if (arr.length() > 0) arr.getJSONObject(arr.length()-1) else null
        val previousKm = previous?.optDouble("kmAtFill", nowKm) ?: nowKm
        val tripKm = (nowKm - previousKm).coerceAtLeast(0.0)
        val average = if (previous != null && isFull && previous.optBoolean("full", true) && kg > 0) tripKm / kg else 0.0
        val item = JSONObject().put("date", SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date()))
            .put("kg", kg).put("rupees", rupees).put("full", isFull).put("kmAtFill", nowKm)
            .put("tripKm", tripKm).put("average", average)
        arr.put(item)
        prefs.edit().putString("fills", arr.toString()).apply()
    }

    private fun refresh() {
        ensureTodayBucket()
        val km = prefs.getFloat("distance_km", 0f)
        val todayKm = prefs.getFloat("daily_distance_km", 0f)
        distance.text = String.format(Locale.getDefault(), "%.1f KM", km)
        dailyDistance.text = String.format(Locale.getDefault(), "%.1f KM", todayKm)
        val currentSpeed = prefs.getFloat("current_speed_kmh", 0f)
        speedometer.speed = currentSpeed
        average.text = if (todayKm > 0) String.format(Locale.getDefault(), "%.1f KM/H", todayKm / maxOf(1.0, (System.currentTimeMillis() - prefs.getLong("tracking_start_ms", System.currentTimeMillis())) / 3600000.0)) else "0 KM/H"
        topSpeed.text = String.format(Locale.getDefault(), "%.0f KM/H", prefs.getFloat("top_speed_kmh", 0f))
        status.text = if (prefs.getBoolean("tracking", false)) "प्रवास सुरू आहे" else "प्रवास बंद आहे"
        gps.text = "GPS सेवा: ${if (prefs.getBoolean("tracking", false)) "चालू" else "बंद"}"
        val arr = JSONArray(prefs.getString("fills", "[]"))
        val lines = mutableListOf<String>()
        for (i in arr.length()-1 downTo 0) {
            val o = arr.getJSONObject(i)
            val avg = o.optDouble("average", 0.0)
            lines.add("${o.optString("date")}  |  ${o.optDouble("kg")} KG  |  ${o.optDouble("tripKm")} KM" +
                if (avg > 0) "  |  ${"%.2f".format(avg)} KM/KG" else "  |  Average पुढील Full Filling नंतर")
        }
        history.text = if (lines.isEmpty()) "अजून Filling नोंद नाही." else lines.joinToString("\n\n")
    }

    private fun ensureTodayBucket() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.getString("daily_date", "") != today) {
            prefs.edit().putString("daily_date", today).putFloat("daily_distance_km", 0f).apply()
        }
    }

    private fun shareBackup() {
        val data = JSONObject()
            .put("app", "Auto Mileage Mitra")
            .put("exportedAt", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            .put("totalDistanceKm", prefs.getFloat("distance_km", 0f).toDouble())
            .put("dailyDate", prefs.getString("daily_date", ""))
            .put("dailyDistanceKm", prefs.getFloat("daily_distance_km", 0f).toDouble())
            .put("fills", JSONArray(prefs.getString("fills", "[]")))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Auto Mileage Mitra Backup")
            putExtra(Intent.EXTRA_TEXT, data.toString(2))
        }
        startActivity(Intent.createChooser(send, "Backup कुठे सेव्ह करायचा?"))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}


private class SpeedometerView(context: android.content.Context) : View(context) {
    var speed: Float = 0f
        set(value) { field = value.coerceIn(0f, 160f); invalidate() }
    private val arc = android.graphics.Paint(3).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 14f; strokeCap = android.graphics.Paint.Cap.ROUND }
    private val tick = android.graphics.Paint(3).apply { color = 0xFF53657A.toInt(); strokeWidth = 2f }
    private val txt = android.graphics.Paint(3).apply { color = 0xFF34465E.toInt(); textAlign = android.graphics.Paint.Align.CENTER; textSize = 14f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val needle = android.graphics.Paint(3).apply { color = 0xFF2476C7.toInt(); strokeWidth = 5f; strokeCap = android.graphics.Paint.Cap.ROUND }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f; val cy = height * .57f; val radius = minOf(width * .39f, height * .43f)
        val oval = android.graphics.RectF(cx-radius, cy-radius, cx+radius, cy+radius)
        arc.color = 0xFFE3EAF2.toInt(); canvas.drawArc(oval, 135f, 270f, false, arc)
        arc.color = 0xFF2476C7.toInt(); canvas.drawArc(oval, 135f, 270f * speed / 160f, false, arc)
        for (i in 0..16) {
            val a = Math.toRadians(135.0 + i * 270.0 / 16)
            val inner = radius - 14f; val outer = radius + 2f
            canvas.drawLine(cx + inner*kotlin.math.cos(a).toFloat(), cy + inner*kotlin.math.sin(a).toFloat(),
                cx + outer*kotlin.math.cos(a).toFloat(), cy + outer*kotlin.math.sin(a).toFloat(), tick)
            if (i % 2 == 0) canvas.drawText((i*10).toString(), cx+(radius-34f)*kotlin.math.cos(a).toFloat(),
                cy+(radius-34f)*kotlin.math.sin(a).toFloat()+5f, txt)
        }
        val a = Math.toRadians(135.0 + 270.0 * speed / 160f)
        canvas.drawLine(cx, cy, cx+(radius-48f)*kotlin.math.cos(a).toFloat(), cy+(radius-48f)*kotlin.math.sin(a).toFloat(), needle)
        canvas.drawCircle(cx, cy, 8f, needle)
        txt.color = 0xFF17365D.toInt(); txt.textSize = 42f
        canvas.drawText(String.format(Locale.getDefault(), "%.0f", speed), cx, cy+58f, txt)
        txt.color = 0xFF66758A.toInt(); txt.textSize = 14f
        canvas.drawText("KM/H", cx, cy+82f, txt)
    }
}
