package com.tiebapura.app.ui.component

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 详情页状态栏「冻结让位」holder（对齐 Inkvol `LibraryStatusBar` + `frozenStatusBarTop`）：
 *
 * 背景：系统栏恢复是一个 inset 动画（0 → 40dp，中间值 0.38/0.76dp）。页面若读实时
 * `WindowInsets.statusBars`，返回时会出现「顶栏先上移一个状态栏高度再回落」的跳动。
 *
 * 规则：
 * - [stableTopPx] 只记录 `statusBarsIgnoringVisibility` 的稳定值（> 1dp 阈值，挡住动画中间值），并持续记忆化；
 * - 预览/图墙打开时 [freeze]，页面顶栏/正文让位全程消费冻结值；关闭动画结束后 [unfreeze]；
 * - [visible] 记录进预览前的真实显隐（历史字段）；恢复时已改为无条件恢复 systemBars（见 PreviewBarGuard.restoreNow），
 *   [unfreeze] 会把该位复位为 true，避免脏值残留到下一次恢复；
 * - 恢复前必须把 `systemBarsBehavior` 复位为 `BEHAVIOR_DEFAULT`，否则 `show()` 被系统当临时唤出、几秒后自动缩回。
 */
object DetailStatusBar {

    /** 进预览/图墙前的真实状态栏显隐（仅作记录；恢复不再按它分支，退出时会被复位为 true） */
    var visible: Boolean = true

    /** 稳定状态栏高度（px），仅记录 > 阈值 的值 */
    var stableTopPx: Int = 0
        private set

    /** 冻结中的状态栏高度（px）；null = 未冻结（读实时 inset）。Compose 状态：freeze/unfreeze 驱动页面重组 */
    var frozenTopPx: Int? by mutableStateOf(null)
        private set

    val frozen: Boolean get() = frozenTopPx != null

    fun recordStable(px: Int, thresholdPx: Int) {
        if (px > thresholdPx) stableTopPx = px
    }

    fun freeze() {
        frozenTopPx = stableTopPx.takeIf { it > 0 }
    }

    fun unfreeze() {
        frozenTopPx = null
        // A2：解冻即复位"进入前显隐"意图位，避免残留 false 污染后续流程
        visible = true
    }
}
