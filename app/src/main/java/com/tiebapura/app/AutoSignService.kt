package com.tiebapura.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tiebapura.app.data.repository.AutoSignController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 一键签到前台服务（F-041 后台签到）：
 *
 * · 保活：前台服务让进程在浮层收起/退后台后不被系统回收——签到引擎（AutoSignController
 *   进程级 scope）继续逐吧签到直到完成；
 * · 进度通知：观察 AutoSignController.ui（引擎每步回调刷新）， ongoing 常驻；
 * · 结果通知：引擎出结果（完成/已停止/失败）时发一条可点击通知（点击回 App），
 *   随后 stopSelf 结束服务；
 * · 通知未授权降级：POST_NOTIFICATIONS 被拒时通知发不出（不崩溃），用户按降级文案
 *   「可点顶部按钮查看结果」回浮层看进度——引擎不受影响。
 */
class AutoSignService : Service() {

    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var observer: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_PROGRESS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "一键签到进度", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "后台签到进行中的常驻进度"
                },
            )
        }
        if (manager.getNotificationChannel(CHANNEL_RESULT) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_RESULT, "一键签到结果", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "后台签到完成的提醒"
                },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 前台服务 5s 内必须 startForeground（ForegroundServiceDidNotStartInTime 会崩进程）
        startForeground(PROGRESS_ID, buildProgressNotification(AutoSignController.ui.value))
        observer?.cancel()
        observer = scope.launch {
            AutoSignController.ui.collect { ui ->
                when {
                    ui.running -> notifyProgress(ui)
                    ui.resultToken > 0L -> {
                        notifyResult(ui)
                        stopSelf()
                    }

                    else -> stopSelf() // 服务启动时引擎已不在跑（异常兜底）
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observer?.cancel()
        observer = null
        super.onDestroy()
    }

    private fun contentIntent(): PendingIntent =
        PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )

    private fun buildProgressNotification(ui: com.tiebapura.app.data.repository.AutoSignUi): Notification {
        val p = ui.progress
        val label = when {
            p.note.isNotEmpty() -> p.note
            p.forumName.isNotEmpty() -> "正在签到：${p.forumName}"
            else -> "准备中…"
        }
        val stats = if (p.total > 0) {
            "进度 ${p.finished}/${p.total} · 成功 ${p.signed} · 失败 ${p.failed}"
        } else {
            "正在统计需签到的吧…"
        }
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_auto_sign)
            .setContentTitle("一键签到进行中")
            .setContentText("$label · $stats")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$label\n$stats"))
            .setProgress(p.total, p.finished, p.total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent())
            .build()
    }

    private fun notifyProgress(ui: com.tiebapura.app.data.repository.AutoSignUi) {
        getSystemService(NotificationManager::class.java)
            .notify(PROGRESS_ID, buildProgressNotification(ui))
    }

    private fun notifyResult(ui: com.tiebapura.app.data.repository.AutoSignUi) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.cancel(PROGRESS_ID)
        manager.notify(
            RESULT_ID,
            NotificationCompat.Builder(this, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_stat_auto_sign)
                .setContentTitle(ui.resultTitle)
                .setContentText(ui.resultMessage)
                .setStyle(NotificationCompat.BigTextStyle().bigText(ui.resultMessage))
                .setAutoCancel(true)
                .setContentIntent(contentIntent())
                .build(),
        )
    }

    private companion object {
        const val CHANNEL_PROGRESS = "auto_sign_progress"
        const val CHANNEL_RESULT = "auto_sign_result"
        const val PROGRESS_ID = 1001
        const val RESULT_ID = 1002
    }
}
