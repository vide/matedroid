package com.matedroid.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.matedroid.data.demo.DemoMode
import com.matedroid.domain.ConnectionTimeout
import com.matedroid.domain.CostPerKwhBasis
import com.matedroid.domain.HighSocWarning
import com.matedroid.domain.LowSocWarning
import com.matedroid.domain.ShortEntryFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manual override for car image selection.
 *
 * @param variant The model variant (e.g., "my", "myj", "myjs", "myjp")
 * @param wheelCode The wheel code (e.g., "WY18P", "WY19P")
 */
data class CarImageOverride(
    val variant: String,
    val wheelCode: String
) {
    fun toJson(): String = """{"variant":"$variant","wheelCode":"$wheelCode"}"""

    companion object {
        fun fromJson(json: String): CarImageOverride? {
            return try {
                val obj = JSONObject(json)
                CarImageOverride(
                    variant = obj.getString("variant"),
                    wheelCode = obj.getString("wheelCode")
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}

/**
 * A car as this phone last saw it on the server.
 *
 * Teslamate numbers cars per database, so an id on its own says nothing about which car it
 * is. Remembering the VIN and the name against that id lets the app name its cars while the
 * server is out of reach — which, for a Teslamate only reachable on the home LAN, is most of
 * the time — and lets a backup carry an identity a restore can match on.
 */
data class KnownCar(
    val carId: Int,
    val vin: String? = null,
    val name: String? = null
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "matedroid_settings")

data class AppSettings(
    val serverUrl: String = "",
    val secondaryServerUrl: String = "",
    val apiToken: String = "",
    val httpBasicAuthUsername: String = "",
    val httpBasicAuthPassword: String = "",
    val acceptInvalidCerts: Boolean = false,
    /**
     * [android.security.KeyChain] alias of the client certificate presented for mutual TLS,
     * or null for none. Only the alias is stored; the key and certificate stay in Android's
     * credential storage. It names an entry on this phone, so it is never put in a backup.
     */
    val clientCertAlias: String? = null,
    val connectTimeoutSeconds: Int = ConnectionTimeout.AUTO,
    val currencyCode: String = "EUR",
    val costPerKwhBasis: CostPerKwhBasis = CostPerKwhBasis.DEFAULT,
    val showShortDrivesCharges: Boolean = false,
    val shortDriveMinDurationMin: Int = ShortEntryFilter.DEFAULT_MIN_DRIVE_DURATION_MIN,
    val shortDriveMinDistance: Double = ShortEntryFilter.DEFAULT_MIN_DRIVE_DISTANCE,
    val shortChargeMinEnergyKwh: Double = ShortEntryFilter.DEFAULT_MIN_CHARGE_ENERGY_KWH,
    val highSocWarningThreshold: Int = HighSocWarning.DEFAULT_THRESHOLD,
    val lowSocWarningThreshold: Int = LowSocWarning.DEFAULT_THRESHOLD,
    val teslamateBaseUrl: String = "",
    val lastSelectedCarId: Int? = null
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank()

    /**
     * True while the app is showing the built-in sample dataset instead of talking to a
     * server. Derived from [serverUrl] rather than stored separately, so the two can never
     * disagree — see [DemoMode.SERVER_URL].
     */
    val isDemoMode: Boolean
        get() = DemoMode.isDemoUrl(serverUrl)

    val hasSecondaryServer: Boolean
        get() = secondaryServerUrl.isNotBlank()
}

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val serverUrlKey = stringPreferencesKey("server_url")
    private val secondaryServerUrlKey = stringPreferencesKey("secondary_server_url")
    private val apiTokenKey = stringPreferencesKey("api_token")
    private val httpBasicAuthUsernameKey = stringPreferencesKey("http_basic_auth_username")
    private val httpBasicAuthPasswordKey = stringPreferencesKey("http_basic_auth_password")
    private val acceptInvalidCertsKey = booleanPreferencesKey("accept_invalid_certs")
    private val clientCertAliasKey = stringPreferencesKey("client_cert_alias")
    private val connectTimeoutSecondsKey = intPreferencesKey("connect_timeout_seconds")
    private val currencyCodeKey = stringPreferencesKey("currency_code")
    private val costPerKwhBasisKey = stringPreferencesKey("cost_per_kwh_basis")
    private val showShortDrivesChargesKey = booleanPreferencesKey("show_short_drives_charges")
    private val shortDriveMinDurationKey = intPreferencesKey("short_drive_min_duration_min")
    private val shortDriveMinDistanceKey = doublePreferencesKey("short_drive_min_distance")
    private val shortChargeMinEnergyKey = doublePreferencesKey("short_charge_min_energy_kwh")
    private val highSocWarningThresholdKey = intPreferencesKey("high_soc_warning_threshold")
    private val lowSocWarningThresholdKey = intPreferencesKey("low_soc_warning_threshold")
    private val teslamateBaseUrlKey = stringPreferencesKey("teslamate_base_url")
    private val lastSelectedCarIdKey = intPreferencesKey("last_selected_car_id")
    private val carImageOverridesKey = stringPreferencesKey("car_image_overrides")
    private val knownCarsKey = stringPreferencesKey("known_cars")
    private val notificationPermissionAskedKey = booleanPreferencesKey("notification_permission_asked")
    private val isImperialKey = booleanPreferencesKey("is_imperial")

    /** Last known TeslamateAPI unit system; used to restore [com.matedroid.domain.UnitSystem] at app start. */
    val isImperial: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[isImperialKey] ?: false
    }

    suspend fun saveIsImperial(value: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[isImperialKey] = value
        }
    }

    val notificationPermissionAsked: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[notificationPermissionAskedKey] ?: false
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { preferences ->
        AppSettings(
            serverUrl = preferences[serverUrlKey] ?: "",
            secondaryServerUrl = preferences[secondaryServerUrlKey] ?: "",
            apiToken = preferences[apiTokenKey] ?: "",
            httpBasicAuthUsername = preferences[httpBasicAuthUsernameKey] ?: "",
            httpBasicAuthPassword = preferences[httpBasicAuthPasswordKey] ?: "",
            acceptInvalidCerts = preferences[acceptInvalidCertsKey] ?: false,
            clientCertAlias = preferences[clientCertAliasKey]?.takeIf { it.isNotBlank() },
            connectTimeoutSeconds = preferences[connectTimeoutSecondsKey] ?: ConnectionTimeout.AUTO,
            currencyCode = preferences[currencyCodeKey] ?: "EUR",
            costPerKwhBasis = CostPerKwhBasis.fromId(preferences[costPerKwhBasisKey]),
            showShortDrivesCharges = preferences[showShortDrivesChargesKey] ?: false,
            shortDriveMinDurationMin = preferences[shortDriveMinDurationKey]
                ?: ShortEntryFilter.DEFAULT_MIN_DRIVE_DURATION_MIN,
            shortDriveMinDistance = preferences[shortDriveMinDistanceKey]
                ?: ShortEntryFilter.DEFAULT_MIN_DRIVE_DISTANCE,
            shortChargeMinEnergyKwh = preferences[shortChargeMinEnergyKey]
                ?: ShortEntryFilter.DEFAULT_MIN_CHARGE_ENERGY_KWH,
            highSocWarningThreshold = preferences[highSocWarningThresholdKey]
                ?: HighSocWarning.DEFAULT_THRESHOLD,
            lowSocWarningThreshold = preferences[lowSocWarningThresholdKey]
                ?: LowSocWarning.DEFAULT_THRESHOLD,
            teslamateBaseUrl = preferences[teslamateBaseUrlKey] ?: "",
            lastSelectedCarId = preferences[lastSelectedCarIdKey]
        )
    }

    val showShortDrivesCharges: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[showShortDrivesChargesKey] ?: false
    }

    /**
     * Flow of car image overrides, keyed by car ID.
     */
    val carImageOverrides: Flow<Map<Int, CarImageOverride>> = context.dataStore.data.map { preferences ->
        val jsonString = preferences[carImageOverridesKey] ?: "{}"
        parseOverridesJson(jsonString)
    }

    private fun parseOverridesJson(jsonString: String): Map<Int, CarImageOverride> {
        return try {
            val result = mutableMapOf<Int, CarImageOverride>()
            val obj = JSONObject(jsonString)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val carId = key.toIntOrNull() ?: continue
                val overrideJson = obj.getJSONObject(key)
                val override = CarImageOverride(
                    variant = overrideJson.getString("variant"),
                    wheelCode = overrideJson.getString("wheelCode")
                )
                result[carId] = override
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** Every car this phone has seen on the server, oldest id first. */
    val knownCars: Flow<List<KnownCar>> = context.dataStore.data.map { preferences ->
        parseKnownCarsJson(preferences[knownCarsKey] ?: "{}")
    }

    /**
     * Remember these cars. Merged rather than replaced: a car the server has stopped
     * listing may still have drives and trips on this phone, and they should keep their name.
     */
    suspend fun saveKnownCars(cars: List<KnownCar>) {
        if (cars.isEmpty()) return
        context.dataStore.edit { preferences ->
            val merged = parseKnownCarsJson(preferences[knownCarsKey] ?: "{}")
                .associateBy { it.carId }
                .toMutableMap()
            cars.forEach { merged[it.carId] = it }
            preferences[knownCarsKey] = knownCarsToJson(merged.values.sortedBy { it.carId })
        }
    }

    private fun parseKnownCarsJson(jsonString: String): List<KnownCar> {
        return try {
            val obj = JSONObject(jsonString)
            buildList {
                for (key in obj.keys()) {
                    val carId = key.toIntOrNull() ?: continue
                    val car = obj.getJSONObject(key)
                    add(
                        KnownCar(
                            carId = carId,
                            vin = car.optString("vin").takeIf { it.isNotBlank() },
                            name = car.optString("name").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }.sortedBy { it.carId }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun knownCarsToJson(cars: Collection<KnownCar>): String {
        val obj = JSONObject()
        for (car in cars) {
            val carObj = JSONObject()
            car.vin?.let { carObj.put("vin", it) }
            car.name?.let { carObj.put("name", it) }
            obj.put(car.carId.toString(), carObj)
        }
        return obj.toString()
    }

    private fun overridesToJson(overrides: Map<Int, CarImageOverride>): String {
        val obj = JSONObject()
        for ((carId, override) in overrides) {
            val overrideObj = JSONObject()
            overrideObj.put("variant", override.variant)
            overrideObj.put("wheelCode", override.wheelCode)
            obj.put(carId.toString(), overrideObj)
        }
        return obj.toString()
    }

    suspend fun saveSettings(
        serverUrl: String,
        secondaryServerUrl: String,
        apiToken: String,
        httpBasicAuthUsername: String,
        httpBasicAuthPassword: String,
        acceptInvalidCerts: Boolean,
        currencyCode: String
    ) {
        context.dataStore.edit { preferences ->
            preferences[serverUrlKey] = serverUrl
            preferences[secondaryServerUrlKey] = secondaryServerUrl
            preferences[apiTokenKey] = apiToken
            preferences[httpBasicAuthUsernameKey] = httpBasicAuthUsername
            preferences[httpBasicAuthPasswordKey] = httpBasicAuthPassword
            preferences[acceptInvalidCertsKey] = acceptInvalidCerts
            preferences[currencyCodeKey] = currencyCode
        }
    }

    /** Remember the client certificate alias for mTLS; null or blank removes it. */
    suspend fun setClientCertAlias(alias: String?) {
        context.dataStore.edit { preferences ->
            if (alias.isNullOrBlank()) {
                preferences.remove(clientCertAliasKey)
            } else {
                preferences[clientCertAliasKey] = alias
            }
        }
    }

    suspend fun saveHttpBasicAuth(username: String, password: String) {
        context.dataStore.edit { preferences ->
            preferences[httpBasicAuthUsernameKey] = username
            preferences[httpBasicAuthPasswordKey] = password
        }
    }

    /**
     * Seconds OkHttp may spend establishing a connection, or [ConnectionTimeout.AUTO] to let
     * the presence of a fallback server decide — see [ConnectionTimeout].
     */
    suspend fun saveConnectTimeoutSeconds(seconds: Int) {
        context.dataStore.edit { preferences ->
            preferences[connectTimeoutSecondsKey] = seconds
        }
    }

    /**
     * Enter demo mode, replacing whatever connection was configured.
     *
     * The previous server URL and credentials are cleared rather than parked somewhere for
     * later: demo mode is entered from onboarding, where there is nothing to preserve, and
     * keeping a shadow copy of someone's API token around for a restore that may never come
     * is not a trade worth making. Leaving demo mode returns to onboarding.
     */
    suspend fun enterDemoMode() {
        context.dataStore.edit { preferences ->
            preferences[serverUrlKey] = DemoMode.SERVER_URL
            preferences[secondaryServerUrlKey] = ""
            preferences[apiTokenKey] = ""
            preferences[httpBasicAuthUsernameKey] = ""
            preferences[httpBasicAuthPasswordKey] = ""
            preferences[teslamateBaseUrlKey] = ""
            preferences.remove(lastSelectedCarIdKey)
            preferences.remove(knownCarsKey)
        }
    }

    /** Leave demo mode, putting the app back in its unconfigured first-run state. */
    suspend fun exitDemoMode() {
        context.dataStore.edit { preferences ->
            preferences[serverUrlKey] = ""
            preferences[teslamateBaseUrlKey] = ""
            preferences.remove(lastSelectedCarIdKey)
            preferences.remove(carImageOverridesKey)
            preferences.remove(knownCarsKey)
        }
    }

    suspend fun saveServerUrl(url: String) {
        context.dataStore.edit { preferences ->
            preferences[serverUrlKey] = url
        }
    }

    suspend fun saveCurrency(currencyCode: String) {
        context.dataStore.edit { preferences ->
            preferences[currencyCodeKey] = currencyCode
        }
    }

    suspend fun saveCostPerKwhBasis(basis: CostPerKwhBasis) {
        context.dataStore.edit { preferences ->
            preferences[costPerKwhBasisKey] = basis.id
        }
    }

    suspend fun saveShowShortDrivesCharges(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[showShortDrivesChargesKey] = show
        }
    }

    /**
     * Thresholds behind the "short drive / charge" rule. Distance is stored in the user's
     * display unit — see [ShortEntryFilter] for why it is not normalised to km.
     */
    suspend fun saveShortEntryThresholds(
        driveMinDurationMin: Int,
        driveMinDistance: Double,
        chargeMinEnergyKwh: Double
    ) {
        context.dataStore.edit { preferences ->
            preferences[shortDriveMinDurationKey] = driveMinDurationMin
            preferences[shortDriveMinDistanceKey] = driveMinDistance
            preferences[shortChargeMinEnergyKey] = chargeMinEnergyKwh
        }
    }

    /**
     * Battery level above which the dashboard flags a high state of charge.
     * [HighSocWarning.DISABLED] hides the warning altogether — see [HighSocWarning].
     */
    suspend fun saveHighSocWarningThreshold(threshold: Int) {
        context.dataStore.edit { preferences ->
            preferences[highSocWarningThresholdKey] = threshold
        }
    }

    /**
     * Battery level below which the percentage reads as low (red).
     * [LowSocWarning.DISABLED] leaves it in the palette colour — see [LowSocWarning].
     */
    suspend fun saveLowSocWarningThreshold(threshold: Int) {
        context.dataStore.edit { preferences ->
            preferences[lowSocWarningThresholdKey] = threshold
        }
    }

    suspend fun saveTeslamateBaseUrl(url: String) {
        context.dataStore.edit { preferences ->
            preferences[teslamateBaseUrlKey] = url
        }
    }

    suspend fun saveLastSelectedCarId(carId: Int) {
        context.dataStore.edit { preferences ->
            preferences[lastSelectedCarIdKey] = carId
        }
    }

    /**
     * Save or clear a car image override.
     *
     * @param carId The car ID to save the override for
     * @param override The override to save, or null to clear
     */
    suspend fun saveCarImageOverride(carId: Int, override: CarImageOverride?) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[carImageOverridesKey] ?: "{}"
            val currentMap = parseOverridesJson(currentJson).toMutableMap()

            if (override != null) {
                currentMap[carId] = override
            } else {
                currentMap.remove(carId)
            }

            preferences[carImageOverridesKey] = overridesToJson(currentMap)
        }
    }

    suspend fun saveNotificationPermissionAsked() {
        context.dataStore.edit { preferences ->
            preferences[notificationPermissionAskedKey] = true
        }
    }

    /**
     * The slice of settings a backup file can put back.
     *
     * Every field is nullable and a null means "the file did not carry this", so a restore
     * never blanks out something it has nothing to say about. The API token and the HTTP
     * Basic Auth credentials are absent on purpose: backups are shared through whatever app
     * the user picks, so they are never written into one and never overwritten by one.
     */
    data class RestorableSettings(
        val serverUrl: String? = null,
        val secondaryServerUrl: String? = null,
        val teslamateBaseUrl: String? = null,
        val acceptInvalidCerts: Boolean? = null,
        val connectTimeoutSeconds: Int? = null,
        val currencyCode: String? = null,
        val costPerKwhBasisId: String? = null,
        val isImperial: Boolean? = null,
        val showShortDrivesCharges: Boolean? = null,
        val shortDriveMinDurationMin: Int? = null,
        val shortDriveMinDistance: Double? = null,
        val shortChargeMinEnergyKwh: Double? = null,
        val highSocWarningThreshold: Int? = null,
        val lowSocWarningThreshold: Int? = null,
        val lastSelectedCarId: Int? = null,
        val carImageOverrides: Map<Int, CarImageOverride>? = null
    )

    /** Apply everything a restored backup had to say, in one write. */
    suspend fun restoreFromBackup(values: RestorableSettings) {
        context.dataStore.edit { preferences ->
            values.serverUrl?.let { preferences[serverUrlKey] = it }
            values.secondaryServerUrl?.let { preferences[secondaryServerUrlKey] = it }
            values.teslamateBaseUrl?.let { preferences[teslamateBaseUrlKey] = it }
            values.acceptInvalidCerts?.let { preferences[acceptInvalidCertsKey] = it }
            values.connectTimeoutSeconds?.let { preferences[connectTimeoutSecondsKey] = it }
            values.currencyCode?.let { preferences[currencyCodeKey] = it }
            values.costPerKwhBasisId?.let { preferences[costPerKwhBasisKey] = it }
            values.isImperial?.let { preferences[isImperialKey] = it }
            values.showShortDrivesCharges?.let { preferences[showShortDrivesChargesKey] = it }
            values.shortDriveMinDurationMin?.let { preferences[shortDriveMinDurationKey] = it }
            values.shortDriveMinDistance?.let { preferences[shortDriveMinDistanceKey] = it }
            values.shortChargeMinEnergyKwh?.let { preferences[shortChargeMinEnergyKey] = it }
            values.highSocWarningThreshold?.let { preferences[highSocWarningThresholdKey] = it }
            values.lowSocWarningThreshold?.let { preferences[lowSocWarningThresholdKey] = it }
            values.lastSelectedCarId?.let { preferences[lastSelectedCarIdKey] = it }
            values.carImageOverrides?.let { preferences[carImageOverridesKey] = overridesToJson(it) }
        }
    }

    suspend fun clearSettings() {
        context.dataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
