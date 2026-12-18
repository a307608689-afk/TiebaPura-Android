package com.tiebapura.app.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.tiebapura.app.data.auth.AccountSwitcher
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.UserInfoRepository
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 应用内网页登录（对齐鸿蒙 `Login.ets`）。
 *
 * 三条必须照抄的机制：
 * 1. 登录 URL 带 `u=https%3A%2F%2Ftieba.baidu.com%2F`：passport 在 302 中带 stoken 并种下 **tieba 域 STOKEN**
 *    （收藏/关注等写接口必需）。不带 `u` 会停在 passport 域，STOKEN 缺失。
 * 2. 进页先**清空 WebView Cookie**：否则「添加账号」会静默变成重登旧号。
 * 3. 检测到 BDUSS 后**先导航到贴吧首页**，轮询等 tieba 域 STOKEN 种下（最多 8s）再落盘；
 *    Cookie 串 **tieba 域排最前**，保证后续取到的是 tieba 域的 STOKEN/BDUSS。
 */
private const val LOGIN_URL =
    "https://wappass.baidu.com/passport/?login&u=https%3A%2F%2Ftieba.baidu.com%2F"
private const val TIEBA_URL = "https://tieba.baidu.com/"
private const val PASSPORT_URL = "https://wappass.baidu.com/"
private const val LOGIN_UA =
    "Mozilla/5.0 (iPhone; CPU iPhone OS 16_0 like Mac OS X) AppleWebKit/605.1.15 " +
        "(KHTML, like Gecko) Version/16.0 Mobile/15E148 Safari/604.1 TiebaPura/1.0"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onLoggedIn: () -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf("在下方页面完成百度账号登录") }
    var busy by remember { mutableStateOf(false) }
    var harvesting by remember { mutableStateOf(false) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.userAgentString = LOGIN_UA
        }
    }

    fun readCookie(): String {
        val cm = CookieManager.getInstance()
        val tieba = cm.getCookie(TIEBA_URL).orEmpty()
        val passport = cm.getCookie(PASSPORT_URL).orEmpty()
        return listOf(tieba, passport).filter { it.isNotEmpty() }.joinToString("; ")
    }

    suspend fun harvestAndFinish() {
        if (harvesting) return
        harvesting = true
        busy = true
        status = "正在获取 tieba 域 STOKEN…"
        try {
            webView.loadUrl(TIEBA_URL)
            var stokenReady = false
            for (i in 0 until 16) {
                delay(500)
                if (readCookie().contains("STOKEN=")) {
                    stokenReady = true
                    break
                }
            }
            val finalCookie = readCookie()
            if (!finalCookie.contains("BDUSS=")) {
                status = "还没有检测到贴吧登录态，请先完成百度账号登录。"
                return
            }
            // 收藏等按账号隔离的功能需要 uid：登录后立即解析当前账号资料（对齐上游 Login.finishLogin → fetchUserInfo）
            val userRepo = UserInfoRepository()
            var info = runCatching { userRepo.fetchSelf() }.getOrNull()
            if (info?.userId.isNullOrEmpty()) {
                delay(400)
                info = runCatching { userRepo.fetchSelf() }.getOrNull()
            }
            // 多账号（M5 B1）：uid 已知 → 建档/更新并设为当前账号；uid 未知 → 暂存匿名登录态（后续资料自愈晋升）
            AuthManager.loginWith(finalCookie, info?.userId, info?.name, info?.avatar)
            // 账号态变化广播：各常驻页按 accountEpoch 重建/重载（登录页自身由调用方 onLoggedIn 关闭）
            AccountSwitcher.notifyAccountChanged()
            val uidTip = if (info?.userId.isNullOrEmpty()) "（账号信息获取失败，可稍后重试）" else ""
            status = if (stokenReady) "登录成功（STOKEN 已获取）$uidTip" else "登录成功（未检测到 STOKEN，收藏类操作受限）"
            onLoggedIn()
        } catch (e: Exception) {
            status = "读取登录态失败：${e.message}"
        } finally {
            busy = false
            harvesting = false
        }
    }

    DisposableEffect(webView) {
        // 进页清空网页登录态（多账号前提）
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        webView.clearHistory()
        webView.loadUrl(LOGIN_URL)
        onDispose { webView.destroy() }
    }

    Column(Modifier.fillMaxSize().background(colors.bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SolidSurface(Modifier.size(44.dp).tpClickable(CircleShape) { onBack() }, shape = CircleShape) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(TpIcons.Back, "返回", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text("登录贴吧", fontSize = fs(18), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text("在应用内完成百度账号登录", fontSize = fs(11), color = colors.textSecondary)
            }
            SolidSurface(
                modifier = Modifier.size(44.dp).tpClickable(CircleShape) {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    webView.clearHistory()
                    webView.loadUrl(LOGIN_URL)
                    status = "已清除网页登录态"
                },
                shape = CircleShape,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("清除", fontSize = fs(12), color = colors.textSecondary)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = 4.dp)) {
            Text("①", fontSize = fs(15), color = colors.brand)
            Spacer(Modifier.width(Spacing.sm))
            Text(status, fontSize = fs(13), color = colors.textSecondary, modifier = Modifier.weight(1f))
            Text("安全登录", fontSize = fs(12), color = colors.success)
        }

        AndroidView(
            factory = {
                webView.apply {
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            // 安全验证可能在 onPageFinished 后仍需一次渲染切换，延迟读取避免误判中间态
                            scope.launch {
                                delay(300)
                                if (!harvesting && readCookie().contains("BDUSS=")) {
                                    harvestAndFinish()
                                }
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )

        Button(
            onClick = { scope.launch { harvestAndFinish() } },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
                .height(46.dp),
        ) {
            Text(if (busy) "正在读取登录态…" else "完成登录")
        }

        Text(
            "登录凭证只保存在本应用沙箱内（加密），用于贴吧网页请求。",
            fontSize = fs(11),
            color = colors.textTertiary,
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.md),
        )
    }
}
