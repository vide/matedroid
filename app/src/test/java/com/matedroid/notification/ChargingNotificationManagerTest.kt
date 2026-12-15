package com.matedroid.notification

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.matedroid.data.api.models.BatteryDetails
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.CarStatus
import com.matedroid.data.api.models.ChargingDetails
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChargingNotificationManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = ChargingNotificationManager(context)

    @Test
    fun `notification content includes current charging power`() {
        val notification = manager.buildNotification(
            car = CarData(carId = 1, name = "Test car"),
            status = CarStatus(
                batteryDetails = BatteryDetails(batteryLevel = 57),
                chargingDetails = ChargingDetails(chargerPower = 11)
            )
        )

        val content = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(content.contains("57% → 80%\n⚡ 11 kW"))
    }

    @Test
    fun `notification content omits missing or zero charging power`() {
        val missingPowerNotification = manager.buildNotification(
            car = CarData(carId = 1, name = "Test car"),
            status = CarStatus(chargingDetails = ChargingDetails(chargerPower = null))
        )
        val zeroPowerNotification = manager.buildNotification(
            car = CarData(carId = 1, name = "Test car"),
            status = CarStatus(chargingDetails = ChargingDetails(chargerPower = 0))
        )

        assertFalse(
            missingPowerNotification.extras.getCharSequence(Notification.EXTRA_TEXT)
                .toString().contains("kW")
        )
        assertFalse(
            zeroPowerNotification.extras.getCharSequence(Notification.EXTRA_TEXT)
                .toString().contains("kW")
        )
    }
}
