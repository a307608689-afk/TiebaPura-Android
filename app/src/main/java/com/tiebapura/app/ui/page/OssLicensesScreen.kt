package com.tiebapura.app.ui.page

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

/**
 * 开源引用与致谢页（2026-12-18 新建）。
 * 清单与 NOTICE.md、README「参考与致谢」同源：依赖 / 参考项目增删须三处同步
 * （维护规则见 NOTICE.md §一）。本工程为独立重写实现，仅参考下列公开项目的
 * 接口路径、协议字段模型与交互设计，未复制其源代码、字节码、UI 资源或签名材料。
 */
private data class OssItem(
    val name: String,
    val license: String,
    val usage: String,
    val repo: String,
    /** false 时卡片附「未声明协议，仅作对照参考」说明 */
    val licenseDeclared: Boolean = true,
)

private const val REPO_ANDROID = "https://github.com/a307608689-afk/TiebaPura-Android"

/** 随 APK 分发的 Maven 依赖（与 NOTICE.md §一 一致；junit 仅测试编译期使用，不随包分发故不列） */
private val BUNDLED_DEPS = listOf(
    OssItem(
        "AndroidX Core / Activity / Window / Lifecycle / Splashscreen / Security-Crypto",
        "Apache-2.0",
        "The Android Open Source Project",
        "https://android.googlesource.com/platform/frameworks/support",
    ),
    OssItem(
        "Jetpack Compose（ui / graphics / material3 / material-icons-extended / ui-tooling，BOM 2026.09.00）",
        "Apache-2.0",
        "The Android Open Source Project",
        "https://android.googlesource.com/platform/frameworks/support",
    ),
    OssItem(
        "Kotlin 标准库与协程 / 序列化（kotlinx-coroutines-android / kotlinx-serialization-json）",
        "Apache-2.0",
        "JetBrains s.r.o.",
        "https://github.com/JetBrains/kotlin",
    ),
    OssItem(
        "OkHttp 5.5.1",
        "Apache-2.0",
        "Square, Inc.",
        "https://github.com/square/okhttp",
    ),
    OssItem(
        "backdrop 2.0.1（图层录制 + 模糊采样）",
        "Apache-2.0",
        "Kyant",
        "https://github.com/Kyant0/AndroidLiquidGlass",
    ),
    OssItem(
        "Shapes 1.2.1（连续曲率形状）",
        "Apache-2.0",
        "Kyant",
        "https://github.com/Kyant0/Shapes",
    ),
)

/** 参考项目（与 README「参考与致谢」表一致，均独立重写参照、未复制文件） */
private val REF_PROJECTS = listOf(
    OssItem(
        "TiebaLite",
        "GPL-3.0",
        "贴吧接口路径、Protobuf 字段模型、部分端点（吧内搜索 / 批量签到）",
        "https://github.com/min09577/TiebaLite",
    ),
    OssItem(
        "aiotieba",
        "The Unlicense",
        "接口公共参数、签名算法、请求 / 响应结构对照",
        "https://github.com/lumina37/aiotieba",
    ),
    OssItem(
        "tbclient.protobuf",
        "未声明",
        "Protobuf 消息定义的结构性参照（仅供比对，未复制文件）",
        "https://github.com/n0099/tbclient.protobuf",
        licenseDeclared = false,
    ),
    OssItem(
        "bdFun",
        "GPL-3.0",
        "沉浸材质体系参照：录制—消费模型、三级降级链、渐显带 / 底栏玻璃参数；本工程在其上自行实现",
        "https://github.com/QxTeak/bdFun",
    ),
    OssItem(
        "tieba_mobile_emotions",
        "未声明",
        "贴吧黄豆表情的运行时加载源（jsDelivr CDN 引用，不随包分发）",
        "https://github.com/microlong666/tieba_mobile_emotions",
        licenseDeclared = false,
    ),
)

/** 协议兼容性说明（与 README「GPLv3 合规关系」段同口径） */
private val COMPLIANCE_NOTES = listOf(
    "TiebaLite / bdFun 与本应用同为 GPL-3.0：仅参考其公开设计与字段模型，以 Kotlin / Compose 重新实现，未复制其源代码、DEX 字节码、UI 资源或签名材料，授权链条完整、无歧义。",
    "aiotieba 采用 The Unlicense（公有领域），与 GPL-3.0 完全兼容。",
    "未声明协议的项目仅作结构性对照参考，不构成代码复制；如后续需要引入其代码，将先取得对应授权。",
    "本应用与百度公司无关；贴吧接口属第三方服务，接口可用性与风控以百度实际规则为准。",
)

@Composable
fun OssLicensesScreen(onBack: () -> Unit) {
    val colors = TpTheme.colors
    val context = LocalContext.current

    fun openRepo(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Toast.makeText(context, "浏览器打开失败，请手动访问该地址", Toast.LENGTH_SHORT).show()
        }
    }

    SettingsScaffold("开源致谢", onBack) { padding, state ->
        SettingsList(padding, state) {
            item {
                // 总声明
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(
                        "开源引用与致谢",
                        fontSize = fs(18),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                    )
                    Text(
                        "本应用 TiebaPura（Android 端）是非官方的第三方百度贴吧客户端，以 GNU GPL v3.0 协议开源发布。",
                        fontSize = fs(13),
                        color = colors.textSecondary,
                    )
                    Text(
                        "本工程为独立重写实现，仅参考下列公开项目的接口路径、协议字段模型与交互设计，未复制其源代码、字节码、UI 资源或签名材料。感谢原作者与社区的公开工作。",
                        fontSize = fs(13),
                        color = colors.textSecondary,
                    )
                }
            }
            item {
                // 本应用源码仓库入口
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .tpClickable(RoundedCornerShape(Radius.lg)) { openRepo(REPO_ANDROID) }
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(TpIcons.Folder, null, tint = colors.brand, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "TiebaPura · Android 端源码",
                            fontSize = fs(16),
                            fontWeight = FontWeight.Medium,
                            color = colors.textPrimary,
                        )
                        Text(
                            "GNU GPL v3.0 · github.com/a307608689-afk/TiebaPura-Android",
                            fontSize = fs(13),
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
            item { SectionLabel("随包分发的依赖（点击卡片在浏览器打开仓库）") }
            items(BUNDLED_DEPS) { item -> OssCard(item) { openRepo(item.repo) } }
            item { SectionLabel("参考项目") }
            items(REF_PROJECTS) { item -> OssCard(item) { openRepo(item.repo) } }
            item { SectionLabel("协议兼容性说明") }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgCard, RoundedCornerShape(Radius.lg))
                        .padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    COMPLIANCE_NOTES.forEach { ComplianceRow(it) }
                }
            }
        }
    }
}

/** 分区小标题（同设置页「诊断」标签风格） */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = fs(13),
        color = TpTheme.colors.textSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sm),
    )
}

/** 项目卡：名称 + 协议徽标 + 说明 + 仓库地址（整卡可点，浏览器打开） */
@Composable
private fun OssCard(item: OssItem, onClick: () -> Unit) {
    val colors = TpTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.lg))
            .tpClickable(RoundedCornerShape(Radius.lg)) { onClick() }
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                item.name,
                fontSize = fs(15),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                item.license,
                fontSize = fs(11),
                fontWeight = FontWeight.Medium,
                color = colors.brand,
                modifier = Modifier
                    .background(colors.brandBg, RoundedCornerShape(Radius.sm))
                    .padding(horizontal = Spacing.sm, vertical = 3.dp),
            )
        }
        Text(
            item.usage,
            fontSize = fs(13),
            color = colors.textSecondary,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        if (!item.licenseDeclared) {
            Text(
                "该项目未声明开源协议：本工程仅作协议字段的结构性对照参考，未复制其文件或代码。",
                fontSize = fs(11),
                color = colors.textTertiary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                item.repo.removePrefix("https://"),
                fontSize = fs(12),
                color = colors.brand,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(TpIcons.Chevron, null, tint = colors.brand, modifier = Modifier.size(14.dp))
        }
    }
}

/** 合规说明行（小圆点 + 文本） */
@Composable
private fun ComplianceRow(text: String) {
    val colors = TpTheme.colors
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(colors.brand),
        )
        Text(text, fontSize = fs(12), color = colors.textSecondary)
    }
}
