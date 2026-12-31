package com.matedroid.domain

import android.content.Context
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.data.repository.ApiResult
import com.matedroid.data.repository.TeslamateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.osmdroid.util.GeoPoint
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * GPS routes of individual drives, simplified for overview maps.
 *
 * TeslamateAPI only returns positions in the drive detail, one (large) request per drive, so
 * every route is kept on disk once fetched: a finished drive never changes. The files live in
 * `cacheDir` rather than in Room because they can always be downloaded again, and because a
 * schema bump would make existing backups lose their stats section on restore.
 */
@Singleton
class DriveRouteRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val teslamateRepository: TeslamateRepository,
    private val settingsDataStore: SettingsDataStore
) {
    /** Routes already on disk, by drive id. A drive known to have no positions maps to an empty list. */
    suspend fun getCachedRoutes(carId: Int, drives: List<DriveData>): Map<Int, List<GeoPoint>> {
        val serverUrl = serverUrl()
        return withContext(Dispatchers.IO) {
            buildMap {
                for (drive in drives) {
                    ensureActive()
                    val file = cacheFile(serverUrl, carId, drive)
                    if (!file.exists()) continue
                    runCatching { deserialize(file.readBytes()) }
                        .onSuccess { put(drive.driveId, it) }
                }
            }
        }
    }

    /** Downloads, simplifies and caches one route. Null when the request failed. */
    suspend fun fetchRoute(carId: Int, drive: DriveData): List<GeoPoint>? {
        val serverUrl = serverUrl()
        val result = teslamateRepository.getDriveDetail(carId, drive.driveId)
        // The repository turns every exception into an error, cancellation included.
        currentCoroutineContext().ensureActive()
        if (result !is ApiResult.Success) return null

        return withContext(Dispatchers.IO) {
            val points = result.data.positions.orEmpty().mapNotNull { position ->
                val lat = position.latitude ?: return@mapNotNull null
                val lon = position.longitude ?: return@mapNotNull null
                GeoPoint(lat, lon)
            }
            val route = RouteSimplifier.simplify(points, lat = { it.latitude }, lon = { it.longitude })
            runCatching { write(cacheFile(serverUrl, carId, drive), serialize(route)) }
            route
        }
    }

    private suspend fun serverUrl(): String = settingsDataStore.settings.first().serverUrl

    /**
     * Drive ids only mean something against the server that issued them, and demo ids are
     * regenerated daily, so the server and the start date are part of the key.
     */
    private fun cacheFile(serverUrl: String, carId: Int, drive: DriveData): File {
        val key = "$serverUrl|$carId|${drive.driveId}|${drive.startDate}"
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, DIR_NAME), name)
    }

    /** Written aside and renamed, so an interrupted write never leaves a truncated route behind. */
    private fun write(file: File, data: ByteArray) {
        val dir = file.parentFile ?: return
        dir.mkdirs()
        val staging = File.createTempFile("route", ".tmp", dir)
        staging.writeBytes(data)
        if (!staging.renameTo(file)) staging.delete()
    }

    private fun serialize(points: List<GeoPoint>): ByteArray {
        val buffer = ByteBuffer.allocate(points.size * BYTES_PER_POINT)
        points.forEach {
            buffer.putDouble(it.latitude)
            buffer.putDouble(it.longitude)
        }
        return buffer.array()
    }

    private fun deserialize(data: ByteArray): List<GeoPoint> {
        val buffer = ByteBuffer.wrap(data)
        return List(data.size / BYTES_PER_POINT) { GeoPoint(buffer.getDouble(), buffer.getDouble()) }
    }

    private companion object {
        const val DIR_NAME = "drive_routes"
        const val BYTES_PER_POINT = 16
    }
}
