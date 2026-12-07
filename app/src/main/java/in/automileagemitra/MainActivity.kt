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
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF4F7FB.toInt())
        }
        fun heading(s: String, size: Float = 22f) = TextView(this).apply {
            text = s; textSize = size; setTextColor(0xFF12345A.toInt())
            setPadding(0, 10, 0, 10)
        }
        root.addView(heading("🚕 Auto Mileage Mitra", 25f))
        root.addView(heading("दिवसभराचे GPS किलोमीटर आणि CNG मायलेज", 15f))
        status = heading("प्रवास सुरू नाही", 17f); root.addView(status)
        distance = heading("एकूण: 0.00 KM", 28f); root.addView(distance)
        dailyDistance = heading("आजचे: 0.00 KM", 22f); root.addView(dailyDistance)
        gps = heading("GPS: तपासणी बाकी", 14f); root.addView(gps)

        val start = Button(this).apply { text = "दिवस सुरू करा  •  START"; setOnClickListener { ensurePermissionsAndStart() } }
        root.addView(start)
        root.addView(Button(this).apply {
            text = "दिवस बंद करा  •  STOP"
            setOnClickListener {
                stopService(Intent(this@MainActivity, GpsTrackingService::class.java))
                prefs.edit().putBoolean("tracking", false).apply()
                refresh()
            }
        })
        root.addView(heading("CNG Filling नोंद", 20f))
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
                kg.text.clear(); rupees.text.clear(); refresh()
                toast("Filling नोंद सेव्ह झाली")
            }
        })
        root.addView(Button(this).apply {
            text = "डेटा Backup / Share करा"
            setOnClickListener { shareBackup() }
        })
        root.addView(heading("Filling History आणि Average", 20f))
        history = heading("", 14f); root.addView(history)
        root.addView(Button(this).apply {
            text = "Samsung GPS / Battery Settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        })
        root.addView(heading("टीप: प्रत्येक वेळी शक्यतो एकाच पद्धतीने Full Tank करा. अचूक Average साठी सलग दोन Full Tank नोंदी आवश्यक आहेत.", 13f))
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
        distance.text = String.format(Locale.getDefault(), "एकूण: %.2f KM", km)
        dailyDistance.text = String.format(Locale.getDefault(), "आजचे: %.2f KM", todayKm)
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
