package com.tiebapura.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 图标层：全站唯一图标来源，**禁止用字符当图标**。
 *
 * 规范：
 * - 24×24 视口，实际渲染 20dp（视觉重量与 44dp 圆钮匹配）；
 * - 统一 1.8f 线宽、圆头圆角（Round cap / join），不混用实心与描边；
 * - 颜色一律由调用方 tint 决定（选中 = 品牌色 + scale 1.05，不画彩色胶囊底）；
 * - 圆 / 圆角矩形一律用贝塞尔手绘（PathBuilder 只有基础指令，K=0.5523 逼近）。
 */
private const val STROKE = 1.8f
private const val K = 0.5523f

private inline fun strokeIcon(
    name: String,
    crossinline block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ) { block() }
}.build()

/** 圆（四段三次贝塞尔） */
private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    val k = r * K
    moveTo(cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    close()
}

/** 圆角矩形（四条边 + 四个贝塞尔圆角） */
private fun PathBuilder.roundRect(x0: Float, y0: Float, x1: Float, y1: Float, c: Float) {
    val k = c * K
    moveTo(x0 + c, y0)
    lineTo(x1 - c, y0)
    curveTo(x1 - c + k, y0, x1, y0 + c - k, x1, y0 + c)
    lineTo(x1, y1 - c)
    curveTo(x1, y1 - c + k, x1 - c + k, y1, x1 - c, y1)
    lineTo(x0 + c, y1)
    curveTo(x0 + c - k, y1, x0, y1 - c + k, x0, y1 - c)
    lineTo(x0, y0 + c)
    curveTo(x0, y0 + c - k, x0 + c - k, y0, x0 + c, y0)
    close()
}

object TpIcons {

    /** 返回：单折 chevron，线条不贴边 */
    val Back: ImageVector = strokeIcon("TpBack") {
        moveTo(14.5f, 5.5f)
        lineTo(8f, 12f)
        lineTo(14.5f, 18.5f)
    }

    /** 搜索：圆 + 手柄 */
    val Search: ImageVector = strokeIcon("TpSearch") {
        circle(cx = 10.5f, cy = 10.5f, r = 6f)
        moveTo(15.2f, 15.2f)
        lineTo(19.8f, 19.8f)
    }

    /** 更多：三点横排 */
    val More: ImageVector = strokeIcon("TpMore") {
        circle(6f, 12f, 1.3f)
        circle(12f, 12f, 1.3f)
        circle(18f, 12f, 1.3f)
    }

    /** 首页：屋顶 + 门洞轮廓 */
    val Home: ImageVector = strokeIcon("TpHome") {
        moveTo(4.5f, 11f)
        lineTo(12f, 4.5f)
        lineTo(19.5f, 11f)
        lineTo(19.5f, 19f)
        lineTo(14.5f, 19f)
        lineTo(14.5f, 14f)
        lineTo(9.5f, 14f)
        lineTo(9.5f, 19f)
        lineTo(4.5f, 19f)
        close()
    }

    /** 进吧：2×2 圆角方格 */
    val Forum: ImageVector = strokeIcon("TpForum") {
        roundRect(4.5f, 4.5f, 10.5f, 10.5f, 2f)
        roundRect(13.5f, 4.5f, 19.5f, 10.5f, 2f)
        roundRect(4.5f, 13.5f, 10.5f, 19.5f, 2f)
        roundRect(13.5f, 13.5f, 19.5f, 19.5f, 2f)
    }

    /** 收藏：五角星（对齐鸿蒙 sys.symbol.star） */
    val Star: ImageVector = strokeIcon("TpStar") {
        moveTo(12f, 4.4f)
        lineTo(13.9f, 9.9f)
        lineTo(19.8f, 10.1f)
        lineTo(15.1f, 13.6f)
        lineTo(16.8f, 19.2f)
        lineTo(12f, 15.9f)
        lineTo(7.2f, 19.2f)
        lineTo(8.9f, 13.6f)
        lineTo(4.2f, 10.1f)
        lineTo(10.1f, 9.9f)
        close()
    }

    /** 收藏（旧版书签语义，页内仍可用） */
    val Bookmark: ImageVector = strokeIcon("TpBookmark") {
        moveTo(7f, 4.5f)
        lineTo(17f, 4.5f)
        lineTo(17f, 19.5f)
        lineTo(12f, 15.8f)
        lineTo(7f, 19.5f)
        close()
    }

    /** 消息：信封（对齐鸿蒙 sys.symbol.envelope） */
    val Envelope: ImageVector = strokeIcon("TpEnvelope") {
        roundRect(4.5f, 6f, 19.5f, 18f, 2f)
        moveTo(5f, 7.2f)
        lineTo(12f, 12.8f)
        lineTo(19f, 7.2f)
    }

    /** 消息（旧版对话气泡语义，页内仍可用） */
    val Message: ImageVector = strokeIcon("TpMessage") {
        moveTo(5f, 6f)
        lineTo(19f, 6f)
        lineTo(19f, 15f)
        lineTo(10.5f, 15f)
        lineTo(6.5f, 18.6f)
        lineTo(6.5f, 15f)
        lineTo(5f, 15f)
        close()
    }

    /** 我的：头 + 肩 */
    val Person: ImageVector = strokeIcon("TpPerson") {
        circle(cx = 12f, cy = 7.4f, r = 3.2f)
        moveTo(5f, 19.6f)
        curveTo(5f, 15.6f, 8.6f, 13.4f, 12f, 13.4f)
        curveTo(15.4f, 13.4f, 19f, 15.6f, 19f, 19.6f)
    }

    /** 右向 chevron（列表导航行） */
    val Chevron: ImageVector = strokeIcon("TpChevron") {
        moveTo(9.5f, 5.5f)
        lineTo(15.5f, 12f)
        lineTo(9.5f, 18.5f)
    }

    /** 勾选（弹窗选中项） */
    val Check: ImageVector = strokeIcon("TpCheck") {
        moveTo(5.5f, 12.5f)
        lineTo(10f, 17f)
        lineTo(18.5f, 7.5f)
    }

    /** 分享（卡片操作栏，对齐鸿蒙 `sys.symbol.share`） */
    val Share: ImageVector = strokeIcon("TpShare") {
        moveTo(12f, 15.5f)
        lineTo(12f, 4.5f)
        moveTo(8f, 8.2f)
        lineTo(12f, 4.4f)
        lineTo(16f, 8.2f)
        moveTo(5.5f, 13.5f)
        lineTo(5.5f, 18.6f)
        lineTo(18.5f, 18.6f)
        lineTo(18.5f, 13.5f)
    }

    /** 评论（气泡三点，对齐鸿蒙 `ellipsis_message_fill` 的语义） */
    val Comment: ImageVector = strokeIcon("TpComment") {
        moveTo(4.5f, 6.2f)
        lineTo(19.5f, 6.2f)
        lineTo(19.5f, 16.2f)
        lineTo(10.2f, 16.2f)
        lineTo(6.2f, 19.4f)
        lineTo(6.2f, 16.2f)
        lineTo(4.5f, 16.2f)
        close()
        moveTo(9.2f, 11.2f)
        lineTo(9.21f, 11.2f)
        moveTo(12f, 11.2f)
        lineTo(12.01f, 11.2f)
        moveTo(14.8f, 11.2f)
        lineTo(14.81f, 11.2f)
    }

    /** 排序（上下双箭头 ⇅，错位布局：上箭头尾收中部、下箭头尾起中部，视觉重心成对角线） */
    val Sort: ImageVector = strokeIcon("TpSort") {
        moveTo(8.5f, 15f)
        lineTo(8.5f, 4.75f)
        moveTo(5.6f, 7.65f)
        lineTo(8.5f, 4.75f)
        lineTo(11.4f, 7.65f)
        moveTo(15.5f, 9f)
        lineTo(15.5f, 19.25f)
        moveTo(12.6f, 16.35f)
        lineTo(15.5f, 19.25f)
        lineTo(18.4f, 16.35f)
    }

    /** 加号（发帖 FAB） */
    val Plus: ImageVector = strokeIcon("TpPlus") {
        moveTo(12f, 5f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(19f, 12f)
    }

    /** 深色模式（月亮） */
    val Moon: ImageVector = strokeIcon("TpMoon") {
        moveTo(19.5f, 14.6f)
        curveTo(18.3f, 15.2f, 16.9f, 15.6f, 15.4f, 15.6f)
        curveTo(10.9f, 15.6f, 7.3f, 12f, 7.3f, 7.5f)
        curveTo(7.3f, 6f, 7.7f, 4.6f, 8.4f, 3.4f)
        curveTo(5.3f, 4.6f, 3.1f, 7.6f, 3.1f, 11.1f)
        curveTo(3.1f, 15.6f, 6.7f, 19.2f, 11.2f, 19.2f)
        curveTo(14.7f, 19.2f, 17.7f, 17.1f, 19.5f, 14.6f)
        close()
    }

    /** 点赞（心形轮廓；已赞用 brand 色表达，不另画实心） */
    val Heart: ImageVector = strokeIcon("TpHeart") {
        moveTo(12f, 19.2f)
        curveTo(12f, 19.2f, 4.2f, 14.6f, 4.2f, 9.6f)
        curveTo(4.2f, 6.9f, 6.3f, 4.8f, 8.9f, 4.8f)
        curveTo(10.4f, 4.8f, 11.5f, 5.6f, 12f, 6.6f)
        curveTo(12.5f, 5.6f, 13.6f, 4.8f, 15.1f, 4.8f)
        curveTo(17.7f, 4.8f, 19.8f, 6.9f, 19.8f, 9.6f)
        curveTo(19.8f, 14.6f, 12f, 19.2f, 12f, 19.2f)
    }

    /** 置顶（图钉轮廓） */
    val Pin: ImageVector = strokeIcon("TpPin") {
        moveTo(8.5f, 5f)
        lineTo(15.5f, 5f)
        moveTo(10f, 5f)
        lineTo(10f, 9.5f)
        moveTo(14f, 5f)
        lineTo(14f, 9.5f)
        moveTo(10f, 9.5f)
        lineTo(6.5f, 12f)
        lineTo(17.5f, 12f)
        lineTo(14f, 9.5f)
        moveTo(12f, 12f)
        lineTo(12f, 20f)
    }

    /** 分类（文件夹轮廓） */
    val Folder: ImageVector = strokeIcon("TpFolder") {
        moveTo(4.5f, 8f)
        lineTo(4.5f, 18f)
        lineTo(19.5f, 18f)
        lineTo(19.5f, 9.5f)
        lineTo(11f, 9.5f)
        lineTo(9f, 7.5f)
        lineTo(4.5f, 7.5f)
        close()
    }

    /** 未分类 / 打开态文件夹 */
    val FolderOpen: ImageVector = strokeIcon("TpFolderOpen") {
        moveTo(4.5f, 8f)
        lineTo(4.5f, 18f)
        lineTo(19.5f, 18f)
        lineTo(19.5f, 9.5f)
        lineTo(11f, 9.5f)
        lineTo(9f, 7.5f)
        lineTo(4.5f, 7.5f)
        close()
        moveTo(4.5f, 12.5f)
        lineTo(19.5f, 12.5f)
    }

    /** 编辑（铅笔） */
    val Edit: ImageVector = strokeIcon("TpEdit") {
        moveTo(5f, 19f)
        lineTo(5.5f, 15f)
        lineTo(15.5f, 5f)
        lineTo(19f, 8.5f)
        lineTo(9f, 18.5f)
        close()
        moveTo(13.5f, 7f)
        lineTo(17f, 10.5f)
    }

    /** 删除（垃圾桶） */
    val Trash: ImageVector = strokeIcon("TpTrash") {
        moveTo(5f, 7f)
        lineTo(19f, 7f)
        moveTo(9.5f, 7f)
        lineTo(9.5f, 4.5f)
        lineTo(14.5f, 4.5f)
        lineTo(14.5f, 7f)
        moveTo(7f, 7f)
        lineTo(8f, 19.5f)
        lineTo(16f, 19.5f)
        lineTo(17f, 7f)
        moveTo(10.5f, 10.5f)
        lineTo(10.5f, 16.5f)
        moveTo(13.5f, 10.5f)
        lineTo(13.5f, 16.5f)
    }

    /** 导出备份（向上箭头 + 底线） */
    val Upload: ImageVector = strokeIcon("TpUpload") {
        moveTo(12f, 15.5f)
        lineTo(12f, 5f)
        moveTo(8f, 8.8f)
        lineTo(12f, 4.8f)
        lineTo(16f, 8.8f)
        moveTo(5.5f, 19f)
        lineTo(18.5f, 19f)
    }

    /** 导入备份（向下箭头 + 底线） */
    val Download: ImageVector = strokeIcon("TpDownload") {
        moveTo(12f, 4.5f)
        lineTo(12f, 15f)
        moveTo(8f, 11.2f)
        lineTo(12f, 15.2f)
        lineTo(16f, 11.2f)
        moveTo(5.5f, 19f)
        lineTo(18.5f, 19f)
    }

    /** 关闭：叉 */
    val Close: ImageVector = strokeIcon("TpClose") {
        moveTo(6.5f, 6.5f)
        lineTo(17.5f, 17.5f)
        moveTo(17.5f, 6.5f)
        lineTo(6.5f, 17.5f)
    }

    /** 九宫格（图墙入口） */
    val Grid: ImageVector = strokeIcon("TpGrid") {
        roundRect(4.5f, 4.5f, 10.5f, 10.5f, 1.5f)
        roundRect(13.5f, 4.5f, 19.5f, 10.5f, 1.5f)
        roundRect(4.5f, 13.5f, 10.5f, 19.5f, 1.5f)
        roundRect(13.5f, 13.5f, 19.5f, 19.5f, 1.5f)
    }

    /** 图片 */
    val Picture: ImageVector = strokeIcon("TpPicture") {
        roundRect(4f, 5f, 20f, 19f, 2.5f)
        circle(9f, 10f, 1.4f)
        moveTo(5f, 17f)
        lineTo(9.5f, 12.8f)
        lineTo(13f, 16f)
        lineTo(15.8f, 13.4f)
        lineTo(19f, 16.6f)
    }

    /** 表情（笑脸） */
    val Face: ImageVector = strokeIcon("TpFace") {
        circle(12f, 12f, 8.2f)
        circle(9.2f, 10f, 0.9f)
        circle(14.8f, 10f, 0.9f)
        moveTo(8.5f, 14.2f)
        curveTo(10f, 16.2f, 14f, 16.2f, 15.5f, 14.2f)
    }

    /** 键盘 */
    val Keyboard: ImageVector = strokeIcon("TpKeyboard") {
        roundRect(3.5f, 6.5f, 20.5f, 17.5f, 2.2f)
        moveTo(7f, 10f)
        lineTo(7.2f, 10f)
        moveTo(10.5f, 10f)
        lineTo(10.7f, 10f)
        moveTo(14f, 10f)
        lineTo(14.2f, 10f)
        moveTo(17.5f, 10f)
        lineTo(17.7f, 10f)
        moveTo(7f, 14f)
        lineTo(17f, 14f)
    }

    /** @ 提及 */
    val At: ImageVector = strokeIcon("TpAt") {
        circle(12f, 12f, 4f)
        moveTo(16f, 12f)
        lineTo(16f, 13.4f)
        curveTo(16f, 15.2f, 18.8f, 15.2f, 19f, 12.8f)
        curveTo(19.4f, 8.2f, 16.4f, 4.6f, 12f, 4.6f)
        curveTo(7.2f, 4.6f, 4.4f, 8f, 4.4f, 12f)
        curveTo(4.4f, 16.4f, 7.8f, 19.4f, 12.2f, 19.4f)
        curveTo(14f, 19.4f, 15.6f, 18.9f, 16.8f, 18f)
    }

    /** 发送（纸飞机） */
    val Send: ImageVector = strokeIcon("TpSend") {
        moveTo(4f, 11.4f)
        lineTo(20f, 4.5f)
        lineTo(14.2f, 20f)
        lineTo(11.4f, 13.2f)
        close()
        moveTo(11.4f, 13.2f)
        lineTo(20f, 4.5f)
    }

    /** 链接 */
    val Link: ImageVector = strokeIcon("TpLink") {
        moveTo(10f, 14f)
        curveTo(11.5f, 15.6f, 14f, 15.6f, 15.4f, 14.2f)
        lineTo(18.4f, 11.2f)
        curveTo(19.8f, 9.8f, 19.8f, 7.4f, 18.4f, 6f)
        curveTo(17f, 4.6f, 14.6f, 4.6f, 13.2f, 6f)
        lineTo(11.8f, 7.4f)
        moveTo(14f, 10f)
        curveTo(12.5f, 8.4f, 10f, 8.4f, 8.6f, 9.8f)
        lineTo(5.6f, 12.8f)
        curveTo(4.2f, 14.2f, 4.2f, 16.6f, 5.6f, 18f)
        curveTo(7f, 19.4f, 9.4f, 19.4f, 10.8f, 18f)
        lineTo(12.2f, 16.6f)
    }

    /** 复制（双页） */
    val Copy: ImageVector = strokeIcon("TpCopy") {
        roundRect(8f, 8f, 19.5f, 19.5f, 2.2f)
        moveTo(16f, 8f)
        lineTo(16f, 6.5f)
        curveTo(16f, 5.2f, 15f, 4.5f, 14f, 4.5f)
        lineTo(6.5f, 4.5f)
        curveTo(5.2f, 4.5f, 4.5f, 5.2f, 4.5f, 6.5f)
        lineTo(4.5f, 14f)
        curveTo(4.5f, 15f, 5.2f, 16f, 6.5f, 16f)
        lineTo(8f, 16f)
    }

    /** 通知 / 提醒（铃铛） */
    val Bell: ImageVector = strokeIcon("TpBell") {
        moveTo(6f, 16.5f)
        lineTo(6f, 11f)
        curveTo(6f, 7.6f, 8.6f, 5f, 12f, 5f)
        curveTo(15.4f, 5f, 18f, 7.6f, 18f, 11f)
        lineTo(18f, 16.5f)
        close()
        moveTo(10f, 19.4f)
        curveTo(10.4f, 20.4f, 11.2f, 21f, 12f, 21f)
        curveTo(12.8f, 21f, 13.6f, 20.4f, 14f, 19.4f)
    }

    /** 浅色模式（太阳） */
    val Sun: ImageVector = strokeIcon("TpSun") {
        circle(12f, 12f, 4f)
        moveTo(12f, 2.8f); lineTo(12f, 5.2f)
        moveTo(12f, 18.8f); lineTo(12f, 21.2f)
        moveTo(2.8f, 12f); lineTo(5.2f, 12f)
        moveTo(18.8f, 12f); lineTo(21.2f, 12f)
        moveTo(5.5f, 5.5f); lineTo(7.2f, 7.2f)
        moveTo(16.8f, 16.8f); lineTo(18.5f, 18.5f)
        moveTo(18.5f, 5.5f); lineTo(16.8f, 7.2f)
        moveTo(7.2f, 16.8f); lineTo(5.5f, 18.5f)
    }

    /** 时间 / 历史（时钟） */
    val Clock: ImageVector = strokeIcon("TpClock") {
        circle(12f, 12f, 8.2f)
        moveTo(12f, 7.4f)
        lineTo(12f, 12f)
        lineTo(15.4f, 14f)
    }

    /** 屏蔽 / 黑名单（盾牌） */
    val Shield: ImageVector = strokeIcon("TpShield") {
        moveTo(12f, 3.4f)
        lineTo(19f, 6.2f)
        lineTo(19f, 11.2f)
        curveTo(19f, 15.6f, 16f, 18.9f, 12f, 20.6f)
        curveTo(8f, 18.9f, 5f, 15.6f, 5f, 11.2f)
        lineTo(5f, 6.2f)
        close()
        moveTo(8.8f, 12f)
        lineTo(11f, 14.2f)
        lineTo(15.4f, 9.8f)
    }

    /** 设置（齿轮） */
    val Gear: ImageVector = strokeIcon("TpGear") {
        circle(12f, 12f, 3f)
        circle(12f, 12f, 6.2f)
        moveTo(12f, 2.6f); lineTo(12f, 5.8f)
        moveTo(12f, 18.2f); lineTo(12f, 21.4f)
        moveTo(2.6f, 12f); lineTo(5.8f, 12f)
        moveTo(18.2f, 12f); lineTo(21.4f, 12f)
        moveTo(5.4f, 5.4f); lineTo(7.6f, 7.6f)
        moveTo(16.4f, 16.4f); lineTo(18.6f, 18.6f)
        moveTo(18.6f, 5.4f); lineTo(16.4f, 7.6f)
        moveTo(7.6f, 16.4f); lineTo(5.4f, 18.6f)
    }

    /** 刷新 / 同步（环形箭头） */
    val Refresh: ImageVector = strokeIcon("TpRefresh") {
        moveTo(4.5f, 12f)
        curveTo(4.5f, 7.9f, 7.9f, 4.5f, 12f, 4.5f)
        curveTo(15.1f, 4.5f, 17.8f, 6.3f, 19f, 9f)
        moveTo(19.2f, 4.6f); lineTo(19f, 9f); lineTo(14.6f, 8.8f)
        moveTo(19.5f, 12f)
        curveTo(19.5f, 16.1f, 16.1f, 19.5f, 12f, 19.5f)
        curveTo(8.9f, 19.5f, 6.2f, 17.7f, 5f, 15f)
        moveTo(4.8f, 19.4f); lineTo(5f, 15f); lineTo(9.4f, 15.2f)
    }

    /** 云盘 / 同步（云朵） */
    val Cloud: ImageVector = strokeIcon("TpCloud") {
        moveTo(7.2f, 18.5f)
        lineTo(17f, 18.5f)
        curveTo(19.4f, 18.5f, 21f, 16.8f, 21f, 14.7f)
        curveTo(21f, 12.7f, 19.5f, 11.2f, 17.5f, 11f)
        curveTo(17f, 7.9f, 14.4f, 5.5f, 11.2f, 5.5f)
        curveTo(7.9f, 5.5f, 5.2f, 8.1f, 5f, 11.3f)
        curveTo(3.5f, 11.8f, 2.5f, 13.1f, 2.5f, 14.7f)
        curveTo(2.5f, 16.8f, 4.5f, 18.5f, 7.2f, 18.5f)
        close()
    }

    /** WiFi */
    val Wifi: ImageVector = strokeIcon("TpWifi") {
        circle(12f, 18.2f, 1.2f)
        moveTo(8.2f, 14.8f)
        curveTo(10.3f, 12.9f, 13.7f, 12.9f, 15.8f, 14.8f)
        moveTo(5.3f, 11.5f)
        curveTo(9.1f, 7.9f, 14.9f, 7.9f, 18.7f, 11.5f)
        moveTo(2.6f, 8.3f)
        curveTo(7.9f, 3.4f, 16.1f, 3.4f, 21.4f, 8.3f)
    }

    /** 添加好友 / 关注（人 + 加号） */
    val UserPlus: ImageVector = strokeIcon("TpUserPlus") {
        circle(9.8f, 8.2f, 3.3f)
        moveTo(3.4f, 19.6f)
        curveTo(3.4f, 16f, 6.2f, 13.6f, 9.8f, 13.6f)
        curveTo(12.3f, 13.6f, 14.5f, 14.7f, 15.8f, 16.6f)
        moveTo(18.2f, 7.4f)
        lineTo(18.2f, 13.4f)
        moveTo(15.2f, 10.4f)
        lineTo(21.2f, 10.4f)
    }
}
