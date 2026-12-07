package com.automileagemitra

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.*
import kotlin.math.abs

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
        if (!location.hasAccuracy() || location.accuracy > 35f) return
        val lastLat = prefs.getFloat("last_lat", Float.NaN)
        val lastLon = prefs.getFloat("last_lon", Float.NaN)
        if (!lastLat.isNaN() && !lastLon.isNaN()) {
            val previous = Location("previous").apply { latitude = lastLat.toDouble(); longitude = lastLon.toDouble() }
            val delta = previous.distanceTo(location)
            // Reject GPS jumps and stationary drift; accumulate only plausible movement.
            if (delta in 5f..250f && location.speed < 45f) {
                val total = prefs.getFloat("distance_km", 0f) + delta / 1000f
                prefs.edit().putFloat("distance_km", total).apply()
            }
        }
        prefs.edit().putFloat("last_lat", location.latitude.toFloat())
            .putFloat("last_lon", location.longitude.toFloat()).apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onDestroy() {
        if (::client.isInitialized && ::callback.isInitialized) client.removeLocationUpdates(callback)
        // Avoid counting the overnight gap as vehicle travel when tracking starts next day.
        prefs.edit().remove("last_lat").remove("last_lon").apply()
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
