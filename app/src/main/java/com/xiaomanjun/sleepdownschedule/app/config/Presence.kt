package com.xiaomanjun.sleepdownschedule.app.config

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.PublicConfiguration
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class PresenceHeartbeat(val sessionId: String, val version: String, val platform: String = "android")

@Serializable
internal data class PresenceSummary(val onlineCount: Int, val activeToday: Int, val serverTime: Long)

internal fun presenceTarget(config: PublicConfiguration, consent: Boolean, foreground: Boolean): String? =
    if (consent) presenceSummaryTarget(config, foreground) else null

internal fun presenceSummaryTarget(config: PublicConfiguration, foreground: Boolean): String? =
    config.presenceBaseUrl?.trimEnd('/')?.takeIf { it.isNotBlank() && config.switches.presence && foreground }

internal fun nextActiveDays(savedDay: Long, savedDays: Int, today: Long): Int =
    if (today > savedDay) (savedDays + 1).coerceAtLeast(1) else savedDays

internal object Presence {
    private val heartbeatJson = Json { encodeDefaults = true }
    private val summaryJson = Json { ignoreUnknownKeys = true }
    private val mutableSummary = MutableStateFlow<PresenceSummary?>(null)
    val summary = mutableSummary.asStateFlow()
    private val mutableDays = MutableStateFlow(0)
    val days = mutableDays.asStateFlow()

    fun start(context: Context, scope: CoroutineScope) {
        val prefs = context.getSharedPreferences("gnomon_local_activity", Context.MODE_PRIVATE)
        val lifecycle = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
        val sessionId = UUID.randomUUID().toString()
        scope.launch {
            lifecycle.collectLatest { state ->
                if (state.isAtLeast(Lifecycle.State.STARTED)) {
                    while (isActive) {
                        val today = LocalDate.now().toEpochDay()
                        val savedDay = prefs.getLong("day", Long.MIN_VALUE)
                        val count = nextActiveDays(savedDay, prefs.getInt("days", 0), today)
                        if (today > savedDay) prefs.edit { putLong("day", today); putInt("days", count) }
                        mutableDays.value = count
                        delay(60_000)
                    }
                }
            }
        }
        scope.launch {
            combine(SleepDownRemoteConfig.publicConfig, DeviceExperience.state, lifecycle, DeviceExperience.networkAvailable) {
                config, device, state, online ->
                    val foreground = online && state.isAtLeast(Lifecycle.State.STARTED)
                    presenceSummaryTarget(config, foreground) to (presenceTarget(config, device.sharePresence, foreground) != null)
            }.distinctUntilChanged().collectLatest { (origin, consent) ->
                mutableSummary.value = null
                if (origin == null) return@collectLatest
                while (isActive) {
                    mutableSummary.value = withContext(Dispatchers.IO) {
                        runCatching {
                            request(origin, if (consent) PresenceHeartbeat(sessionId, BuildConfig.VERSION_NAME) else null)
                        }.getOrNull()
                    }
                    delay(75_000)
                }
            }
        }
    }

    private fun request(origin: String, heartbeat: PresenceHeartbeat?): PresenceSummary {
        val path = if (heartbeat == null) "summary" else "heartbeat"
        val connection = URL("$origin/api/v1/presence/$path").openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 4_000
            connection.readTimeout = 5_000
            connection.setRequestProperty("User-Agent", "Gnomon Presence")
            if (heartbeat != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                val body = heartbeatJson.encodeToString(PresenceHeartbeat.serializer(), heartbeat)
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            check(connection.responseCode == 200)
            val bytes = connection.inputStream.use { it.readNBytes(2049) }
            require(bytes.size <= 2048)
            return summaryJson.decodeFromString<PresenceSummary>(bytes.toString(Charsets.UTF_8)).also {
                require(it.onlineCount >= 0 && it.activeToday >= 0 && it.serverTime > 0)
            }
        } finally {
            connection.disconnect()
        }
    }
}
