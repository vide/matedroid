package com.matedroid.domain.share

import com.matedroid.util.haversineMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.osmdroid.util.GeoPoint

class RoutePrivacyTest {
    private fun metersBetween(a: GeoPoint, b: GeoPoint) =
        haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)

    @Test
    fun `500 m are cut off each end, even inside one long stretch`() {
        val route = listOf(GeoPoint(40.0, -5.0), GeoPoint(40.1, -5.0), GeoPoint(40.2, -5.0))

        val trimmed = RoutePrivacy.trimEnds(route)

        assertEquals(3, trimmed.size)
        assertEquals(500.0, metersBetween(route.first(), trimmed.first()), 1.0)
        assertEquals(500.0, metersBetween(route.last(), trimmed.last()), 1.0)
        assertEquals(route[1], trimmed[1])
    }

    @Test
    fun `a route too short to lose both ends is dropped`() {
        val route = listOf(GeoPoint(40.0, -5.0), GeoPoint(40.008, -5.0))
        assertTrue(RoutePrivacy.trimEnds(route).isEmpty())
    }

    @Test
    fun `routes without a length are dropped`() {
        assertTrue(RoutePrivacy.trimEnds(emptyList()).isEmpty())
        assertTrue(RoutePrivacy.trimEnds(listOf(GeoPoint(40.0, -5.0))).isEmpty())
    }
}
