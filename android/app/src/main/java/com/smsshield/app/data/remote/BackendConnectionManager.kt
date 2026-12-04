package com.smsshield.app.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.smsshield.app.data.preferences.UserPreferencesRepository
import com.smsshield.domain.model.BackendConnectionSnapshot
import com.smsshield.domain.model.BackendConnectionState
import com.smsshield.domain.model.RetryBackoffPolicy
import com.smsshield.domain.model.UrlValidationResult
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.random.Random

/**
 * Centralized coordinator managing AI backend connectivity, network callbacks,
 * cloud cold-start detection, and bounded exponential backoff recovery.
 */
class BackendConnectionManager private constructor(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        private const val TAG = "BackendConnectionMgr"

        @Volatile
        private var INSTANCE: BackendConnectionManager? = null

        fun getInstance(context: Context): BackendConnectionManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BackendConnectionManager(
                    context.applicationContext,
                    UserPreferencesRepository(context.applicationContext)
                ).also { INSTANCE = it }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val probeMutex = Mutex()
    private var backoffJob: Job? = null
    private var networkCallbackRegistered = false
    private var lastTransportSignature: String? = null

    private val _connectionState = MutableStateFlow(BackendConnectionSnapshot())
    val connectionState: StateFlow<BackendConnectionSnapshot> = _connectionState.asStateFlow()

    private val _reconnectedEvents = MutableSharedFlow<Long>(extraBufferCapacity = 4)
    val reconnectedEvents: SharedFlow<Long> = _reconnectedEvents.asSharedFlow()

    private val connectivityManager: ConnectivityManager? by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }

    /**
     * Initializes legacy URL migration, connectivity monitoring, and initial probe.
     */
    fun initialize() {
        registerNetworkCallbackIfNeeded()

        scope.launch {
            try {
                preferencesRepository.migrateLegacyBackendUrlIfNeeded()
            } catch (e: Exception) {
                Log.w(TAG, "URL migration skipped: ${e.message}")
            }

            // Watch preference changes (URL edit or autoReconnect toggle)
            preferencesRepository.userPreferencesFlow
                .map { Triple(it.backendUrl, it.autoReconnectEnabled, it.lastSuccessfulBackendSyncAtMs) }
                .distinctUntilChanged()
                .collect { (url, autoReconnect, lastSync) ->
                    val current = _connectionState.value
                    _connectionState.value = current.copy(
                        activeBackendUrl = url,
                        lastConnectedAtMs = current.lastConnectedAtMs ?: lastSync
                    )
                    if (!autoReconnect) {
                        cancelScheduledRetry()
                    }
                    if (current.activeBackendUrl != url) {
                        resetAndCheckNow("url_changed")
                    }
                }
        }

        triggerImmediateCheck(reason = "app_launch", force = true)
    }

    private fun registerNetworkCallbackIfNeeded() {
        if (networkCallbackRegistered) return
        val cm = connectivityManager ?: return
        try {
            val initialAvailable = isDeviceOnline()
            lastTransportSignature = currentTransportSignature()
            if (!initialAvailable) {
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.OFFLINE,
                        isNetworkAvailable = false,
                        lastErrorMessage = "No active internet connection.",
                        nextRetryAtMs = null
                    )
                }
            }

            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val signature = currentTransportSignature()
                    val transportChanged = lastTransportSignature != null && lastTransportSignature != signature
                    lastTransportSignature = signature
                    Log.i(TAG, "Network available (transportChanged=$transportChanged)")
                    _connectionState.update { it.copy(isNetworkAvailable = true) }
                    resetAndCheckNow(if (transportChanged) "network_switched" else "network_restored")
                }

                override fun onLost(network: Network) {
                    val stillOnline = isDeviceOnline()
                    lastTransportSignature = if (stillOnline) currentTransportSignature() else null
                    Log.w(TAG, "Network lost (stillOnline=$stillOnline)")
                    if (!stillOnline) {
                        cancelScheduledRetry()
                        _connectionState.update {
                            it.copy(
                                state = BackendConnectionState.OFFLINE,
                                isNetworkAvailable = false,
                                nextRetryAtMs = null,
                                lastErrorMessage = "Internet connection unavailable."
                            )
                        }
                    } else {
                        // Failover between Wi-Fi and Mobile Data
                        resetAndCheckNow("network_failover")
                    }
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    val signature = buildTransportSignature(capabilities)
                    if (hasInternet && lastTransportSignature != signature) {
                        lastTransportSignature = signature
                        Log.i(TAG, "Network transport switched ($signature); re-verifying backend.")
                        _connectionState.update { it.copy(isNetworkAvailable = true) }
                        resetAndCheckNow("network_capabilities_changed")
                    }
                }
            })
            networkCallbackRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register NetworkCallback: ${e.message}")
        }
    }

    private fun isDeviceOnline(): Boolean {
        val cm = connectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun currentTransportSignature(): String? {
        val cm = connectivityManager ?: return null
        val net = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(net) ?: return null
        return buildTransportSignature(caps)
    }

    private fun buildTransportSignature(caps: NetworkCapabilities): String {
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val cell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return "wifi=$wifi|cell=$cell|vpn=$vpn"
    }

    fun resetAndCheckNow(reason: String) {
        cancelScheduledRetry()
        _connectionState.update { it.copy(retryAttempt = 0, nextRetryAtMs = null, retryAfterSeconds = null) }
        triggerImmediateCheck(reason = reason, force = true)
    }

    fun triggerImmediateCheck(reason: String = "manual", force: Boolean = false) {
        scope.launch {
            checkHealthSuspend(reason = reason, force = force)
        }
    }

    /**
     * Executes a single bounded health probe (deduplicated via [probeMutex]) and schedules
     * exponential backoff recovery on transient failures.
     */
    suspend fun checkHealthSuspend(reason: String = "probe", force: Boolean = false): Boolean {
        return probeMutex.withLock {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val rawUrl = prefs.backendUrl.trim().ifBlank { UserPreferencesRepository.DEFAULT_BACKEND_URL }
            val validation = RetryBackoffPolicy.validateBackendUrl(rawUrl)

            if (validation is UrlValidationResult.Invalid) {
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.CONFIGURATION_ERROR,
                        activeBackendUrl = rawUrl,
                        lastAttemptAtMs = System.currentTimeMillis(),
                        lastErrorMessage = validation.reason,
                        nextRetryAtMs = null
                    )
                }
                return@withLock false
            }

            val validUrl = (validation as UrlValidationResult.Valid).normalizedUrl
            val online = isDeviceOnline()
            if (!online) {
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.OFFLINE,
                        isNetworkAvailable = false,
                        activeBackendUrl = validUrl,
                        lastAttemptAtMs = System.currentTimeMillis(),
                        lastErrorMessage = "Device offline. Local heuristic protection active.",
                        nextRetryAtMs = null
                    )
                }
                return@withLock false
            }

            val prev = _connectionState.value
            // Avoid interrupting an active cooldown unless forced or transport changed
            if (!force && prev.state == BackendConnectionState.RATE_LIMITED) {
                val until = prev.nextRetryAtMs ?: 0L
                if (System.currentTimeMillis() < until) {
                    return@withLock false
                }
            }

            val inTransitionState = when (prev.state) {
                BackendConnectionState.SERVER_WAKING_UP -> BackendConnectionState.SERVER_WAKING_UP
                BackendConnectionState.RECONNECTING,
                BackendConnectionState.SERVER_UNAVAILABLE -> BackendConnectionState.RECONNECTING
                else -> BackendConnectionState.CONNECTING
            }
            _connectionState.update {
                it.copy(
                    state = inTransitionState,
                    isNetworkAvailable = true,
                    activeBackendUrl = validUrl,
                    lastAttemptAtMs = System.currentTimeMillis()
                )
            }

            val startedMs = System.currentTimeMillis()
            try {
                val api = ApiClient.getApi(validUrl)
                val response = api.probeHealth()
                val latency = System.currentTimeMillis() - startedMs
                val code = response.code()

                if (response.isSuccessful) {
                    val body = response.body().orEmpty()
                    val statusVal = body["status"]?.toString()?.lowercase()
                    val healthy = body.isNotEmpty() && (statusVal == "healthy" || statusVal == "ok" || body.containsKey("app_name"))
                    if (healthy) {
                        onBackendConnected(validUrl, latency)
                        return@withLock true
                    } else {
                        handleTransientFailure(
                            url = validUrl,
                            nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                            errorMsg = "Backend returned incomplete health payload.",
                            autoReconnect = prefs.autoReconnectEnabled,
                            retryAfterSec = null
                        )
                        return@withLock false
                    }
                }

                when {
                    code == 429 -> {
                        val retryAfter = response.headers()["Retry-After"]?.toLongOrNull() ?: 60L
                        handleTransientFailure(
                            url = validUrl,
                            nextState = BackendConnectionState.RATE_LIMITED,
                            errorMsg = "Rate limit active (HTTP 429). Pausing for ${retryAfter}s.",
                            autoReconnect = prefs.autoReconnectEnabled,
                            retryAfterSec = retryAfter
                        )
                    }
                    RetryBackoffPolicy.isColdStartHttpError(code) -> {
                        handleTransientFailure(
                            url = validUrl,
                            nextState = BackendConnectionState.SERVER_WAKING_UP,
                            errorMsg = "Cloud server waking up (HTTP $code).",
                            autoReconnect = prefs.autoReconnectEnabled,
                            retryAfterSec = null
                        )
                    }
                    RetryBackoffPolicy.isPermanentHttpError(code) -> {
                        cancelScheduledRetry()
                        _connectionState.update {
                            it.copy(
                                state = BackendConnectionState.CONFIGURATION_ERROR,
                                activeBackendUrl = validUrl,
                                lastErrorMessage = "Permanent server configuration/auth error (HTTP $code).",
                                nextRetryAtMs = null
                            )
                        }
                    }
                    else -> {
                        handleTransientFailure(
                            url = validUrl,
                            nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                            errorMsg = "Backend unavailable (HTTP $code).",
                            autoReconnect = prefs.autoReconnectEnabled,
                            retryAfterSec = null
                        )
                    }
                }
                return@withLock false
            } catch (e: SocketTimeoutException) {
                Log.w(TAG, "Health probe timed out ($reason): ${e.message}")
                val isRenderHost = validUrl.contains("onrender.com", ignoreCase = true)
                handleTransientFailure(
                    url = validUrl,
                    nextState = if (isRenderHost) BackendConnectionState.SERVER_WAKING_UP else BackendConnectionState.SERVER_UNAVAILABLE,
                    errorMsg = if (isRenderHost) "Cloud AI server is waking up from idle sleep..." else "Connection timed out while contacting backend.",
                    autoReconnect = prefs.autoReconnectEnabled,
                    retryAfterSec = null
                )
                return@withLock false
            } catch (e: SSLException) {
                Log.e(TAG, "TLS certificate error: ${e.message}")
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.CONFIGURATION_ERROR,
                        activeBackendUrl = validUrl,
                        lastErrorMessage = "HTTPS certificate validation failed: ${e.message}",
                        nextRetryAtMs = null
                    )
                }
                return@withLock false
            } catch (e: UnknownHostException) {
                val stillOnline = isDeviceOnline()
                if (!stillOnline) {
                    cancelScheduledRetry()
                    _connectionState.update {
                        it.copy(
                            state = BackendConnectionState.OFFLINE,
                            isNetworkAvailable = false,
                            activeBackendUrl = validUrl,
                            lastErrorMessage = "Device offline / DNS unreachable.",
                            nextRetryAtMs = null
                        )
                    }
                } else {
                    handleTransientFailure(
                        url = validUrl,
                        nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                        errorMsg = "Unable to resolve backend host (${e.message}).",
                        autoReconnect = prefs.autoReconnectEnabled,
                        retryAfterSec = null
                    )
                }
                return@withLock false
            } catch (e: ConnectException) {
                handleTransientFailure(
                    url = validUrl,
                    nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                    errorMsg = "Backend refused connection (${e.message}).",
                    autoReconnect = prefs.autoReconnectEnabled,
                    retryAfterSec = null
                )
                return@withLock false
            } catch (e: IOException) {
                handleTransientFailure(
                    url = validUrl,
                    nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                    errorMsg = "Network I/O error: ${e.message}",
                    autoReconnect = prefs.autoReconnectEnabled,
                    retryAfterSec = null
                )
                return@withLock false
            } catch (e: IllegalArgumentException) {
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.CONFIGURATION_ERROR,
                        activeBackendUrl = validUrl,
                        lastErrorMessage = e.message ?: "Invalid backend configuration.",
                        nextRetryAtMs = null
                    )
                }
                return@withLock false
            } catch (e: Exception) {
                handleTransientFailure(
                    url = validUrl,
                    nextState = BackendConnectionState.SERVER_UNAVAILABLE,
                    errorMsg = "Backend check error: ${e.message}",
                    autoReconnect = prefs.autoReconnectEnabled,
                    retryAfterSec = null
                )
                return@withLock false
            }
        }
    }

    /**
     * Called by ScanRepository whenever a live scan (message, QR, URL) succeeds so UI
     * connectivity immediately reflects actual healthy state without waiting for a separate ping.
     */
    fun notifyScanSuccess(url: String, latencyMs: Long? = null) {
        scope.launch {
            onBackendConnected(url, latencyMs)
        }
    }

    /**
     * Called by ScanRepository whenever a scan call fails due to network/server unavailability
     * so shared state updates immediately and schedules bounded automatic recovery.
     */
    fun notifyScanFailure(url: String, error: Throwable) {
        scope.launch {
            val prefs = preferencesRepository.userPreferencesFlow.first()
            val online = isDeviceOnline()
            if (!online) {
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.OFFLINE,
                        isNetworkAvailable = false,
                        activeBackendUrl = url,
                        lastErrorMessage = "Internet unavailable; offline heuristic fallback active.",
                        nextRetryAtMs = null
                    )
                }
                return@launch
            }

            val nextState = when {
                error is SocketTimeoutException && url.contains("onrender.com", ignoreCase = true) ->
                    BackendConnectionState.SERVER_WAKING_UP
                error is retrofit2.HttpException && error.code() == 429 ->
                    BackendConnectionState.RATE_LIMITED
                error is retrofit2.HttpException && RetryBackoffPolicy.isColdStartHttpError(error.code()) ->
                    BackendConnectionState.SERVER_WAKING_UP
                error is retrofit2.HttpException && RetryBackoffPolicy.isPermanentHttpError(error.code()) ->
                    BackendConnectionState.CONFIGURATION_ERROR
                else -> BackendConnectionState.SERVER_UNAVAILABLE
            }

            if (nextState == BackendConnectionState.CONFIGURATION_ERROR) {
                cancelScheduledRetry()
                _connectionState.update {
                    it.copy(
                        state = nextState,
                        activeBackendUrl = url,
                        lastErrorMessage = "Configuration/API error: ${error.message}",
                        nextRetryAtMs = null
                    )
                }
                return@launch
            }

            val retryAfter = if (error is retrofit2.HttpException && error.code() == 429) {
                error.response()?.headers()?.get("Retry-After")?.toLongOrNull() ?: 60L
            } else {
                null
            }

            handleTransientFailure(
                url = url,
                nextState = nextState,
                errorMsg = error.message ?: "Temporary backend failure",
                autoReconnect = prefs.autoReconnectEnabled,
                retryAfterSec = retryAfter
            )
        }
    }

    private suspend fun onBackendConnected(url: String, latencyMs: Long?) {
        val now = System.currentTimeMillis()
        val wasDisconnected = _connectionState.value.state != BackendConnectionState.CONNECTED
        cancelScheduledRetry()
        _connectionState.update {
            it.copy(
                state = BackendConnectionState.CONNECTED,
                isNetworkAvailable = true,
                activeBackendUrl = url,
                lastConnectedAtMs = now,
                lastAttemptAtMs = now,
                lastErrorMessage = null,
                retryAttempt = 0,
                nextRetryAtMs = null,
                retryAfterSeconds = null,
                latencyMs = latencyMs ?: it.latencyMs
            )
        }
        try {
            preferencesRepository.recordLastBackendSync(now)
        } catch (_: Exception) { }

        if (wasDisconnected) {
            Log.i(TAG, "Backend connection restored ($url, latency=${latencyMs}ms)")
            _reconnectedEvents.tryEmit(now)
        }
    }

    private fun handleTransientFailure(
        url: String,
        nextState: BackendConnectionState,
        errorMsg: String,
        autoReconnect: Boolean,
        retryAfterSec: Long?
    ) {
        val currentAttempt = _connectionState.value.retryAttempt
        if (!autoReconnect) {
            cancelScheduledRetry()
            _connectionState.update {
                it.copy(
                    state = nextState,
                    activeBackendUrl = url,
                    lastAttemptAtMs = System.currentTimeMillis(),
                    lastErrorMessage = errorMsg,
                    nextRetryAtMs = null,
                    retryAfterSeconds = retryAfterSec
                )
            }
            return
        }

        val delayMs = RetryBackoffPolicy.computeDelayMs(
            attempt = currentAttempt,
            retryAfterSeconds = retryAfterSec,
            randomUnit = Random.nextDouble()
        )
        val nextRetryAt = System.currentTimeMillis() + delayMs

        _connectionState.update {
            it.copy(
                state = nextState,
                isNetworkAvailable = true,
                activeBackendUrl = url,
                lastAttemptAtMs = System.currentTimeMillis(),
                lastErrorMessage = errorMsg,
                retryAttempt = currentAttempt + 1,
                nextRetryAtMs = nextRetryAt,
                retryAfterSeconds = retryAfterSec
            )
        }

        scheduleBackoffRetry(delayMs)
    }

    private fun scheduleBackoffRetry(delayMs: Long) {
        // Prevent duplicate simultaneous retry loops
        if (backoffJob?.isActive == true) {
            return
        }
        backoffJob = scope.launch {
            Log.i(TAG, "Scheduling automatic backend recovery probe in ${delayMs / 1000}s")
            delay(delayMs)
            backoffJob = null
            if (isDeviceOnline()) {
                checkHealthSuspend(reason = "scheduled_backoff", force = true)
            } else {
                _connectionState.update {
                    it.copy(
                        state = BackendConnectionState.OFFLINE,
                        isNetworkAvailable = false,
                        nextRetryAtMs = null
                    )
                }
            }
        }
    }

    private fun cancelScheduledRetry() {
        backoffJob?.cancel()
        backoffJob = null
    }
}
