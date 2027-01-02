package com.matedroid.domain.share

import com.matedroid.util.haversineMeters
import org.osmdroid.util.GeoPoint

/** Hides where routes begin and end, so a shared picture does not point at anyone's home. */
object RoutePrivacy {
    const val HIDDEN_METERS = 500.0

    /**
     * Cuts [hiddenMeters] of road off both ends of [route]. A route too short to lose that much
     * comes back empty: drawing what is left would give away the place it is meant to hide.
     */
    fun trimEnds(route: List<GeoPoint>, hiddenMeters: Double = HIDDEN_METERS): List<GeoPoint> {
        val fromStart = dropMeters(route, hiddenMeters)
        return dropMeters(fromStart.asReversed(), hiddenMeters).reversed()
    }

    private fun dropMeters(route: List<GeoPoint>, meters: Double): List<GeoPoint> {
        var remaining = meters
        for (i in 1 until route.size) {
            val from = route[i - 1]
            val to = route[i]
            val length = haversineMeters(from.latitude, from.longitude, to.latitude, to.longitude)
            if (length > remaining) {
                // The cut lands partway along a stretch: routes are simplified, so one stretch
                // of motorway can be kilometres long.
                val f = remaining / length
                val cut = GeoPoint(
                    from.latitude + (to.latitude - from.latitude) * f,
                    from.longitude + (to.longitude - from.longitude) * f
                )
                return listOf(cut) + route.subList(i, route.size)
            }
            remaining -= length
        }
        return emptyList()
    }
}
