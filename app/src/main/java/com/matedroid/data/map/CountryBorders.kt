package com.matedroid.data.map

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** A country outline. Each ring alternates x and y, in world pixels at zoom 0. */
class CountryShape(
    /** ISO 3166-1 alpha-2, or null for the few territories without a code. */
    val isoCode: String?,
    val label: SlippyMap.Point,
    /** Web map zoom from which the country is worth naming: 2 for France, 5 for Andorra. */
    val labelZoom: Float,
    val rings: List<Ring>
) {
    class Ring(val xy: FloatArray) {
        val minX = xy.filterIndexed { i, _ -> i % 2 == 0 }.min()
        val maxX = xy.filterIndexed { i, _ -> i % 2 == 0 }.max()
        val minY = xy.filterIndexed { i, _ -> i % 2 == 1 }.min()
        val maxY = xy.filterIndexed { i, _ -> i % 2 == 1 }.max()
    }
}

/**
 * The world's country borders, bundled with the app so an overview map can be drawn offline.
 *
 * Natural Earth data packed by `util/build_country_borders.py`, which documents the format.
 * Read once and kept: the share screen redraws on every option the user toggles.
 */
@Singleton
class CountryBorders @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val mutex = Mutex()
    private var shapes: List<CountryShape>? = null

    suspend fun get(): List<CountryShape> = mutex.withLock {
        shapes ?: withContext(Dispatchers.IO) {
            context.assets.open(ASSET).use(::parse)
        }.also { shapes = it }
    }

    companion object {
        private const val ASSET = "country_borders.bin"
        private const val SCALE = 1000.0

        internal fun parse(input: InputStream): List<CountryShape> {
            val data = DataInputStream(input.buffered())
            return List(data.readUnsignedShort()) {
                val iso = ByteArray(2).also(data::readFully).toString(Charsets.US_ASCII)
                val labelLon = data.readInt() / SCALE
                val labelLat = data.readInt() / SCALE
                val labelZoom = data.readUnsignedByte() / 10f
                CountryShape(
                    isoCode = iso.takeIf { it != "--" },
                    label = SlippyMap.Point(latitude = labelLat, longitude = labelLon),
                    labelZoom = labelZoom,
                    rings = List(data.readUnsignedShort()) { readRing(data) }
                )
            }
        }

        private fun readRing(data: DataInputStream): CountryShape.Ring {
            val xy = FloatArray(data.readUnsignedShort() * 2)
            var lon = 0
            var lat = 0
            for (i in xy.indices step 2) {
                lon += if (i == 0) data.readInt() else data.readShort().toInt()
                lat += if (i == 0) data.readInt() else data.readShort().toInt()
                xy[i] = SlippyMap.lonToWorldPx(lon / SCALE, 0).toFloat()
                // Mercator runs off to infinity at the poles, and Antarctica reaches one.
                xy[i + 1] = SlippyMap.latToWorldPx((lat / SCALE).coerceIn(-85.0, 85.0), 0).toFloat()
            }
            return CountryShape.Ring(xy)
        }
    }
}
