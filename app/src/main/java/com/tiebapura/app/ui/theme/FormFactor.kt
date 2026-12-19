package com.tiebapura.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 六形态判定（Android 版，对齐鸿蒙 `common/Theme.ets` 的判定函数组）。
 *
 * 判定顺序（不可颠倒）：
 *   `<600` 窄窗闸门（各列数函数首行）→ 折叠分支 → 型号兜底 → 比例带 → 异常 false。
 *
 * Android 落点：
 * - 折叠态：`androidx.window` 的 `FoldingFeature`（`WindowInfoTracker.windowLayoutInfo`）；
 * - 窗口宽高：Compose `LocalConfiguration.screenWidthDp/screenHeightDp`（窗口实值，含分屏/小窗）；
 * - 物理比例：`DisplayMetrics` 物理宽高比（密度无关、旋转不变）；
 * - 平板/2in1：`smallestScreenWidthDp >= 600`（与鸿蒙 `deviceType === tablet/2in1` 同义）。
 */
data class FormFactor(
    val windowWidthDp: Int,
    val windowHeightDp: Int,
    val isFoldable: Boolean,
    val isFoldableExpanded: Boolean,
    val isTabletOr2in1: Boolean,
    val physicalRatio: Float,
    val screenShortSideDp: Float,
    val productModel: String,
) {
    val isLandscape: Boolean get() = windowWidthDp > windowHeightDp

    /** 阔折叠（Pura X Max）：折叠 + 展开 + 比例带 (1.36, 1.48) */
    val isPuraXMaxDevice: Boolean
        get() = isFoldable && isFoldableExpanded && physicalRatio > 1.36f && physicalRatio < 1.48f

    /** 大折叠（Mate X 系列展开态）：折叠 + 展开 + 非 Pura X + 比例带 (1.0, 1.25) */
    val isLargeFoldDevice: Boolean
        get() = isFoldable && isFoldableExpanded && !isPuraXFoldModel() &&
            physicalRatio > 1.0f && physicalRatio < 1.25f

    /** 阔直屏（直板比例带 1.4~1.85 / 型号兜底 / Pura X 或阔折叠展开态） */
    val isWideBarDevice: Boolean
        get() {
            if (isFoldable) {
                return isFoldableExpanded && (isPuraXFoldModel() || isPuraXMaxDevice)
            }
            if (isTabletOr2in1) return false
            if (isPuraXFoldModel() || productModel == WIDE_BAR_MODEL) return true
            return physicalRatio > 1.4f && physicalRatio < 1.85f
        }

    /**
     * 阔直屏**直板**判定（对齐鸿蒙 `isWideBarFlatDevice()`）：只认非折叠、非平板/2in1 的直板手机，
     * 比例带 (1.4, 1.85) 或型号兜底（不含 Pura X 折叠兜底）。
     * 用途：**只**服务「关闭自动旋转」开关（使用习惯页显隐 + 宿主旋转下发），不参与列数/宽度档位判定。
     */
    val isWideBarFlatDevice: Boolean
        get() {
            if (isFoldable || isTabletOr2in1) return false
            if (productModel == WIDE_BAR_MODEL) return true
            return physicalRatio > 1.4f && physicalRatio < 1.85f
        }

    /** 大屏形态设备（平板 / 2in1 / 折叠屏 / 阔直屏）—— 对齐 `isWideFormDevice()` */
    val isWideFormDevice: Boolean
        get() = isTabletOr2in1 || isFoldable || isWideBarDevice

    /**
     * 「平板帖子回复单列」开关的生效设备范围：平板 / 2in1 + 折叠屏展开态。
     * 阔直屏（含 Pura X / Pura X Max，其 `isWideBarDevice` 为 true）与手机不在范围内。
     */
    val isTabletOrFoldExpanded: Boolean
        get() = isTabletOr2in1 || (isFoldable && isFoldableExpanded) || isLargeFoldDevice

    /** 阔直屏竖屏全屏白名单：窗口宽 ≈ 屏幕短边（容差 24vp），用于越过 `<600` 闸门 */
    val isWideBarFullscreen: Boolean
        get() = isWideBarDevice && screenShortSideDp > 0f &&
            abs(windowWidthDp - screenShortSideDp) <= 24f

    /**
     * 窄窗 `<600` 闸门（各列数函数首行）；**阔直屏全屏白名单越过闸门**（§17.4 硬规则）。
     */
    private fun isNarrowWindow(): Boolean =
        windowWidthDp in 1 until Breakpoint.SM && !isWideBarFullscreen

    private fun isPuraXFoldModel(): Boolean {
        val m = productModel.uppercase()
        return m.startsWith("VDE-AL")
    }

    /**
     * 列表页列数（首页 / 吧主页 / 收藏 / 精选共用；对齐鸿蒙最新列数函数）：
     * - 窄窗 `<600` 闸门最前（分屏 / 自由小窗 / 折叠态外屏）；
     * - 阔直屏（含阔折叠）：竖 1 / 横 3；
     * - 平板 / 大折叠：竖 2 / 横 3（「列数调整」3x4 档覆盖为竖 3 / 横 4）；
     * - 非大屏直板手机（含手机横屏）：恒 1。
     */
    fun listColumns(columnModeOverride: Int = 0): Int {
        if (isNarrowWindow()) return 1
        if (isWideBarDevice) return if (isLandscape) 3 else 1
        if (!isWideFormDevice) return 1
        return when (columnModeOverride) {
            2 -> if (isLandscape) 4 else 3
            else -> if (isLandscape) 3 else 2
        }
    }

    /**
     * ThreadDetail 回复区列数（对齐鸿蒙 `ThreadDetail.replyColumns()` 最新源码）：
     * 手机/窄窗 1；阔折叠 2；阔直屏 1；大折叠 2；平板恒 2（横竖屏均 2）。
     * `tabletReplySingle` = 个性化「平板帖子回复单列」开启：平板 / 折叠展开态强制 1 列（其余形态不受影响）。
     */
    fun threadDetailReplyColumns(tabletReplySingle: Boolean = false): Int {
        if (isNarrowWindow()) return 1
        if (tabletReplySingle && isTabletOrFoldExpanded) return 1
        if (isPuraXMaxDevice) return 2
        if (isWideBarDevice) return 1
        if (isLargeFoldDevice) return 2
        if (!isWideFormDevice) return 1
        if (windowWidthDp < Breakpoint.SM) return 1
        return 2
    }

    /**
     * SubPostDetail 回复区列数（对齐鸿蒙 `SubPostDetail.replyColumns()` 最新源码）：
     * 手机/窄窗 1；阔直屏 1；大折叠 1；阔折叠 1（落 `isWideBarDevice`）；平板 竖 2 / 横 3。
     * `tabletReplySingle` 开启：平板 / 折叠展开态强制 1 列（其余形态不受影响）。
     */
    fun subPostReplyColumns(tabletReplySingle: Boolean = false): Int {
        if (isNarrowWindow()) return 1
        if (tabletReplySingle && isTabletOrFoldExpanded) return 1
        if (isWideBarDevice) return 1
        if (isLargeFoldDevice) return 1
        if (!isWideFormDevice) return 1
        if (windowWidthDp < Breakpoint.SM) return 1
        return if (isLandscape) 3 else 2
    }

    /** 是否左右分栏（仅大屏横屏）：大折叠与其他大屏同口径 `width >= 600 && landscape` */
    fun isSplitMode(): Boolean =
        isWideFormDevice && windowWidthDp >= Breakpoint.SM && isLandscape

    /** 「平板帖子回复单列」生效：设备在范围内 + 开关开启（非横屏窄窗仍走各列数函数首行闸门） */
    fun replySingleColumnActive(tabletReplySingle: Boolean): Boolean =
        tabletReplySingle && isTabletOrFoldExpanded && !isNarrowWindow()

    /** ThreadDetail 分栏左栏宽 = 屏宽/3（未就绪回退 420）；「回复单列」生效时主楼/回复区 50/50 */
    fun threadDetailSplitMainWidth(tabletReplySingle: Boolean = false): Int = when {
        replySingleColumnActive(tabletReplySingle) ->
            if (windowWidthDp > 0) (windowWidthDp / 2f).roundToInt() else 420
        windowWidthDp > 0 -> (windowWidthDp / 3f).roundToInt()
        else -> 420
    }

    /** ThreadDetail 宫格单格高：大折叠 / 阔折叠 72，其余 120 */
    fun threadDetailGridCellHeight(): Int =
        if (isLargeFoldDevice || isPuraXMaxDevice) 72 else 120

    /** ThreadDetail 评论岛 / 回复面板宽（对齐 `dockPillWidth()` 源码：手机 屏宽−64；平板/阔屏 400 封顶；大折叠 dialogCardWidth） */
    fun threadDetailDockWidth(): Int {
        val w = if (windowWidthDp > 0) windowWidthDp - 64 else 296
        if (!isWideFormDevice) return max(240, w)
        if (isLargeFoldDevice) return dialogCardWidth()
        return max(240, min(w, 400))
    }

    fun threadDetailDockHeight(): Int = if (isLargeFoldDevice) 62 else 66

    /** 系统级弹窗 / 面板宽：`max(200, min(400, 屏宽−48))` */
    fun dialogCardWidth(): Int {
        val w = if (windowWidthDp > 0) windowWidthDp else 360
        return max(200, min(400, w - 48))
    }

    companion object {
        const val WIDE_BAR_MODEL = "VOL-AL00"

        fun of(
            context: Context,
            config: Configuration,
            layoutInfo: WindowLayoutInfo?,
            everFoldable: Boolean,
        ): FormFactor {
            val feature = layoutInfo?.displayFeatures
                ?.filterIsInstance<FoldingFeature>()
                ?.firstOrNull()
            val foldable = everFoldable || feature != null
            val expanded = feature != null && feature.state == FoldingFeature.State.FLAT
            val dm = context.resources.displayMetrics
            val pw = dm.widthPixels.coerceAtLeast(1)
            val ph = dm.heightPixels.coerceAtLeast(1)
            val ratio = max(pw, ph).toFloat() / min(pw, ph).toFloat()
            val density = dm.density.coerceAtLeast(0.1f)
            val shortSideDp = min(pw, ph) / density
            val model = runCatching { Build.MODEL }.getOrDefault("")
            return FormFactor(
                windowWidthDp = config.screenWidthDp,
                windowHeightDp = config.screenHeightDp,
                isFoldable = foldable,
                isFoldableExpanded = expanded,
                isTabletOr2in1 = config.smallestScreenWidthDp >= Breakpoint.SM,
                physicalRatio = ratio,
                screenShortSideDp = shortSideDp,
                productModel = model,
            )
        }
    }
}

/** Compose 入口：全站唯一的形态判定读取点（窗口实时值 + 折叠态监听） */
@Composable
fun rememberFormFactor(): FormFactor {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    var layoutInfo by remember { mutableStateOf<WindowLayoutInfo?>(null) }
    var everFoldable by remember { mutableStateOf(false) }
    val activity = remember(context) { context.findActivity() }
    LaunchedEffect(activity) {
        val act = activity ?: return@LaunchedEffect
        runCatching {
            WindowInfoTracker.getOrCreate(act).windowLayoutInfo(act).collect { info ->
                layoutInfo = info
                if (info.displayFeatures.any { it is FoldingFeature }) everFoldable = true
            }
        }
    }
    val ff = FormFactor.of(context, config, layoutInfo, everFoldable)
    return remember(ff, everFoldable, layoutInfo) { ff }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
