package com.senalmapa.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.senalmapa.app.R
import com.senalmapa.app.data.SignalDatabase
import com.senalmapa.app.data.SignalPointEntity
import com.senalmapa.app.data.SignalReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SignalTrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationTracker: LocationTracker
    private lateinit var signalMonitor: SignalMonitor
    private var latestReading = SignalReading()
    private var previousLocation: Location? = null
    private var previousStatus: String? = null
    private var lastStatusRecordAt = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        locationTracker = LocationTracker(this, ::onLocation)
        signalMonitor = SignalMonitor(this) { reading ->
            latestReading = reading
            broadcastReading(reading)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }
            else -> {
                if (!hasLocationPermission()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startAsForeground()
                signalMonitor.start()
                locationTracker.start()
                broadcastReading(latestReading)
            }
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun onLocation(location: Location) {
        if (!location.hasAccuracy() || location.accuracy > MAX_ACCURACY_METERS) return

        val now = System.currentTimeMillis()
        val moved = previousLocation?.distanceTo(location) ?: Float.MAX_VALUE
        val status = latestReading.status.name
        val statusChanged = status != previousStatus
        val shouldSave = previousLocation == null ||
            moved >= MIN_DISTANCE_METERS ||
            (statusChanged && now - lastStatusRecordAt >= MIN_STATUS_INTERVAL_MS)

        if (!shouldSave) return

        val point = SignalPointEntity(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy,
            timestamp = location.time.takeIf { it > 0L } ?: now,
            signalDbm = latestReading.dbm,
            rsrpDbm = latestReading.rsrp,
            rsrqDb = latestReading.rsrq,
            sinrDb = latestReading.sinr,
            networkType = latestReading.networkType,
            operatorName = latestReading.operatorName,
            status = latestReading.status.label
        )

        serviceScope.launch {
            SignalDatabase.getInstance(applicationContext).signalPointDao().insert(point)
        }

        previousLocation = Location(location)
        previousStatus = status
        if (statusChanged) lastStatusRecordAt = now
    }

    private fun broadcastReading(reading: SignalReading) {
        val intent = Intent(ACTION_TELEMETRY).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATUS, reading.status.label)
            putExtra(EXTRA_DBM, reading.dbm ?: Int.MIN_VALUE)
            putExtra(EXTRA_RSRP, reading.rsrp ?: Int.MIN_VALUE)
            putExtra(EXTRA_NETWORK, reading.networkType)
            putExtra(EXTRA_OPERATOR, reading.operatorName)
        }
        sendBroadcast(intent)
    }

    private fun stopTracking() {
        locationTracker.stop()
        signalMonitor.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        locationTracker.stop()
        signalMonitor.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_signal)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_START = "com.senalmapa.app.action.START"
        const val ACTION_STOP = "com.senalmapa.app.action.STOP"
        const val ACTION_TELEMETRY = "com.senalmapa.app.action.TELEMETRY"
        const val EXTRA_STATUS = "status"
        const val EXTRA_DBM = "dbm"
        const val EXTRA_RSRP = "rsrp"
        const val EXTRA_NETWORK = "network"
        const val EXTRA_OPERATOR = "operator"

        private const val CHANNEL_ID = "signal_tracking"
        private const val NOTIFICATION_ID = 4102
        private const val MIN_DISTANCE_METERS = 6f
        private const val MAX_ACCURACY_METERS = 35f
        private const val MIN_STATUS_INTERVAL_MS = 5_000L
    }
}
