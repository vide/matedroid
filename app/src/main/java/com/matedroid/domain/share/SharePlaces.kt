package com.matedroid.domain.share

import com.matedroid.data.local.entity.DriveSummary
import com.matedroid.data.local.entity.GeocodeCache
import org.osmdroid.util.GeoPoint

/** A named spot on the share map. */
data class SharePlace(val name: String, val point: GeoPoint)

/** Names for the ends of the routes: cities only, since a full address is nobody's business. */
class SharePlaces(geocodes: List<GeocodeCache>) {
    private val cities = geocodes.mapNotNull { g -> g.city?.let { (g.gridLat to g.gridLon) to it } }.toMap()

    fun cityAt(point: GeoPoint?, address: String): String? =
        point?.let { cities[(it.latitude * 100).toInt() to (it.longitude * 100).toInt()] }
            ?: cityOf(address)

    /**
     * Places to mark, most relevant first. [fullRoutes] name the places and [shownRoutes], which
     * may have had their ends cut, say where the marks go.
     *
     * A drive or a trip gets its two ends; anything else the cities visited most often.
     */
    fun toMark(
        content: ShareContent,
        fullRoutes: Map<Int, List<GeoPoint>>,
        shownRoutes: Map<Int, List<GeoPoint>>
    ): List<SharePlace> {
        val ends = content.drives.flatMap { drive ->
            val shown = shownRoutes[drive.driveId]?.takeIf { it.size >= 2 } ?: return@flatMap emptyList()
            val full = fullRoutes[drive.driveId]
            listOf(
                cityAt(full?.firstOrNull(), drive.startAddress) to shown.first(),
                cityAt(full?.lastOrNull(), drive.endAddress) to shown.last()
            )
        }
        if (content.kind == ShareKind.DRIVE || content.kind == ShareKind.TRIP) {
            // Unnamed ends are still marked, so the route reads as going from one to the other.
            return listOfNotNull(ends.firstOrNull(), ends.lastOrNull())
                .map { (name, point) -> SharePlace(name.orEmpty(), point) }
        }
        return ends.filter { it.first != null }
            .groupBy({ it.first!! }, { it.second })
            .entries.sortedByDescending { it.value.size }
            .map { (name, points) -> SharePlace(name, mostCentral(points)) }
    }

    /** "Valencia → Madrid", a single name for a round trip, or null when nothing is known. */
    fun title(drives: List<DriveSummary>, fullRoutes: Map<Int, List<GeoPoint>>): String? {
        val first = drives.firstOrNull() ?: return null
        val last = drives.last()
        val from = cityAt(fullRoutes[first.driveId]?.firstOrNull(), first.startAddress) ?: first.startAddress
        val to = cityAt(fullRoutes[last.driveId]?.lastOrNull(), last.endAddress) ?: last.endAddress
        val names = listOf(from, to).filter { it.isNotBlank() }.distinct()
        return names.joinToString(" → ").takeIf { it.isNotEmpty() }
    }

    /** One of the real points, so the mark sits on a road and not in a field between two. */
    private fun mostCentral(points: List<GeoPoint>): GeoPoint {
        val lat = points.sumOf { it.latitude } / points.size
        val lon = points.sumOf { it.longitude } / points.size
        return points.minBy {
            val dLat = it.latitude - lat
            val dLon = it.longitude - lon
            dLat * dLat + dLon * dLon
        }
    }

    private companion object {
        /** TeslaMate writes "Street 12, City"; without a comma it is a geofence, such as "Home". */
        fun cityOf(address: String): String? =
            address.substringAfterLast(", ", "").takeIf { it.isNotBlank() }
    }
}
