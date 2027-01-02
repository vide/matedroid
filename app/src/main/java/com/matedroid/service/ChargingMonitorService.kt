package com.matedroid.service

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.matedroid.R
import com.matedroid.data.repository.TeslamateRepository
import com.matedroid.data.sync.ChargingCheckUseCase
import com.matedroid.data.sync.ChargingNotificationWorker
import com.matedroid.notification.ChargingNotificationManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service for monitoring charging sessions.
 *
 * Runs while the car is charging to provide real-time notification updates.
 * Uses a foreground notification (the charging notification itself) to stay alive.
 */
@AndroidEntryPoint
class ChargingMonitorService : Service() {

    companion object {
        private const val TAG = "ChargingMonitorService"
        private const val UPDATE_INTERVAL_MS = 30_000L  // 30 seconds
        private const val INITIAL_NOTIFICATION_ID = 3999  // Temporary ID for initial foreground

        /**
         * True between onCreate and onDestroy. ChargingNotificationWorker skips its own
         * check while this is set — the service's loop runs the same one (incl. sentry),
         * and both polling would double every API call.
         */
        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, ChargingMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ChargingMonitorService::class.java)
            context.stopService(intent)
        }
    }

    @Inject lateinit var teslamateRepository: TeslamateRepository
    @Inject lateinit var chargingCheckUseCase: ChargingCheckUseCase
    @Inject lateinit var chargingNotificationManager: ChargingNotificationManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    // Consecutive checks that found no charging car. This deliberately lumps
    // together "car really isn't charging" and "check errored" (API/network
    // failure) — either way, after maxChecksWithoutCharging strikes (~90 s)
    // there's nothing left for this service to monitor and it stops itself.
    private var checksWithoutCharging = 0
    private val maxChecksWithoutCharging = 3
    private var isMonitoring = false
    private val activeNotificationCarIds = mutableSetOf<Int>()

    // Last successfully posted foreground notification, so a redundant start command can
    // satisfy the system's startForeground() deadline without flashing the placeholder.
    private var lastForegroundId = INITIAL_NOTIFICATION_ID
    private var lastForegroundNotification: Notification? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        Log.d(TAG, "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (isMonitoring) {
            // Every startForegroundService() call (the worker sends one per 30 s poll while
            // charging) re-arms the system's "must call startForeground()" deadline, so we
            // must satisfy it even when already monitoring — waiting up to 30 s for the
            // monitor loop risks a ForegroundServiceDidNotStartInTimeException.
            Log.d(TAG, "Service already monitoring, re-posting foreground notification")
            val current = lastForegroundNotification
            if (current != null) {
                postForeground(lastForegroundId, current)
            } else {
                startForegroundImmediately()
            }
            return START_STICKY
        }

        Log.d(TAG, "Service started")

        // Must call startForeground immediately (within 5 seconds)
        startForegroundImmediately()

        // Then start the monitoring loop
        startMonitoring()

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Log.d(TAG, "Service destroyed, cancelling ${activeNotificationCarIds.size} notifications")
        isRunning = false
        isMonitoring = false
        monitorJob?.cancel()

        // Explicitly cancel all charging notifications so they don't linger
        // when the service stops (e.g., after consecutive API failures due to VPN loss)
        for (carId in activeNotificationCarIds) {
            chargingNotificationManager.cancelNotification(carId)
        }
        activeNotificationCarIds.clear()

        // Also cancel the placeholder notification in case it was never replaced
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(INITIAL_NOTIFICATION_ID)

        // The worker chain waits out the idle interval while this service runs (its check
        // would only duplicate the loop above). Now that the loop is gone, put it back on the
        // active cadence so a still-plugged or sentry-armed car keeps its 30 s checks.
        ChargingNotificationWorker.schedulePeriodicWork(applicationContext)

        serviceScope.cancel()
        super.onDestroy()
    }

    /**
     * Start foreground immediately with a placeholder notification.
     * This must be called within 5 seconds of startForegroundService().
     */
    private fun startForegroundImmediately() {
        // Ensure channel exists
        chargingNotificationManager.ensureChannelExists()

        val notification = NotificationCompat.Builder(this, ChargingNotificationManager.CHANNEL_ID)
            .setContentTitle(getString(R.string.charging_notification_title, ""))
            .setContentText(getString(R.string.charging_notification_loading))
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (postForeground(INITIAL_NOTIFICATION_ID, notification)) {
            Log.d(TAG, "Started foreground with placeholder notification")
        } else {
            stopSelf()
        }
    }

    /** SDK-gated startForeground wrapper; remembers the last posted notification on success. */
    private fun postForeground(notificationId: Int, notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    notificationId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(notificationId, notification)
            }
            lastForegroundId = notificationId
            lastForegroundNotification = notification
            true
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed", e)
            false
        }
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        isMonitoring = true
        monitorJob = serviceScope.launch {
            // Small delay to let things settle after service start
            delay(500)

            // Initial check
            val initialResult = performChargingCheck()
            if (!initialResult) {
                checksWithoutCharging++
                Log.d(TAG, "Initial check found no charging car ($checksWithoutCharging/$maxChecksWithoutCharging)")
            } else {
                checksWithoutCharging = 0
            }

            // Continue monitoring
            while (isActive) {
                delay(UPDATE_INTERVAL_MS)

                val stillCharging = performChargingCheck()
                if (stillCharging) {
                    checksWithoutCharging = 0
                    Log.d(TAG, "Updated charging notification")
                } else {
                    checksWithoutCharging++
                    Log.d(TAG, "Check found no charging car ($checksWithoutCharging/$maxChecksWithoutCharging)")

                    if (checksWithoutCharging >= maxChecksWithoutCharging) {
                        Log.d(TAG, "No charging car for $maxChecksWithoutCharging consecutive checks, stopping service")
                        stopSelf()
                        break
                    }
                }
            }
        }
    }

    /**
     * Update the foreground notification, falling back to direct notification on failure.
     */
    private fun updateForegroundNotification(
        notificationId: Int,
        notification: Notification,
        car: com.matedroid.data.api.models.CarData,
        status: com.matedroid.data.api.models.CarStatus,
        units: com.matedroid.data.api.models.Units?,
        liveChargeAvailable: Boolean
    ) {
        if (!postForeground(notificationId, notification)) {
            chargingNotificationManager.showChargingNotification(
                car, status, units, liveChargeAvailable,
                chronometerBaseMs = status.stateSinceEpochMs
            )
        }
    }

    /**
     * Check charging status and update notification.
     * Returns true if any car is charging; false when none is charging
     * or the check itself failed (not configured, API error, exception).
     */
    private suspend fun performChargingCheck(): Boolean {
        try {
            val checked = when (val result = chargingCheckUseCase.checkAllCars()) {
                is ChargingCheckUseCase.Result.NotConfigured -> {
                    Log.d(TAG, "Server not configured")
                    return false
                }
                is ChargingCheckUseCase.Result.Error -> {
                    Log.e(TAG, "Failed to fetch cars: ${result.message}")
                    return false
                }
                is ChargingCheckUseCase.Result.Checked -> result
            }

            var anyCharging = false

            for (check in checked.cars) {
                val car = check.car
                val status = check.status
                val notificationId = ChargingNotificationManager.NOTIFICATION_ID_BASE + car.carId

                when {
                    check.isCharging -> {
                        anyCharging = true
                        activeNotificationCarIds.add(car.carId)
                        Log.d(TAG, "Car ${car.carId} charging at ${status.batteryLevel}%")

                        val liveChargeAvailable = teslamateRepository.isCurrentChargeAvailable(car.carId)
                        val notification = chargingNotificationManager.buildNotification(
                            car, status, check.units, liveChargeAvailable,
                            chronometerBaseMs = status.stateSinceEpochMs
                        )
                        updateForegroundNotification(notificationId, notification, car, status, check.units, liveChargeAvailable)
                    }

                    check.dcFinishedPluggedIn -> {
                        // DC charge finished but cable still plugged — keep notification alive
                        anyCharging = true
                        activeNotificationCarIds.add(car.carId)
                        Log.d(TAG, "Car ${car.carId} DC charge finished but still plugged in")

                        val notification = chargingNotificationManager.buildNotification(
                            car, status, check.units,
                            dcFinishedPluggedIn = true,
                            chronometerBaseMs = status.stateSinceEpochMs
                        )
                        updateForegroundNotification(notificationId, notification, car, status, check.units, liveChargeAvailable = false)
                    }

                    else -> {
                        activeNotificationCarIds.remove(car.carId)
                        chargingNotificationManager.cancelNotification(car.carId)
                    }
                }
            }

            return anyCharging
        } catch (e: Exception) {
            Log.e(TAG, "Error during charging check", e)
            return false
        }
    }
}
