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
    private lateinit var history: LinearLayout
    private lateinit var fillProgress: TextView
    private lateinit var fillKgValue: TextView
    private lateinit var fillCostValue: TextView
    private lateinit var previousFillDistance: TextView
    private lateinit var fillMileageValue: TextView
    private lateinit var speedometer: SpeedometerView
    private lateinit var average: TextView
    private lateinit var topSpeed: TextView
    private lateinit var homeCngValue: TextView
    private lateinit var homeCostValue: TextView
    private lateinit var homeMileageValue: TextView
    private lateinit var tripHistory: TextView
    private lateinit var fillReport: TextView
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
        // One-time clean start for the corrected GPS odometer. Old mileage
        // totals/history are intentionally cleared so the new measurement starts at zero.
        if (prefs.getInt("gps_engine_version", 0) < 2) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            prefs.edit()
                .putInt("gps_engine_version", 2)
                .putString("daily_date", today)
                .putFloat("distance_km", 0f)
                .putFloat("daily_distance_km", 0f)
                .putFloat("trip_distance_km", 0f)
                .putFloat("current_speed_kmh", 0f)
                .putFloat("top_speed_kmh", 0f)
                .putString("fills", "[]")
                .putString("trips", "[]")
                .remove("last_lat").remove("last_lon")
                .remove("last_location_time_ms")
                .remove("last_location_elapsed_ns")
                .remove("last_location_accuracy")
                .putBoolean("tracking", false)
                .apply()
        }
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
        val navy = 0xFFFFFFFF.toInt()
        val blue = 0xFFFF8A00.toInt()
        val yellow = 0xFFFFD400.toInt()
        val muted = 0xFFB8C3C8.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF000000.toInt())
            fitsSystemWindows = true
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(14, 5, 14, 5)
            setBackgroundColor(0xFF000000.toInt())
        }
        val logo = TextView(this).apply {
            text = "🛺"; textSize = 31f; setPadding(0, 0, 10, 0)
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(TextView(this).apply {
            text = "Auto Mileage Mitra"; textSize = 20f
            setTextColor(0xFFFFFFFF.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        brand.addView(TextView(this).apply {
            text = "तुमचा प्रवास • तुमचा हिशोब"; textSize = 11f
            setTextColor(0xFFFFD400.toInt())
        })
        header.addView(logo)
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val live = TextView(this).apply {
            text = "⚙"; textSize = 26f; setTextColor(0xFFFFD400.toInt())
        }
        header.addView(live)
        root.addView(header)

        val pageHost = FrameLayout(this).apply {
            setPadding(10, 7, 10, 5)
        }
        root.addView(pageHost, LinearLayout.LayoutParams(-1, 0, 1f))

        fun text(s: String, size: Float = 15f, color: Int = navy, bold: Boolean = false) =
            TextView(this).apply {
                text = s
                textSize = size * 1.10f
                setTextColor(color)
                setTypeface(android.graphics.Typeface.create(
                    "sans-serif", if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.BOLD
                ))
                setIncludeFontPadding(true)
                setPadding(3, 2, 3, 2)
            }
        fun card(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 7, 10, 7)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF101214.toInt())
                cornerRadius = 16f * resources.displayMetrics.density
                setStroke((1.5f * resources.displayMetrics.density).toInt(), 0xFF263238.toInt())
            }
            elevation = 4f
        }
        fun metric(caption: String, value: TextView): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 5, 6, 5)
            addView(text(caption, 13f, 0xFFFFD400.toInt(), true))
            addView(value)
        }
        fun row(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(caption: String, color: Int = blue, action: () -> Unit) = Button(this).apply {
            text = caption
            isAllCaps = false
            textSize = 16f
            // High-contrast app-style buttons: dark text on yellow, white on orange.
            setTextColor(if (color == yellow) 0xFF171B20.toInt() else 0xFFFFFFFF.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            minHeight = (50 * resources.displayMetrics.density).toInt()
            elevation = 3f
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(color)
                cornerRadius = 12f * resources.displayMetrics.density
            }
            setOnClickListener { action() }
        }

        val home = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val homeTop = row()
        val welcome = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        welcome.addView(text("आजचा प्रवास", 19f, 0xFFFFFFFF.toInt(), true))
        status = text("● प्रवास बंद आहे", 12f, muted, true)
        welcome.addView(status)
        homeTop.addView(welcome, LinearLayout.LayoutParams(0, -2, 1f))
        gps = text("GPS तयार", 12f, blue, true)
        homeTop.addView(gps)
        home.addView(homeTop)

        val controls = row().apply { setPadding(0, 5, 0, 7) }
        controls.addView(button("▶ प्रवास सुरू", blue) { ensurePermissionsAndStart() },
            LinearLayout.LayoutParams(0, (52 * resources.displayMetrics.density).toInt(), 1f).apply { rightMargin = 6 })
        controls.addView(button("■ थांबवा", yellow) {
            if (prefs.getBoolean("tracking", false)) saveCurrentTrip()
            stopService(Intent(this@MainActivity, GpsTrackingService::class.java))
            prefs.edit().putBoolean("tracking", false).putFloat("current_speed_kmh", 0f)
                .remove("tracking_start_ms").remove("last_lat").remove("last_lon").apply()
            refresh()
        }, LinearLayout.LayoutParams(0, (52 * resources.displayMetrics.density).toInt(), 1f).apply { leftMargin = 6 })
        val gauge = card().apply {
            setPadding(8, 7, 8, 8)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF080A0B.toInt())
                cornerRadius = 20f * resources.displayMetrics.density
                setStroke((1 * resources.displayMetrics.density).toInt(), 0xFF263238.toInt())
            }
        }
        gauge.addView(text("LIVE SPEEDOMETER", 13f, 0xFFFFD400.toInt(), true).apply {
            gravity = android.view.Gravity.CENTER
        })
        speedometer = SpeedometerView(this)
        gauge.addView(speedometer, LinearLayout.LayoutParams(-1, (175 * resources.displayMetrics.density).toInt()))
        home.addView(gauge, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 9 })

        val stats = card().apply {
            setPadding(10, 8, 10, 8)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF101214.toInt())
                cornerRadius = 18f * resources.displayMetrics.density
                setStroke((1 * resources.displayMetrics.density).toInt(), 0xFF263238.toInt())
            }
        }
        val firstMetrics = row()
        distance = text("0.0 KM", 31f, 0xFFFFD400.toInt(), true)
        dailyDistance = text("0.0 KM", 29f, 0xFFFFD400.toInt(), true)
        firstMetrics.addView(metric("या ट्रिपचे अंतर", distance), LinearLayout.LayoutParams(0, -2, 1f))
        firstMetrics.addView(metric("आजचे एकूण KM", dailyDistance), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(firstMetrics)
        val secondMetrics = row()
        average = text("0 KM/H", 21f, 0xFFFFD400.toInt(), true)
        topSpeed = text("0 KM/H", 21f, 0xFFFFD400.toInt(), true)
        secondMetrics.addView(metric("सरासरी वेग", average), LinearLayout.LayoutParams(0, -2, 1f))
        secondMetrics.addView(metric("कमाल वेग", topSpeed), LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(secondMetrics)
        home.addView(stats, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 })

        // Three prominent dashboard tiles matching the approved reference screen.
        val homeFuelRow = row().apply { setPadding(0, 0, 0, 8) }
        fun homeTile(symbol: String, caption: String, value: TextView, tint: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(5, 9, 5, 9)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF080808.toInt())
                    cornerRadius = 16f * resources.displayMetrics.density
                    setStroke((2f * resources.displayMetrics.density).toInt(), tint)
                }
                addView(text(symbol, 25f, tint, true).apply { gravity = android.view.Gravity.CENTER })
                addView(text(caption, 12f, 0xFFFFFFFF.toInt(), true).apply { gravity = android.view.Gravity.CENTER })
                addView(value.apply { gravity = android.view.Gravity.CENTER })
            }
        }
        homeCngValue = text("-- KG", 20f, 0xFFFFD400.toInt(), true)
        homeCostValue = text("₹ --", 20f, 0xFFFF8A00.toInt(), true)
        homeMileageValue = text("--", 20f, 0xFFFFD400.toInt(), true)
        homeFuelRow.addView(homeTile("⛽", "CNG", homeCngValue, 0xFF39E600.toInt()),
            LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 4 })
        homeFuelRow.addView(homeTile("₹", "खर्च", homeCostValue, 0xFFFF8A00.toInt()),
            LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 2; rightMargin = 2 })
        homeFuelRow.addView(homeTile("◉", "मायलेज", homeMileageValue, 0xFFE34BEF.toInt()),
            LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 4 })
        home.addView(homeFuelRow)
        home.addView(controls)

        home.addView(text("🛺  सुरक्षित प्रवास • जास्त बचत", 15f, 0xFFFFD400.toInt(), true).apply {
            gravity = android.view.Gravity.CENTER
            setPadding(4, 7, 4, 7)
        })

        val cngPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val cngScrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(3, 3, 3, 12)
        }
        cngScrollContent.addView(text("CNG Mileage Details", 22f, yellow, true))
        cngScrollContent.addView(text("प्रत्येक Filling नंतरचा स्पष्ट हिशोब", 13f, muted, true))

        val mileagePanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(5, 5, 5, 5)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF090909.toInt())
                cornerRadius = 18f * resources.displayMetrics.density
                setStroke((2 * resources.displayMetrics.density).toInt(), 0xFFFF8A00.toInt())
            }
            elevation = 5f
        }
        val panelTitle = text("⛽  CNG मायलेज माहिती", 19f, 0xFF101010.toInt(), true)
        panelTitle.setPadding(10, 8, 10, 8)
        mileagePanel.addView(panelTitle)
        fun metricTile(title: String, value: TextView): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(10, 12, 6, 12)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xFF090909.toInt())
                    cornerRadius = 10f * resources.displayMetrics.density
                    setStroke((1 * resources.displayMetrics.density).toInt(), 0xFFFFC400.toInt())
                }
                addView(text(title, 14f, 0xFFFFFFFF.toInt(), true))
                addView(value)
            }
        }
        val topGrid = row()
        fillProgress = text("0.00 KM", 29f, 0xFF39E600.toInt(), true)
        fillKgValue = text("-- KG", 27f, 0xFFFFD400.toInt(), true)
        topGrid.addView(metricTile("शेवटच्या Filling नंतर चाललेले अंतर", fillProgress),
            LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = 4 })
        topGrid.addView(metricTile("CNG भरलेली मात्रा", fillKgValue),
            LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 4 })
        mileagePanel.addView(topGrid)
        val bottomGrid = row().apply { setPadding(0, 6, 0, 0) }
        fillCostValue = text("₹ --", 27f, yellow, true)
        previousFillDistance = text("-- KM", 27f, 0xFFE34BEF.toInt(), true)
        bottomGrid.addView(metricTile("खर्च झालेले पैसे", fillCostValue),
            LinearLayout.LayoutParams(0, -1, 1f).apply { rightMargin = 4 })
        bottomGrid.addView(metricTile("मागील Filling पासून चाललेले अंतर", previousFillDistance),
            LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = 4 })
        mileagePanel.addView(bottomGrid)
        val averagePanel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(12, 10, 12, 10)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF090909.toInt())
                cornerRadius = 12f * resources.displayMetrics.density
                setStroke((2 * resources.displayMetrics.density).toInt(), yellow)
            }
        }
        averagePanel.addView(text("KM/KG मायलेज", 17f, 0xFFFFFFFF.toInt(), true),
            LinearLayout.LayoutParams(0, -2, 1f))
        fillMileageValue = text("-- KM/KG", 27f, 0xFF39E600.toInt(), true)
        averagePanel.addView(fillMileageValue)
        mileagePanel.addView(averagePanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 6 })
        cngScrollContent.addView(mileagePanel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8; bottomMargin = 12 })

        val formCard = card()
        formCard.addView(text("नवीन CNG Filling", 18f, yellow, true))
        val kg = EditText(this).apply {
            hint = "भरलेले CNG किलो (उदा. 3.20)"
            textSize = 18f; inputType = 8194; setSingleLine(true)
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFCDD2D8.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(yellow)
        }
        val rupees = EditText(this).apply {
            hint = "एकूण रुपये (ऐच्छिक)"
            textSize = 18f; inputType = 2; setSingleLine(true)
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFCDD2D8.toInt())
            backgroundTintList = android.content.res.ColorStateList.valueOf(yellow)
        }
        val full = CheckBox(this).apply {
            text = "टाकी पूर्ण भरली (Full Tank)"; textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            buttonTintList = android.content.res.ColorStateList.valueOf(yellow)
            isChecked = true
        }
        formCard.addView(kg); formCard.addView(rupees); formCard.addView(full)
        formCard.addView(button("Filling सेव्ह करा", yellow) {
            val k = kg.text.toString().toDoubleOrNull()
            if (k == null || k <= 0) { toast("कृपया योग्य CNG किलो भरा"); return@button }
            saveFill(k, rupees.text.toString().toDoubleOrNull() ?: 0.0, full.isChecked)
            kg.text.clear(); rupees.text.clear(); refresh(); toast("CNG नोंद सेव्ह झाली")
        })
        formCard.visibility = View.GONE
        cngScrollContent.addView(formCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
        val historyCard = card()
        historyCard.addView(text("Filling History", 18f, yellow, true))
        history = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        historyCard.addView(history)
        historyCard.visibility = View.GONE
        cngScrollContent.addView(historyCard)
        val cngActions = row().apply { setPadding(0, 5, 0, 8) }
        cngActions.addView(button("⛽ New Filling", blue) {
            formCard.visibility = if (formCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            if (formCard.visibility == View.VISIBLE) cngScrollContent.post { cngScrollContent.requestChildFocus(formCard, formCard) }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = 4 })
        cngActions.addView(button("▤ View History", yellow) {
            historyCard.visibility = if (historyCard.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 4 })
        cngScrollContent.addView(cngActions, 0)
        cngPage.addView(cngScrollContent)
        val reportPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        reportPage.addView(text("📊 REPORTS & MILEAGE", 22f, yellow, true))
        reportPage.addView(text("प्रत्येक Filling मधील अंतर आणि प्रत्यक्ष मायलेज", 13f, muted, true))
        val reportScroll = ScrollView(this).apply { isFillViewport = true }
        val reportContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val reportCard = card().apply {
            setPadding(12, 12, 12, 12)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF080808.toInt())
                cornerRadius = 18f * resources.displayMetrics.density
                setStroke((2f * resources.displayMetrics.density).toInt(), yellow)
            }
        }
        reportCard.addView(text("⛽  FILLING ते FILLING हिशोब", 18f, yellow, true))
        reportCard.addView(text("प्रत्येक दोन सलग फीलिंगमधील अंतर आणि त्या टप्प्याचे मायलेज", 12f, 0xFFFFFFFF.toInt(), true))
        fillReport = text("अजून Filling नोंद नाही.", 15f, 0xFFFFFFFF.toInt(), true).apply {
            setPadding(4, 10, 4, 8)
            setLineSpacing(5f, 1.05f)
        }
        reportCard.addView(fillReport)
        reportContent.addView(reportCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 10 })
        val tripCard = card().apply {
            setPadding(12, 12, 12, 12)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF080808.toInt())
                cornerRadius = 18f * resources.displayMetrics.density
                setStroke((2f * resources.displayMetrics.density).toInt(), 0xFFFF8A00.toInt())
            }
        }
        tripCard.addView(text("🚕  TRIP HISTORY", 18f, yellow, true))
        tripHistory = text("अजून ट्रिप नोंद नाही.", 14f, 0xFFFFFFFF.toInt(), true).apply {
            setPadding(4, 8, 4, 8)
            setLineSpacing(4f, 1.05f)
        }
        tripCard.addView(tripHistory)
        reportContent.addView(tripCard)
        reportScroll.addView(reportContent)
        reportPage.addView(reportScroll)

        val mapPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mapPage.addView(text("📍 GPS प्रवास", 21f, navy, true))
        val mapCard = card()
        mapCard.addView(text("GPS ट्रॅकिंग", 16f, navy, true))
        mapCard.addView(text("प्रवास सुरू केल्यावर अंतर आणि लोकेशन अपडेट होईल.", 14f, muted))
        mapCard.addView(text("नकाशा दृश्य पुढील अपडेटमध्ये जोडले जाईल. सध्याचे GPS अंतर मोजणे सुरूच राहील.", 13f, blue))
        mapPage.addView(mapCard)
        mapPage.addView(button("लोकेशन सेटिंग उघडा", blue) {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        })

        val morePage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        morePage.addView(text("⚙️ अधिक पर्याय", 21f, navy, true))
        morePage.addView(text("डेटा सुरक्षित ठेवण्यासाठी वेळोवेळी बॅकअप घ्या.", 13f, muted))
        morePage.addView(button("डेटा Backup / Share करा", blue) { shareBackup() })
        morePage.addView(button("Samsung GPS / Battery Settings", yellow) {
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        })
        morePage.addView(text("अचूक CNG Average साठी सलग दोन Full Tank नोंदी आवश्यक आहेत.", 12f, muted))

        val cngScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(0xFF000000.toInt())
            addView(cngPage)
        }
        val pages = listOf(home, cngScroll, reportPage, mapPage, morePage)
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(3, 2, 3, 2)
            minimumHeight = (48 * resources.displayMetrics.density).toInt()
            setBackgroundColor(0xFF171B20.toInt())
            elevation = 8f
        }
        val names = listOf("⌂\nमुख्य", "⛽\nCNG", "▥\nरिपोर्ट", "●\nGPS", "⚙\nअधिक")
        var selected = 0
        fun showPage(index: Int) {
            selected = index
            pageHost.removeAllViews()
            pageHost.addView(pages[index], FrameLayout.LayoutParams(-1, -1))
            for (i in 0 until nav.childCount) {
                (nav.getChildAt(i) as TextView).apply {
                    setTextColor(if (i == selected) blue else muted)
                    setBackgroundColor(if (i == selected) 0xFF332900.toInt() else 0xFF000000.toInt())
                }
            }
            refresh()
        }
        names.forEachIndexed { index, name ->
            val item = TextView(this).apply {
                text = name
                textSize = 12f
                gravity = android.view.Gravity.CENTER
                setPadding(1, 5, 1, 5)
                minHeight = (44 * resources.displayMetrics.density).toInt()
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setOnClickListener { showPage(index) }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        showPage(0)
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
        // Every deliberate START begins a fresh trip and clears the previous GPS baseline.
        val startNow = System.currentTimeMillis()
        prefs.edit().putFloat("trip_distance_km", 0f)
            .putLong("trip_start_ms", startNow)
            .putLong("tracking_start_ms", startNow)
            .remove("last_lat").remove("last_lon").remove("last_location_time_ms")
            .putBoolean("tracking", true).apply()
        ContextCompat.startForegroundService(this, Intent(this, GpsTrackingService::class.java))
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

    private fun editFill(index: Int) {
        val arr = JSONArray(prefs.getString("fills", "[]"))
        if (index !in 0 until arr.length()) return
        val item = arr.getJSONObject(index)
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 8, 20, 4)
        }
        fun field(hintText: String, value: String, numeric: Boolean = false): EditText =
            EditText(this).apply {
                hint = hintText
                setSingleLine(true)
                setText(value)
                inputType = if (numeric) 8194 else android.text.InputType.TYPE_CLASS_TEXT
            }
        val dateField = field("दिनांक व वेळ (dd-MM-yyyy HH:mm)", item.optString("date"))
        val kgField = field("CNG किलो", item.optDouble("kg").toString(), true)
        val rupeesField = field("रक्कम रुपये", item.optDouble("rupees").toString(), true)
        val fullField = CheckBox(this).apply {
            text = "टाकी पूर्ण भरली (Full Tank)"
            isChecked = item.optBoolean("full", true)
        }
        form.addView(dateField); form.addView(kgField); form.addView(rupeesField); form.addView(fullField)
        android.app.AlertDialog.Builder(this)
            .setTitle("Filling नोंद Edit करा")
            .setView(form)
            .setNegativeButton("रद्द", null)
            .setPositiveButton("सेव्ह करा") { _, _ ->
                val kg = kgField.text.toString().toDoubleOrNull()
                val rupees = rupeesField.text.toString().toDoubleOrNull()
                if (kg == null || kg <= 0 || rupees == null || rupees < 0 || dateField.text.isNullOrBlank()) {
                    toast("दिनांक, योग्य किलो आणि रक्कम भरा")
                    return@setPositiveButton
                }
                item.put("date", dateField.text.toString().trim())
                    .put("kg", kg).put("rupees", rupees).put("full", fullField.isChecked)
                recalculateFills(arr)
                prefs.edit().putString("fills", arr.toString()).apply()
                refresh()
                toast("Filling नोंद अपडेट झाली")
            }.show()
    }

    private fun recalculateFills(arr: JSONArray) {
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (i == 0) {
                item.put("tripKm", 0.0).put("average", 0.0)
            } else {
                val previous = arr.getJSONObject(i - 1)
                val km = (item.optDouble("kmAtFill") - previous.optDouble("kmAtFill")).coerceAtLeast(0.0)
                val kg = item.optDouble("kg", 0.0)
                val avg = if (item.optBoolean("full", true) && previous.optBoolean("full", true) && kg > 0) km / kg else 0.0
                item.put("tripKm", km).put("average", avg)
            }
        }
    }

    private fun refresh() {
        ensureTodayBucket()
        val todayKm = prefs.getFloat("daily_distance_km", 0f)
        val tripKm = prefs.getFloat("trip_distance_km", 0f)
        distance.text = String.format(Locale.getDefault(), "%.1f KM", tripKm)
        dailyDistance.text = String.format(Locale.getDefault(), "%.1f KM", todayKm)
        val currentSpeed = prefs.getFloat("current_speed_kmh", 0f)
        speedometer.speed = currentSpeed
        average.text = if (todayKm > 0) String.format(Locale.getDefault(), "%.1f KM/H", todayKm / maxOf(1.0, (System.currentTimeMillis() - prefs.getLong("tracking_start_ms", System.currentTimeMillis())) / 3600000.0)) else "0 KM/H"
        topSpeed.text = String.format(Locale.getDefault(), "%.0f KM/H", prefs.getFloat("top_speed_kmh", 0f))
        status.text = if (prefs.getBoolean("tracking", false)) "प्रवास सुरू आहे" else "प्रवास बंद आहे"
        gps.text = "GPS सेवा: ${if (prefs.getBoolean("tracking", false)) "चालू" else "बंद"}"
        val arr = JSONArray(prefs.getString("fills", "[]"))
        if (::homeCngValue.isInitialized) {
            val lastDashFill = if (arr.length() > 0) arr.getJSONObject(arr.length() - 1) else null
            homeCngValue.text = if (lastDashFill != null) String.format(Locale.getDefault(), "%.2f KG", lastDashFill.optDouble("kg")) else "-- KG"
            homeCostValue.text = if (lastDashFill != null && lastDashFill.optDouble("rupees") > 0)
                String.format(Locale.getDefault(), "₹ %.0f", lastDashFill.optDouble("rupees")) else "₹ --"
            val dashAvg = if (lastDashFill != null) lastDashFill.optDouble("average", 0.0) else 0.0
            homeMileageValue.text = if (dashAvg > 0) String.format(Locale.getDefault(), "%.1f", dashAvg) else "--"
        }
        val currentOdometer = prefs.getFloat("distance_km", 0f).toDouble()
        val lastFill = if (arr.length() > 0) arr.getJSONObject(arr.length() - 1) else null
        val kmAfterLastFill = if (lastFill != null)
            (currentOdometer - lastFill.optDouble("kmAtFill", currentOdometer)).coerceAtLeast(0.0) else 0.0
        if (::fillProgress.isInitialized) {
            fillProgress.text = String.format(Locale.getDefault(), "%.2f KM", kmAfterLastFill)
            fillKgValue.text = if (lastFill != null) String.format(Locale.getDefault(), "%.2f KG", lastFill.optDouble("kg")) else "-- KG"
            fillCostValue.text = if (lastFill != null && lastFill.optDouble("rupees") > 0)
                String.format(Locale.getDefault(), "₹ %.0f", lastFill.optDouble("rupees")) else "₹ --"
            val previousInterval = if (lastFill != null) lastFill.optDouble("tripKm", 0.0) else 0.0
            previousFillDistance.text = if (arr.length() > 1)
                String.format(Locale.getDefault(), "%.2f KM", previousInterval) else "-- KM"
            val lastAverage = if (lastFill != null) lastFill.optDouble("average", 0.0) else 0.0
            fillMileageValue.text = if (lastAverage > 0)
                String.format(Locale.getDefault(), "%.2f KM/KG", lastAverage) else "-- KM/KG"
        }
        val lines = mutableListOf<String>()
        for (i in arr.length()-1 downTo 0) {
            val o = arr.getJSONObject(i)
            val avg = o.optDouble("average", 0.0)
            val intervalKm = o.optDouble("tripKm", 0.0)
            val cost = o.optDouble("rupees", 0.0)
            val detail = if (i == 0) {
                "पहिली Filling — पुढील Filling पासून अंतर मोजले जाईल"
            } else {
                "मागील Filling पासून चालले: ${String.format(Locale.getDefault(), "%.2f", intervalKm)} KM"
            }
            val mileage = if (avg > 0) {
                "मायलेज: ${String.format(Locale.getDefault(), "%.2f", avg)} KM/KG"
            } else if (i == 0) {
                "मायलेज: पुढील Full Tank नोंदीनंतर"
            } else {
                "मायलेज: सलग दोन Full Tank नोंदी आवश्यक"
            }
            lines.add(
                "दिनांक: ${o.optString("date")}\n" +
                "CNG भरले: ${String.format(Locale.getDefault(), "%.2f", o.optDouble("kg"))} KG" +
                (if (cost > 0) "   |   खर्च: ₹${String.format(Locale.getDefault(), "%.0f", cost)}" else "") +
                "\n$detail\n$mileage"
            )
        }
        history.removeAllViews()
        if (arr.length() == 0) {
            history.addView(text("अजून Filling नोंद नाही. पहिली Filling सेव्ह केल्यावर हिशोब सुरू होईल.", 14f, 0xFFFFFFFF.toInt()))
        } else {
            for (i in arr.length() - 1 downTo 0) {
                val item = arr.getJSONObject(i)
                val avg = item.optDouble("average", 0.0)
                val info = text(
                    "दिनांक: ${item.optString("date")}\nCNG: ${"%.2f".format(item.optDouble("kg"))} KG  |  खर्च: ₹${"%.0f".format(item.optDouble("rupees"))}\nअंतर: ${"%.2f".format(item.optDouble("tripKm"))} KM  |  मायलेज: ${if (avg > 0) "%.2f".format(avg) + " KM/KG" else "--"}",
                    14f, 0xFFFFFFFF.toInt(), true
                )
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val edit = Button(this).apply {
                    text = "✎ Edit"; isAllCaps = false
                    setOnClickListener { editFill(i) }
                }
                val delete = Button(this).apply {
                    text = "Delete"; isAllCaps = false
                    setOnClickListener {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle("Filling नोंद डिलीट करायची?")
                            .setMessage("ही नोंद काढून पुढील Filling चे अंतर व मायलेज पुन्हा मोजले जाईल.")
                            .setNegativeButton("रद्द", null)
                            .setPositiveButton("Delete") { _, _ ->
                                val updated = JSONArray()
                                for (j in 0 until arr.length()) if (j != i) updated.put(arr.getJSONObject(j))
                                recalculateFills(updated)
                                prefs.edit().putString("fills", updated.toString()).apply()
                                refresh()
                                toast("Filling नोंद डिलीट झाली")
                            }.show()
                    }
                }
                actions.addView(edit, LinearLayout.LayoutParams(0, -2, 1f))
                actions.addView(delete, LinearLayout.LayoutParams(0, -2, 1f))
                val entry = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(4, 8, 4, 8)
                    addView(info)
                    addView(actions)
                }
                history.addView(entry)
                if (i > 0) history.addView(android.view.View(this).apply {
                    setBackgroundColor(0xFF424242.toInt())
                    layoutParams = LinearLayout.LayoutParams(-1, (1 * resources.displayMetrics.density).toInt())
                })
            }
        }
        if (::fillReport.isInitialized) {
            var totalKg = 0.0
            var totalCost = 0.0
            var totalIntervalKm = 0.0
            var measuredKg = 0.0
            var measuredKm = 0.0
            val reportLines = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val kg = o.optDouble("kg", 0.0)
                val cost = o.optDouble("rupees", 0.0)
                val km = o.optDouble("tripKm", 0.0)
                val avg = o.optDouble("average", 0.0)
                totalKg += kg
                totalCost += cost
                if (i > 0) totalIntervalKm += km
                if (avg > 0 && kg > 0) { measuredKg += kg; measuredKm += km }
                val intervalText = if (i == 0) "अंतर: पहिली Filling — मागील Filling नाही"
                    else "अंतर: मागील Filling पासून ${String.format(Locale.getDefault(), "%.2f", km)} KM"
                val avgText = if (avg > 0) "या टप्प्याचे मायलेज: ${String.format(Locale.getDefault(), "%.2f", avg)} KM/KG"
                    else "या टप्प्याचे मायलेज: सलग Full Tank नोंदीनंतर उपलब्ध"
                reportLines.add(
                    "FILLING ${i + 1}  •  ${o.optString("date")}\n" +
                    "भरलेले CNG: ${String.format(Locale.getDefault(), "%.2f", kg)} KG\n" +
                    "या Filling चा खर्च: ₹${String.format(Locale.getDefault(), "%.0f", cost)}\n" +
                    "$intervalText\n$avgText"
                )
            }
            val overallAverage = if (measuredKg > 0) measuredKm / measuredKg else 0.0
            val avgSummary = if (overallAverage > 0)
                "⭐ एकूण सरासरी मायलेज: ${String.format(Locale.getDefault(), "%.2f", overallAverage)} KM/KG"
            else "⭐ सरासरी मायलेज: दोन सलग Full Tank नोंदी झाल्यावर दिसेल"
            val summary = "━━━━━━━━━━━━━━━━━━━━\n" +
                "📌 एकूण हिशोब\n" +
                "चाललेले अंतर: ${String.format(Locale.getDefault(), "%.2f", totalIntervalKm)} KM\n" +
                "मायलेजसाठी मोजलेला CNG: ${String.format(Locale.getDefault(), "%.2f", measuredKg)} KG\n" +
                "एकूण Filling खर्च: ₹${String.format(Locale.getDefault(), "%.0f", totalCost)}\n" +
                "$avgSummary\n" +
                "मायलेज कसे काढले? अंतर (KM) ÷ CNG (KG)\n" +
                "━━━━━━━━━━━━━━━━━━━━\n\n" +
                "🧾 प्रत्येक Filling चा तपशील (नवीन ते जुनी)\n\n"
            fillReport.text = if (reportLines.isEmpty()) "अजून Filling नोंद नाही." else summary + reportLines.asReversed().joinToString("\n\n━━━━━━━━━━━━━━━━━━━━\n\n")
        }
        if (::tripHistory.isInitialized) {
            val trips = JSONArray(prefs.getString("trips", "[]"))
            val tripLines = mutableListOf<String>()
            for (i in trips.length()-1 downTo 0) {
                val t = trips.getJSONObject(i)
                tripLines.add("${t.optString("date")}  |  ${"%.2f".format(t.optDouble("km"))} KM  |  ${t.optString("start")}–${t.optString("end")}  |  ${t.optString("duration")}")
            }
            tripHistory.text = if (tripLines.isEmpty()) "अजून ट्रिप नोंद नाही." else tripLines.joinToString("\n\n")
        }
    }

    private fun saveCurrentTrip() {
        val start = prefs.getLong("trip_start_ms", 0L)
        val end = System.currentTimeMillis()
        val km = prefs.getFloat("trip_distance_km", 0f).toDouble()
        if (start <= 0L || km <= 0.001) return
        val trips = JSONArray(prefs.getString("trips", "[]"))
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val mins = ((end - start) / 60000L).coerceAtLeast(0L)
        val duration = "${mins / 60} तास ${mins % 60} मिनिटे"
        trips.put(JSONObject().put("date", dateFmt.format(Date(start)))
            .put("start", timeFmt.format(Date(start))).put("end", timeFmt.format(Date(end)))
            .put("duration", duration).put("km", km))
        prefs.edit().putString("trips", trips.toString()).putFloat("trip_distance_km", 0f)
            .remove("trip_start_ms").apply()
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
            .put("tripHistory", JSONArray(prefs.getString("trips", "[]")))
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
    private val arc = android.graphics.Paint(3).apply { color = 0xFF263238.toInt(); style = android.graphics.Paint.Style.STROKE; strokeWidth = 14f; strokeCap = android.graphics.Paint.Cap.ROUND }
    private val tick = android.graphics.Paint(3).apply { color = 0xFFFFD400.toInt(); strokeWidth = 2f }
    private val txt = android.graphics.Paint(3).apply { color = 0xFFF5F5F5.toInt(); textAlign = android.graphics.Paint.Align.CENTER; textSize = 14f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    private val needle = android.graphics.Paint(3).apply { color = 0xFFFFD400.toInt(); strokeWidth = 5f; strokeCap = android.graphics.Paint.Cap.ROUND }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f; val cy = height * .57f; val radius = minOf(width * .39f, height * .43f)
        val oval = android.graphics.RectF(cx-radius, cy-radius, cx+radius, cy+radius)
        arc.color = 0xFF3B4148.toInt(); canvas.drawArc(oval, 135f, 270f, false, arc)
        arc.color = 0xFFFFD400.toInt(); canvas.drawArc(oval, 135f, 270f * speed / 160f, false, arc)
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
        txt.color = 0xFFFFFFFF.toInt(); txt.textSize = 54f
        canvas.drawText(String.format(Locale.getDefault(), "%.0f", speed), cx, cy+58f, txt)
        txt.color = 0xFFFFD400.toInt(); txt.textSize = 14f
        canvas.drawText("KM/H", cx, cy+82f, txt)
    }
}
