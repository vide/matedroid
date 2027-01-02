package com.matedroid.notification

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.test.core.app.ApplicationProvider
import com.matedroid.data.api.models.BatteryDetails
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.CarDetails
import com.matedroid.data.api.models.CarExterior
import com.matedroid.data.api.models.CarStatus
import com.matedroid.data.api.models.ChargingDetails
import com.matedroid.data.api.models.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class, qualifiers = "en-rUS")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChargingNotificationManagerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = ChargingNotificationManager(context)

    private val car = CarData(
        carId = 1,
        name = "Chase",
        carDetails = CarDetails(model = "Y"),
        carExterior = CarExterior(exteriorColor = "DeepBlue", wheelType = "Gemini19")
    )

    private fun status(phases: Int? = 3, timeToFull: Double? = 0.5, state: String = "Charging") = CarStatus(
        batteryDetails = BatteryDetails(batteryLevel = 72, ratedBatteryRange = 320.4),
        chargingDetails = ChargingDetails(
            pluggedIn = true,
            chargingState = state,
            chargeEnergyAdded = 12.34,
            chargeLimitSoc = 80,
            chargerActualCurrent = 16,
            chargerPhases = phases,
            chargerPower = 11,
            chargerVoltage = 230,
            timeToFullCharge = timeToFull
        )
    )

    private fun build(status: CarStatus, minutesAgo: Int = 25, finished: Boolean = false): Notification =
        manager.buildNotification(
            car, status, Units(unitOfLength = "km"),
            dcFinishedPluggedIn = finished,
            chronometerBaseMs = System.currentTimeMillis() - minutesAgo * 60_000L - 5_000L
        )

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.lines() =
        extras.getCharSequence(Notification.EXTRA_TEXT).toString().split("\n")

    @Test
    fun `AC charge shows level, power, time to limit and electrical details`() {
        val n = build(status())
        assertEquals("Chase \u26A1 72% \u00B7 11 kW", n.title())
        val lines = n.lines()
        assertTrue(lines[0], lines[0].startsWith("30m to 80% \u00B7 ready at "))
        assertEquals("AC \u00B7 230 V \u00B7 16 A \u00B7 +12.3 kWh \u00B7 320 km", lines[1])
        assertEquals("Expanded, Android shows two lines at most", 2, lines.size)
        assertEquals("25m", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
    }

    @Test
    fun `DC charge leaves out the on-board charger readings`() {
        assertEquals("DC \u00B7 +12.3 kWh \u00B7 320 km", build(status(phases = 0)).lines()[1])
    }

    @Test
    fun `missing estimate falls back to the limit`() {
        assertEquals("\u2192 80%", build(status(timeToFull = 0.0)).lines()[0])
    }

    @Test
    fun `chip carries level and time left to the limit`() {
        assertEquals("72% 30m", build(status()).shortCriticalText)
        assertEquals("72% 3h", build(status(timeToFull = 2.75)).shortCriticalText)
        assertEquals("72%", build(status(timeToFull = null)).shortCriticalText)
        val finished = build(status(phases = null, timeToFull = 0.0, state = "Complete"), finished = true)
        assertEquals("72% \u2713", finished.shortCriticalText)
    }

    @Test
    fun `finished DC charge keeps the level and asks to unplug`() {
        val n = build(status(phases = null, state = "Complete"), finished = true)
        assertEquals("Chase \u00B7 72% \u2014 Charge complete", n.title())
        assertEquals(listOf("Unplug to free the DC spot", "+12.3 kWh \u00B7 320 km"), n.lines())
        assertEquals("25m", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
    }

    @Test
    fun `notification still qualifies as a live update`() {
        // Not hasPromotableCharacteristics(): the early Android 16 build Robolectric ships
        // still demanded a colorized notification, later ones refuse it.
        val n = build(status())
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(n.extras.getBoolean("android.requestPromotedOngoing"))
        assertEquals(
            Notification.ProgressStyle::class.java.name,
            n.extras.getString(Notification.EXTRA_TEMPLATE)
        )
    }

    @Test
    fun `car icon is square and holds the whole car`() {
        val drawable = build(status()).getLargeIcon().loadDrawable(context) as BitmapDrawable
        val bitmap: Bitmap = drawable.bitmap
        assertEquals(bitmap.width, bitmap.height)

        // A cropped car would run into the top or bottom; a fitted one leaves them empty
        for (x in 0 until bitmap.width) {
            assertEquals(0, Color.alpha(bitmap.getPixel(x, 0)))
            assertEquals(0, Color.alpha(bitmap.getPixel(x, bitmap.height - 1)))
        }
        assertFalse((0 until bitmap.height).all { Color.alpha(bitmap.getPixel(bitmap.width / 2, it)) == 0 })
    }
}
