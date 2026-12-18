package com.tiebapura.app.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.ReplyRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.TpTopBar
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable
import kotlinx.coroutines.launch

/** 发帖路由目标（批 8 / F-146：吧名 + 吧 id，来自吧主页 FAB） */
data class ComposeTarget(val forumName: String, val forumId: String)

/**
 * 发帖页（F-146/147，对齐鸿蒙 `pages/ComposeThread.ets`）：
 * - 顶栏「发布到 {吧名}吧」+ 返回；标题输入（48 高）/ 正文输入（220 高）圆角 bgElevated；
 * - 风控说明静态文案（F-147）；
 * - 发布按钮状态机：发布主题 → 确认发布（toast「再次点击发布，确认提交主题」）→ 发布中（禁用）；
 * - 校验顺序：登录 → 吧名 → 标题非空 → 正文非空；成功 toast + 返回并回调刷新。
 */
@Composable
fun ComposeThreadScreen(
    target: ComposeTarget,
    onBack: () -> Unit,
    onPublished: () -> Unit = {},
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ReplyRepository() }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var pendingPublish by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun publish() {
        if (publishing) return
        if (!AuthManager.isLoggedIn) {
            toast("请先登录贴吧账号")
            return
        }
        val kw = target.forumName.trim()
        if (kw.isEmpty()) {
            toast("缺少贴吧名称")
            return
        }
        val t = title.trim()
        val c = content.trim()
        if (t.isEmpty()) {
            toast("请输入主题标题")
            return
        }
        if (c.isEmpty()) {
            toast("请输入主题内容")
            return
        }
        if (!pendingPublish) {
            pendingPublish = true
            toast("再次点击发布，确认提交主题")
            return
        }
        publishing = true
        scope.launch {
            val res = runCatching { repo.publishThread(kw, t, c, target.forumId) }
            publishing = false
            res.onSuccess { r ->
                toast(r.message.ifEmpty { "发布成功" })
                onPublished()
                onBack()
            }.onFailure { e ->
                pendingPublish = false
                toast(e.message ?: "发帖失败")
            }
        }
    }

    BackHandler(enabled = !publishing) { onBack() }

    PageShell(
        progress = 0f,
        background = colors.bg,
        topBarContentHeight = 44.dp,
        topBarGap = 8.dp,
        bottomBarHeight = 0.dp,
        bottomBarGap = 0.dp,
        topBar = { p, backdrop, materialHeight ->
            TpTopBar(
                progress = p,
                backdrop = backdrop,
                materialHeight = materialHeight,
                title = "发布到 ${target.forumName}吧",
                leadingIcon = TpIcons.Back,
                onLeading = { if (!publishing) onBack() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // 标题
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(colors.bgElevated, RoundedCornerShape(Radius.md))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = title,
                    onValueChange = { title = it; pendingPublish = false },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = fs(16), color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.brand),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth()) {
                            if (title.isEmpty()) {
                                Text("主题标题", fontSize = fs(16), color = colors.textTertiary)
                            }
                            inner()
                        }
                    },
                )
            }
            // 正文
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(colors.bgElevated, RoundedCornerShape(Radius.md))
                    .padding(12.dp),
            ) {
                BasicTextField(
                    value = content,
                    onValueChange = { content = it; pendingPublish = false },
                    textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.brand),
                    modifier = Modifier.fillMaxSize(),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize()) {
                            if (content.isEmpty()) {
                                Text("写下主题内容", fontSize = fs(15), color = colors.textTertiary)
                            }
                            inner()
                        }
                    },
                )
            }
            // F-147 风控说明
            Text(
                "发布请求会携带当前登录 Cookie，并由贴吧服务端校验 tbs、权限和风控状态。",
                fontSize = fs(12),
                color = colors.textSecondary,
            )
            // 发布按钮：发布主题 → 确认发布 → 发布中
            val shape = RoundedCornerShape(23.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(if (pendingPublish) colors.success else colors.brand, shape)
                    .then(if (publishing) Modifier else Modifier.tpClickable(shape) { publish() }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (publishing) "发布中" else if (pendingPublish) "确认发布" else "发布主题",
                    fontSize = fs(15),
                    color = Color.White,
                )
            }
        }
    }
}
