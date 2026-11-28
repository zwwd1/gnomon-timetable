package cn.scvtc.campus

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.DateFormat
import java.util.Date

internal enum class SyncStage { NONE, PREPARING, AUTHENTICATING, READING, WRITING, SUCCESS, PARTIAL, FAILED, OFFLINE, AUTH_REQUIRED, CACHE }
internal data class CampusSyncState(
    val stage: SyncStage = SyncStage.NONE,
    val accountKey: String? = null,
    val lastAttempt: Long = 0,
    val lastSuccess: Long = 0,
    val message: String = "尚未同步",
) {
    val busy get() = when (stage) {
        SyncStage.PREPARING, SyncStage.AUTHENTICATING, SyncStage.READING, SyncStage.WRITING -> true
        else -> false
    }
    val label get() = if (stage == SyncStage.SUCCESS) {
        "同步成功 · ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(lastSuccess))}"
    } else message
}

internal class CampusSyncStatus(private val operation: String) {
    companion object {
        val schedule = CampusSyncStatus("课表")
        val academic = CampusSyncStatus("成绩与学分")

        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences("campus_sync_status", Context.MODE_PRIVATE)
    }

    private val mutableState = MutableStateFlow(CampusSyncState())
    val state = mutableState.asStateFlow()

    // 保留已发布的账号与业务域存储键。
    fun accountKey(account: String) = scvtcKey("$account|$operation")

    @Synchronized
    fun restore(prefs: SharedPreferences, account: String, previousSuccess: Long = 0) {
        val key = accountKey(account)
        if (state.value.busy || state.value.accountKey == key) return
        mutableState.value = savedState(prefs, key, previousSuccess)
    }

    @Synchronized
    fun begin(prefs: SharedPreferences, account: String, previousSuccess: Long = 0) {
        val key = accountKey(account)
        val now = System.currentTimeMillis()
        prefs.edit().putLong("attempt:$key", now).apply()
        mutableState.value = savedState(prefs, key, previousSuccess).copy(
            stage = SyncStage.PREPARING,
            lastAttempt = now,
            message = "准备同步$operation…"
        )
    }

    private fun savedState(prefs: SharedPreferences, key: String, previousSuccess: Long): CampusSyncState {
        val success = maxOf(prefs.getLong("success:$key", 0), previousSuccess)
        return CampusSyncState(
            stage = if (success > 0) SyncStage.CACHE else SyncStage.NONE,
            accountKey = key,
            lastAttempt = prefs.getLong("attempt:$key", 0),
            lastSuccess = success,
            message = if (success > 0) "本机缓存 · 点击刷新" else "尚未同步 · 点击刷新"
        )
    }

    @Synchronized
    fun phase(stage: SyncStage, message: String) {
        mutableState.value = state.value.copy(stage = stage, message = message)
    }

    fun success(prefs: SharedPreferences, time: Long) = finish(prefs, time, SyncStage.SUCCESS, "同步成功")

    fun partial(prefs: SharedPreferences, time: Long, message: String) = finish(prefs, time, SyncStage.PARTIAL, message)

    // 教务协调器在数据保存成功后记录同步时间。
    @Synchronized
    private fun finish(prefs: SharedPreferences, time: Long, stage: SyncStage, message: String) {
        val current = state.value
        val key = checkNotNull(current.accountKey)
        prefs.edit().putLong("success:$key", time).apply()
        mutableState.value = current.copy(stage = stage, lastSuccess = time, message = message)
    }

    fun failure(context: Context, authentication: Boolean = false) {
        when {
            authentication -> phase(SyncStage.AUTH_REQUIRED, "需补充认证 · 缓存保留")
            context.getSystemService(ConnectivityManager::class.java).activeNetwork == null ->
                phase(SyncStage.OFFLINE, "离线 · 使用上次缓存")
            else -> phase(SyncStage.FAILED, "同步失败 · 点击重试")
        }
    }
}
