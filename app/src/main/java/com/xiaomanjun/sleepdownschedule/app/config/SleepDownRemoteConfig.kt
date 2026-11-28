package com.xiaomanjun.sleepdownschedule.app.config

import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*

import com.xiaomanjun.sleepdownschedule.feature.importing.*

import android.content.Context
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.net.HttpURLConnection
import java.net.URL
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

object SleepDownRemoteConfig {
    private const val RefreshIntervalMillis = 5L * 60L * 1_000L
    private const val ExperiencePrefs = "sleepdown_remote_experience"
    private const val ShownNoticesKey = "shown_notice_ids_v1"
    private const val AcceptedPrivacyKey = "accepted_privacy_version"
    private const val AcceptedTermsKey = "accepted_terms_version"

    private val initialized = AtomicBoolean(false)
    private val refreshInProgress = AtomicBoolean(false)
    private val dialogNoticesShownThisProcess = ConcurrentHashMap.newKeySet<Long>()
    private val mutableState = MutableStateFlow(RemoteConfigState())
    val state = mutableState.asStateFlow()
    private val mutableExperience = MutableStateFlow(RemoteExperienceState())
    val experience = mutableExperience.asStateFlow()
    private val mutablePublicConfig = MutableStateFlow(PublicConfiguration())
    internal val publicConfig = mutablePublicConfig.asStateFlow()

    @Volatile private var appContext: Context? = null

    fun initialize(context: Context, scope: CoroutineScope) {
        val applicationContext = context.applicationContext
        if (!initialized.compareAndSet(false, true)) return
        appContext = applicationContext
        scope.launch(Dispatchers.IO) {
            val prefs = applicationContext.getSharedPreferences("public_remote_config", Context.MODE_PRIVATE)
            prefs.getString("body", null)?.let {
                runCatching { decodePublicConfiguration(it) }.getOrNull()?.let { cached ->
                    publish(applicationContext, cached, prefs.getLong("success", 0))
                }
            }
            combine(ProcessLifecycleOwner.get().lifecycle.currentStateFlow, DeviceExperience.networkAvailable) { lifecycle, online ->
                lifecycle.isAtLeast(Lifecycle.State.STARTED) && online
            }.distinctUntilChanged().collectLatest { available ->
                if (!available) return@collectLatest
                while (isActive) {
                    recomputeExperience(applicationContext)
                    refreshIfNeeded(applicationContext, force = false)
                    delay(RefreshIntervalMillis)
                }
            }
        }
    }

    fun refresh(scope: CoroutineScope, force: Boolean = true) {
        val context = appContext ?: return
        recomputeExperience(context)
        scope.launch(Dispatchers.IO) { refreshIfNeeded(context, force) }
    }

    private fun refreshIfNeeded(context: Context, force: Boolean) {
        val prefs = context.getSharedPreferences("public_remote_config", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val age = now - prefs.getLong("attempt", 0L)
        if (age in 0 until (if (force) 15_000L else RefreshIntervalMillis)) return
        if (!refreshInProgress.compareAndSet(false, true)) return
        prefs.edit { putLong("attempt", now) }
        mutableState.value = mutableState.value.copy(lastError = null, isRefreshing = true)
        try {
            val sources = listOf(
                "https://raw.githubusercontent.com/zwwd1/gnomon-timetable/main/releases/remote-config.json",
                "https://api.github.com/repos/zwwd1/gnomon-timetable/contents/releases/remote-config.json?ref=main"
            )
            for ((index, source) in sources.withIndex()) {
                val loaded = runCatching {
                    val connection = (URL(source).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 4_000
                        readTimeout = 5_000
                        setRequestProperty("Accept", "application/vnd.github.raw+json")
                        if (prefs.getInt("source", -1) == index && prefs.contains("body")) {
                            prefs.getString("etag", null)?.let { setRequestProperty("If-None-Match", it) }
                        }
                    }
                    try {
                        val body = when (connection.responseCode) {
                            304 -> checkNotNull(prefs.getString("body", null))
                            200 -> connection.inputStream.use { input ->
                                val bytes = input.readNBytes(128 * 1024 + 1)
                                require(bytes.size <= 128 * 1024)
                                bytes.toString(Charsets.UTF_8)
                            }
                            else -> error("public config unavailable")
                        }
                        val config = decodePublicConfiguration(body)
                        val success = System.currentTimeMillis()
                        prefs.edit {
                            putString("body", body)
                            putInt("source", index)
                            putString("etag", connection.getHeaderField("ETag") ?: prefs.getString("etag", null).takeIf { connection.responseCode == 304 })
                            putLong("success", success)
                        }
                        publish(context, config, success)
                    } finally {
                        connection.disconnect()
                    }
                }
                if (loaded.isSuccess) return
            }
            mutableState.value = mutableState.value.copy(lastError = "公开配置暂不可用")
        } finally {
            mutableState.value = mutableState.value.copy(isRefreshing = false)
            refreshInProgress.set(false)
        }
    }

    private fun publish(context: Context, config: PublicConfiguration, fetchedAt: Long) {
        val previous = mutablePublicConfig.value
        mutablePublicConfig.value = config
        mutableState.value = RemoteConfigState(
            RemoteBootstrap(1, fetchedAt / 1000, notices = config.notices, donations = config.donations),
            fetchedAt
        )
        recomputeExperience(context)
        if (previous.switches.ai != config.switches.ai) AiImportSettingsStore.notifyRemoteConfigChanged()
    }

    fun managedFreeSettings(context: Context, effort: AiReasoningEffort): AiImportSettings {
        val ai = mutableState.value.bootstrap?.ai
        val profile = managedProfile(ai, effort)
        val key = if (ai?.availability(estimatedServerTimeSeconds()) == RemoteAiAvailability.AVAILABLE) {
            runCatching {
                require(BuildConfig.SLEEPDOWN_REMOTE_AI_ENABLED && BuildConfig.SLEEPDOWN_REMOTE_CONFIG_SECRET.isNotBlank())
                RemoteSecretCrypto.decrypt(
                    BuildConfig.SLEEPDOWN_REMOTE_CONFIG_SECRET,
                    SigningCertificateDigest.current(context),
                    ai,
                    context.packageName
                )
            }.getOrDefault("")
        } else ""
        return AiImportSettings(profile, key)
    }

    fun isManagedFreeAvailable(context: Context): Boolean = managedFreeSettings(
        context,
        AiProviderPresets.dailyFree.reasoningEffort
    ).let { it.apiKey.isNotBlank() && it.profile.baseUrl.isNotBlank() && it.profile.defaultModel.isNotBlank() }

    fun managedFreeStatusMessage(context: Context): String {
        if (!mutablePublicConfig.value.switches.ai) return "AI 服务暂时停用。"
        if (mutableState.value.bootstrap?.ai == null) return "自定义 AI 仅在主动使用时连接所选服务。"
        val ai = mutableState.value.bootstrap?.ai ?: return "正在获取每日免费 AI 配置，请稍后重试。"
        when (ai.availability(estimatedServerTimeSeconds())) {
            RemoteAiAvailability.DISABLED -> return ai.message.ifBlank { "每日免费 AI 当前正在维护，请稍后重试，或使用自己的 API Key。" }
            RemoteAiAvailability.EXPIRED -> return ai.message.ifBlank { "每日免费 AI 配置已过期，请稍后重试。" }
            RemoteAiAvailability.UNSUPPORTED -> return "每日免费 AI 配置版本暂不受支持，请更新应用。"
            RemoteAiAvailability.AVAILABLE -> Unit
        }
        if (!BuildConfig.SLEEPDOWN_REMOTE_AI_ENABLED) return "当前构建未启用每日免费 AI，请使用自己的 API Key。"
        if (!isManagedFreeAvailable(context)) return "每日免费 AI 安全配置校验失败，请刷新配置或使用自己的 API Key。"
        return ai.message.ifBlank { "服务正常 · ${ai.model}" }
    }

    fun markNoticeShown(context: Context, notice: RemoteNotice) {
        if (notice.displayMode == "dialog") {
            dialogNoticesShownThisProcess += notice.id
        } else {
            val prefs = context.getSharedPreferences(ExperiencePrefs, Context.MODE_PRIVATE)
            val shown = prefs.getStringSet(ShownNoticesKey, emptySet()).orEmpty().toMutableSet()
            shown += notice.id.toString()
            prefs.edit { putStringSet(ShownNoticesKey, shown) }
        }
        recomputeExperience(context.applicationContext)
    }

    fun acceptAgreement(context: Context, agreement: RemoteAgreementSummary) {
        val type = mutableState.value.bootstrap?.agreements?.let { set ->
            when (agreement) { set.privacy -> "privacy"; set.terms -> "terms"; else -> null }
        } ?: return
        context.getSharedPreferences(ExperiencePrefs, Context.MODE_PRIVATE).edit(commit = true) {
            putLong(if (type == "privacy") AcceptedPrivacyKey else AcceptedTermsKey, agreement.version)
        }
        recomputeExperience(context.applicationContext)
    }

    private fun recomputeExperience(context: Context) {
        val bootstrap = mutableState.value.bootstrap
        if (bootstrap == null) { mutableExperience.value = RemoteExperienceState(); return }
        val prefs = context.getSharedPreferences(ExperiencePrefs, Context.MODE_PRIVATE)
        val agreement = listOfNotNull(bootstrap.agreements.privacy, bootstrap.agreements.terms).firstOrNull { item ->
            val accepted = prefs.getLong(
                if (item === bootstrap.agreements.privacy) AcceptedPrivacyKey else AcceptedTermsKey,
                0L
            )
            item.required && item.version > accepted && (accepted == 0L || item.forceReaccept)
        }
        val shown = prefs.getStringSet(ShownNoticesKey, emptySet()).orEmpty()
        val now = estimatedServerTimeSeconds()
        val notice = bootstrap.notices.firstOrNull { item ->
            item.enabled && item.startAt <= now && (item.endAt == null || item.endAt > now) &&
                BuildConfig.VERSION_CODE.toLong() in (item.minVersionCode ?: 0)..(item.maxVersionCode ?: Long.MAX_VALUE) &&
                if (item.displayMode == "dialog") item.id !in dialogNoticesShownThisProcess
                else item.id.toString() !in shown
        }
        mutableExperience.value = RemoteExperienceState(agreement, notice)
    }

    private fun activateResolvedProvider(context: Context) {
        runCatching { AiImportSettingsStore.activateAvailableSettings(context) }
            .onFailure { error ->
                // A malformed/expired remote credential must remain a normal unavailable state;
                // it must never prevent the rest of the app from starting.
                android.util.Log.w("SleepDownRemoteConfig", "Unable to activate cached AI config", error)
            }
    }

    private fun managedProfile(ai: RemoteAiConfig?, effort: AiReasoningEffort): AiProviderProfile {
        val endpoint = if (ai?.endpointStyle == "chat_completions") AiEndpointStyle.CHAT_COMPLETIONS else AiEndpointStyle.RESPONSES
        val supportsResponses = endpoint == AiEndpointStyle.RESPONSES
        return AiProviderPresets.dailyFree.copy(
            baseUrl = ai?.baseUrl.orEmpty(),
            defaultModel = ai?.model.orEmpty(),
            // Keep the backend-published MiMo credential on its required custom header even if
            // the preset defaults are changed later.
            authType = AiAuthType.CustomHeader,
            capabilities = AiProviderPresets.dailyFree.capabilities.copy(
                supportsImageInput = ai?.supportsVision == true,
                supportsResponses = supportsResponses
            ),
            endpointStyle = endpoint,
            supportsVision = ai?.supportsVision == true,
            availableModels = listOfNotNull(ai?.model?.takeIf(String::isNotBlank)),
            reasoningEffort = effort
        )
    }

    internal fun estimatedServerTimeSeconds(): Long = System.currentTimeMillis() / 1_000L
}
