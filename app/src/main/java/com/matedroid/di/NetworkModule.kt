package com.matedroid.di

import android.annotation.SuppressLint
import android.content.Context
import android.security.KeyChain
import com.matedroid.BuildConfig
import com.matedroid.data.api.NominatimApi
import com.matedroid.data.api.OpenMeteoApi
import com.matedroid.data.api.TeslamateApi
import com.matedroid.data.demo.DemoTeslamateApi
import com.matedroid.data.local.SettingsDataStore
import com.matedroid.domain.ConnectionTimeout
import com.squareup.moshi.Moshi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.net.Socket
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val USER_AGENT = "MateDroid/${BuildConfig.VERSION_NAME}"

    /** Disk budget for cached map tiles; a drive's worth of frames is a few hundred KB. */
    private const val MAP_TILE_CACHE_BYTES = 20L * 1024 * 1024

    private val userAgentInterceptor = Interceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", USER_AGENT)
            .build()
        chain.proceed(request)
    }

    @Provides
    @Singleton
    fun provideMoshi(): Moshi {
        return Moshi.Builder()
            .build()
    }

    @Provides
    @Singleton
    fun provideTeslamateApiFactory(
        @ApplicationContext context: Context,
        settingsDataStore: SettingsDataStore,
        moshi: Moshi
    ): TeslamateApiFactory {
        return TeslamateApiFactory(context, settingsDataStore, moshi)
    }

    @Provides
    @Singleton
    fun provideNominatimApi(moshi: Moshi): NominatimApi {
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl("https://nominatim.openstreetmap.org/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(NominatimApi::class.java)
    }

    /**
     * Client for OpenStreetMap raster tiles, used to paint the map in the navigation
     * notification.
     *
     * The disk cache is the point of it: the frame is redrawn as the car moves, and without
     * a cache every redraw would re-download tiles that have not changed. OSM's tile usage
     * policy expects both the cache and the identifying User-Agent, which the shared
     * interceptor supplies.
     */
    @Provides
    @Singleton
    @Named("mapTiles")
    fun provideMapTileClient(@ApplicationContext context: Context): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .cache(Cache(File(context.cacheDir, "map-tiles"), MAP_TILE_CACHE_BYTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

    @Provides
    @Singleton
    fun provideOpenMeteoApi(moshi: Moshi): OpenMeteoApi {
        val okHttpClient = OkHttpClient.Builder()
            .addInterceptor(userAgentInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl("https://archive-api.open-meteo.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OpenMeteoApi::class.java)
    }
}

/**
 * Cache key for API instances, combining URL and security settings.
 */
private data class ApiCacheKey(
    val baseUrl: String,
    val acceptInvalidCerts: Boolean,
    val clientCertAlias: String?,
    val apiToken: String,
    val httpBasicAuthUsername: String,
    val httpBasicAuthPassword: String,
    val connectTimeoutSeconds: Int
)

/**
 * Factory for creating TeslamateApi instances with caching support.
 *
 * Supports caching multiple API instances (e.g., for primary and secondary servers)
 * to avoid recreating clients when switching between servers during fallback.
 */
class TeslamateApiFactory(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val moshi: Moshi
) {
    // Cache multiple API instances keyed by their configuration
    private val apiCache = mutableMapOf<ApiCacheKey, TeslamateApi>()

    /**
     * Kept outside [apiCache] on purpose: it holds a generated dataset whose drive and charge
     * ids screens are already holding, so it must survive [invalidateCache].
     */
    private val demoApi: TeslamateApi by lazy { DemoTeslamateApi() }

    /**
     * Creates or returns a cached TeslamateApi instance for the given URL.
     *
     * @param baseUrl The base URL for the API
     * @param acceptInvalidCerts Override for accepting invalid certificates. If null, uses the setting from DataStore.
     * @param connectTimeoutSeconds Override for the connect timeout, already resolved. If null,
     *   it is resolved from the settings in DataStore — see [ConnectionTimeout].
     * @param clientCertAlias Override for the [KeyChain] alias of the mTLS client certificate.
     *   If null, uses the setting from DataStore; a blank string means "no certificate", so a
     *   caller testing an unsaved form can say the certificate was just cleared.
     * @return A TeslamateApi instance configured for the given URL
     */
    suspend fun create(
        baseUrl: String,
        acceptInvalidCerts: Boolean? = null,
        connectTimeoutSeconds: Int? = null,
        clientCertAlias: String? = null
    ): TeslamateApi {
        val settings = settingsDataStore.settings.first()

        // Demo mode answers every request in-process. Checked before anything is built so
        // that Test Connection, the workers and the widget all take the same path as the
        // screens, and no URL derived from the sentinel is ever dialled.
        if (settings.isDemoMode) return demoApi

        val normalizedUrl = baseUrl.trimEnd('/') + "/"
        val useInsecure = acceptInvalidCerts ?: settings.acceptInvalidCerts
        val certAlias = (clientCertAlias ?: settings.clientCertAlias)?.takeIf { it.isNotBlank() }
        val apiToken = settings.apiToken
        val basicAuthUsername = settings.httpBasicAuthUsername
        val basicAuthPassword = settings.httpBasicAuthPassword
        val timeoutSeconds = connectTimeoutSeconds ?: ConnectionTimeout.resolveSeconds(
            setting = settings.connectTimeoutSeconds,
            hasFallbackServer = settings.hasSecondaryServer
        )

        // The timeout and the certificate alias are part of the key so changing them in
        // Settings takes effect on the next request rather than on the next app start.
        val cacheKey = ApiCacheKey(
            normalizedUrl,
            useInsecure,
            certAlias,
            apiToken,
            basicAuthUsername,
            basicAuthPassword,
            timeoutSeconds
        )

        // Return cached API if available
        apiCache[cacheKey]?.let { return it }

        // Create new API instance
        val okHttpClient = createOkHttpClient(
            apiToken,
            useInsecure,
            basicAuthUsername,
            basicAuthPassword,
            timeoutSeconds,
            certAlias
        )

        val api = Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TeslamateApi::class.java)

        // Cache the API instance
        apiCache[cacheKey] = api

        // Limit cache size to prevent memory leaks (keep last 4 configurations)
        if (apiCache.size > 4) {
            val oldestKey = apiCache.keys.first()
            apiCache.remove(oldestKey)
        }

        return api
    }

    /**
     * Invalidates all cached API instances.
     * Call this when settings change that require recreating the API clients.
     */
    fun invalidateCache() {
        apiCache.clear()
    }

    /**
     * Internal rather than private so a unit test can assert that the configured timeout
     * really reaches OkHttp, in the unit OkHttp expects.
     */
    internal fun createOkHttpClient(
        apiToken: String,
        acceptInvalidCerts: Boolean,
        basicAuthUsername: String = "",
        basicAuthPassword: String = "",
        connectTimeoutSeconds: Int = ConnectionTimeout.WITHOUT_FALLBACK_SECONDS,
        clientCertAlias: String? = null
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val requestBuilder = chain.request().newBuilder()
                    .header("User-Agent", "MateDroid/${BuildConfig.VERSION_NAME}")
                // A request must carry a single Authorization header — addHeader() appends,
                // and duplicate Authorization headers get rejected/mishandled by many
                // proxies and servers. When both credentials are configured the API token
                // wins, as it's the credential TeslamateApi itself validates.
                if (apiToken.isNotBlank()) {
                    requestBuilder.header("Authorization", "Bearer $apiToken")
                } else if (basicAuthUsername.isNotBlank() && basicAuthPassword.isNotBlank()) {
                    requestBuilder.header("Authorization",
                        okhttp3.Credentials.basic(basicAuthUsername, basicAuthPassword))
                }
                chain.proceed(requestBuilder.build())
            }
            // User-configurable, and short by default when a fallback server is configured:
            // executeWithFallback tries the primary server on EVERY request, so dual-address
            // setups (local IP + VPN IP) hit this timeout on each call while on the other
            // network before falling back. See ConnectionTimeout for the whole trade-off.
            .connectTimeout(connectTimeoutSeconds.toLong(), TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        // Only add logging in debug builds, and use HEADERS level to avoid OOM
        // with large response bodies (drive details can be 15MB+)
        if (BuildConfig.DEBUG) {
            val loggingInterceptor = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.HEADERS
                // Keep credentials (Bearer token / Basic auth) out of logcat
                redactHeader("Authorization")
            }
            builder.addInterceptor(loggingInterceptor)
        }

        val keyManagers: Array<KeyManager>? = if (!clientCertAlias.isNullOrBlank()) {
            arrayOf(KeyChainKeyManager(context, clientCertAlias))
        } else {
            null
        }
        configureTls(builder, acceptInvalidCerts, keyManagers)

        return builder.build()
    }

    /**
     * Wires the TLS settings into [builder]: trust-all when [acceptInvalidCerts], the
     * platform trust store otherwise, plus [keyManagers] to present a client certificate.
     * The two are independent, so they compose: a self-signed server that also demands a
     * client certificate works with both on.
     *
     * Nothing is replaced when neither applies, leaving OkHttp's own defaults untouched.
     * [trustManagerOverride] exists for tests, which need to trust an ephemeral CA.
     */
    internal fun configureTls(
        builder: OkHttpClient.Builder,
        acceptInvalidCerts: Boolean,
        keyManagers: Array<KeyManager>?,
        trustManagerOverride: X509TrustManager? = null
    ) {
        if (!acceptInvalidCerts && keyManagers == null) return

        val trustManager: X509TrustManager = when {
            acceptInvalidCerts -> trustAllManager()
            trustManagerOverride != null -> trustManagerOverride
            else -> TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                .apply { init(null as KeyStore?) }
                .trustManagers
                .filterIsInstance<X509TrustManager>()
                .first()
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(keyManagers, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        builder.sslSocketFactory(sslContext.socketFactory, trustManager)

        // Only the explicit opt-in switches hostname checking off; presenting a client
        // certificate must never weaken how the server is verified.
        if (acceptInvalidCerts) {
            builder.hostnameVerifier { _, _ -> true }
        }
    }

    @SuppressLint("TrustAllX509TrustManager", "CustomX509TrustManager")
    private fun trustAllManager(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    }
}

/**
 * Presents one client certificate from Android's system credential storage during a TLS
 * handshake, for servers that require mutual TLS (a Cloudflare Access mTLS policy, or an
 * nginx/Caddy reverse proxy with client verification).
 *
 * The private key never leaves [KeyChain]; the platform signs on its behalf. Only the
 * alias the user picked is offered, whatever key types or issuers the server asks for, so
 * the choice made in the system picker is the choice used.
 *
 * [KeyChain.getPrivateKey] and [KeyChain.getCertificateChain] block on a binder call and
 * throw on the main thread; OkHttp runs handshakes on its own threads, which is why this
 * is safe to use from a client.
 */
internal class KeyChainKeyManager(
    private val context: Context,
    private val alias: String
) : X509ExtendedKeyManager() {

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?
    ): String = alias

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?
    ): String = alias

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? =
        if (alias == this.alias) KeyChain.getCertificateChain(context, this.alias) else null

    override fun getPrivateKey(alias: String?): PrivateKey? =
        if (alias == this.alias) KeyChain.getPrivateKey(context, this.alias) else null

    override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> =
        arrayOf(alias)

    // This manager only ever acts as a client.
    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?
    ): String? = null

    override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String>? =
        null
}
