package com.tiebapura.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

/**
 * 顶栏（全站唯一实现）：材质渐显带 + 44dp 内容行（返回钮 / 标题 / 动作钮）。
 *
 * 几何由 `PageShell` 传入（材质带高度），这里不再自行计算——避免页面各自算留白。
 */
@Composable
fun TpTopBar(
    progress: Float,
    backdrop: Backdrop?,
    materialHeight: Dp,
    title: String,
    leadingIcon: ImageVector? = null,
    onLeading: (() -> Unit)? = null,
    trailingIcon: ImageVector? = null,
    onTrailing: (() -> Unit)? = null,
    /** 顶栏与底栏共用根层 backdrop 时必须传 false（否则自采样递归 → native 栈溢出） */
    useBackdrop: Boolean = true,
    /** 右侧文字动作钮（如「编辑/完成」胶囊）；与 trailingIcon 二选一 */
    trailingText: String? = null,
    onTrailingText: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    ProgressiveTopBarMaterial(
        progress = progress,
        backdrop = backdrop,
        height = materialHeight,
        useBackdrop = useBackdrop,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingIcon != null) {
                    SolidSurface(
                        modifier = Modifier
                            .size(44.dp)
                            .then(if (onLeading != null) Modifier.tpClickable(CircleShape) { onLeading() } else Modifier),
                        shape = CircleShape,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(leadingIcon, "返回", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer8()
                } else {
                    Text(
                        title,
                        fontSize = fs(18),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }

                if (leadingIcon != null) {
                    // 居中标题（返回钮在左时）
                    Text(
                        title,
                        fontSize = fs(16),
                        fontWeight = FontWeight.Medium,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp),
                    )
                } else {
                    Box(Modifier.weight(1f))
                }

                if (trailingIcon != null) {
                    SolidSurface(
                        modifier = Modifier
                            .size(44.dp)
                            .then(if (onTrailing != null) Modifier.tpClickable(CircleShape) { onTrailing() } else Modifier),
                        shape = CircleShape,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(trailingIcon, "操作", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                if (trailingText != null) {
                    val pill = RoundedCornerShape(18.dp)
                    SolidSurface(
                        modifier = Modifier
                            .height(36.dp)
                            .then(if (onTrailingText != null) Modifier.tpClickable(pill) { onTrailingText() } else Modifier),
                        shape = pill,
                    ) {
                        Box(
                            Modifier.height(36.dp).padding(androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                trailingText,
                                fontSize = fs(14),
                                fontWeight = FontWeight.Medium,
                                color = colors.brand,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spacer8() {
    androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
}
