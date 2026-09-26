package com.matedroid.data.repository

import android.util.Log
import com.matedroid.data.api.TeslamateApi
import com.matedroid.data.api.models.BatteryHealth
import com.matedroid.data.api.models.CarData
import com.matedroid.data.api.models.CarStatus
import com.matedroid.data.api.models.ChargeData
import com.matedroid.data.api.models.ChargeDetail
import com.matedroid.data.api.models.DriveData
import com.matedroid.data.api.models.DriveDetail
import com.matedroid.data.api.models.GlobalSettingsData
import com.matedroid.data.api.models.Units
import com.matedroid.data.api.models.UpdateData
import com.matedroid.data.local.AppSettings
import com.matedroid.data.local.KnownCar
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.di.TeslamateApiFactory
import com.matedroid.domain.LocalDayBoundaries
import com.matedroid.domain.UnitSystem
import com.matedroid.domain.UnreadableDaySearch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import retrofit2.Response

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val code: Int? = null,
        val details: String? = null,
        // The server answered successfully but had nothing for this resource (TeslamateApi
        // replies HTTP 200 {"error":"No rows were returned!"}, e.g. a drive without positions).
        // Retrying won't change that, unlike a network or HTTP error.
        val noData: Boolean = false,
        // TeslamateAPI answered, but its database query for the whole list failed — typically
        // one entry with a NULL it can't read. Retrying won't help; the entry must be fixed.
        val isServerQueryFailure: Boolean = false
    ) : ApiResult<Nothing>()
}

data class CarStatusWithUnits(
    val status: CarStatus,
    val units: Units
)

/**
 * Typed outcome of the current-charge endpoint: the server answering
 * "no active charge" is an authoritative response, distinct from errors.
 */
sealed class CurrentChargeOutcome {
    data class Active(val detail: ChargeDetail) : CurrentChargeOutcome()
    data object NoActiveCharge : CurrentChargeOutcome()
}

/**
 * Represents exceptions that should trigger a fallback to the secondary server.
 * These are network-level errors where the server is unreachable, not application-level errors.
 */
private fun Throwable.isNetworkError(): Boolean {
    return this is SocketTimeoutException ||
            this is ConnectException ||
            this is UnknownHostException ||
            this is SSLException ||
            this is java.io.IOException && message?.contains("connection", ignoreCase = true) == true
}

/**
 * Checks if an exception is a JSON parsing error.
 * These errors indicate the server returned something that isn't valid JSON
 * or doesn't match the expected schema.
 */
private fun Throwable.isJsonParsingError(): Boolean {
    return this is JsonDataException ||
            this is JsonEncodingException ||
            (this is java.io.IOException && message?.contains("JsonReader", ignoreCase = true) == true)
}

@Singleton
class TeslamateRepository @Inject constructor(
    private val apiFactory: TeslamateApiFactory,
    private val settingsDataStore: SettingsDataStore
) {
    companion object {
        private const val TAG = "TeslamateRepository"

        /** TeslamateAPI's detail error when the entry isn't there at all, rather than unreadable. */
        private const val NO_ROWS_ERROR = "No rows were returned!"

        /**
         * How long a probe that got no definitive answer keeps [isCurrentChargeAvailable]
         * answering false before the endpoint is tried again.
         */
        internal const val CURRENT_CHARGE_PROBE_RETRY_MS = 5 * 60_000L
    }

    // Cache: true = endpoint exists (API 1.24+), false = 404 (older API)
    private val currentChargeApiAvailable = ConcurrentHashMap<Int, Boolean>()

    // When the last probe for a car ended without a definitive answer, so the next one can
    // wait out CURRENT_CHARGE_PROBE_RETRY_MS instead of firing on every poll.
    private val currentChargeProbeFailedAt = ConcurrentHashMap<Int, Long>()

    // One probe in flight at a time. The dashboard asks every 5 s while a car is charging and
    // the monitor service every 30 s; without this each tick started its own request while
    // the previous one was still waiting on the server.
    private val currentChargeProbeMutex = Mutex()

    /**
     * Check whether the current charge endpoint is available for the given car.
     *
     * Only a definitive answer is remembered for the app session: a 2xx means the endpoint
     * exists (204 or 200 with an error body is what it answers when nothing is charging),
     * 404 means an old TM version without it. Anything else — timeout, DNS, 5xx, a proxy's
     * 401/403 — must not disable the live-charge UI until process death, but it must not be
     * re-probed on every poll either: the probe is a full `charges/current` request, and
     * while a car is charging it is asked for every 5 s by the dashboard and every 30 s by
     * the monitor service. A failed probe therefore answers false for
     * [CURRENT_CHARGE_PROBE_RETRY_MS] before the next attempt.
     *
     * Every [getCurrentCharge] call feeds the same cache, so once the live screen has fetched
     * the charge no probe is needed at all.
     */
    suspend fun isCurrentChargeAvailable(carId: Int): Boolean {
        currentChargeApiAvailable[carId]?.let { return it }
        return currentChargeProbeMutex.withLock {
            // A probe that finished while we were waiting for the lock may have answered.
            currentChargeApiAvailable[carId]?.let { return@withLock it }
            val failedAt = currentChargeProbeFailedAt[carId]
            if (failedAt != null && System.currentTimeMillis() - failedAt < CURRENT_CHARGE_PROBE_RETRY_MS) {
                return@withLock false
            }
            val result = executeWithFallback { api ->
                val response = api.getCurrentCharge(carId)
                recordCurrentChargeAvailability(carId, response.code())
                if (response.isSuccessful) ApiResult.Success(true)
                else ApiResult.Error("Not available", response.code())
            }
            if (result is ApiResult.Error && result.code == null) {
                // No response was seen (network failure), so nothing was recorded yet.
                recordCurrentChargeAvailability(carId, null)
            }
            currentChargeApiAvailable[carId] ?: false
        }
    }

    /**
     * Remember what an HTTP status from `charges/current` says about the endpoint: 2xx and
     * 404 are definitive, anything else (including a network failure, [code] null) only
     * postpones the next probe.
     */
    private fun recordCurrentChargeAvailability(carId: Int, code: Int?) {
        when {
            code != null && code in 200..299 -> {
                currentChargeApiAvailable[carId] = true
                currentChargeProbeFailedAt.remove(carId)
            }
            code == 404 -> {
                currentChargeApiAvailable[carId] = false
                currentChargeProbeFailedAt.remove(carId)
            }
            else -> currentChargeProbeFailedAt[carId] = System.currentTimeMillis()
        }
    }

    private suspend fun getSettings(): AppSettings = settingsDataStore.settings.first()

    private suspend fun getApiForUrl(url: String): TeslamateApi? {
        if (url.isBlank()) return null
        return apiFactory.create(url)
    }

    /**
     * Executes an API call with automatic fallback to the secondary server if configured.
     *
     * The fallback is triggered only for network-level errors (timeout, connection refused,
     * DNS failure, SSL errors). HTTP errors (4xx, 5xx) do NOT trigger fallback because
     * they indicate the server is reachable but returned an error.
     *
     * @param apiCall The API call to execute, given a TeslamateApi instance
     * @return The result of the API call
     */
    private suspend fun <T> executeWithFallback(
        apiCall: suspend (TeslamateApi) -> ApiResult<T>
    ): ApiResult<T> {
        val settings = getSettings()

        if (settings.serverUrl.isBlank()) {
            return ApiResult.Error("Server not configured")
        }

        // Try primary server first
        val primaryApi = getApiForUrl(settings.serverUrl)
            ?: return ApiResult.Error("Server not configured")

        val primaryResult = try {
            apiCall(primaryApi)
        } catch (e: Exception) {
            if (e.isNetworkError() && settings.hasSecondaryServer) {
                Log.d(TAG, "Primary server failed with network error, trying secondary: ${e.message}")
                null // Will try secondary
            } else {
                // Not a network error or no secondary server, return the error
                return when {
                    e is javax.net.ssl.SSLHandshakeException ->
                        ApiResult.Error("SSL certificate error. Enable 'Accept invalid certificates' for self-signed certs.")
                    e.isJsonParsingError() ->
                        ApiResult.Error(
                            message = "Invalid response from server",
                            details = "The server returned an unexpected response that could not be parsed.\n\n" +
                                    "This usually means:\n" +
                                    "• The API URL might be incorrect\n" +
                                    "• The server is returning an error page\n" +
                                    "• TeslaMate API is not properly configured\n\n" +
                                    "Technical details: ${e.message}"
                        )
                    else -> ApiResult.Error(e.message ?: "Connection failed")
                }
            }
        }

        // If primary succeeded or returned an HTTP error, return it
        if (primaryResult != null) {
            // Only fallback on network errors, not on HTTP errors
            if (primaryResult is ApiResult.Success) {
                return primaryResult
            }
            // For HTTP errors, don't fallback - the server is reachable
            if (primaryResult is ApiResult.Error && primaryResult.code != null) {
                return primaryResult
            }
        }

        // Try secondary server if available
        if (settings.hasSecondaryServer) {
            Log.d(TAG, "Trying secondary server: ${settings.secondaryServerUrl}")
            val secondaryApi = getApiForUrl(settings.secondaryServerUrl)
                ?: return primaryResult ?: ApiResult.Error("Secondary server not configured")

            return try {
                apiCall(secondaryApi)
            } catch (e: Exception) {
                Log.d(TAG, "Secondary server also failed: ${e.message}")
                // Both servers failed, return a combined error message
                when {
                    e is javax.net.ssl.SSLHandshakeException ->
                        ApiResult.Error("Both servers failed. SSL certificate error on secondary server.")
                    e.isJsonParsingError() ->
                        ApiResult.Error(
                            message = "Invalid response from secondary server",
                            details = "The secondary server returned an unexpected response.\n\n" +
                                    "Technical details: ${e.message}"
                        )
                    else -> ApiResult.Error("Both servers unreachable: ${e.message}")
                }
            }
        }

        // No secondary server, return the primary error
        return primaryResult ?: ApiResult.Error("Connection failed")
    }

    /**
     * Pings [serverUrl] with the settings the caller passes rather than the saved ones, so
     * Settings can test the form as it stands before anything is committed to disk.
     */
    suspend fun testConnection(
        serverUrl: String,
        acceptInvalidCerts: Boolean = false,
        connectTimeoutSeconds: Int? = null
    ): ApiResult<Unit> {
        return try {
            val api = apiFactory.create(serverUrl, acceptInvalidCerts, connectTimeoutSeconds)
            val response = api.ping()
            if (response.isSuccessful) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Server returned ${response.code()}", response.code())
            }
        } catch (e: javax.net.ssl.SSLHandshakeException) {
            ApiResult.Error("SSL certificate error. Enable 'Accept invalid certificates' for self-signed certs.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Connection failed")
        }
    }

    /**
     * Map a Retrofit [Response] to an [ApiResult]: on a successful HTTP status,
     * run [extract] on the (nullable) body and wrap a non-null result as Success,
     * otherwise report the missing payload; on a non-2xx status, surface the code.
     * [what] names the resource for the error messages.
     *
     * Any thrown exception propagates to [executeWithFallback], which owns the
     * network-error / secondary-server handling.
     */
    private inline fun <B, T> Response<B>.toResult(
        what: String,
        extract: (B?) -> T?
    ): ApiResult<T> =
        if (isSuccessful) {
            extract(body())?.let { ApiResult.Success(it) }
                ?: ApiResult.Error("No $what returned", noData = true)
        } else {
            ApiResult.Error("Failed to fetch $what: ${code()}", code())
        }

    /**
     * The HTTP 200 error body of a detail request, when it means the entry exists but can't be read.
     * Also marked noData so the sync files it as empty instead of retrying it on every run.
     */
    private fun unreadableEntry(error: String?): ApiResult.Error? =
        error?.takeIf { it != NO_ROWS_ERROR }
            ?.let { ApiResult.Error(it, noData = true, isServerQueryFailure = true) }

    suspend fun getCars(): ApiResult<List<CarData>> =
        executeWithFallback { api -> api.getCars().toResult("cars") { it?.data?.cars ?: emptyList() } }
            .also { result ->
                // Remember who each car id belongs to while the server is answering. A
                // backup taken later — on mobile data, away from a LAN-only Teslamate — can
                // then still name the cars it carries and record the VIN a restore matches on.
                if (result is ApiResult.Success) {
                    settingsDataStore.saveKnownCars(
                        result.data.map { KnownCar(it.carId, it.carDetails?.vin, it.name) }
                    )
                }
            }

    suspend fun getCar(carId: Int): ApiResult<CarData> =
        executeWithFallback { api -> api.getCar(carId).toResult("car") { it?.data?.cars?.firstOrNull() } }

    suspend fun getCarStatus(carId: Int): ApiResult<CarStatusWithUnits> {
        val result = executeWithFallback { api ->
            api.getCarStatus(carId).toResult("status") { body ->
                body?.data?.let { data -> data.status?.let { CarStatusWithUnits(it, data.units ?: Units()) } }
            }
        }
        if (result is ApiResult.Success) {
            updateUnitSystem(result.data.units.isImperial)
        }
        return result
    }

    // Tracks what we last persisted so the DataStore write happens at most once per change.
    private var lastPersistedImperial: Boolean? = null

    /** Keep [UnitSystem] (and its persisted copy) in sync with the server's unit setting. */
    private suspend fun updateUnitSystem(imperial: Boolean) {
        UnitSystem.isImperial = imperial
        if (lastPersistedImperial != imperial) {
            lastPersistedImperial = imperial
            settingsDataStore.saveIsImperial(imperial)
        }
    }

    suspend fun getCharges(
        carId: Int,
        startDate: String? = null,
        endDate: String? = null,
        page: Int = 1,
        show: Int = 50000
    ): ApiResult<List<ChargeData>> =
        executeWithFallback { api ->
            val response = api.getCharges(carId, startDate, endDate, page = page, show = show)
            // An HTTP 200 error body must not read as "no charges": the list screen would show
            // an empty period and the sync would store nothing and count it a success (#385).
            response.body()?.error?.let {
                return@executeWithFallback ApiResult.Error(it, isServerQueryFailure = true)
            }
            response.toResult("charges") { it?.data?.charges ?: emptyList() }
        }

    /** The days holding charges TeslamateAPI can't read, within [from]..[to]; see [UnreadableDaySearch]. */
    suspend fun findUnreadableChargeDays(carId: Int, from: LocalDate, to: LocalDate): UnreadableDaySearch.Result? =
        UnreadableDaySearch.find(from, to) { start, end ->
            getCharges(carId, LocalDayBoundaries.startOfDay(start), LocalDayBoundaries.endOfDay(end))
                .isServerQueryFailure()
        }

    suspend fun getCurrentCharge(carId: Int): ApiResult<CurrentChargeOutcome> {
        return executeWithFallback { api ->
            val response = api.getCurrentCharge(carId)
            // The live screen's own fetch is the best probe there is — see isCurrentChargeAvailable.
            recordCurrentChargeAvailability(carId, response.code())
            if (response.isSuccessful) {
                val body = response.body()
                val detail = body?.data?.charge
                when {
                    detail != null -> ApiResult.Success(CurrentChargeOutcome.Active(detail))
                    // TeslamateAPI answers 200 + {"error": "..."} (or 204) when there is
                    // no active charge — an authoritative answer, not a failure. At charge
                    // start this is returned for a short while before the charge appears.
                    body?.error != null || response.code() == 204 ->
                        ApiResult.Success(CurrentChargeOutcome.NoActiveCharge)
                    else -> ApiResult.Error("No current charge data returned")
                }
            } else {
                ApiResult.Error("Failed to fetch current charge: ${response.code()}", response.code())
            }
        }
    }

    suspend fun getChargeDetail(carId: Int, chargeId: Int): ApiResult<ChargeDetail> =
        executeWithFallback { api ->
            val response = api.getChargeDetail(carId, chargeId)
            unreadableEntry(response.body()?.error) ?: response.toResult("charge detail") { it?.data?.charge }
        }

    suspend fun getDrives(
        carId: Int,
        startDate: String? = null,
        endDate: String? = null,
        page: Int = 1,
        show: Int = 50000
    ): ApiResult<List<DriveData>> =
        executeWithFallback { api ->
            val response = api.getDrives(carId, startDate, endDate, page = page, show = show)
            // Same HTTP 200 error body as getCharges — see there.
            response.body()?.error?.let {
                return@executeWithFallback ApiResult.Error(it, isServerQueryFailure = true)
            }
            response.toResult("drives") { it?.data?.drives ?: emptyList() }
        }

    /** The days holding drives TeslamateAPI can't read, within [from]..[to]; see [UnreadableDaySearch]. */
    suspend fun findUnreadableDriveDays(carId: Int, from: LocalDate, to: LocalDate): UnreadableDaySearch.Result? =
        UnreadableDaySearch.find(from, to) { start, end ->
            getDrives(carId, LocalDayBoundaries.startOfDay(start), LocalDayBoundaries.endOfDay(end))
                .isServerQueryFailure()
        }

    /** true = the query failed on the server, false = it loaded, null = some other failure. */
    private fun ApiResult<*>.isServerQueryFailure(): Boolean? = when (this) {
        is ApiResult.Success -> false
        is ApiResult.Error -> if (isServerQueryFailure) true else null
    }

    suspend fun getDriveDetail(carId: Int, driveId: Int): ApiResult<DriveDetail> =
        executeWithFallback { api ->
            val response = api.getDriveDetail(carId, driveId)
            unreadableEntry(response.body()?.error) ?: response.toResult("drive detail") { it?.data?.drive }
        }

    suspend fun getBatteryHealth(carId: Int): ApiResult<BatteryHealth> =
        executeWithFallback { api -> api.getBatteryHealth(carId).toResult("battery health") { it?.data?.batteryHealth } }

    suspend fun getUpdates(carId: Int): ApiResult<List<UpdateData>> =
        executeWithFallback { api ->
            api.getUpdates(carId, page = 1, show = 50000).toResult("updates") { it?.data?.updates ?: emptyList() }
        }

    suspend fun getGlobalSettings(): ApiResult<GlobalSettingsData> =
        executeWithFallback { api -> api.getGlobalSettings().toResult("global settings") { it?.data } }
}
