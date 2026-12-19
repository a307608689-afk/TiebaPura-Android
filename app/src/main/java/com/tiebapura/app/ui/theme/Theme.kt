package com.tiebapura.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tiebapura.app.data.SettingsStore

/**
 * 令牌层（单一真源）：语义色 / 字号 / 间距 / 圆角 / 断点。
 *
 * 规则（设计与动画规范 §2）：
 * - 页面主体只用语义色，不用系统反色资源、不用临时 hex；
 * - 字号一律走 [fs]，禁止裸 fontSize；
 * - 深色不是浅色反相：底 / 卡 / 抬升三层保持 3~6 级明度差。
 */
data class TpColors(
    val isDark: Boolean,
    val bg: Color,
    val bgCard: Color,
    val bgElevated: Color,
    val bgSurface: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val brand: Color,
    val brandBg: Color,
    val danger: Color,
    val success: Color,
    val badgePin: Color,
    val skeletonBase: Color,
)

val LightColors = TpColors(
    isDark = false,
    bg = Color(0xFFF2F4F7),
    bgCard = Color(0xFFFFFFFF),
    bgElevated = Color(0xFFFFFFFF),
    bgSurface = Color(0xFFF5F6F8),
    divider = Color(0xFFEBEDF0),
    textPrimary = Color(0xFF1A1A1A),
    textSecondary = Color(0xFF4E545C),
    textTertiary = Color(0xFF9AA0A6),
    brand = Color(0xFF3173FF),
    brandBg = Color(0xFFEAF1FE),
    danger = Color(0xFFF5222D),
    success = Color(0xFF52C41A),
    badgePin = Color(0xFFFF8A8A),
    skeletonBase = Color(0xFFE3E7EF),
)

val DarkColors = TpColors(
    isDark = true,
    bg = Color(0xFF101114),
    bgCard = Color(0xFF1B1E24),
    bgElevated = Color(0xFF252A33),
    bgSurface = Color(0xFF262B34),
    divider = Color(0xFF2E2E33),
    textPrimary = Color(0xFFF0F2F5),
    textSecondary = Color(0xFFA8AEB8),
    textTertiary = Color(0xFF6E7480),
    brand = Color(0xFF3173FF),
    brandBg = Color(0xFF1A2B4A),
    danger = Color(0xFFF5222D),
    success = Color(0xFF52C41A),
    badgePin = Color(0xFFE06161),
    skeletonBase = Color(0xFF252A33),
)

val LocalTpColors = staticCompositionLocalOf { LightColors }

/**
 * 手动深色档的响应式开关（F-047 深色快捷钮）。
 *
 * 语义对齐鸿蒙：月亮钮 = 显式手动入口 → **关闭「跟随系统」**并写入手动档
 * （参考上游纪律：跟随档只被显式点击关闭，系统切色不碰它）。
 * `rev` 自增仅用于驱动 `rememberAppDark` 重组重读 SettingsStore（SharedPreferences 无观察者）。
 */
object DarkSwitch {
    var rev by mutableIntStateOf(0)

    /** 显式手动切档（月亮钮 / 设置行） */
    fun apply(dark: Boolean) {
        SettingsStore.setFollowSystemDark(false)
        SettingsStore.setDarkMode(dark)
        rev++
    }

    /** 「跟随系统深色模式」开关：开启后跟随系统（手动档归零），关闭后由手动档接管；立即重组全 App */
    fun applyFollowSystem(follow: Boolean) {
        SettingsStore.setFollowSystemDark(follow)
        if (follow) SettingsStore.setDarkMode(false)
        rev++
    }
}

/** 全 App 生效深色档：跟随系统档跟 `isSystemInDarkTheme()`，手动档读 SettingsStore */
@Composable
fun rememberAppDark(): Boolean {
    DarkSwitch.rev // 订阅：手动切换时重组
    val sysDark = isSystemInDarkTheme()
    return if (SettingsStore.followSystemDark()) sysDark else SettingsStore.darkMode()
}

/** 字号 6 档（与鸿蒙 `FontSizeManager` 同值）：0.85 / 0.95 / 1.00 / 1.10 / 1.20 / 1.35 */
val FONT_LEVEL_SCALES = floatArrayOf(0.85f, 0.95f, 1.00f, 1.10f, 1.20f, 1.35f)

/**
 * 字号档响应式开关：改档位后全 App 的 [fs] 立即生效。
 * `rev` 自增驱动 [TpTheme] 重组重读 SettingsStore（SharedPreferences 无观察者）。
 */
object FontSizeSwitch {
    var rev by mutableIntStateOf(0)

    fun apply(level: Int) {
        SettingsStore.setFontSizeLevel(level.coerceIn(0, 5))
        rev++
    }
}

/** 当前字号缩放（由 `TpTheme` 提供；[fs] 的唯一缩放来源） */
val LocalFontScale = staticCompositionLocalOf { 1f }

@Composable
fun rememberFontScale(): Float {
    FontSizeSwitch.rev // 订阅：改档时重组
    val lv = SettingsStore.fontSizeLevel().coerceIn(0, 5)
    return FONT_LEVEL_SCALES[lv]
}

/**
 * 「平板帖子回复单列」开关的响应式版本号：设置页切换时自增，
 * 已挂载的帖子详情 / 楼中楼详情重组重读 SettingsStore（设置路由是覆盖层，详情页仍在组合中）。
 */
object ReplyLayoutSwitch {
    var rev by mutableIntStateOf(0)

    fun apply(enabled: Boolean) {
        SettingsStore.setTabletReplySingleColumn(enabled)
        rev++
    }
}

/** 令牌访问器：`TpTheme.colors.bg` */
object TpTheme {
    val colors: TpColors
        @Composable @ReadOnlyComposable get() = LocalTpColors.current
}

@Composable
fun TpTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalTpColors provides if (dark) DarkColors else LightColors,
        LocalFontScale provides rememberFontScale(),
        content = content,
    )
}

/** 间距（4pt 栅格 + 例外白名单见规范 §2.3） */
object Spacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp

    /** 例外：卡距 / 宫格 gap */
    val cardGap: Dp = 6.dp
}

/** 圆角：随对象尺度走，不随层级走 */
object Radius {
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val card: Dp = 26.dp
    val grid: Dp = 18.dp
}

/** 断点（判定顺序不可颠倒，见规范 §2.5） */
object Breakpoint {
    const val SM: Int = 600
    const val MD: Int = 840
    const val LG: Int = 1440
}

/** 字号缩放：全局唯一入口。全局缩放来自字号设置（6 档 0.85~1.35），`scale` 仅供局部预览叠加 */
@Composable
@ReadOnlyComposable
fun fs(base: Int, scale: Float = 1f): TextUnit = (base * LocalFontScale.current * scale).sp

/** 等级徽章色（规范 §2.1）：1-3 绿 / 4-9 蓝 / 10-14 红 / 15-18 黄；其余用主色/三级文字色 */
fun levelColor(level: Int): Color = when (level) {
    in 1..3 -> Color(0xFF4CAF50)
    in 4..9 -> Color(0xFF2196F3)
    in 10..14 -> Color(0xFFF44336)
    in 15..18 -> Color(0xFFFFC107)
    else -> Color(0xFF9AA0A6)
}
