package com.matedroid.domain.share

import com.matedroid.data.local.entity.ChargeSummary
import com.matedroid.data.local.entity.DriveSummary
import com.matedroid.data.local.entity.GeocodeCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

internal fun shareDrive(
    id: Int,
    date: String = "2026-06-14",
    from: String = "Calle Mayor 1, Valencia",
    to: String = "Gran Vía 2, Madrid",
    distance: Double = 352.0,
    energy: Double? = 55.0
) = DriveSummary(
    driveId = id, carId = 1, startDate = "${date}T09:00:00+02:00", endDate = "${date}T12:41:00+02:00",
    durationMin = 221, startAddress = from, endAddress = to, distance = distance, speedMax = 121,
    speedAvg = 95, powerMax = 200, powerMin = -60, startBatteryLevel = 82, endBatteryLevel = 19,
    outsideTempAvg = null, insideTempAvg = null, energyConsumed = energy, efficiency = null
)

private fun charge(id: Int, cost: Double?) = ChargeSummary(
    chargeId = id, carId = 1, startDate = "2026-06-14T10:00:00Z", endDate = "2026-06-14T10:20:00Z",
    durationMin = 20, address = "", latitude = 39.5, longitude = -2.0, energyAdded = 40.0,
    energyUsed = null, cost = cost, startBatteryLevel = 20, endBatteryLevel = 70,
    outsideTempAvg = null, odometer = 0.0
)

class ShareContentTest {
    private fun content(kind: ShareKind, drives: List<DriveSummary>, charges: List<ChargeSummary>?) =
        ShareContent.from(kind, drives, charges, dcChargeIds = setOf(1), countries = 2)

    @Test
    fun `figures add up over the drives`() {
        val result = content(
            ShareKind.YEAR,
            listOf(shareDrive(2, "2026-07-01"), shareDrive(1, "2026-01-29")),
            listOf(charge(1, 20.0), charge(2, null))
        )
        assertEquals(704.0, result.distance, 0.001)
        assertEquals(442, result.durationMin)
        assertEquals(156.25, result.efficiency!!, 0.001)
        assertEquals(20.0 / 704.0 * 100, result.costPer100!!, 0.001)
        assertEquals(1, result.dcCharges)
        assertEquals("2026-01-29", result.firstDay.toString())
        assertEquals("2026-07-01", result.lastDay.toString())
    }

    @Test
    fun `only figures that exist are offered`() {
        val drive = content(ShareKind.DRIVE, listOf(shareDrive(1, energy = null)), null).availableItems
        assertFalse(ShareItem.COST in drive)
        assertFalse(ShareItem.DRIVES in drive)
        assertFalse(ShareItem.EFFICIENCY in drive)
        assertFalse(ShareItem.COUNTRIES in drive)
        assertTrue(ShareItem.BATTERY in drive)

        val year = content(ShareKind.YEAR, listOf(shareDrive(1)), listOf(charge(1, 20.0))).availableItems
        assertTrue(ShareItem.COST in year)
        assertTrue(ShareItem.DC_CHARGES in year)
        assertFalse(ShareItem.BATTERY in year)
        assertFalse(ShareItem.PLACES in year)
        assertTrue(ShareItem.CHART in year)
    }

    @Test
    fun `the chart of all time keeps the years without drives`() {
        val drives = listOf(shareDrive(1, "2023-05-01"), shareDrive(2, "2025-05-01"), shareDrive(3, "2025-06-01"))
        assertEquals(
            listOf(2023 to 352.0, 2024 to 0.0, 2025 to 704.0),
            content(ShareKind.ALL_TIME, drives, null).distanceByPeriod
        )
        assertTrue(content(ShareKind.FILTERED, drives, null).distanceByPeriod.isEmpty())
    }

    @Test
    fun `a street address never reaches the picture when there is a city`() {
        val drive = shareDrive(1)
        assertEquals("Valencia → Madrid", SharePlaces(emptyList()).title(listOf(drive), emptyMap()))
    }

    @Test
    fun `the geocoded city wins over the address`() {
        val places = SharePlaces(listOf(GeocodeCache(3947, -37, "ES", "Spain", null, "Mislata", 0)))
        assertEquals("Mislata", places.cityAt(GeoPoint(39.475, -0.375), "Home"))
        assertNull(places.cityAt(GeoPoint(10.0, 10.0), "Home"))
    }

    @Test
    fun `marks sit on the cut route, not on the hidden end`() {
        val full = listOf(GeoPoint(39.47, -0.37), GeoPoint(40.0, -2.0), GeoPoint(40.41, -3.70))
        val shown = RoutePrivacy.trimEnds(full)
        val marks = SharePlaces(emptyList()).toMark(
            content(ShareKind.DRIVE, listOf(shareDrive(1)), null), mapOf(1 to full), mapOf(1 to shown)
        )
        assertEquals(listOf("Valencia", "Madrid"), marks.map { it.name })
        assertEquals(listOf(shown.first(), shown.last()), marks.map { it.point })
    }

    @Test
    fun `a list marks its cities by number of visits`() {
        val route = listOf(GeoPoint(39.47, -0.37), GeoPoint(40.41, -3.70))
        val drives = listOf(
            shareDrive(1), shareDrive(2, to = "Plaza 3, Sevilla"), shareDrive(3, to = "Plaza 3, Sevilla")
        )
        val routes = drives.associate { it.driveId to route }
        val marks = SharePlaces(emptyList())
            .toMark(content(ShareKind.FILTERED, drives, emptyList()), routes, routes)
        assertEquals(listOf("Valencia", "Sevilla", "Madrid"), marks.map { it.name })
    }
}
