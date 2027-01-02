package com.matedroid.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.matedroid.MainActivity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.matedroid.R
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.CarStatus
import com.matedroid.data.api.models.Units
import com.matedroid.domain.model.CarImageResolver
import com.matedroid.domain.model.UnitFormatter
import com.matedroid.ui.theme.CarColorPalettes
import com.matedroid.util.formatDuration
import com.matedroid.util.formatTime
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Manager for charging session notifications.
 *
 * On Android 16+, displays Live Update notifications with a visual progress bar
 * showing battery level and charge progress.
 *
 * On older Android versions, displays standard persistent (dismissable) notifications.
 */
@Singleton
class ChargingNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "ChargingNotificationManager"
        const val CHANNEL_ID = "charging_session_channel"
        const val NOTIFICATION_ID_BASE = 3000

        /** Side of the square large icon the car is fitted into. */
        private const val CAR_ICON_SIZE_PX = 256

        /** Pixels fainter than this count as empty margin around the car. */
        private const val CAR_ICON_MIN_ALPHA = 16
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as NotificationManager

    // Decoded car images keyed by asset path (singleton-lifetime, a handful of small PNGs)
    private val carImageCache = ConcurrentHashMap<String, Bitmap>()

    /**
     * Show or update the charging notification for a car.
     *
     * @param car The car data (for name and image)
     * @param status The current car status with charging details
     */
    fun showChargingNotification(
        car: CarData,
        status: CarStatus,
        units: Units?,
        liveChargeAvailable: Boolean = false,
        dcFinishedPluggedIn: Boolean = false,
        chronometerBaseMs: Long? = null
    ) {
        createNotificationChannel()
        val notificationId = NOTIFICATION_ID_BASE + car.carId
        val notification = buildNotification(car, status, units, liveChargeAvailable, dcFinishedPluggedIn, chronometerBaseMs)
        notificationManager.notify(notificationId, notification)
        Log.d(TAG, "Showed charging notification for car ${car.carId}: ${status.batteryLevel}% -> ${status.chargeLimitSoc}%")
    }

    /**
     * Build a charging notification for a car (without showing it).
     * Used by ChargingMonitorService for foreground notification.
     */
    fun buildNotification(
        car: CarData,
        status: CarStatus,
        units: Units?,
        liveChargeAvailable: Boolean = false,
        dcFinishedPluggedIn: Boolean = false,
        chronometerBaseMs: Long? = null
    ): Notification {
        createNotificationChannel()

        val batteryLevel = status.batteryLevel ?: 0
        val chargeLimit = status.chargeLimitSoc ?: 80
        val elapsedMinutes = chronometerBaseMs?.let {
            ((System.currentTimeMillis() - it) / 60_000L).toInt().coerceAtLeast(0)
        }

        val title = if (dcFinishedPluggedIn) {
            context.getString(
                R.string.charging_notification_dc_finished_title,
                "${car.displayName} \u00B7 $batteryLevel%"
            )
        } else {
            buildTitle(car.displayName, batteryLevel, status.chargerPower)
        }
        val contentText = buildContentText(status, units, chargeLimit, dcFinishedPluggedIn)
        val smallIconRes =
            if (dcFinishedPluggedIn) R.drawable.ic_notification_warning else R.drawable.ic_notification
        // Once finished, navigate to the main dashboard, not the charge screen
        val effectiveLiveCharge = liveChargeAvailable && !dcFinishedPluggedIn

        return if (Build.VERSION.SDK_INT >= 36) {
            buildProgressStyleNotification(
                car = car,
                title = title,
                contentText = contentText,
                // Bare duration: in the collapsed view it shares the line with the title
                elapsedText = elapsedMinutes?.let { formatDuration(context.resources, it) },
                chipText = buildChipText(batteryLevel, minutesToLimit(status), dcFinishedPluggedIn),
                batteryLevel = batteryLevel,
                chargeLimit = chargeLimit,
                liveChargeAvailable = effectiveLiveCharge,
                smallIconRes = smallIconRes
            )
        } else {
            buildFallbackNotification(
                carId = car.carId,
                title = title,
                contentText = contentText,
                batteryLevel = batteryLevel,
                liveChargeAvailable = effectiveLiveCharge,
                smallIconRes = smallIconRes,
                chronometerBaseMs = chronometerBaseMs
            )
        }
    }

    /**
     * Cancel the charging notification for a car.
     */
    fun cancelNotification(carId: Int) {
        val notificationId = NOTIFICATION_ID_BASE + carId
        notificationManager.cancel(notificationId)
        Log.d(TAG, "Cancelled charging notification for car $carId")
    }

    /**
     * Ensure the notification channel exists.
     * Called by ChargingMonitorService before creating its foreground notification.
     */
    fun ensureChannelExists() {
        createNotificationChannel()
    }

    /**
     * Build title for the notification (e.g., "Elysa ⚡ 72% · 11 kW").
     *
     * The level and power live here because some Android skins show nothing but the title
     * when the notification is collapsed.
     */
    private fun buildTitle(carName: String, batteryLevel: Int, chargerPower: Int?): String {
        val power = chargerPower?.let { " \u00B7 $it kW" }.orEmpty()
        return "$carName \u26A1 $batteryLevel%$power"
    }

    /**
     * Text of the status bar chip: battery level and time left to the limit ("72% 25m"),
     * or a check mark once the charge is over ("80% ✓").
     * Android recommends at most 7 characters, so the time is a single unit and is not
     * localized.
     */
    private fun buildChipText(batteryLevel: Int, minutesLeft: Int?, dcFinishedPluggedIn: Boolean): String = when {
        dcFinishedPluggedIn -> "$batteryLevel% \u2713"
        minutesLeft == null -> "$batteryLevel%"
        minutesLeft < 100 -> "$batteryLevel% ${minutesLeft}m"
        else -> "$batteryLevel% ${(minutesLeft / 60.0).roundToInt()}h"
    }

    /** Minutes until the charge limit, or null when the car gives no estimate. */
    private fun minutesToLimit(status: CarStatus): Int? =
        status.timeToFullCharge?.let { (it * 60).roundToInt() }?.takeIf { it > 0 }

    /**
     * Build the content text, most relevant line first: collapsed, only that one is visible.
     * Expanded, ProgressStyle shows two lines at most, so there is no point in adding a third.
     */
    private fun buildContentText(
        status: CarStatus,
        units: Units?,
        chargeLimit: Int,
        dcFinishedPluggedIn: Boolean
    ): String {
        val headline = if (dcFinishedPluggedIn) {
            context.getString(R.string.charging_notification_dc_finished_content)
        } else {
            buildTimeToLimit(minutesToLimit(status), chargeLimit)
        }

        // While DC charging the car reports its idle on-board charger here, not the station
        val acDetails = status.chargingDetails.takeUnless { status.isDcCharging || dcFinishedPluggedIn }
        val details = listOfNotNull(
            (if (status.isDcCharging) "DC" else "AC").takeUnless { dcFinishedPluggedIn },
            acDetails?.chargerVoltage?.takeIf { it > 0 }?.let { "$it V" },
            acDetails?.chargerActualCurrent?.takeIf { it > 0 }?.let { "$it A" },
            status.chargeEnergyAdded?.takeIf { it > 0 }?.let { "+%.1f kWh".format(it) },
            status.ratedBatteryRangeKm?.let { UnitFormatter.formatDistance(it, units, decimals = 0) }
        ).joinToString(" \u00B7 ")

        return listOf(headline, details).filter { it.isNotEmpty() }.joinToString("\n")
    }

    /** "35m to 80% · ready at 15:30", or just the limit when the car gives no estimate. */
    private fun buildTimeToLimit(minutes: Int?, chargeLimit: Int): String {
        if (minutes == null) return "\u2192 $chargeLimit%"
        val readyAt = LocalDateTime.now()
            .plusMinutes(minutes.toLong())
            .formatTime(Locale.getDefault(), android.text.format.DateFormat.is24HourFormat(context))
        return context.getString(
            R.string.charging_notification_time_to_limit,
            formatDuration(context.resources, minutes),
            chargeLimit,
            readyAt
        )
    }

    /**
     * Build Android 16+ ProgressStyle notification with visual battery progress bar.
     * Uses NotificationCompat APIs (matching official Android sample).
     */
    @RequiresApi(36)
    private fun buildProgressStyleNotification(
        car: CarData,
        title: String,
        contentText: String,
        elapsedText: String?,
        chipText: String,
        batteryLevel: Int,
        chargeLimit: Int,
        liveChargeAvailable: Boolean,
        smallIconRes: Int = R.drawable.ic_notification
    ): Notification {
        // Get car palette accent color
        val palette = CarColorPalettes.forExteriorColor(
            car.carExterior?.exteriorColor,
            darkTheme = false  // Use light theme colors for notification
        )

        // Load car image
        val carBitmap = loadCarImage(car)

        val accentArgb = palette.accent.toArgb()
        val grayArgb = android.graphics.Color.argb(80, 128, 128, 128)

        // Clamp values to safe ranges
        val soc = batteryLevel.coerceIn(0, 100)
        val limit = chargeLimit.coerceIn(soc, 100)

        Log.d(TAG, "ProgressStyle: soc=$soc, limit=$limit (segments: $soc, ${limit - soc}, ${100 - limit})")

        // 3 segments: charged (accent, bright) | charging-to-limit (accent, dimmed) | beyond limit (gray, dimmed)
        val segments = listOfNotNull(
            if (soc > 0) Notification.ProgressStyle.Segment(soc).setColor(accentArgb) else null,
            if (limit - soc > 0) Notification.ProgressStyle.Segment(limit - soc).setColor(accentArgb) else null,
            if (100 - limit > 0) Notification.ProgressStyle.Segment(100 - limit).setColor(grayArgb) else null,
        )

        val progressStyle = Notification.ProgressStyle()
            .setProgress(soc)
            .setStyledByProgress(true)
            .setProgressTrackerIcon(
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_bolt)
            )
            .setProgressSegments(segments)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(elapsedText)
            .setShortCriticalText(chipText)
            // No chronometer: some Android skins appear to show it in place of the content text
            .setShowWhen(false)
            .setSmallIcon(smallIconRes)
            .setProgress(100, soc, false)
            .setStyle(progressStyle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(createContentIntent(car.carId, liveChargeAvailable))

        // Add car image as large icon if available
        carBitmap?.let { bitmap ->
            builder.setLargeIcon(bitmap)
        }

        // Request promoted ongoing status (Live Update)
        builder.extras.putBoolean("android.requestPromotedOngoing", true)

        return builder.build()
    }

    /**
     * Build fallback notification for Android < 16.
     */
    private fun buildFallbackNotification(
        carId: Int,
        title: String,
        contentText: String,
        batteryLevel: Int,
        liveChargeAvailable: Boolean,
        smallIconRes: Int = R.drawable.ic_notification,
        chronometerBaseMs: Long? = null
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setSmallIcon(smallIconRes)
            .setProgress(100, batteryLevel, false)
            .setOngoing(false)  // Dismissable on older Android
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)  // Show on lock screen
            .setContentIntent(createContentIntent(carId, liveChargeAvailable))

        // Show live elapsed timer in the status bar
        if (chronometerBaseMs != null) {
            builder.setUsesChronometer(true)
            builder.setShowWhen(true)
            builder.setWhen(chronometerBaseMs)
        }

        return builder.build()
    }

    /**
     * Create a PendingIntent that opens the app.
     * When [liveChargeAvailable] is true, navigates to the current charge screen;
     * otherwise just opens the main activity.
     */
    private fun createContentIntent(carId: Int, liveChargeAvailable: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (liveChargeAvailable) {
                putExtra("EXTRA_NAVIGATE_TO", "current_charge")
                putExtra("EXTRA_CAR_ID", carId)
            }
        }
        return PendingIntent.getActivity(
            context,
            carId, // Use carId as requestCode for multi-car uniqueness
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Load car image from assets.
     * Decoded bitmaps are memoized per asset path — this runs on every notification
     * update (every 30s while charging), so avoid re-decoding the same PNG.
     * Failures are not cached, so a null result can be retried.
     */
    private fun loadCarImage(car: CarData): Bitmap? {
        return try {
            val assetPath = CarImageResolver.getAssetPath(
                model = car.carDetails?.model,
                exteriorColor = car.carExterior?.exteriorColor,
                wheelType = car.carExterior?.wheelType,
                trimBadging = car.carDetails?.trimBadging
            )

            carImageCache[assetPath] ?: context.assets.open(assetPath).use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            }?.let(::fitIntoSquare)?.also { carImageCache[assetPath] = it }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load car image", e)
            null
        }
    }

    /**
     * Trim the transparent margins around the car and center it in a square.
     * The source images are 16:9, and Android skins that expect a square large icon would
     * otherwise crop off the front and the back of the car.
     */
    private fun fitIntoSquare(source: Bitmap): Bitmap {
        val bounds = opaqueBounds(source)
        val scale = CAR_ICON_SIZE_PX.toFloat() / maxOf(bounds.width(), bounds.height())
        val width = (bounds.width() * scale).roundToInt()
        val height = (bounds.height() * scale).roundToInt()
        val left = (CAR_ICON_SIZE_PX - width) / 2
        val top = (CAR_ICON_SIZE_PX - height) / 2

        val square = Bitmap.createBitmap(CAR_ICON_SIZE_PX, CAR_ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
        Canvas(square).drawBitmap(
            source,
            bounds,
            Rect(left, top, left + width, top + height),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        )
        return square
    }

    /** Smallest rectangle holding every visible pixel; the whole image if there is none. */
    private fun opaqueBounds(bitmap: Bitmap): Rect {
        val width = bitmap.width
        val pixels = IntArray(width * bitmap.height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, bitmap.height)

        val bounds = Rect()
        pixels.forEachIndexed { index, pixel ->
            if (pixel ushr 24 >= CAR_ICON_MIN_ALPHA) {
                val x = index % width
                val y = index / width
                bounds.union(Rect(x, y, x + 1, y + 1))
            }
        }
        return if (bounds.isEmpty) Rect(0, 0, width, bitmap.height) else bounds
    }

    /**
     * Create the notification channel for charging notifications.
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.charging_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT  // Default importance for lock screen visibility
            ).apply {
                description = context.getString(R.string.charging_channel_description)
                setShowBadge(false)  // Don't show app badge for ongoing charging
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)  // No sound
                enableVibration(false)  // No vibration
            }

            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Convert Compose Color to Android ARGB int.
     */
    private fun androidx.compose.ui.graphics.Color.toArgb(): Int {
        return android.graphics.Color.argb(
            (alpha * 255).toInt(),
            (red * 255).toInt(),
            (green * 255).toInt(),
            (blue * 255).toInt()
        )
    }
}
