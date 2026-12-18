package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.sync.FavSyncManager
import com.tiebapura.app.data.sync.SyncConfigStore
import com.tiebapura.app.data.sync.WebDavClient
import com.tiebapura.app.ui.component.ConfirmDialog
import com.tiebapura.app.ui.component.SettingsActionRow
import com.tiebapura.app.ui.component.SettingsCard
import com.tiebapura.app.ui.component.SettingsDivider
import com.tiebapura.app.ui.component.SettingsSwitchRow
import com.tiebapura.app.ui.component.SettingsValueRow
import com.tiebapura.app.ui.component.TpDoubleInputDialog
import com.tiebapura.app.ui.component.TpInputDialog
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 数据同步二级设置页（B9，对齐鸿蒙 `SyncSettings.ets`）：
 * 收藏分类 + 本地表情 → WebDAV 云盘双向同步（缺省坚果云）。
 *
 * - 一张设置卡：开关行×2（仅 WiFi 仅主开关开启时显示）+ 值行×5（服务器/云盘账户/目录/测试连接/立即同步）；
 * - 危险动作整行「清除云端同步数据」（仅已启用且已配置时显示，保留确认 → DELETE 两文件 + 立即重新全量上传）；
 * - 页内输入覆盖层（服务器 / 目录单行、云盘账户双行 + 密码掩码不回显）；
 * - 测试连接三步（根目录 PROPFIND → 同步目录 PROPFIND → 404 逐层 MKCOL 自动创建再确认）；
 * - 门禁/防抖/冷却由 FavSyncManager 编排，本页只做 UI 与文案映射。
 */
@Composable
fun SyncSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 运行态（FavSyncManager 冷启动恢复 / setEnabled = 第二写入方；Compose state 订阅）
    val enabled = FavSyncManager.enabled
    val wifiOnly = FavSyncManager.wifiOnly
    val syncTick = FavSyncManager.syncTick

    var serverDisplay by remember { mutableStateOf(WebDavClient.DEFAULT_SERVER) }
    var account by remember { mutableStateOf("") }
    var passwordSet by remember { mutableStateOf(false) }
    var dir by remember { mutableStateOf(FavSyncManager.DEFAULT_DIR) }
    var testState by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var lastSyncOk by remember { mutableStateOf(false) }
    var lastSyncAt by remember { mutableStateOf(0L) }

    var showServerDialog by remember { mutableStateOf(false) }
    var showDirDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    /** 重读同步配置与上次同步状态（进入页面 / 配置保存后 / 同步完成广播） */
    fun refresh() {
        serverDisplay = FavSyncManager.serverRaw().ifEmpty { WebDavClient.DEFAULT_SERVER }
        account = FavSyncManager.account()
        passwordSet = FavSyncManager.passwordSet()
        dir = FavSyncManager.configDir()
        val s = FavSyncManager.lastState()
        lastSyncOk = s?.ok ?: false
        lastSyncAt = s?.at ?: 0L
    }

    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(syncTick) { refresh() }

    /** 云盘账户状态文案：两项齐 → 已设置；只有一项 → 未完成；都无 → 未设置 */
    fun accountState(): String = when {
        account.isNotEmpty() && passwordSet -> "已设置"
        account.isNotEmpty() || passwordSet -> "未完成"
        else -> "未设置"
    }

    fun davErrText(e: Throwable): String {
        if (e is WebDavClient.DavError) {
            return when (e.kind) {
                "auth" -> "应用密码错误"
                "network" -> "网络异常"
                "notfound" -> "目录不存在"
                else -> "服务异常（HTTP ${e.status}）"
            }
        }
        return e.message ?: "未知错误"
    }

    fun onToggleEnabled() {
        val next = !enabled
        FavSyncManager.setEnabled(next)
        if (next) {
            if (!FavSyncManager.hasConfig()) toast("已开启同步，请先配置坚果云账号与应用密码")
        } else {
            toast("已关闭同步")
        }
    }

    /** 测试连接三步（诊断动作，跳过仅 WiFi 门禁；先保存态输入以当前输入框值为准） */
    fun testConnection() {
        if (testing) return
        if (!FavSyncManager.hasConfig()) {
            toast("请先配置坚果云账号与应用密码")
            return
        }
        testing = true
        testState = "测试中…"
        scope.launch {
            try {
                val created = withContext(Dispatchers.IO) {
                    val auth = WebDavClient.basicAuth(account, FavSyncManager.appPassword())
                    val server = serverDisplay
                    val d = FavSyncManager.configDir()
                    // ① 根目录探针：验密码 + 服务器可达
                    WebDavClient.propfind(WebDavClient.dirUrl(server, "/"), auth)
                    // ② 同步目录：存在 → 通过；404 → 逐层 MKCOL 自动创建 → 再确认
                    var mk = false
                    try {
                        WebDavClient.propfind(WebDavClient.dirUrl(server, d), auth)
                    } catch (e: WebDavClient.DavError) {
                        if (e.kind != "notfound") throw e
                        val segs = d.split('/').filter { it.isNotEmpty() }
                        var acc = ""
                        for (s in segs) {
                            acc += "/$s"
                            WebDavClient.mkcol(WebDavClient.dirUrl(server, acc), auth)
                        }
                        WebDavClient.propfind(WebDavClient.dirUrl(server, d), auth)
                        mk = true
                    }
                    mk
                }
                testState = "已连接"
                toast(if (created) "连接成功（同步目录已创建）" else "连接成功")
            } catch (e: Exception) {
                testState = davErrText(e)
                toast(if (e is WebDavClient.DavError && e.kind == "auth") "应用密码错误，请检查" else "连接失败：$testState")
            } finally {
                testing = false
            }
        }
    }

    /** 立即同步（manual：跳过失败冷却；仅 WiFi 门禁不跳） */
    fun syncNow() {
        if (syncing) return
        syncing = true
        scope.launch {
            val state = withContext(Dispatchers.IO) { FavSyncManager.triggerSync(true) }
            when {
                state.msg == "no-config" -> toast("请先配置坚果云账号与应用密码")
                state.msg == "wifi-gate" -> toast("当前非 WiFi，同步已跳过（可关闭「仅 WiFi」后重试）")
                state.msg == "sync-running" -> toast("同步进行中，请稍候")
                state.ok -> toast("已同步")
                else -> toast("同步失败：${state.msg}")
            }
            refresh()
            syncing = false
        }
    }

    /** 清除云端两个同步文件 → 立即重新全量上传（manual 跳冷却；D1 删除语义兜底） */
    fun clearCloud() {
        if (clearing) return
        if (!FavSyncManager.hasConfig()) {
            toast("请先配置坚果云账号与应用密码")
            return
        }
        clearing = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val auth = WebDavClient.basicAuth(account, FavSyncManager.appPassword())
                    val server = serverDisplay
                    val d = FavSyncManager.configDir()
                    val accountId = AuthManager.userId.trim()
                    // DELETE（404 幂等成功）；DavError 单文件失败不阻塞另一文件与重新上传
                    try {
                        WebDavClient.del(WebDavClient.fileUrl(server, d, listOf("memes.json")), auth)
                    } catch (_: WebDavClient.DavError) {
                    }
                    if (accountId.isNotEmpty()) {
                        try {
                            WebDavClient.del(WebDavClient.fileUrl(server, d, listOf("favorites", "$accountId.json")), auth)
                        } catch (_: WebDavClient.DavError) {
                        }
                    }
                }
                val state = withContext(Dispatchers.IO) { FavSyncManager.triggerSync(true) }
                when {
                    state.ok -> toast("已清除云端数据并重新上传")
                    state.msg == "wifi-gate" -> toast("云端已清除；当前非 WiFi，重新上传已跳过")
                    else -> toast("云端已清除；重新上传失败：${state.msg}")
                }
            }.onFailure { e ->
                toast("清除失败：${davErrText(e)}")
            }
            clearing = false
            refresh()
        }
    }

    fun fmtTime(at: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(at))

    val syncValueText = when {
        lastSyncAt <= 0L -> "未同步"
        lastSyncOk -> fmtTime(lastSyncAt)
        else -> "上次失败"
    }

    SettingsScaffold("数据同步", onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                SettingsCard {
                    SettingsSwitchRow(
                        icon = TpIcons.Folder,
                        title = "收藏与表情同步",
                        subtitle = "同步收藏分类与本地表情到坚果云",
                        checked = enabled,
                    ) { onToggleEnabled() }
                    SettingsDivider()
                    // 仅 WiFi（仅主开关开启时显示）
                    if (enabled) {
                        SettingsSwitchRow(
                            icon = TpIcons.Wifi,
                            title = "仅 WiFi 启用",
                            subtitle = "移动数据下自动同步跳过",
                            checked = wifiOnly,
                        ) { FavSyncManager.setWifiOnly(!wifiOnly) }
                        SettingsDivider()
                    }
                    SettingsValueRow(
                        icon = TpIcons.Cloud,
                        title = "服务器地址",
                        subtitle = "WebDAV 端点，默认坚果云",
                        value = serverDisplay,
                    ) { showServerDialog = true }
                    SettingsDivider()
                    SettingsValueRow(
                        icon = TpIcons.Person,
                        title = "云盘账户",
                        subtitle = "WebDAV 账号与密码",
                        value = accountState(),
                    ) { showAccountDialog = true }
                    SettingsDivider()
                    SettingsValueRow(
                        icon = TpIcons.FolderOpen,
                        title = "同步目录",
                        subtitle = "云端存储目录",
                        value = dir,
                    ) { showDirDialog = true }
                    SettingsDivider()
                    SettingsValueRow(
                        icon = TpIcons.Search,
                        title = "测试连接",
                        subtitle = "验证账号与应用密码是否可用",
                        value = testState.ifEmpty { "未测试" },
                    ) { testConnection() }
                    SettingsDivider()
                    SettingsValueRow(
                        icon = TpIcons.Refresh,
                        title = "立即同步",
                        subtitle = "手动触发一次完整同步",
                        value = syncValueText,
                    ) { syncNow() }
                }
            }
            // 危险动作整行（仅已启用且已配置时显示；对齐退出登录样式）
            if (enabled && account.isNotEmpty() && passwordSet) {
                item {
                    SettingsCard {
                        SettingsActionRow(title = "清除云端同步数据", danger = true) { showClearConfirm = true }
                    }
                }
            }
            item { Spacer(Modifier.fillMaxWidth().height(Spacing.xl)) }
        }
    }

    // 服务器地址（留空回缺省坚果云）
    if (showServerDialog) {
        TpInputDialog(
            title = "服务器地址",
            subtitle = "WebDAV 端点，留空使用默认坚果云；其它网盘（群晖 / Alist / NextCloud 等）填其 WebDAV 地址",
            initialValue = serverDisplay,
            placeholder = WebDavClient.DEFAULT_SERVER,
            onConfirm = { v ->
                SyncConfigStore.putString(SyncConfigStore.KEY_SERVER, v)
                refresh()
                toast("已保存")
                showServerDialog = false
            },
            onDismiss = { showServerDialog = false },
        )
    }

    // 同步目录（留空回缺省 /TiebaPura/）
    if (showDirDialog) {
        TpInputDialog(
            title = "同步目录",
            subtitle = "云端存储目录，留空使用默认 /TiebaPura/",
            initialValue = dir,
            placeholder = "/TiebaPura/",
            onConfirm = { v ->
                SyncConfigStore.putString(SyncConfigStore.KEY_DIR, v)
                refresh()
                toast("已保存")
                showDirDialog = false
            },
            onDismiss = { showDirDialog = false },
        )
    }

    // 云盘账户（账号 + WebDAV 密码一次填写；密码掩码不回显，重填即修改）
    if (showAccountDialog) {
        TpDoubleInputDialog(
            title = "云盘账户",
            subtitle = "WebDAV 登录账号与密码。坚果云请使用「应用密码」（官网「账户信息 → 安全选项」生成，非登录密码）；其它 WebDAV 网盘按其说明填写。",
            label1 = "账号",
            placeholder1 = "请输入账号（邮箱 / 手机号）",
            initialValue1 = account,
            label2 = "密码",
            placeholder2 = "请输入 WebDAV 密码",
            initialValue2 = "",
            password2 = true,
            onConfirm = { a, p ->
                if (a.isEmpty() || p.isEmpty()) {
                    toast("账号与密码都需要填写")
                } else {
                    FavSyncManager.saveConfig(a, p, dir)
                    refresh()
                    toast("已保存")
                    showAccountDialog = false
                }
            },
            onDismiss = { showAccountDialog = false },
        )
    }

    // 清除云端保留确认（B0 保留确认清单）
    if (showClearConfirm) {
        ConfirmDialog(
            title = "清除云端同步数据",
            message = "将删除云端的同步数据，并以本机当前数据重新全量上传。用于双端数据不一致时强制对齐，云端旧数据不可恢复。",
            confirmText = "清除并重新上传",
            danger = true,
            onConfirm = {
                showClearConfirm = false
                clearCloud()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}
