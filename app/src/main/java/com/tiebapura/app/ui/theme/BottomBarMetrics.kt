package com.tiebapura.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 悬浮底栏 / 底部胶囊在导航栏 inset 之上的统一外边距（全站一致）。
 *
 * 原为 30dp：Android 上「导航栏 inset（手势导航约 24dp，含小白条区域）+ 30dp」是叠加的，
 * 胶囊底边离系统小白条过远。统一收到 10dp：胶囊底边落在小白条上方约 10dp，
 * 既靠近小白条又保留返回手势上滑的安全区（不建议低于 6dp，容易和系统返回手势抢触发）。
 */
val BottomBarGap: Dp = 10.dp
