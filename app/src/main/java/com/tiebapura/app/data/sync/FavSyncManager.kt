package com.tiebapura.app.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tiebapura.app.data.auth.AuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 收藏与表情同步 · 配置/调度管理（对齐鸿蒙 `FavSyncManager.ets`，方案 §4.4）。
 *
 * 职责：SYNC_* 配置读写与冷启动恢复、deviceId 生成、变更防抖 2min / 启动延迟 15s /
 * 退后台收口 / 手动触发调度、仅 WiFi 三态门禁（D9：手动不跳门禁、wifi==null 自动拦手动放行）。
 * 引擎本体在 [FavSyncStore]（本类只编排，不碰协议与合并）。
 */
object FavSyncManager {

    /** 数据变更防抖：2min 后合并为一轮同步（方案 D8） */
    private const val DEBOUNCE_MS = 2 * 60 * 1000L

    /** 启动延迟触发：15s（等首屏渲染与网络就绪） */
    private const val BOOT_DELAY_MS = 15 * 1000L

    /** 同步目录缺省值 */
    const val DEFAULT_DIR: String = "/TiebaPura/"

    private var initDone = false
    private var appCtx: Context? = null
    private var deviceId = ""
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingRun: Runnable? = null

    // 页面订阅的运行态（冷启动恢复 / setEnabled = 第二写入方；UI 只读，走本类方法写）
    private var enabledState by mutableStateOf(false)
    val enabled: Boolean
        get() = enabledState
    private var wifiOnlyState by mutableStateOf(true)
    val wifiOnly: Boolean
        get() = wifiOnlyState
    private var syncTickState by mutableIntStateOf(0)
    val syncTick: Int
        get() = syncTickState

    /** 冷启动恢复（TiebaApp.onCreate；UI 打开同步页前必已完成） */
    fun init(context: Context) {
        if (initDone) return
        initDone = true
        appCtx = context.applicationContext
        SyncConfigStore.init(context)
        enabledState = SyncConfigStore.getBoolean(SyncConfigStore.KEY_ENABLED, false)
        wifiOnlyState = SyncConfigStore.getBoolean(SyncConfigStore.KEY_WIFI_ONLY, true)
        deviceId = SyncConfigStore.getString(SyncConfigStore.KEY_DEVICE_ID)
        if (deviceId.isEmpty()) {
            deviceId = "dev_${System.currentTimeMillis()}_${(0..99999).random()}"
            SyncConfigStore.putString(SyncConfigStore.KEY_DEVICE_ID, deviceId)
        }
        // 启动延迟触发一轮（受门禁/冷却约束；未启用不排）
        if (enabledState) scheduleSync(BOOT_DELAY_MS)
    }

    /** 数据变更钩子（收藏/表情/黄豆收藏写操作）：2min 防抖后同步一轮；未启用直接短路 */
    fun notifyDataChanged() {
        if (!enabledState) return
        scheduleSync(DEBOUNCE_MS)
    }

    /** 排一轮同步（重置既有定时器；delayMs 后触发，受门禁/冷却约束） */
    fun scheduleSync(delayMs: Long) {
        pendingRun?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            pendingRun = null
            scope.launch { runCatching { triggerSync(false) } }
        }
        pendingRun = r
        mainHandler.postDelayed(r, delayMs)
    }

    /** 取消待执行的防抖/启动触发（开关关闭、退后台收口用） */
    fun cancelPending() {
        pendingRun?.let {
            mainHandler.removeCallbacks(it)
            pendingRun = null
        }
    }

    fun setEnabled(v: Boolean) {
        enabledState = v
        SyncConfigStore.putBoolean(SyncConfigStore.KEY_ENABLED, v)
        if (v) {
            // 开启即排一轮（3s；未配置时 triggerSync 以 no-config 短路，无害）
            scheduleSync(3000)
        } else {
            cancelPending()
        }
    }

    fun setWifiOnly(v: Boolean) {
        wifiOnlyState = v
        SyncConfigStore.putBoolean(SyncConfigStore.KEY_WIFI_ONLY, v)
    }

    /** 保存 WebDAV 配置（dir 空串回缺省；密码经 SyncConfigStore 加密落盘） */
    fun saveConfig(account: String, password: String, dir: String) {
        SyncConfigStore.putString(SyncConfigStore.KEY_ACCOUNT, account.trim())
        SyncConfigStore.putString(SyncConfigStore.KEY_APP_PASSWORD, password)
        val d = dir.trim()
        SyncConfigStore.putString(SyncConfigStore.KEY_DIR, d.ifEmpty { DEFAULT_DIR })
    }

    fun configDir(): String = SyncConfigStore.getString(SyncConfigStore.KEY_DIR).ifEmpty { DEFAULT_DIR }

    /** 服务器原始值（'' = 未自定义，UI 显示缺省坚果云） */
    fun serverRaw(): String = SyncConfigStore.getString(SyncConfigStore.KEY_SERVER)

    fun account(): String = SyncConfigStore.getString(SyncConfigStore.KEY_ACCOUNT)

    /** 当前应用密码（仅同步引擎 / 测试连接内部使用，不回显 UI） */
    fun appPassword(): String = SyncConfigStore.getString(SyncConfigStore.KEY_APP_PASSWORD)

    fun passwordSet(): Boolean = SyncConfigStore.getString(SyncConfigStore.KEY_APP_PASSWORD).isNotEmpty()

    /** 账号与应用密码均已配置 */
    fun hasConfig(): Boolean = account().isNotEmpty() && passwordSet()

    private fun buildConfig(): FavSyncStore.FavSyncConfig {
        var dir = SyncConfigStore.getString(SyncConfigStore.KEY_DIR)
        if (dir.isEmpty()) dir = DEFAULT_DIR
        return FavSyncStore.FavSyncConfig(
            server = serverRaw(),
            account = account(),
            password = SyncConfigStore.getString(SyncConfigStore.KEY_APP_PASSWORD),
            dir = dir,
            // accountId 实时取（切号后跟随当前账号；未登录 = 空串，引擎跳过分类对象）
            accountId = AuthManager.userId.trim(),
            deviceId = deviceId,
        )
    }

    /**
     * 同步入口（手动/自动统一）。
     * manual=true：跳过失败冷却（用户显式意图）；仅 WiFi 门禁不跳（方案 D9 门禁对两者一致，
     * 手动被拦时 UI 按 msg='wifi-gate' 提示）。
     */
    suspend fun triggerSync(manual: Boolean): FavSyncStore.SyncState {
        if (!initDone) return FavSyncStore.SyncState(false, 0, "sync-not-ready")
        if (!hasConfig()) return FavSyncStore.SyncState(false, 0, "no-config")
        if (wifiOnlyState) {
            // 三态：true=WiFi 放行；false=明确非 WiFi 拦；null=查询失败——手动放行、自动保守拦
            val wifi = wifiState()
            if (wifi == false || (wifi == null && !manual)) {
                return FavSyncStore.SyncState(false, 0, "wifi-gate")
            }
        }
        return FavSyncStore.syncOnce(manual, buildConfig())
    }

    /** 退后台收口（TiebaApp ActivityLifecycleCallbacks）：有待执行的防抖变更 → 立即同步一次 */
    fun onBackground() {
        val pending = pendingRun != null
        cancelPending()
        if (pending && enabledState) {
            scope.launch { runCatching { triggerSync(false) } }
        }
    }

    /** WiFi 状态三态判定（true=WiFi / false=明确非 WiFi / null=查询失败） */
    fun wifiState(): Boolean? = runCatching {
        val cm = appCtx?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrNull()

    /** 同步完成广播（设置页「立即同步」行刷新读 SYNC_LAST_STATE） */
    fun bumpTick() {
        if (Looper.myLooper() == Looper.getMainLooper()) syncTickState++ else mainHandler.post { syncTickState++ }
    }

    /** 读取上次同步结果（无记录 null） */
    fun lastState(): FavSyncStore.SyncState? = FavSyncStore.loadLastState()
}
