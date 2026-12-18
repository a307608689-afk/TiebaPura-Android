package com.tiebapura.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.ui.theme.BottomBarGap
import com.tiebapura.app.ui.theme.BottomShade
import com.tiebapura.app.ui.theme.GlassCapsule
import com.tiebapura.app.ui.theme.GlassEdge
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

/** 五个 Tab 的图标与文案（首页 / 进吧 / 收藏 / 消息 / 我的）——对齐鸿蒙 sys.symbol：house/grid/star/envelope/person */
private val TAB_ICONS: List<Pair<ImageVector, String>> = listOf(
    TpIcons.Home to "首页",
    TpIcons.Forum to "进吧",
    TpIcons.Star to "收藏",
    TpIcons.Envelope to "消息",
    TpIcons.Person to "我的",
)

/**
 * 底部 Tab 栏（全站唯一实现，29 个页面共用）。
 *
 * 几何（壳层 §14）：胶囊高 66、左右外边距 24、距底 30 + navBars；
 * shade 与胶囊共用 alpha、**不进采样树**。
 */
@Composable
fun TpBottomBar(
    backdrop: Backdrop?,
    selected: Int,
    onSelect: (Int) -> Unit,
    navBottom: Dp,
    alpha: Float = 1f,
    /**
     * 是否使用玻璃采样。
     *
     * 底栏被提到 `RootTabs` 层（固定不随 Tab 平移）后，它采样的是**外层** backdrop；
     * 而页面内部 `PageShell` 已有自己的 layerBackdrop，**嵌套录制取不到内容**（实测玻璃变纯白块）。
     * 因此根层底栏传 `false`，改用不透明胶囊（视觉等价，且不依赖采样）。
     */
    useBackdrop: Boolean = true,
) {
    val colors = TpTheme.colors
    // 规范 §4.3：手机 = 屏宽 − 48；平板 / 大折叠 / 横屏 = **400 封顶**（不封顶会被拉成一条长条，很难看）
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val barWidth = minOf((screenWidth - 48).dp, 400.dp)

    // 底栏**不要涟漪**：切换本身有高亮反馈，波纹反而显得脏（用户明确要求去掉）
    val rippleSources = remember { List(TAB_ICONS.size) { MutableInteractionSource() } }

    val tabs: @Composable () -> Unit = {
        // 水平内边距：weight 等分格子的天然比例是「中距 = 端距 × 2」（图标在格子内居中），
        // 加 padding 把端距推到与中距 ≈1:1（手机/平板全端生效，热区仍是等分五格）
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TAB_ICONS.forEachIndexed { index, (icon, label) ->
                val isSelected = index == selected
                // 热区必须等分整宽 + 占满高：只包住图标的话，点击命中率极低（实测点不中）
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = rippleSources[index],
                            indication = null,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (isSelected) colors.brand else colors.textSecondary,
                            modifier = Modifier.scale(if (isSelected) 1.05f else 1f),
                        )
                        Text(
                            label,
                            fontSize = fs(11),
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxWidth()) {
        BottomShade(
            alpha = alpha,
            height = 66.dp + BottomBarGap + navBottom,
            color = colors.bg,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        if (useBackdrop) {
            GlassCapsule(
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = BottomBarGap + navBottom)
                    .width(barWidth)
                    .height(66.dp),
                edge = GlassEdge.Highlight,
            ) { tabs() }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = BottomBarGap + navBottom)
                    .width(barWidth)
                    .height(66.dp)
                    .clip(CircleShape)
                    .background(colors.bgElevated.copy(alpha = 0.97f))
                    .border(0.5.dp, colors.divider, CircleShape),
            ) { tabs() }
        }
    }
}
