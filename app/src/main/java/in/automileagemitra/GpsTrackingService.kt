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
        // Reject weak fixes before they can affect the odometer.
        if (!location.hasAccuracy() || location.accuracy > 20f) return

        val speedMps = if (location.hasSpeed()) location.speed else 0f
        if (location.hasSpeed() && speedMps > 22f) return
        val speedKmh = speedMps * 3.6f
        val oldTop = prefs.getFloat("top_speed_kmh", 0f)
        prefs.edit().putFloat("current_speed_kmh", speedKmh)
            .putFloat("top_speed_kmh", maxOf(oldTop, speedKmh)).apply()

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.getString("daily_date", "") != today) {
            // Start a new day without connecting yesterday's last GPS point.
            prefs.edit().putString("daily_date", today).putFloat("daily_distance_km", 0f)
                .remove("last_lat").remove("last_lon")
                .remove("last_location_elapsed_ns").remove("last_location_accuracy").apply()
        }

        val lastLat = prefs.getFloat("last_lat", Float.NaN)
        val lastLon = prefs.getFloat("last_lon", Float.NaN)
        val elapsedNs = location.elapsedRealtimeNanos
        val lastElapsedNs = prefs.getLong("last_location_elapsed_ns", 0L)
        val previousAccuracy = prefs.getFloat("last_location_accuracy", 20f)

        if (!lastLat.isNaN() && !lastLon.isNaN() && lastElapsedNs > 0L && elapsedNs > lastElapsedNs) {
            val previous = Location("previous").apply {
                latitude = lastLat.toDouble()
                longitude = lastLon.toDouble()
            }
            val delta = previous.distanceTo(location)
            val elapsedSeconds = ((elapsedNs - lastElapsedNs) / 1_000_000_000f).coerceIn(1f, 15f)
            // Use the phone's reported GPS speed and both fix accuracies to set a
            // realistic maximum movement. A single GPS jump must never add kilometres.
            val accuracyAllowance = maxOf(6f, (previousAccuracy + location.accuracy) * 0.5f)
            val expectedSpeed = if (location.hasSpeed()) speedMps else 8f
            val maxPlausibleDelta = minOf(70f, maxOf(12f, expectedSpeed * elapsedSeconds * 1.5f + accuracyAllowance))
            val minUsefulDelta = maxOf(3f, location.accuracy * 0.20f)

            if (delta >= minUsefulDelta && delta <= maxPlausibleDelta) {
                val incrementKm = delta / 1000f
                prefs.edit()
                    .putFloat("distance_km", prefs.getFloat("distance_km", 0f) + incrementKm)
                    .putFloat("daily_distance_km", prefs.getFloat("daily_distance_km", 0f) + incrementKm)
                    .putFloat("trip_distance_km", prefs.getFloat("trip_distance_km", 0f) + incrementKm)
                    .apply()
            }
            // Always move the baseline forward, even after rejecting a jump,
            // so one bad GPS fix cannot poison every following measurement.
        }

        prefs.edit().putFloat("last_lat", location.latitude.toFloat())
            .putFloat("last_lon", location.longitude.toFloat())
            .putLong("last_location_elapsed_ns", elapsedNs)
            .putFloat("last_location_accuracy", location.accuracy).apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() {
        prefs.edit().putFloat("current_speed_kmh", 0f).apply()
        if (::client.isInitialized && ::callback.isInitialized) client.removeLocationUpdates(callback)
        // Avoid counting the overnight gap as vehicle travel when tracking starts next day.
        prefs.edit().remove("last_lat").remove("last_lon").remove("last_location_elapsed_ns").remove("last_location_accuracy").apply()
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
