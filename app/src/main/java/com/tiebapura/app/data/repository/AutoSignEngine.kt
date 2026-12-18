package com.tiebapura.app.data.repository

import com.tiebapura.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class AutoSignStage(val ord: Int) {
    /** 拉取关注吧列表 */
    Preparing(0),
    /** 官方一键签到（批量） */
    Official(1),
    /** 逐吧签到 */
    Signing(2),
}

/** 签到过程中的进度快照（UI 每步回调刷新） */
data class AutoSignProgress(
    val stage: AutoSignStage = AutoSignStage.Preparing,
    /** 需要签到的吧总数（已排除今日已签到的吧） */
    val total: Int = 0,
    /** 已处理数量（官方一键签到完成数 + 逐吧已处理数） */
    val finished: Int = 0,
    val signed: Int = 0,
    val failed: Int = 0,
    /** 当前正在签到的吧名（官方批量阶段为空串） */
    val forumName: String = "",
    /** 阶段说明文案（官方一键签到提示等） */
    val note: String = "",
)

/** 一键签到结果 */
data class AutoSignResult(
    val total: Int,
    val signed: Int,
    val failed: Int,
    /** 今日已签到、无需处理的吧数 */
    val alreadySigned: Int,
    /** 本次签到成功的吧名（供列表就地打勾，免一次整表刷新） */
    val signedForumNames: List<String>,
    val cancelled: Boolean,
    val officialUsed: Boolean,
    val message: String,
)

/**
 * 一键签到引擎（1:1 移植鸿蒙 `AutoSignManager.signAll`，对齐贴吧 Lite）：
 *
 * 流程：拉全量关注吧 →（可选）官方一键签到批量处理 →「未完成」的吧逐吧签到兜底。
 * · 慢速模式：逐吧签到间隔随机 3.5~8 秒（普通模式固定 2 秒），降低被风控概率；
 * · 官方一键签到：先用 msign 批量签，减少逐吧数量；
 * · 支持取消（间隔期间可中断，已签成功的结果照常返回）。
 *
 * 今日已签过滤：服务端 isSign **之外**再用 ForumSignStore 本地记录兜底——
 * 关注列表接口的 is_sign 可能滞后（刚签完立即拉取仍为未签），本地记录是权威来源。
 */
class AutoSignEngine(
    private val slowMode: () -> Boolean,
    private val useOfficial: () -> Boolean,
) {
    private val signRepo = ForumSignRepository()
    private val followRepo = FollowForumRepository()

    private var running = false

    @Volatile
    private var cancelled = false

    fun isRunning(): Boolean = running

    /** 取消签到：当前请求返回后停止后续吧，已签成功的结果照常返回 */
    fun cancel() {
        cancelled = true
    }

    /** 逐吧间隔：慢速随机 3.5~8s，普通固定 2s（对齐贴吧 Lite） */
    private fun intervalMs(): Int =
        if (slowMode()) 3500 + Random.nextInt(4500) else 2000

    /** 可中断的等待：切成 200ms 小片，取消后立刻继续 */
    private suspend fun cancellableDelay(ms: Int) {
        var waited = 0
        while (waited < ms && !cancelled) {
            val step = minOf(200, ms - waited)
            delay(step.toLong())
            waited += step
        }
    }

    suspend fun signAll(
        onProgress: (AutoSignProgress) -> Unit,
        cachedForums: List<FollowForum> = emptyList(),
    ): AutoSignResult {
        if (running) throw IllegalStateException("正在签到中，请稍候")
        running = true
        cancelled = false
        try {
            onProgress(
                AutoSignProgress(
                    stage = AutoSignStage.Preparing,
                    note = "正在获取关注的吧…",
                ),
            )
            val forums: List<FollowForum> = try {
                followRepo.fetchAll()
            } catch (e: Exception) {
                if (cachedForums.isEmpty()) {
                    throw IllegalStateException(e.message ?: "获取关注的吧失败")
                }
                // 拉取失败但有本地已加载列表：按其继续签到（今日已签到的吧本就会被跳过）
                cachedForums
            }

            val signedToday = ForumSignStore.loadSignedTodaySet()
            val pending = ArrayList<FollowForum>()
            var alreadySigned = 0
            for (forum in forums) {
                if (forum.isSign || forum.forumName in signedToday) {
                    alreadySigned++
                    continue
                }
                if (forum.forumName.isEmpty()) continue
                pending.add(forum)
            }
            val total = pending.size
            if (total == 0) {
                return AutoSignResult(
                    total = 0, signed = 0, failed = 0, alreadySigned = alreadySigned,
                    signedForumNames = emptyList(), cancelled = false, officialUsed = false,
                    message = if (forums.isEmpty()) "还没有关注的吧" else "关注的吧今天都已签到",
                )
            }

            val signedNames = ArrayList<String>()
            var signed = 0
            var failed = 0
            var officialUsed = false
            var remaining: List<FollowForum> = pending

            // 1) 官方一键签到：先让服务端批量处理，减少后续逐吧签到的数量
            if (useOfficial()) {
                officialUsed = true
                onProgress(
                    AutoSignProgress(
                        stage = AutoSignStage.Official,
                        total = total,
                        note = "官方一键签到中…",
                    ),
                )
                val ids = pending.mapNotNull { f -> f.forumId.takeIf { it.isNotEmpty() } }
                val doneIds = runCatching { signRepo.signOfficial(ids) }.getOrDefault(emptyList())
                val doneSet = doneIds.toSet()
                /** 官方批量签到成功的吧名（服务端不返回连续天数，统一按 1 天落盘） */
                val officialSigned = ArrayList<String>()
                remaining = pending.filter { f ->
                    if (f.forumId in doneSet) {
                        signed++
                        signedNames.add(f.forumName)
                        officialSigned.add(f.forumName)
                        false
                    } else {
                        true
                    }
                }
                ForumSignStore.saveSignDaysBatch(officialSigned, 1)
                onProgress(
                    AutoSignProgress(
                        stage = AutoSignStage.Signing,
                        total = total,
                        finished = signed,
                        signed = signed,
                        note = if (signed > 0) "官方一键签到完成 $signed 个吧"
                        else "官方一键签到未生效，改为逐吧签到",
                    ),
                )
            }

            // 2) 逐吧签到兜底（官方批量未覆盖/失败/关闭官方签到时的全部吧）
            for ((i, forum) in remaining.withIndex()) {
                if (cancelled) break
                onProgress(
                    AutoSignProgress(
                        stage = AutoSignStage.Signing,
                        total = total,
                        finished = signed + failed,
                        signed = signed,
                        failed = failed,
                        forumName = forum.forumName,
                    ),
                )
                try {
                    val signResult = signRepo.sign(forum.forumName, forum.forumId)
                    signed++
                    signedNames.add(forum.forumName)
                    ForumSignStore.saveSignDays(forum.forumName, signResult.signDays)
                } catch (e: Exception) {
                    failed++
                }
                // 每个吧签到完成后等待固定/随机间隔（慢速模式更久）；最后一个无需再等
                if (i < remaining.size - 1 && !cancelled) {
                    cancellableDelay(intervalMs())
                }
            }

            var message = "已签到 $signed 个吧"
            if (failed > 0) message += "，$failed 个失败"
            if (alreadySigned > 0) message += "（另有 $alreadySigned 个今日已签到）"
            if (cancelled) message = "已停止：$message"
            return AutoSignResult(
                total = total,
                signed = signed,
                failed = failed,
                alreadySigned = alreadySigned,
                signedForumNames = signedNames,
                cancelled = cancelled,
                officialUsed = officialUsed,
                message = message,
            )
        } finally {
            running = false
        }
    }
}

/** 浮层 UI 状态（进程级：Tab 卸载/浮层收起后引擎继续跑，重开浮层即见当前进度/结果） */
data class AutoSignUi(
    val show: Boolean = false,
    val running: Boolean = false,
    val progress: AutoSignProgress = AutoSignProgress(),
    val resultMessage: String = "",
    /** 结果通知标题（一键签到完成 / 已停止 / 失败），随 F-041 前台服务通知用 */
    val resultTitle: String = "",
    /** 每次出结果自增，供页面按 token 合并签到结果（就地打勾） */
    val resultToken: Long = 0,
    val signedNames: List<String> = emptyList(),
)

/**
 * 一键签到进程级控制器：
 * · 引擎跑在自建 scope（不随组合销毁）——「后台签到」（收起浮层继续跑）与 Tab 卸载都不打断；
 * · UI 状态走 StateFlow，浮层重开即接上当前进度（鸿蒙「再点一次即重新打开进度浮层查看」同语义）。
 * · 通知推送（完成后系统通知）随 F-041 前台服务在下一批接入。
 */
object AutoSignController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = AutoSignEngine(
        slowMode = { SettingsStore.autoSignSlowMode() },
        useOfficial = { SettingsStore.autoSignUseOfficial() },
    )

    private val _ui = MutableStateFlow(AutoSignUi())
    val ui: StateFlow<AutoSignUi> = _ui

    fun isRunning(): Boolean = engine.isRunning()

    /**
     * 启动一键签到。已在跑时仅重新打开浮层查看进度（不重复启动）。
     * @param cachedForums 页面已加载的关注吧快照（全量拉取失败时的兜底）
     */
    fun start(cachedForums: List<FollowForum>) {
        if (engine.isRunning()) {
            _ui.value = _ui.value.copy(show = true)
            return
        }
        _ui.value = AutoSignUi(show = true, running = true)
        scope.launch {
            val result = try {
                engine.signAll(
                    onProgress = { p -> _ui.value = _ui.value.copy(progress = p) },
                    cachedForums = cachedForums,
                )
            } catch (e: Exception) {
                // 整体失败：出结果态时以失败标题走通知与浮层
                _ui.value = _ui.value.copy(
                    running = false,
                    resultMessage = e.message ?: "签到失败，请稍后重试",
                    resultTitle = "一键签到失败",
                    resultToken = _ui.value.resultToken + 1,
                )
                return@launch
            }
            _ui.value = AutoSignUi(
                show = true,
                running = false,
                resultMessage = result.message,
                resultTitle = if (result.message.startsWith("已停止")) "一键签到已停止" else "一键签到完成",
                resultToken = _ui.value.resultToken + 1,
                signedNames = result.signedForumNames,
            )
        }
    }

    /** 停止签到（当前请求返回后中断；引擎保持 running 直到结果落地） */
    fun cancel() = engine.cancel()

    /** 关闭浮层（引擎不受影响） */
    fun dismiss() {
        _ui.value = _ui.value.copy(show = false)
    }

    /** 后台签到：收起浮层继续签到（完成后通知推送随 F-041 接入） */
    fun background() {
        _ui.value = _ui.value.copy(show = false)
    }
}
