package com.automileagemitra

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GpsTrackingService : Service() {
    private lateinit var client: FusedLocationProviderClient
    private lateinit var callback: LocationCallback
    private val prefs by lazy { getSharedPreferences("amm", MODE_PRIVATE) }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val notification = NotificationCompat.Builder(this, "gps_track")
            .setContentTitle("Auto Mileage Mitra")
            .setContentText("GPS द्वारे किलोमीटर मोजत आहे")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= Q()) {
            startForeground(22, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else startForeground(22, notification)

        client = LocationServices.getFusedLocationProviderClient(this)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateDistanceMeters(5f).build()
        callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { addLocation(it) }
            }
        }
        try { client.requestLocationUpdates(request, callback, mainLooper) } catch (_: SecurityException) { stopSelf() }
    }

    private fun addLocation(location: Location) {
        if (!location.hasAccuracy() || location.accuracy > 25f) return
        val speedKmh = if (location.hasSpeed()) location.speed * 3.6f else 0f
        val oldTop = prefs.getFloat("top_speed_kmh", 0f)
        prefs.edit().putFloat("current_speed_kmh", speedKmh)
            .putFloat("top_speed_kmh", maxOf(oldTop, speedKmh)).apply()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val previousDay = prefs.getString("daily_date", "")
        if (previousDay != today) {
            // Reset the daily total and never bridge GPS points across midnight.
            prefs.edit().putString("daily_date", today).putFloat("daily_distance_km", 0f)
                .remove("last_lat").remove("last_lon").remove("last_location_time_ms").apply()
        }
        val lastLat = prefs.getFloat("last_lat", Float.NaN)
        val lastLon = prefs.getFloat("last_lon", Float.NaN)
        val nowMs = System.currentTimeMillis()
        val lastTimeMs = prefs.getLong("last_location_time_ms", 0L)
        if (!lastLat.isNaN() && !lastLon.isNaN() && lastTimeMs > 0L) {
            val previous = Location("previous").apply { latitude = lastLat.toDouble(); longitude = lastLon.toDouble() }
            val delta = previous.distanceTo(location)
            val elapsedSeconds = ((nowMs - lastTimeMs).coerceAtLeast(1000L) / 1000f)
            val maxDelta = minOf(150f, maxOf(35f, elapsedSeconds * 30f))
            val reportedSpeedOk = !location.hasSpeed() || location.speed <= 30f
            if (delta in 4f..maxDelta && reportedSpeedOk) {
                val incrementKm = delta / 1000f
                val total = prefs.getFloat("distance_km", 0f) + incrementKm
                val daily = prefs.getFloat("daily_distance_km", 0f) + incrementKm
                val trip = prefs.getFloat("trip_distance_km", 0f) + incrementKm
                prefs.edit().putFloat("distance_km", total)
                    .putFloat("daily_distance_km", daily)
                    .putFloat("trip_distance_km", trip).apply()
            }
        }
        prefs.edit().putFloat("last_lat", location.latitude.toFloat())
            .putFloat("last_lon", location.longitude.toFloat())
            .putLong("last_location_time_ms", nowMs).apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() {
        prefs.edit().putFloat("current_speed_kmh", 0f).apply()
        if (::client.isInitialized && ::callback.isInitialized) client.removeLocationUpdates(callback)
        // Avoid counting the overnight gap as vehicle travel when tracking starts next day.
        prefs.edit().remove("last_lat").remove("last_lon").remove("last_location_time_ms").apply()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("gps_track", "GPS Trip Tracking", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
    private fun Q() = 29
}
