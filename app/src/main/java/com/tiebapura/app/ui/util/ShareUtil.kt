package com.tiebapura.app.ui.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * 帖子分享公共入口（收藏 / 首页 / 吧主页共用）。
 *
 * 文案对齐鸿蒙 `ThreadSharePayload`：标题 + 帖子链接；系统分享不可用时复制链接兜底。
 */
object ShareUtil {

    fun shareThread(context: Context, tid: Long, title: String, forumName: String = ""): Boolean {
        val url = "https://tieba.baidu.com/p/$tid"
        val text = buildString {
            if (title.isNotBlank()) {
                append(title)
                if (forumName.isNotBlank()) append("（").append(forumName).append("吧）")
                append('\n')
            }
            append(url)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val ok = runCatching {
            context.startActivity(Intent.createChooser(intent, "分享帖子"))
        }.isSuccess
        if (!ok) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("帖子链接", text))
            }
        }
        return ok
    }
}
