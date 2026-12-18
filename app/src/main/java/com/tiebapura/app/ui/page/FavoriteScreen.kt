package com.tiebapura.app.ui.page

import android.content.Context
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import com.tiebapura.app.ui.component.TpPullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.tiebapura.app.data.SettingsStore
import com.tiebapura.app.data.auth.AuthManager
import com.tiebapura.app.data.repository.CATEGORY_ALL_ID
import com.tiebapura.app.data.repository.CATEGORY_DEFAULT_ID
import com.tiebapura.app.data.repository.CategoryMapping
import com.tiebapura.app.data.repository.FavoriteAvatarRepository
import com.tiebapura.app.data.repository.FavoriteCache
import com.tiebapura.app.data.repository.FavoriteStore
import com.tiebapura.app.data.repository.FavoriteThread
import com.tiebapura.app.data.repository.FavCategory
import com.tiebapura.app.data.repository.FavSortMode
import com.tiebapura.app.data.repository.PinRecord
import com.tiebapura.app.data.repository.SyncMeta
import com.tiebapura.app.data.repository.ThreadstoreRepository
import com.tiebapura.app.data.repository.UserInfoRepository
import com.tiebapura.app.ui.PageShell
import com.tiebapura.app.ui.component.AvatarPlaceholder
import com.tiebapura.app.ui.component.TpAsyncImage
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.ProgressiveTopBarMaterial
import com.tiebapura.app.ui.theme.Radius
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.immersiveBlockWhenHidden
import com.tiebapura.app.ui.theme.immersiveChromeSink
import com.tiebapura.app.ui.theme.immersiveScrollConnection
import com.tiebapura.app.ui.theme.materialProgressOf
import com.tiebapura.app.ui.theme.rememberFormFactor
import com.tiebapura.app.ui.theme.rememberImmersiveRead
import com.tiebapura.app.ui.theme.rememberMaterialProgress
import com.tiebapura.app.ui.theme.tpClickable
import com.tiebapura.app.ui.theme.tpClickableCard
import com.tiebapura.app.ui.theme.tpCombinedClickable
import com.tiebapura.app.ui.util.ShareUtil
import com.tiebapura.app.common.Pinyin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class FavLoadState { Loading, Success, Empty, Error }

private data class FolderItem(
    val forumName: String,
    val count: Int,
    val pinned: Boolean,
    val pinnedAt: Long,
)

private data class PinConfirm(val forumName: String, val targetPin: Boolean)

private data class FavConfirmData(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val danger: Boolean = false,
)

private data class PostItem(val thread: FavoriteThread, val pinned: Boolean)

private const val FAV_PAGE_SIZE = 20
private const val FAV_SYNC_COOL_MS = 30 * 60 * 1000L
private const val FAV_FULL_SYNC_INTERVAL_MS = 24 * 60 * 60 * 1000L
private const val FAV_SYNC_PAGE_DELAY_MS = 300L
private const val FAV_SYNC_MAX_PAGES = 100
private const val FAV_SYNC_FLUSH_STEP = 20
private const val FAV_ENTER_REFRESH_MIN_GAP_MS = 3000L

/**
 * 收藏页（M3 片 1：数据层 + 页面壳）。
 *
 * 已落地：
 * - 秒开：本地缓存非空直接渲染 + 冷却内后台同步（30min 冷却 / 24h 全量校正 / 增量无差异零副作用 / 全量串行翻页）；
 * - 顶栏五形态 + 根态双行胶囊（吧分类 / 自定义分类，规范 F1 对向平移 320/420 双锁）；
 * - 空态 / 骨架（接力式：骨架 180 退场 → 内容上浮淡入 240）/ SyncHintRow；
 * - 返回键逐级回退（搜索 → 编辑 → 子页 → 根放行）；会话保持（滚动位置与数据快照跨 Tab 恢复）；
 * - 进入/重复点收藏 Tab 无感刷新（enterTick，3s 节流：本地缓存回流 + 云端首页增量）。
 *
 * 后续片：片 2 吧分类链（收纳夹卡/置顶/子页/分页/搜索）；片 3 自定义分类链；片 4 编辑态/排序/拖拽/沉浸；片 5 备份。
 */
@Composable
fun FavoriteScreen(
    onOpenLogin: () -> Unit = {},
    onOpenThread: (ThreadOpenTarget) -> Unit = {},
    onBackdropCreated: ((com.kyant.backdrop.Backdrop) -> Unit)? = null,
    onEditingChanged: (Boolean) -> Unit = {},
    onImmersiveChanged: (Boolean) -> Unit = {},
    authRevision: Int = 0,
    enterTick: Int = 0,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val repo = remember { ThreadstoreRepository() }
    val userInfoRepo = remember { UserInfoRepository() }
    val avatarRepo = remember { FavoriteAvatarRepository() }

    // 列数（统一形态判定：窄窗 1；阔直屏竖 1 横 3；平板/大折叠竖 2 横 3；列数调整仅大屏生效）
    val form = rememberFormFactor()
    val screenWidth = form.windowWidthDp
    val isLandscape = form.isLandscape
    val columns = remember(form) { form.listColumns(SettingsStore.columnModeOverride()) }

    // FavoriteStore / FavoriteCache 已在 TiebaApp.onCreate 初始化（M5 B0）
    val loggedInInit = AuthManager.isLoggedIn
    val initAccount = if (loggedInInit) AuthManager.userId else ""

    // 换号 / 首次进入：清空上一账号会话（在读取会话字段之前完成）
    remember {
        if (FavoriteSession.accountId != initAccount) FavoriteSession.reset(initAccount)
        true
    }

    var accountId by remember { mutableStateOf(initAccount) }

    // ---- 状态 ----
    var categoryTab by remember { mutableStateOf(FavoriteSession.categoryTab) }
    var selectedForum by remember { mutableStateOf(FavoriteSession.selectedForum) }
    var selectedCategoryId by remember { mutableStateOf(FavoriteSession.selectedCategoryId) }
    var threads by remember { mutableStateOf(FavoriteSession.threads ?: emptyList()) }
    var categories by remember { mutableStateOf(FavoriteSession.categories) }
    var mappings by remember { mutableStateOf(FavoriteSession.mappings) }
    var pinnedFolders by remember { mutableStateOf(FavoriteSession.pinnedFolders) }
    var pinnedThreads by remember { mutableStateOf(FavoriteSession.pinnedThreads) }
    var sortMode by remember { mutableStateOf(FavoriteSession.sortMode) }
    var sortBaseline by remember { mutableStateOf<FavSortMode?>(null) }
    var collectTimes by remember { mutableStateOf(FavoriteSession.collectTimes) }
    var threadOrders by remember { mutableStateOf(FavoriteSession.threadOrders) }
    var loadState by remember {
        mutableStateOf(
            when {
                !loggedInInit -> FavLoadState.Empty
                FavoriteSession.threads != null ->
                    if (FavoriteSession.threads!!.isNotEmpty()) FavLoadState.Success else FavLoadState.Empty
                else -> FavLoadState.Loading
            },
        )
    }
    var errorMsg by remember { mutableStateOf("") }
    var notLoggedIn by remember { mutableStateOf(!loggedInInit) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var syncRunning by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(true) }
    var localCacheEmpty by remember { mutableStateOf(false) }
    var syncMeta by remember { mutableStateOf(SyncMeta()) }
    var lastEnterRefreshAt by remember { mutableStateOf(0L) }
    var lastLoadMoreAt by remember { mutableStateOf(0L) }
    var loadToken by remember { mutableStateOf(0) }
    var loadedOnce by remember { mutableStateOf(FavoriteSession.threads != null) }
    var pinConfirm by remember { mutableStateOf<PinConfirm?>(null) }

    var editMode by remember { mutableStateOf(false) }
    var selectedTids by remember { mutableStateOf(emptyList<String>()) }
    var searchMode by remember { mutableStateOf(false) }
    var searchKeyword by remember { mutableStateOf("") }

    // 片 3：自定义分类输入 / 管理弹窗 / 删除确认 / 移入面板
    var categoryInputVisible by remember { mutableStateOf(false) }
    var categoryInputValue by remember { mutableStateOf("") }
    var manageCategory by remember { mutableStateOf<FavCategory?>(null) }
    var manageRenaming by remember { mutableStateOf(false) }
    var manageInputValue by remember { mutableStateOf("") }
    var deleteConfirmCategory by remember { mutableStateOf<FavCategory?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMovePanel by remember { mutableStateOf(false) }
    var movePanelTids by remember { mutableStateOf(emptyList<String>()) }
    var moveChecked by remember { mutableStateOf(emptyList<String>()) }
    var moveQuery by remember { mutableStateOf("") }
    var pickerCreating by remember { mutableStateOf(false) }
    var pickerNewName by remember { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSortPanel by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showExportConfirm by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }

    // 收藏夹吧头像：吧名 → 归一化头像 URL（持久缓存秒出，缺的后台并发 2 解析）
    var avatarUrls by remember { mutableStateOf(FavoriteCache.loadAvatarUrls()) }
    val avatarRequested = remember { HashSet<String>() }

    // F1 对向平移过场状态
    var prevTab by remember { mutableStateOf(-1) }
    var animLock by remember { mutableStateOf(false) }
    var inPct by remember { mutableStateOf(0f) }
    var outPct by remember { mutableStateOf(0f) }

    val folderListState = rememberLazyListState(
        FavoriteSession.folderScrollIndex,
        FavoriteSession.folderScrollOffset,
    )
    val categoryListState = rememberLazyListState(
        FavoriteSession.categoryScrollIndex,
        FavoriteSession.categoryScrollOffset,
    )
    val forumListState = rememberLazyListState(
        FavoriteSession.forumScrollIndex,
        FavoriteSession.forumScrollOffset,
    )
    val categoryThreadListState = rememberLazyListState(
        FavoriteSession.categoryThreadScrollIndex,
        FavoriteSession.categoryThreadScrollOffset,
    )
    val searchListState = rememberLazyListState()
    val folderGridState = rememberLazyGridState(
        FavoriteSession.folderScrollIndex,
        FavoriteSession.folderScrollOffset,
    )
    val categoryGridState = rememberLazyGridState(
        FavoriteSession.categoryScrollIndex,
        FavoriteSession.categoryScrollOffset,
    )
    val forumWideGridState = rememberLazyStaggeredGridState()
    val categoryWideGridState = rememberLazyStaggeredGridState()
    val searchWideGridState = rememberLazyStaggeredGridState()

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun exitEdit() {
        editMode = false
        selectedTids = emptyList()
    }

    /** 换号/登出/自愈拿到 uid 后：清会话与页内状态，回根视图 */
    fun resetFavState(uid: String) {
        FavoriteSession.reset(uid)
        accountId = uid
        categoryTab = 0
        selectedForum = ""
        selectedCategoryId = ""
        threads = emptyList()
        categories = emptyList()
        mappings = emptyList()
        pinnedFolders = emptyList()
        pinnedThreads = emptyList()
        sortMode = FavSortMode.TIME_DESC
        sortBaseline = null
        collectTimes = emptyMap()
        editMode = false
        selectedTids = emptyList()
        searchMode = false
        searchKeyword = ""
        errorMsg = ""
        pinConfirm = null
        categoryInputVisible = false
        categoryInputValue = ""
        manageCategory = null
        manageRenaming = false
        manageInputValue = ""
        deleteConfirmCategory = null
        showDeleteConfirm = false
        showMovePanel = false
        movePanelTids = emptyList()
        moveChecked = emptyList()
        moveQuery = ""
        pickerCreating = false
        pickerNewName = ""
        threadOrders = emptyMap()
        showSortMenu = false
        showSortPanel = false
        showBackupDialog = false
        showExportConfirm = false
        backupBusy = false
        prevTab = -1
        inPct = 0f
        outPct = 0f
        animLock = false
    }

    // ---- 纯数据辅助 ----

    fun mergeByTid(items: List<FavoriteThread>): List<FavoriteThread> {
        val map = LinkedHashMap<String, FavoriteThread>()
        for (t in items) {
            if (t.accountId.isNotEmpty() && t.accountId != accountId) continue
            val key = t.tid.trim()
            if (key.isEmpty()) continue
            map[key] = t
        }
        return map.values.toList()
    }

    fun cloudDiffersFromLocal(cloud: List<FavoriteThread>): Boolean {
        val map = threads.associateBy { it.tid }
        for (c in cloud) {
            val cur = map[c.tid] ?: return true
            if (cur.title != c.title || cur.author != c.author || cur.forumName != c.forumName ||
                cur.abstractText != c.abstractText || cur.replyNum != c.replyNum || cur.createTime != c.createTime
            ) {
                return true
            }
        }
        return false
    }

    fun markSyncTime(at: Long) {
        syncMeta = syncMeta.copy(lastNetAt = at)
        FavoriteCache.saveMeta(accountId, syncMeta)
    }

    fun cleanupPins() {
        val validTids = threads.map { it.tid }.toHashSet()
        val validThreads = pinnedThreads.filter { it.id in validTids }
        if (validThreads.size != pinnedThreads.size) {
            pinnedThreads = validThreads
            FavoriteStore.savePinnedThreads(accountId, validThreads)
        }
        val names = threads.map { it.forumName }.toHashSet()
        val validFolders = pinnedFolders.filter { it.id in names }
        if (validFolders.size != pinnedFolders.size) {
            pinnedFolders = validFolders
            FavoriteStore.savePinnedFolders(accountId, validFolders)
        }
    }

    fun cleanupAfterFullSync() {
        val valid = threads.map { it.tid }.toHashSet()
        val orphanIds = mappings.map { it.tid }.filter { it !in valid }.distinct()
        if (orphanIds.isNotEmpty()) {
            mappings = FavoriteStore.removeMappingsByTids(accountId, orphanIds)
        }
        cleanupPins()
    }

    // ---- 同步 ----

    suspend fun fetchPage(offset: Int, isFirst: Boolean) {
        if (isFirst) loadToken++
        val myToken = loadToken
        val cloud = repo.fetchPage(accountId, offset, FAV_PAGE_SIZE)
        if (myToken != loadToken) return
        var base: List<FavoriteThread> = emptyList()
        if (isFirst) {
            val cached = FavoriteCache.loadThreads(accountId)
            localCacheEmpty = cached.isNullOrEmpty()
            base = cached ?: emptyList()
        }
        threads = if (isFirst) mergeByTid(base + cloud) else mergeByTid(threads + cloud)
        FavoriteCache.saveThreads(accountId, threads)
        hasMore = cloud.size >= FAV_PAGE_SIZE
    }

    suspend fun syncIncremental() {
        if (loading || loadingMore || syncRunning) return
        syncRunning = true
        val started = System.currentTimeMillis()
        try {
            val cloud = repo.fetchPage(accountId, 0, FAV_PAGE_SIZE)
            if (cloud.isNotEmpty() && cloudDiffersFromLocal(cloud)) {
                threads = mergeByTid(threads + cloud)
                FavoriteCache.saveThreads(accountId, threads)
            }
            markSyncTime(started)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 静默：本地内容不受影响
            markSyncTime(started)
        } finally {
            syncRunning = false
        }
    }

    suspend fun startFullSync() {
        if (loading || loadingMore || syncRunning || syncing) return
        syncRunning = true
        syncing = true
        val started = System.currentTimeMillis()
        val collected = ArrayList<FavoriteThread>()
        var full = false
        var cleanRun = true
        var cancelled = false
        try {
            var offset = 0
            var pages = 0
            while (pages < FAV_SYNC_MAX_PAGES) {
                if (loading || loadingMore || refreshing) {
                    cleanRun = false // 用户下拉/触底：让位（只合并，不全量剔除）
                    break
                }
                val page = repo.fetchPage(accountId, offset, FAV_PAGE_SIZE)
                if (page.isEmpty()) {
                    full = true
                    break
                }
                for (p in page) if (p.tid.trim().isNotEmpty()) collected.add(p)
                offset += page.size
                pages++
                if (page.size < FAV_PAGE_SIZE) {
                    full = true
                    break
                }
                if (pages % FAV_SYNC_FLUSH_STEP == 0) {
                    // 阶段落盘：合并写缓存但不重建
                    threads = mergeByTid(collected + threads)
                    FavoriteCache.saveThreads(accountId, threads)
                }
                delay(FAV_SYNC_PAGE_DELAY_MS)
            }
            if (full && cleanRun) {
                // 全量完整：以云为准剔除本地已取消收藏的幽灵帖
                val cloudSet = collected.map { it.tid.trim() }.toHashSet()
                threads = mergeByTid(collected + threads).filter { it.tid.trim() in cloudSet }
            } else {
                threads = mergeByTid(collected + threads)
            }
            FavoriteCache.saveThreads(accountId, threads)
            if (full && cleanRun) {
                cleanupAfterFullSync()
                syncMeta = syncMeta.copy(fullAt = System.currentTimeMillis())
                FavoriteCache.saveMeta(accountId, syncMeta)
            }
        } catch (e: CancellationException) {
            cancelled = true
            if (collected.isNotEmpty()) {
                runCatching { FavoriteCache.saveThreads(accountId, mergeByTid(collected + threads)) }
            }
            throw e
        } catch (e: Exception) {
            // 失败静默：保留已拉部分
            runCatching {
                if (collected.isNotEmpty()) {
                    threads = mergeByTid(collected + threads)
                    FavoriteCache.saveThreads(accountId, threads)
                }
            }
        } finally {
            if (!cancelled) markSyncTime(started)
            syncing = false
            syncRunning = false
        }
    }

    fun launchNetSync() {
        if (localCacheEmpty) {
            scope.launch { startFullSync() }
            return
        }
        val now = System.currentTimeMillis()
        if (now - syncMeta.lastNetAt < FAV_SYNC_COOL_MS) return
        if (now - syncMeta.fullAt > FAV_FULL_SYNC_INTERVAL_MS) {
            scope.launch { startFullSync() }
        } else {
            scope.launch { syncIncremental() }
        }
    }

    fun showCachedIfAny(): Boolean {
        val cached = FavoriteCache.loadThreads(accountId)
        if (cached.isNullOrEmpty()) {
            localCacheEmpty = true
            return false
        }
        localCacheEmpty = false
        threads = mergeByTid(cached + threads)
        loadState = if (threads.isNotEmpty()) FavLoadState.Success else FavLoadState.Empty
        return true
    }

    fun refreshFromCache() {
        val cached = FavoriteCache.loadThreads(accountId) ?: return
        if (cached.isEmpty()) return
        val old = threads
        val oldSet = old.map { it.tid }.toHashSet()
        val cachedSet = cached.map { it.tid }.toHashSet()
        val merged = mergeByTid(cached + old)
        var changed = merged.size != old.size
        if (!changed) {
            for (c in cached) if (c.tid !in oldSet) {
                changed = true
                break
            }
        }
        if (!changed) {
            for (t in old) if (t.tid !in cachedSet) {
                changed = true
                break
            }
        }
        if (!changed) return
        threads = merged
        val removed = oldSet.filter { it !in cachedSet }
        if (removed.isNotEmpty()) {
            mappings = FavoriteStore.removeMappingsByTids(accountId, removed)
            cleanupPins()
        }
    }

    suspend fun loadAll() {
        if (!AuthManager.isLoggedIn) {
            notLoggedIn = true
            loadState = FavLoadState.Empty
            return
        }
        notLoggedIn = false
        // 老版本登录只落 Cookie 未落 uid：自动解析当前账号资料自愈（对齐上游 Login.finishLogin → fetchUserInfo）
        var uid = AuthManager.userId
        if (uid.isEmpty()) {
            val info = runCatching { userInfoRepo.fetchSelf() }.getOrNull()
            if (info != null && info.userId.isNotEmpty()) {
                AuthManager.userId = info.userId
                if (info.name.isNotEmpty()) AuthManager.userName = info.name
                if (info.avatar.isNotEmpty()) AuthManager.avatar = info.avatar
                uid = info.userId
            }
        }
        if (uid.isEmpty()) {
            if (threads.isEmpty()) {
                errorMsg = "获取账号信息失败，请检查网络后重试"
                loadState = FavLoadState.Error
            }
            return
        }
        if (uid != accountId) resetFavState(uid)
        if (threads.isEmpty()) loadState = FavLoadState.Loading
        loading = true
        try {
            syncMeta = FavoriteCache.loadMeta(accountId)
            pinnedFolders = FavoriteStore.loadPinnedFolders(accountId)
            pinnedThreads = FavoriteStore.loadPinnedThreads(accountId)
            categories = FavoriteStore.loadCategories(accountId)
            mappings = FavoriteStore.loadMappings(accountId)
            sortMode = FavoriteStore.loadSortMode(accountId)
            sortBaseline = sortMode
            collectTimes = FavoriteStore.loadCollectTimes(accountId)
            threadOrders = FavoriteStore.loadThreadOrders(accountId)
            if (showCachedIfAny()) {
                loading = false
                loadedOnce = true
                launchNetSync()
                return
            }
            fetchPage(0, true)
            loadState = if (threads.isNotEmpty()) FavLoadState.Success else FavLoadState.Empty
            loadedOnce = true
            // 缓存为空（重装/首装）：进入后自动后台全量预热
            if (localCacheEmpty) launchNetSync()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (threads.isEmpty()) {
                errorMsg = e.message?.takeIf { it.isNotBlank() } ?: "收藏加载失败，请稍后重试"
                loadState = FavLoadState.Error
            } else {
                // 已有会话内容：失败不打扰，保持现状
                loadState = FavLoadState.Success
            }
        } finally {
            loading = false
        }
    }

    suspend fun silentRefresh() {
        if (accountId.isEmpty()) return
        if (loading || loadingMore || syncRunning || syncing) return
        val now = System.currentTimeMillis()
        if (now - lastEnterRefreshAt < FAV_ENTER_REFRESH_MIN_GAP_MS) return
        lastEnterRefreshAt = now
        if (threads.isEmpty()) {
            loadAll()
            return
        }
        runCatching { refreshFromCache() }
        if (accountId.isEmpty()) return
        syncIncremental()
    }

    suspend fun loadMore(silent: Boolean = false) {
        if (loading || loadingMore || !hasMore || accountId.isEmpty()) return
        // 冷却 800ms：内容不足一屏时触底会立刻反复触发
        val now = System.currentTimeMillis()
        if (now - lastLoadMoreAt < 800L) return
        lastLoadMoreAt = now
        loadingMore = true
        try {
            fetchPage(threads.size, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!silent) toast("更多收藏加载失败，请稍后重试")
        } finally {
            loadingMore = false
        }
    }

    fun handleRefresh() {
        if (refreshing) return
        exitEdit()
        refreshing = true
        scope.launch {
            try {
                fetchPage(0, true)
                cleanupPins()
                markSyncTime(System.currentTimeMillis())
                toast("刷新成功")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("刷新失败，请稍后重试")
            } finally {
                refreshing = false
            }
        }
    }

    fun openForum(folder: FolderItem) {
        if (editMode) exitEdit()
        selectedForum = folder.forumName
        FavoriteSession.selectedForum = folder.forumName
        scope.launch { forumListState.scrollToItem(0) }
    }

    fun openThreadItem(t: FavoriteThread) {
        val tidNum = t.tid.toLongOrNull()
        if (tidNum != null && tidNum > 0) {
            onOpenThread(ThreadOpenTarget(tidNum, t.forumName))
        } else {
            toast("帖子信息暂不可用")
        }
    }

    fun shareThreadItem(t: FavoriteThread) {
        val tidNum = t.tid.toLongOrNull()
        if (tidNum != null && tidNum > 0) {
            ShareUtil.shareThread(context, tidNum, t.title, t.forumName)
        } else {
            toast("无法分享该帖子")
        }
    }

    fun requestPinFolder(folder: FolderItem) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        pinConfirm = PinConfirm(folder.forumName, !folder.pinned)
    }

    fun confirmPin() {
        val target = pinConfirm ?: return
        pinConfirm = null
        pinnedFolders = FavoriteStore.setFolderPinned(accountId, target.forumName, target.targetPin)
        toast(if (target.targetPin) "已置顶「${target.forumName}」" else "已取消置顶「${target.forumName}」")
    }

    // ---- 排序 / 拖拽（片 4）----

    /** 切换排序后回到列表顶部（否则会停在原滚动位置，看到的是新顺序下的中段内容） */
    fun scrollActiveListToTop() {
        val list: LazyListState? = when {
            searchMode -> if (columns > 1) null else searchListState
            selectedCategoryId.isNotEmpty() -> if (columns > 1) null else categoryThreadListState
            selectedForum.isNotEmpty() -> if (columns > 1) null else forumListState
            categoryTab == 1 -> if (columns > 1) null else categoryListState
            else -> if (columns > 1) null else folderListState
        }
        val grid: LazyGridState? = when {
            searchMode -> null
            selectedCategoryId.isNotEmpty() -> null
            selectedForum.isNotEmpty() -> null
            categoryTab == 1 -> if (columns > 1) categoryGridState else null
            else -> if (columns > 1) folderGridState else null
        }
        val staggered: LazyStaggeredGridState? = when {
            searchMode -> if (columns > 1) searchWideGridState else null
            selectedCategoryId.isNotEmpty() -> if (columns > 1) categoryWideGridState else null
            selectedForum.isNotEmpty() -> if (columns > 1) forumWideGridState else null
            else -> null
        }
        // ① 非挂起请求：下一次测量即生效（不依赖滚动互斥锁，最稳）
        list?.requestScrollToItem(0)
        grid?.requestScrollToItem(0)
        staggered?.requestScrollToItem(0)
        // ② 兜底：数据重排布局后再强制一次（防被重排后的测量回滚）
        scope.launch {
            withFrameNanos { }
            list?.scrollToItem(0)
            grid?.scrollToItem(0)
            staggered?.scrollToItem(0)
        }
    }

    fun openSortPanel() {
        showSortMenu = false
        sortMode = FavSortMode.CUSTOM
        FavoriteStore.saveSortMode(accountId, FavSortMode.CUSTOM)
        scrollActiveListToTop()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        showSortPanel = true
    }

    fun applySortMode(mode: FavSortMode) {
        val disabled = mode == FavSortMode.CUSTOM && categoryTab != 1
        if (disabled) {
            toast("自定义排序仅支持自定义分类")
            return
        }
        if (mode == FavSortMode.CUSTOM && columns > 1) {
            openSortPanel()
            return
        }
        if (sortMode == mode) {
            showSortMenu = false
            return
        }
        sortMode = mode
        FavoriteStore.saveSortMode(accountId, mode)
        showSortMenu = false
        scrollActiveListToTop()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已切换为${mode.label}")
    }

    // 排序变化兜底回顶：仅在「读库基线」之后发生的用户切换才执行（首屏读库/切 Tab 恢复位置不受影响）
    LaunchedEffect(sortMode) {
        val base = sortBaseline
        if (base != null && base != sortMode) {
            sortBaseline = sortMode
            scrollActiveListToTop()
        }
    }

    fun persistCategoryOrder(ordered: List<FavCategory>) {
        val switched = sortMode != FavSortMode.CUSTOM
        if (switched) {
            sortMode = FavSortMode.CUSTOM
            FavoriteStore.saveSortMode(accountId, FavSortMode.CUSTOM)
        }
        categories = FavoriteStore.reorderCategories(accountId, ordered)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast(if (switched) "已切换为自定义排序，顺序已更新" else "顺序已更新")
    }

    fun persistThreadOrder(orderedTids: List<String>) {
        if (selectedCategoryId.isEmpty()) return
        FavoriteStore.saveThreadOrder(accountId, selectedCategoryId, orderedTids)
        threadOrders = FavoriteStore.loadThreadOrders(accountId)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("顺序已更新")
    }

    // ---- 分类备份（片 5：导出 / 导入）----

    fun buildBackupJson(): String {
        val folders = FavoriteStore.buildBackupFolders(accountId) { tid ->
            threads.firstOrNull { it.tid == tid }?.pid.orEmpty()
        }
        val root = JSONObject()
        root.put("app", "TiebaPura")
        root.put("version", 1)
        root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date()))
        val arr = JSONArray()
        for (f in folders) {
            val fo = JSONObject()
            fo.put("id", f.id)
            fo.put("name", f.name)
            fo.put("cover", f.cover)
            fo.put("createdAt", f.createdAt)
            val ta = JSONArray()
            for (t in f.threads) {
                val to = JSONObject()
                to.put("tid", t.tid)
                to.put("pid", t.pid)
                to.put("addedAt", t.addedAt)
                ta.put(to)
            }
            fo.put("threads", ta)
            arr.put(fo)
        }
        root.put("folders", arr)
        return root.toString(2)
    }

    suspend fun performExportToUri(uri: Uri) {
        try {
            val text = buildBackupJson()
            val out = context.contentResolver.openOutputStream(uri) ?: throw IOException("无法写入文件")
            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            toast("备份已导出")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("导出失败：${e.message ?: "未知错误"}")
        } finally {
            backupBusy = false
        }
    }

    suspend fun performImportFromUri(uri: Uri) {
        try {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: throw IOException("无法读取文件")
            val root = try {
                JSONObject(text)
            } catch (e: Exception) {
                toast("备份文件格式错误，无法解析")
                return
            }
            val app = root.optString("app", "")
            val version = root.opt("version")
            val foldersRaw = root.opt("folders")
            if (app != "TiebaPura" || !(version is Number && version.toInt() == 1) || foldersRaw !is JSONArray) {
                toast("备份文件版本不支持")
                return
            }
            val folders = (jsonToKotlin(foldersRaw) as? List<*>)?.map { entry ->
                (entry as? Map<*, *>)?.entries?.associate { (k, v) -> k.toString() to v } ?: emptyMap()
            } ?: emptyList()
            val importedTids = HashSet<String>()
            for (folder in folders) {
                val rawThreads = folder["threads"] as? List<*> ?: continue
                for (raw in rawThreads) {
                    val t = raw as? Map<*, *> ?: continue
                    val tid = (t["tid"] as? String)?.trim().orEmpty()
                    if (tid.isNotEmpty()) importedTids.add(tid)
                }
            }
            val summary = FavoriteStore.importBackup(accountId, folders) { tid ->
                threads.firstOrNull { it.tid == tid }?.forumName.orEmpty()
            }
            categories = FavoriteStore.loadCategories(accountId)
            mappings = FavoriteStore.loadMappings(accountId)
            val localTids = threads.mapTo(HashSet()) { it.tid }
            val missing = importedTids.count { it !in localTids }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            var msg = "成功导入 ${summary.added} 个新分类，合并 ${summary.merged} 个同名分类，跳过 ${summary.skipped} 条无效记录"
            if (missing > 0) msg += "；其中 $missing 条帖子暂不在收藏缓存，刷新收藏后可显示"
            toast(msg)
            scope.launch {
                runCatching { fetchPage(0, true) }
                runCatching { startFullSync() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("导入失败：${e.message ?: "未知错误"}")
        } finally {
            backupBusy = false
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            backupBusy = false
            toast("已取消导出")
        } else {
            scope.launch { performExportToUri(uri) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            backupBusy = false
        } else {
            scope.launch { performImportFromUri(uri) }
        }
    }

    fun fallbackExportToFilesDir() {
        scope.launch {
            try {
                val text = buildBackupJson()
                val file = File(context.filesDir, "tieba_favorite_backup_${System.currentTimeMillis()}.json")
                file.writeText(text, Charsets.UTF_8)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                toast("已导出到 ${file.absolutePath}")
            } catch (e: Exception) {
                toast("导出失败：${e.message ?: "未知错误"}")
            } finally {
                backupBusy = false
            }
        }
    }

    fun startExport() {
        if (backupBusy) return
        backupBusy = true
        showExportConfirm = false
        val fileName = "tieba_favorite_backup_${System.currentTimeMillis()}.json"
        val ok = runCatching { exportLauncher.launch(fileName) }.isSuccess
        if (!ok) {
            // 系统保存面板不可用：降级写应用私有目录
            fallbackExportToFilesDir()
        }
    }

    fun startImport() {
        if (backupBusy) return
        backupBusy = true
        showBackupDialog = false
        val ok = runCatching {
            importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }.isSuccess
        if (!ok) {
            backupBusy = false
            toast("无法打开文件选择器")
        }
    }

    fun enterEdit() {
        if (searchMode) {
            searchMode = false
            searchKeyword = ""
        }
        editMode = true
        selectedTids = emptyList()
    }

    fun enterEditFor(tid: String) {
        editMode = true
        selectedTids = listOf(tid)
    }

    fun toggleSelect(tid: String) {
        val next = selectedTids.toMutableList()
        if (next.contains(tid)) next.remove(tid) else next.add(tid)
        selectedTids = next
    }

    fun currentEditTids(): List<String> = when {
        selectedForum.isNotEmpty() ->
            buildForumThreads(threads, selectedForum, pinnedThreads, sortMode, collectTimes).map { it.thread.tid }
        selectedCategoryId.isNotEmpty() ->
            buildCategoryThreads(
                threads, selectedCategoryId, mappings, pinnedThreads, sortMode, collectTimes, threadOrders,
            ).map { it.thread.tid }
        else -> emptyList()
    }

    fun toggleSelectAll() {
        val all = currentEditTids()
        if (all.isEmpty()) return
        selectedTids = if (selectedTids.toSet().containsAll(all)) emptyList() else all
    }

    // ---- 自定义分类（片 3）----

    fun beginCreateCategory() {
        categoryInputVisible = true
        categoryInputValue = ""
    }

    fun closeCategoryInput() {
        categoryInputVisible = false
        categoryInputValue = ""
    }

    fun commitCategoryInput() {
        val name = categoryInputValue.trim()
        if (name.isEmpty()) {
            toast("请输入分类名称")
            return
        }
        if (name.length > 12) {
            toast("分类名称最多 12 个字")
            return
        }
        if (categories.any { it.name == name }) {
            toast("该分类已存在")
            return
        }
        categories = FavoriteStore.addCategory(accountId, name, "📁")
        closeCategoryInput()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已保存")
    }

    fun openManageCategory(cat: FavCategory) {
        manageCategory = cat
        manageRenaming = false
        manageInputValue = cat.name
    }

    fun closeManageCategory() {
        manageCategory = null
        manageRenaming = false
    }

    fun commitCategoryRename() {
        val cat = manageCategory ?: return
        val name = manageInputValue.trim()
        if (name.isEmpty()) {
            toast("请输入分类名称")
            return
        }
        if (name.length > 12) {
            toast("分类名称最多 12 个字")
            return
        }
        if (name == cat.name) {
            manageRenaming = false
            manageInputValue = cat.name
            return
        }
        if (categories.any { it.name == name && it.id != cat.id }) {
            toast("该分类已存在")
            return
        }
        val updated = FavoriteStore.renameCategory(accountId, cat.id, name)
        categories = updated
        manageCategory = updated.firstOrNull { it.id == cat.id }
        manageRenaming = false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已保存")
    }

    fun cancelCategoryRename() {
        manageRenaming = false
        manageInputValue = manageCategory?.name.orEmpty()
    }

    fun removeCategoryFromManage() {
        val cat = manageCategory ?: return
        closeManageCategory()
        // 300ms 覆盖管理卡关闭动画，避免两卡在屏幕同一位置重叠
        scope.launch {
            delay(300)
            deleteConfirmCategory = cat
        }
    }

    fun confirmRemoveCategoryDialog() {
        val cat = deleteConfirmCategory ?: return
        deleteConfirmCategory = null
        scope.launch {
            val cover = cat.cover
            val result = FavoriteStore.removeCategory(accountId, cat.id)
            categories = result.categories
            mappings = result.mappings
            if (selectedCategoryId == cat.id) selectedCategoryId = ""
            if (cover.isNotEmpty()) runCatching { java.io.File(cover).delete() }
            toast("分类已删除")
        }
    }

    // ---- 移入分类（片 3）----

    fun openMovePanel() {
        val tids = selectedTids
        if (tids.isEmpty()) {
            toast("请先选择要移入的帖子")
            return
        }
        movePanelTids = tids.toList()
        val checked = ArrayList<String>()
        val allUnclassified = tids.all { tid -> mappings.none { it.tid == tid && it.categoryId != CATEGORY_DEFAULT_ID } }
        if (allUnclassified) checked.add(CATEGORY_DEFAULT_ID)
        for (c in categories) {
            val included = tids.count { tid -> mappings.any { it.tid == tid && it.categoryId == c.id } }
            if (included == tids.size && tids.isNotEmpty()) checked.add(c.id)
        }
        moveChecked = checked
        moveQuery = ""
        pickerCreating = false
        pickerNewName = ""
        showMovePanel = true
    }

    fun closeMovePanel() {
        showMovePanel = false
        pickerCreating = false
        pickerNewName = ""
        moveQuery = ""
    }

    fun toggleMoveTarget(id: String) {
        if (id == CATEGORY_DEFAULT_ID) {
            moveChecked = if (moveChecked.contains(CATEGORY_DEFAULT_ID)) emptyList() else listOf(CATEGORY_DEFAULT_ID)
        } else {
            val next = moveChecked.filter { it != CATEGORY_DEFAULT_ID }.toMutableList()
            if (next.contains(id)) next.remove(id) else next.add(id)
            moveChecked = next
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun startPickerCreate() {
        if (pickerCreating) return
        pickerNewName = ""
        pickerCreating = true
    }

    fun cancelPickerCreate() {
        pickerCreating = false
        pickerNewName = ""
    }

    fun commitPickerCreate() {
        val name = pickerNewName.trim()
        if (name.isEmpty()) {
            toast("请输入分类名称")
            return
        }
        if (name.length > 12) {
            toast("分类名称最多 12 个字")
            return
        }
        if (categories.any { it.name == name }) {
            toast("该分类已存在")
            return
        }
        val created = FavoriteStore.addCategory(accountId, name, "📁")
        categories = created
        val newCat = created.lastOrNull()
        if (newCat != null) {
            val next = moveChecked.filter { it != CATEGORY_DEFAULT_ID }.toMutableList()
            if (next.contains(newCat.id)) next.remove(newCat.id)
            next.add(newCat.id)
            moveChecked = next
        }
        pickerCreating = false
        pickerNewName = ""
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已新建并选中")
    }

    fun applyMove(checked: List<String>) {
        val tids = movePanelTids
        if (tids.isEmpty()) return
        val moveToUnclassified = checked.contains(CATEGORY_DEFAULT_ID)
        val targetIds = if (moveToUnclassified) emptyList() else checked
        var latest = mappings
        for (tid in tids) {
            val item = threads.firstOrNull { it.tid == tid }
            latest = FavoriteStore.setThreadCategories(accountId, tid, item?.forumName.orEmpty(), targetIds)
        }
        mappings = latest
        showMovePanel = false
        pickerCreating = false
        pickerNewName = ""
        moveQuery = ""
        exitEdit()
        val label = if (targetIds.isEmpty()) {
            "未分类"
        } else {
            targetIds.joinToString("、") { id ->
                if (id == CATEGORY_DEFAULT_ID) "未分类" else categories.firstOrNull { it.id == id }?.name ?: ""
            }.ifEmpty { "未分类" }
        }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已移入「$label」（帖子仍保留在吧分类）")
    }

    fun openCategory(cat: FavCategory) {
        if (editMode) exitEdit()
        selectedCategoryId = cat.id
        FavoriteSession.selectedCategoryId = cat.id
        scope.launch { categoryThreadListState.scrollToItem(0) }
    }

    // ---- 编辑态批量删除（片 3 一并落地，移入面板从编辑态进入可验收）----

    fun requestDeleteSelected() {
        if (selectedTids.isEmpty()) {
            toast("请先选择要删除的帖子")
            return
        }
        showDeleteConfirm = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    suspend fun rollbackDelete(
        snapshotThreads: List<FavoriteThread>,
        snapshotPins: List<PinRecord>,
        snapshotMappings: List<CategoryMapping>,
        tids: List<String>,
    ) {
        if (tids.isEmpty()) return
        val rollbackSet = tids.toHashSet()
        val merged = threads.toMutableList()
        for (t in snapshotThreads) {
            if (t.tid in rollbackSet && merged.none { it.tid == t.tid }) merged.add(t)
        }
        threads = mergeByTid(merged)
        val restorePins = snapshotPins.filter { it.id in rollbackSet }
        if (restorePins.isNotEmpty()) {
            val pins = pinnedThreads.toMutableList()
            for (p in restorePins) if (pins.none { it.id == p.id }) pins.add(p)
            pinnedThreads = pins
            FavoriteStore.savePinnedThreads(accountId, pins)
        }
        val restoreMappings = snapshotMappings.filter { it.tid in rollbackSet }
        if (restoreMappings.isNotEmpty()) {
            val mm = mappings.toMutableList()
            for (m in restoreMappings) if (mm.none { it.tid == m.tid && it.categoryId == m.categoryId }) mm.add(m)
            FavoriteStore.saveMappings(accountId, mm)
            mappings = mm
        }
        FavoriteCache.saveThreads(accountId, threads)
    }

    suspend fun confirmDeleteSelected() {
        val selTids = selectedTids.toList()
        if (selTids.isEmpty()) return
        val selSet = selTids.toHashSet()
        val snapshotThreads = threads
        val snapshotPins = pinnedThreads
        val snapshotMappings = mappings
        // 乐观移除本地（列表/置顶/映射/收藏时间/缓存）
        threads = threads.filter { it.tid !in selSet }
        pinnedThreads = pinnedThreads.filter { it.id !in selSet }
        mappings = FavoriteStore.removeMappingsByTids(accountId, selTids)
        for (tid in selTids) FavoriteStore.removeCollectTime(accountId, tid)
        FavoriteCache.saveThreads(accountId, threads)
        if (selectedForum.isNotEmpty() && threads.none { it.forumName == selectedForum }) {
            selectedForum = ""
            FavoriteSession.selectedForum = ""
        }
        exitEdit()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        toast("已取消收藏 ${selTids.size} 条")
        try {
            val groups = LinkedHashMap<String, MutableList<String>>()
            for (t in snapshotThreads) {
                if (t.tid in selSet) {
                    val name = t.forumName.ifEmpty { "贴吧" }
                    groups.getOrPut(name) { ArrayList() }.add(t.tid)
                }
            }
            val failedTids = ArrayList<String>()
            for ((forum, tids) in groups) {
                val failed = runCatching { repo.removeThreadCollections(forum, tids, accountId) }
                    .getOrElse { tids }
                failedTids.addAll(failed)
            }
            if (failedTids.isNotEmpty()) {
                rollbackDelete(snapshotThreads, snapshotPins, snapshotMappings, failedTids)
                toast("${selTids.size - failedTids.size} 条删除成功，${failedTids.size} 条失败已恢复")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            rollbackDelete(snapshotThreads, snapshotPins, snapshotMappings, selTids)
            val msg = e.message ?: "删除失败，请稍后重试"
            toast(if (msg.length > 28) msg.substring(0, 28) + "..." else msg)
        }
    }

    // ---- 生命周期 / 事件联动 ----

    LaunchedEffect(Unit) {
        loadAll()
    }

    LaunchedEffect(FavoriteRefresh.rev) {
        if (FavoriteRefresh.rev > 0 && loadedOnce) {
            runCatching { refreshFromCache() }
        }
    }

    // B9 同步写回广播：云端合并结果落库后重读分类元数据（不触碰收藏帖列表本体）
    LaunchedEffect(FavoriteStore.revision) {
        if (FavoriteStore.revision > 0 && loadedOnce && AuthManager.isLoggedIn) {
            runCatching {
                pinnedFolders = FavoriteStore.loadPinnedFolders(accountId)
                pinnedThreads = FavoriteStore.loadPinnedThreads(accountId)
                categories = FavoriteStore.loadCategories(accountId)
                mappings = FavoriteStore.loadMappings(accountId)
                sortMode = FavoriteStore.loadSortMode(accountId)
                collectTimes = FavoriteStore.loadCollectTimes(accountId)
                threadOrders = FavoriteStore.loadThreadOrders(accountId)
            }
        }
    }

    var seenTick by remember { mutableStateOf(enterTick) }
    LaunchedEffect(enterTick) {
        if (enterTick != seenTick) {
            seenTick = enterTick
            if (loadedOnce) silentRefresh()
        }
    }

    var authRevSeen by remember { mutableStateOf(authRevision) }
    LaunchedEffect(authRevision) {
        if (authRevision != authRevSeen) {
            authRevSeen = authRevision
            // 登录/登出/换号：回根视图并重载
            val freshUid = if (AuthManager.isLoggedIn) AuthManager.userId else ""
            resetFavState(freshUid)
            loadedOnce = false
            loadToken++
            loadAll()
        }
    }

    LaunchedEffect(editMode) {
        onEditingChanged(editMode)
    }

    DisposableEffect(Unit) {
        onDispose {
            if (FavoriteSession.accountId == accountId) {
                FavoriteSession.categoryTab = categoryTab
                FavoriteSession.selectedForum = selectedForum
                FavoriteSession.selectedCategoryId = selectedCategoryId
                FavoriteSession.threads = threads
                FavoriteSession.categories = categories
                FavoriteSession.mappings = mappings
                FavoriteSession.pinnedFolders = pinnedFolders
                FavoriteSession.pinnedThreads = pinnedThreads
                FavoriteSession.sortMode = sortMode
                FavoriteSession.collectTimes = collectTimes
                FavoriteSession.threadOrders = threadOrders
                if (columns > 1) {
                    FavoriteSession.folderScrollIndex = folderGridState.firstVisibleItemIndex
                    FavoriteSession.folderScrollOffset = folderGridState.firstVisibleItemScrollOffset
                    FavoriteSession.categoryScrollIndex = categoryGridState.firstVisibleItemIndex
                    FavoriteSession.categoryScrollOffset = categoryGridState.firstVisibleItemScrollOffset
                } else {
                    FavoriteSession.folderScrollIndex = folderListState.firstVisibleItemIndex
                    FavoriteSession.folderScrollOffset = folderListState.firstVisibleItemScrollOffset
                    FavoriteSession.categoryScrollIndex = categoryListState.firstVisibleItemIndex
                    FavoriteSession.categoryScrollOffset = categoryListState.firstVisibleItemScrollOffset
                }
                FavoriteSession.forumScrollIndex = forumListState.firstVisibleItemIndex
                FavoriteSession.forumScrollOffset = forumListState.firstVisibleItemScrollOffset
                FavoriteSession.categoryThreadScrollIndex = categoryThreadListState.firstVisibleItemIndex
                FavoriteSession.categoryThreadScrollOffset = categoryThreadListState.firstVisibleItemScrollOffset
            }
            onEditingChanged(false)
            onImmersiveChanged(false)
        }
    }

    // ---- 交互 ----

    fun enterSearch() {
        if (editMode) exitEdit()
        searchMode = true
        searchKeyword = ""
    }

    fun exitSearch() {
        searchMode = false
        searchKeyword = ""
    }

    fun switchCategoryTab(target: Int) {
        if (target == categoryTab && selectedForum.isEmpty() && selectedCategoryId.isEmpty()) return
        if (animLock) return
        selectedForum = ""
        selectedCategoryId = ""
        exitEdit()
        val dir = if (target > categoryTab) 1f else -1f
        animLock = true
        prevTab = categoryTab
        categoryTab = target
        FavoriteSession.categoryTab = target
        inPct = dir * 100f
        outPct = 0f
        scope.launch {
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(Motion.TRANSLATE_SWAP_MS, easing = Motion.SpringTranslate),
            ) {
                inPct = dir * 100f * (1f - value)
                outPct = -dir * 100f * value
            }
            delay(100L)
            prevTab = -1
            inPct = 0f
            outPct = 0f
            animLock = false
        }
    }

    val isRoot = selectedForum.isEmpty() && selectedCategoryId.isEmpty()
    val showCapsuleRow = !searchMode && isRoot

    val canGoBack = searchMode || categoryInputVisible || showSortMenu || showSortPanel || showMovePanel ||
        manageCategory != null || pinConfirm != null || showDeleteConfirm || deleteConfirmCategory != null ||
        showBackupDialog || showExportConfirm || editMode ||
        selectedCategoryId.isNotEmpty() || selectedForum.isNotEmpty()
    BackHandler(enabled = canGoBack) {
        when {
            searchMode -> exitSearch()
            categoryInputVisible -> closeCategoryInput()
            showSortMenu -> showSortMenu = false
            showSortPanel -> showSortPanel = false
            showMovePanel && pickerCreating -> cancelPickerCreate()
            showMovePanel -> closeMovePanel()
            manageCategory != null -> closeManageCategory()
            pinConfirm != null -> pinConfirm = null
            showDeleteConfirm -> showDeleteConfirm = false
            deleteConfirmCategory != null -> deleteConfirmCategory = null
            showExportConfirm -> showExportConfirm = false
            showBackupDialog -> showBackupDialog = false
            editMode -> exitEdit()
            selectedCategoryId.isNotEmpty() -> selectedCategoryId = ""
            selectedForum.isNotEmpty() -> selectedForum = ""
        }
    }

    // ---- 派生数据 ----

    val folders = remember(threads, pinnedFolders, sortMode, collectTimes) {
        buildFolders(threads, pinnedFolders, sortMode, collectTimes)
    }
    val sortedCategories = remember(categories, sortMode) {
        when (sortMode) {
            FavSortMode.NAME_ASC -> categories.sortedWith { a, b -> Pinyin.compareByName(a.name, b.name, false) }
            FavSortMode.NAME_DESC -> categories.sortedWith { a, b -> Pinyin.compareByName(a.name, b.name, true) }
            FavSortMode.TIME_ASC -> categories.sortedBy { it.createdAt }
            FavSortMode.TIME_DESC -> categories.sortedByDescending { it.createdAt }
            FavSortMode.CUSTOM -> categories.sortedBy { it.sortOrder }
        }
    }

    val selectedCategoryName = when (selectedCategoryId) {
        CATEGORY_ALL_ID -> "全部"
        CATEGORY_DEFAULT_ID -> "未分类"
        else -> categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "分类"
    }
    val searchResults = remember(threads, categories, mappings, pinnedThreads, searchKeyword) {
        searchFavoriteThreads(threads, categories, mappings, pinnedThreads, searchKeyword)
    }

    // 二次确认浮层模型（删除收藏 / 删除分类 / 置顶收纳夹）
    val confirmModel: FavConfirmData? = when {
        showDeleteConfirm -> FavConfirmData(
            title = "删除收藏",
            message = "将取消收藏 ${selectedTids.size} 条帖子，云端与本地同步移除，确定继续吗？",
            confirmLabel = "删除",
            danger = true,
        )
        deleteConfirmCategory != null -> {
            val c = deleteConfirmCategory!!
            FavConfirmData(
                title = "删除分类",
                message = "删除「${c.name}」后，其中的 ${categoryCountOf(c.id, threads, mappings)} 条帖子将移回未分类，分类本身不可恢复。",
                confirmLabel = "删除",
                danger = true,
            )
        }
        pinConfirm != null -> {
            val p = pinConfirm!!
            if (p.targetPin) {
                FavConfirmData(
                    title = "置顶收纳夹",
                    message = "确定置顶「${p.forumName}」吗？置顶后将优先展示在列表最前。",
                    confirmLabel = "置顶",
                )
            } else {
                FavConfirmData(
                    title = "取消置顶",
                    message = "确定取消置顶「${p.forumName}」吗？",
                    confirmLabel = "取消置顶",
                )
            }
        }
        else -> null
    }
    val onConfirmDialog: () -> Unit = {
        when {
            showDeleteConfirm -> {
                showDeleteConfirm = false
                scope.launch { confirmDeleteSelected() }
            }
            deleteConfirmCategory != null -> confirmRemoveCategoryDialog()
            pinConfirm != null -> confirmPin()
        }
    }
    val onCancelDialog: () -> Unit = {
        when {
            showDeleteConfirm -> showDeleteConfirm = false
            deleteConfirmCategory != null -> deleteConfirmCategory = null
            pinConfirm != null -> pinConfirm = null
        }
    }

    // 收藏夹吧头像解析：只对尚无 URL 的吧名并发 2 请求（已关注缓存优先，其次全站搜吧）
    LaunchedEffect(folders) {
        val missing = folders.map { it.forumName }.filter { name ->
            avatarUrls[name].isNullOrEmpty() && avatarRequested.add(name)
        }
        if (missing.isEmpty()) return@LaunchedEffect
        val sem = Semaphore(2)
        coroutineScope {
            missing.map { name ->
                async {
                    sem.withPermit {
                        val url = runCatching { avatarRepo.fetchForumAvatar(name) }.getOrNull().orEmpty()
                        if (url.isNotEmpty()) {
                            val next = avatarUrls + (name to url)
                            avatarUrls = next
                            FavoriteCache.saveAvatarUrls(next)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    val folderProgress by rememberMaterialProgress(folderListState)
    val categoryProgress by rememberMaterialProgress(categoryListState)
    val folderGridProgress by rememberMaterialProgress(folderGridState)
    val categoryGridProgress by rememberMaterialProgress(categoryGridState)
    val forumProgress by rememberMaterialProgress(forumListState)
    val categoryThreadProgress by rememberMaterialProgress(categoryThreadListState)
    val searchProgress by rememberMaterialProgress(searchListState)
    val forumWideProgress by rememberMaterialProgress(forumWideGridState)
    val categoryWideProgress by rememberMaterialProgress(categoryWideGridState)
    val searchWideProgress by rememberMaterialProgress(searchWideGridState)
    val progress: Float = when {
        searchMode -> if (columns > 1) searchWideProgress else searchProgress
        selectedCategoryId.isNotEmpty() -> if (columns > 1) categoryWideProgress else categoryThreadProgress
        selectedForum.isNotEmpty() -> if (columns > 1) forumWideProgress else forumProgress
        categoryTab == 1 -> if (columns > 1) categoryGridProgress else categoryProgress
        else -> if (columns > 1) folderGridProgress else folderProgress
    }

    // 骨架：仅首屏/无内容加载时出现；已有会话内容不闪骨架
    val showSkeleton = loadState == FavLoadState.Loading && threads.isEmpty() && !notLoggedIn

    // 各形态顶栏让位高（冻结按形态算，避免子页转场期间旧页顶部让位跟着变导致内容上跳）
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val rootTopPad = statusTop + 108.dp
    val barTopPad = statusTop + 52.dp
    val density = LocalDensity.current
    val topThresholdPx = 8 * density.density

    // ---- 沉浸式阅读补全（设置开关默认关）：滚动向下藏顶栏+底栏，向上唤出 ----
    fun isAtTop(): Boolean = when {
        searchMode -> if (columns > 1) {
            val first = searchWideGridState.layoutInfo.visibleItemsInfo.firstOrNull()
            first == null || (first.index == 0 && first.offset.y > 0)
        } else {
            searchListState.firstVisibleItemIndex == 0 && searchListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
        selectedCategoryId.isNotEmpty() -> if (columns > 1) {
            val first = categoryWideGridState.layoutInfo.visibleItemsInfo.firstOrNull()
            first == null || (first.index == 0 && first.offset.y > 0)
        } else {
            categoryThreadListState.firstVisibleItemIndex == 0 &&
                categoryThreadListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
        selectedForum.isNotEmpty() -> if (columns > 1) {
            val first = forumWideGridState.layoutInfo.visibleItemsInfo.firstOrNull()
            first == null || (first.index == 0 && first.offset.y > 0)
        } else {
            forumListState.firstVisibleItemIndex == 0 && forumListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
        categoryTab == 1 -> if (columns > 1) {
            categoryGridState.firstVisibleItemIndex == 0 && categoryGridState.firstVisibleItemScrollOffset <= topThresholdPx
        } else {
            categoryListState.firstVisibleItemIndex == 0 && categoryListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
        else -> if (columns > 1) {
            folderGridState.firstVisibleItemIndex == 0 && folderGridState.firstVisibleItemScrollOffset <= topThresholdPx
        } else {
            folderListState.firstVisibleItemIndex == 0 && folderListState.firstVisibleItemScrollOffset <= topThresholdPx
        }
    }
    val immersiveLocked = editMode || searchMode || showMovePanel || showSortPanel || showSortMenu ||
        categoryInputVisible || manageCategory != null || pinConfirm != null || showDeleteConfirm ||
        deleteConfirmCategory != null
    val immersiveUi = rememberImmersiveRead(
        enabled = SettingsStore.immersiveReadExtra(),
        locked = immersiveLocked,
        resetKey = listOf(selectedForum, selectedCategoryId, categoryTab, columns, isRoot),
        atTop = { isAtTop() },
        onHiddenChanged = { onImmersiveChanged(it) },
    )

    PageShell(
        progress = progress,
        background = colors.bg,
        onBackdropCreated = onBackdropCreated,
        topBarContentHeight = if (showCapsuleRow) 100.dp else 44.dp,
        topBar = { p, bd, materialHeight ->
            val sinkPx = with(LocalDensity.current) { materialHeight.toPx() }
            ProgressiveTopBarMaterial(
                progress = p,
                backdrop = bd,
                height = materialHeight,
                modifier = Modifier.immersiveChromeSink(immersiveUi.sink, sinkPx),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .immersiveBlockWhenHidden(immersiveUi.hidden),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            searchMode -> {
                                FavSearchField(
                                    modifier = Modifier.weight(1f),
                                    keyword = searchKeyword,
                                    onKeywordChange = { searchKeyword = it },
                                    onExit = { exitSearch() },
                                )
                            }

                            editMode -> {
                                FavRoundIcon(TpIcons.Back, "退出编辑") { exitEdit() }
                                Spacer(Modifier.width(Spacing.sm))
                                Text(
                                    "已选 ${selectedTids.size} 项",
                                    fontSize = fs(18),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            selectedCategoryId.isNotEmpty() -> {
                                FavRoundIcon(TpIcons.Back, "返回") { selectedCategoryId = "" }
                                Spacer(Modifier.width(Spacing.sm))
                                FavTitleText(selectedCategoryName, Modifier.weight(1f))
                                FavRoundIcon(TpIcons.Sort, "排序") { showSortMenu = true }
                                Spacer(Modifier.width(Spacing.sm))
                                FavTextPill("编辑") { enterEdit() }
                            }

                            selectedForum.isNotEmpty() -> {
                                FavRoundIcon(TpIcons.Back, "返回") { selectedForum = "" }
                                Spacer(Modifier.width(Spacing.sm))
                                FavTitleText(selectedForum, Modifier.weight(1f))
                                FavRoundIcon(TpIcons.Sort, "排序") { showSortMenu = true }
                                Spacer(Modifier.width(Spacing.sm))
                                FavTextPill("编辑") { enterEdit() }
                            }

                            else -> {
                                Text(
                                    "收藏",
                                    fontSize = fs(22),
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                )
                                Spacer(Modifier.weight(1f))
                                if (categoryTab == 1) {
                                    FavTextPill("备份") { showBackupDialog = true }
                                    Spacer(Modifier.width(Spacing.sm))
                                }
                                FavRoundIcon(TpIcons.Sort, "排序") { showSortMenu = true }
                                Spacer(Modifier.width(12.dp))
                                FavRoundIcon(TpIcons.Search, "搜索") { enterSearch() }
                            }
                        }
                    }
                    if (showCapsuleRow) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.lg, end = Spacing.lg, top = 10.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FavTabCapsule(
                                label = "吧分类",
                                selected = categoryTab == 0,
                                modifier = Modifier.weight(1f),
                            ) { switchCategoryTab(0) }
                            FavTabCapsule(
                                label = "自定义分类",
                                selected = categoryTab == 1,
                                modifier = Modifier.weight(1f),
                            ) { switchCategoryTab(1) }
                        }
                    }
                }
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = showSkeleton,
            transitionSpec = {
                if (targetState) {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                } else {
                    val enter = fadeIn(tween(240, delayMillis = 180, easing = Motion.EaseOut)) +
                        slideInVertically(tween(240, delayMillis = 180, easing = Motion.EaseOut)) { (it * 0.05f).toInt() }
                    enter togetherWith fadeOut(tween(180))
                }
            },
            label = "favSkeletonRelay",
            modifier = Modifier.fillMaxSize().immersiveScrollConnection(immersiveUi),
        ) { skel ->
            if (skel) {
                FavSkeletonList(topPadding = padding.calculateTopPadding())
            } else {
                when {
                    searchMode -> FavSearchResultsView(
                        keyword = searchKeyword,
                        items = searchResults,
                        avatarUrls = avatarUrls,
                        extraCategoryCountOf = { tid ->
                            maxOf(0, mappings.count { it.tid == tid && it.categoryId != CATEGORY_DEFAULT_ID } - 1)
                        },
                        columns = columns,
                        listState = searchListState,
                        wideGridState = searchWideGridState,
                        topPadding = barTopPad,
                        bottomPadding = padding.calculateBottomPadding(),
                        onOpenThread = { openThreadItem(it.thread) },
                        onShare = { shareThreadItem(it.thread) },
                        onLongPress = { },
                    )

                    else -> {
                        val navKey = when {
                            selectedCategoryId.isNotEmpty() -> "cat:$selectedCategoryId"
                            selectedForum.isNotEmpty() -> "forum:$selectedForum"
                            else -> "root"
                        }
                        AnimatedContent(
                            targetState = navKey,
                            transitionSpec = {
                                val pop = targetState == "root"
                                val enterSpec = fadeIn(tween(240, easing = Motion.EaseOut)) +
                                    slideInHorizontally(tween(320, easing = Motion.SpringTranslate)) { w ->
                                        if (pop) -(w * 0.3f).toInt() else w
                                    }
                                val exitSpec = fadeOut(tween(240, easing = Motion.EaseOut)) +
                                    slideOutHorizontally(tween(320, easing = Motion.SpringTranslate)) { w ->
                                        if (pop) w else -(w * 0.3f).toInt()
                                    }
                                (enterSpec togetherWith exitSpec).using(SizeTransform(clip = false))
                            },
                            label = "favSubNav",
                            modifier = Modifier.fillMaxSize(),
                        ) { key ->
                            when {
                                key.startsWith("cat:") -> CategoryThreadsPage(
                                    categoryId = key.removePrefix("cat:"),
                                    threads = threads,
                                    mappings = mappings,
                                    pinnedThreads = pinnedThreads,
                                    sortMode = sortMode,
                                    collectTimes = collectTimes,
                                    threadOrders = threadOrders,
                                    syncing = syncing,
                                    refreshing = refreshing,
                                    loadingMore = loadingMore,
                                    hasMore = hasMore,
                                    columns = columns,
                                    listState = categoryThreadListState,
                                    wideGridState = categoryWideGridState,
                                    topPadding = barTopPad,
                                    bottomPadding = padding.calculateBottomPadding(),
                                    editMode = editMode,
                                    selectedTidsSet = selectedTids.toHashSet(),
                                    avatarUrls = avatarUrls,
                                    onRefresh = { handleRefresh() },
                                    onLoadMore = { scope.launch { loadMore() } },
                                    onOpenThread = { openThreadItem(it) },
                                    onShare = { shareThreadItem(it) },
                                    onToggleSelect = { toggleSelect(it) },
                                    onLongPress = { t ->
                                        if (sortMode != FavSortMode.CUSTOM) enterEditFor(t.tid)
                                    },
                                    onThreadOrderChange = { orderedTids -> persistThreadOrder(orderedTids) },
                                )

                                key.startsWith("forum:") -> ForumThreadsPage(
                                    forumName = key.removePrefix("forum:"),
                                    threads = threads,
                                    pinnedThreads = pinnedThreads,
                                    sortMode = sortMode,
                                    collectTimes = collectTimes,
                                    syncing = syncing,
                                    refreshing = refreshing,
                                    loadingMore = loadingMore,
                                    hasMore = hasMore,
                                    columns = columns,
                                    listState = forumListState,
                                    wideGridState = forumWideGridState,
                                    topPadding = barTopPad,
                                    bottomPadding = padding.calculateBottomPadding(),
                                    editMode = editMode,
                                    selectedTidsSet = selectedTids.toHashSet(),
                                    onRefresh = { handleRefresh() },
                                    onLoadMore = { scope.launch { loadMore() } },
                                    onOpenThread = { openThreadItem(it) },
                                    onShare = { shareThreadItem(it) },
                                    onToggleSelect = { toggleSelect(it) },
                                    onLongPress = { t ->
                                        if (sortMode != FavSortMode.CUSTOM) enterEditFor(t.tid)
                                    },
                                )

                                else -> {
                                    val mounted = buildList {
                                        add(categoryTab)
                                        if (prevTab >= 0 && prevTab != categoryTab) add(prevTab)
                                    }
                                    BoxWithConstraints(Modifier.fillMaxSize()) {
                                        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                                        mounted.forEach { idx ->
                                            key(idx) {
                                                val selected = idx == categoryTab
                                                val pct = if (selected) inPct else outPct
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .offset { IntOffset((widthPx * pct / 100f).roundToInt(), 0) }
                                                        .zIndex(if (selected) 1f else 0f),
                                                ) {
                                                    if (idx == 0) {
                                                        ForumsRootView(
                                                            notLoggedIn = notLoggedIn,
                                                            loadState = loadState,
                                                            errorMsg = errorMsg,
                                                            syncing = syncing,
                                                            folders = folders,
                                                            avatarUrls = avatarUrls,
                                                            columns = columns,
                                                            listState = folderListState,
                                                            gridState = folderGridState,
                                                            topPadding = rootTopPad,
                                                            bottomPadding = padding.calculateBottomPadding(),
                                                            onOpenLogin = onOpenLogin,
                                                            onRetry = { scope.launch { loadAll() } },
                                                            onFolderClick = { folder -> openForum(folder) },
                                                            onFolderLongClick = { folder -> requestPinFolder(folder) },
                                                        )
                                                    } else {
                                                        CustomRootView(
                                                            syncing = syncing,
                                                            columns = columns,
                                                            listState = categoryListState,
                                                            gridState = categoryGridState,
                                                            topPadding = rootTopPad,
                                                            bottomPadding = padding.calculateBottomPadding(),
                                                            categories = sortedCategories,
                                                            categoryCount = { id -> categoryCountOf(id, threads, mappings) },
                                                            categoryInputVisible = categoryInputVisible,
                                                            categoryInputValue = categoryInputValue,
                                                            onCategoryInputChange = { categoryInputValue = it },
                                                            onStartCreateCategory = { beginCreateCategory() },
                                                            onCancelCategoryInput = { closeCategoryInput() },
                                                            onSaveCategoryInput = { commitCategoryInput() },
                                                            onCategoryClick = { cat -> openCategory(cat) },
                                                            onCategoryManage = { cat -> openManageCategory(cat) },
                                                            onCategoryLongPress = if (columns > 1) {
                                                                ({ openSortPanel() })
                                                            } else {
                                                                null
                                                            },
                                                            onCategoryReorder = { ordered -> persistCategoryOrder(ordered) },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 编辑态底部操作栏（全选 / 移入 / 批量删除）——放在浮层之前，移入面板/确认弹窗盖在其上
    FavEditBarOverlay(
        visible = editMode && !searchMode && (selectedForum.isNotEmpty() || selectedCategoryId.isNotEmpty()),
        allSelected = selectedTids.isNotEmpty() && selectedTids.toSet().containsAll(currentEditTids()),
        selectedCount = selectedTids.size,
        onToggleAll = { toggleSelectAll() },
        onMove = { openMovePanel() },
        onDelete = { requestDeleteSelected() },
    )

    // 二次确认浮层（删除收藏 / 删除分类 / 置顶收纳夹）
    FavConfirmOverlay(
        model = confirmModel,
        onCancel = onCancelDialog,
        onConfirm = onConfirmDialog,
    )

    // 分类管理弹窗（信息行 + 原地重命名 + 删除分类）
    FavManageCategoryOverlay(
        model = manageCategory,
        count = manageCategory?.let { categoryCountOf(it.id, threads, mappings) } ?: 0,
        renaming = manageRenaming,
        inputValue = manageInputValue,
        onInputChange = { manageInputValue = it },
        onStartRename = {
            val cat = manageCategory
            if (cat != null) {
                manageRenaming = true
                manageInputValue = cat.name
            }
        },
        onCancelRename = { cancelCategoryRename() },
        onCommitRename = { commitCategoryRename() },
        onRemove = { removeCategoryFromManage() },
        onCancel = { closeManageCategory() },
    )

    // 移入分类面板（半屏浮层 75%）
    FavMovePanelOverlay(
        visible = showMovePanel,
        targets = movePanelTids,
        categories = categories,
        mappings = mappings,
        checked = moveChecked,
        query = moveQuery,
        creating = pickerCreating,
        newName = pickerNewName,
        onQueryChange = { moveQuery = it },
        onToggle = { toggleMoveTarget(it) },
        onStartCreate = { startPickerCreate() },
        onCancelCreate = { cancelPickerCreate() },
        onNewNameChange = { pickerNewName = it },
        onCommitCreate = { commitPickerCreate() },
        onDone = { applyMove(moveChecked) },
        onDismiss = { closeMovePanel() },
    )

    // 排序菜单（5 项，锚定顶栏右侧）
    FavSortMenuOverlay(
        visible = showSortMenu,
        sortMode = sortMode,
        canCustom = categoryTab == 1,
        menuTopPadding = if (isRoot) rootTopPad else barTopPad,
        onSelect = { mode -> applySortMode(mode) },
        onDismiss = { showSortMenu = false },
    )

    // 排序半屏面板（62%，平板自定义排序 / 长按分类卡）
    FavSortPanelOverlay(
        visible = showSortPanel,
        selectedCategoryId = selectedCategoryId,
        selectedCategoryName = selectedCategoryName,
        categories = sortedCategories,
        categoryCount = { id -> categoryCountOf(id, threads, mappings) },
        threads = threads,
        mappings = mappings,
        pinnedThreads = pinnedThreads,
        sortMode = sortMode,
        collectTimes = collectTimes,
        threadOrders = threadOrders,
        avatarUrls = avatarUrls,
        onCategoryReorder = { ordered -> persistCategoryOrder(ordered) },
        onThreadReorder = { tids -> persistThreadOrder(tids) },
        onOpenThread = { openThreadItem(it) },
        onShare = { shareThreadItem(it) },
        onDone = { showSortPanel = false },
    )

    // 分类备份弹窗（标题 + 说明 + 导出/导入两行 + 取消）
    FavBackupDialogOverlay(
        visible = showBackupDialog,
        onExport = {
            showBackupDialog = false
            showExportConfirm = true
        },
        onImport = { startImport() },
        onCancel = { showBackupDialog = false },
    )

    // 导出授权弹窗（将导出 N 个自定义分类及分类内帖子为 JSON 文件。）
    FavExportConfirmOverlay(
        visible = showExportConfirm,
        categoryCount = categories.size,
        onCancel = { showExportConfirm = false },
        onConfirm = { startExport() },
    )
}

// ===== 派生计算 =====

private fun buildFolders(
    threads: List<FavoriteThread>,
    pinnedFolders: List<com.tiebapura.app.data.repository.PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
): List<FolderItem> {
    val pinMap = pinnedFolders.associate { it.id to it.pinnedAt }
    val counts = LinkedHashMap<String, Int>()
    val times = HashMap<String, Long>()
    for (t in threads) {
        val name = t.forumName.ifEmpty { "贴吧" }
        counts[name] = (counts[name] ?: 0) + 1
        val ts = collectTimes[t.tid] ?: ((t.createTime.toLongOrNull() ?: 0L) * 1000L)
        if (ts > 0) {
            val cur = times[name] ?: 0L
            if (ts > cur) times[name] = ts
        }
    }
    val list = counts.map { (name, cnt) ->
        FolderItem(
            forumName = name,
            count = cnt,
            pinned = pinMap.containsKey(name),
            pinnedAt = pinMap[name] ?: 0L,
        )
    }
    return list.sortedWith { a, b ->
        when {
            a.pinned != b.pinned -> if (a.pinned) -1 else 1
            a.pinned && b.pinned -> b.pinnedAt.compareTo(a.pinnedAt)
            sortMode == FavSortMode.TIME_ASC || sortMode == FavSortMode.TIME_DESC -> {
                val ta = times[a.forumName] ?: 0L
                val tb = times[b.forumName] ?: 0L
                if (sortMode == FavSortMode.TIME_ASC) ta.compareTo(tb) else tb.compareTo(ta)
            }
            else -> Pinyin.compareByName(a.forumName, b.forumName, sortMode == FavSortMode.NAME_DESC)
        }
    }
}

private fun categoryCountOf(
    categoryId: String,
    threads: List<FavoriteThread>,
    mappings: List<com.tiebapura.app.data.repository.CategoryMapping>,
): Int {
    if (categoryId == CATEGORY_ALL_ID) return threads.size
    if (categoryId == CATEGORY_DEFAULT_ID) {
        val mappedTids = mappings.filter { it.categoryId != CATEGORY_DEFAULT_ID }.map { it.tid }.toHashSet()
        return threads.count { it.tid !in mappedTids }
    }
    return mappings.count { it.categoryId == categoryId }
}

private fun threadTimeOf(t: FavoriteThread, collectTimes: Map<String, Long>): Long {
    val local = collectTimes[t.tid] ?: 0L
    if (local > 0) return local
    val sec = t.createTime.toLongOrNull() ?: 0L
    return if (sec > 0) sec * 1000L else 0L
}

/** 吧内帖子列表排序（对齐上游 forumThreads：置顶恒顶，其余按排序模式；自定义排序在吧内保持接口序） */
private fun buildForumThreads(
    threads: List<FavoriteThread>,
    forumName: String,
    pinnedThreads: List<PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
): List<PostItem> {
    val pinMap = pinnedThreads.associate { it.id to it.pinnedAt }
    val base = threads.filter { it.forumName == forumName }
        .map { PostItem(it, pinMap.containsKey(it.tid)) }
    val indexed = base.mapIndexed { idx, item -> idx to item }
    return indexed.sortedWith { a, b ->
        val ia = a.first
        val ib = b.first
        val aItem = a.second
        val bItem = b.second
        when {
            aItem.pinned != bItem.pinned -> if (aItem.pinned) -1 else 1
            aItem.pinned && bItem.pinned ->
                (pinMap[bItem.thread.tid] ?: 0L).compareTo(pinMap[aItem.thread.tid] ?: 0L)
            else -> when (sortMode) {
                FavSortMode.NAME_ASC -> Pinyin.compareByName(aItem.thread.title, bItem.thread.title, false)
                FavSortMode.NAME_DESC -> Pinyin.compareByName(aItem.thread.title, bItem.thread.title, true)
                FavSortMode.TIME_ASC ->
                    threadTimeOf(aItem.thread, collectTimes).compareTo(threadTimeOf(bItem.thread, collectTimes))
                FavSortMode.TIME_DESC ->
                    threadTimeOf(bItem.thread, collectTimes).compareTo(threadTimeOf(aItem.thread, collectTimes))
                FavSortMode.CUSTOM -> ia.compareTo(ib)
            }
        }
    }.map { it.second }
}

/**
 * 分类内帖子列表（对齐上游 categoryThreads）：
 * 全部 = 全量（不重排）；未分类 = 无任何自定义映射；自定义分类 = 该分类映射；
 * 排序 = 置顶恒顶 + 当前排序模式；自定义排序模式下未分类/自定义分类按 threadOrders 重排（已知按序 + 未知尾追加）。
 */
private fun buildCategoryThreads(
    threads: List<FavoriteThread>,
    categoryId: String,
    mappings: List<CategoryMapping>,
    pinnedThreads: List<PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
    threadOrders: Map<String, List<String>>,
): List<PostItem> {
    val items: List<FavoriteThread> = when (categoryId) {
        CATEGORY_ALL_ID -> threads
        CATEGORY_DEFAULT_ID -> {
            val mappedTids = mappings.map { it.tid }.toHashSet()
            threads.filter { it.tid !in mappedTids }
        }
        else -> {
            val tidSet = mappings.filter { it.categoryId == categoryId }.map { it.tid }.toHashSet()
            threads.filter { it.tid in tidSet }
        }
    }
    val pinMap = pinnedThreads.associate { it.id to it.pinnedAt }
    val base = items.map { PostItem(it, pinMap.containsKey(it.tid)) }
    val indexed = base.mapIndexed { idx, item -> idx to item }
    val sorted = indexed.sortedWith { a, b ->
        val ia = a.first
        val ib = b.first
        val aItem = a.second
        val bItem = b.second
        when {
            aItem.pinned != bItem.pinned -> if (aItem.pinned) -1 else 1
            aItem.pinned && bItem.pinned ->
                (pinMap[bItem.thread.tid] ?: 0L).compareTo(pinMap[aItem.thread.tid] ?: 0L)
            else -> when (sortMode) {
                FavSortMode.NAME_ASC -> Pinyin.compareByName(aItem.thread.title, bItem.thread.title, false)
                FavSortMode.NAME_DESC -> Pinyin.compareByName(aItem.thread.title, bItem.thread.title, true)
                FavSortMode.TIME_ASC ->
                    threadTimeOf(aItem.thread, collectTimes).compareTo(threadTimeOf(bItem.thread, collectTimes))
                FavSortMode.TIME_DESC ->
                    threadTimeOf(bItem.thread, collectTimes).compareTo(threadTimeOf(aItem.thread, collectTimes))
                FavSortMode.CUSTOM -> if (categoryId == CATEGORY_ALL_ID) ia.compareTo(ib) else 0
            }
        }
    }.map { it.second }
    if (sortMode != FavSortMode.CUSTOM || categoryId == CATEGORY_ALL_ID) return sorted
    val order = threadOrders[categoryId] ?: return sorted
    if (order.isEmpty()) return sorted
    val pos = order.withIndex().associate { it.value to it.index }
    val known = sorted.filter { pos.containsKey(it.thread.tid) }.sortedBy { pos[it.thread.tid] ?: 0 }
    val unknown = sorted.filter { !pos.containsKey(it.thread.tid) }
    return known + unknown
}

/** 收藏本地搜索（对齐上游 searchResults：标题 / 吧名 / 分类名命中→该分类下全部帖；不搜作者/摘要） */private fun searchFavoriteThreads(
    threads: List<FavoriteThread>,
    categories: List<FavCategory>,
    mappings: List<CategoryMapping>,
    pinnedThreads: List<PinRecord>,
    keyword: String,
): List<PostItem> {
    val kw = keyword.trim().lowercase()
    if (kw.isEmpty()) return emptyList()
    val catTids = HashSet<String>()
    for (c in categories) {
        if (c.name.lowercase().contains(kw)) {
            for (m in mappings) if (m.categoryId == c.id) catTids.add(m.tid)
        }
    }
    val pinMap = pinnedThreads.associate { it.id to it.pinnedAt }
    val out = ArrayList<PostItem>()
    for (t in threads) {
        if (t.title.lowercase().contains(kw) || t.forumName.lowercase().contains(kw) || catTids.contains(t.tid)) {
            out.add(PostItem(t, pinMap.containsKey(t.tid)))
        }
    }
    return out
}

/** 备份 JSON 解析结果转普通 Kotlin 结构（JSONObject.NULL → null；对象 → Map；数组 → List） */
private fun jsonToKotlin(v: Any?): Any? = when (v) {
    null, JSONObject.NULL -> null
    is JSONObject -> {
        val m = HashMap<String, Any?>()
        val ks = v.keys()
        while (ks.hasNext()) {
            val k = ks.next()
            m[k] = jsonToKotlin(v.opt(k))
        }
        m
    }
    is JSONArray -> {
        val list = ArrayList<Any?>()
        for (i in 0 until v.length()) list.add(jsonToKotlin(v.opt(i)))
        list
    }
    is Number, is Boolean, is String -> v
    else -> v
}

@Composable
private fun FavRoundIcon(icon: ImageVector, contentDesc: String, onClick: () -> Unit) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = Modifier.size(44.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDesc, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FavTextPill(label: String, onClick: () -> Unit) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(
            modifier = Modifier.height(40.dp).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, fontSize = fs(14), color = colors.textPrimary)
        }
    }
}

@Composable
private fun FavTitleText(text: String, modifier: Modifier = Modifier) {
    val colors = TpTheme.colors
    Text(
        text,
        fontSize = fs(22),
        fontWeight = FontWeight.Bold,
        color = colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun FavTabCapsule(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    SolidSurface(
        modifier = modifier.height(44.dp).tpClickable(CircleShape) { onClick() },
        shape = CircleShape,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                fontSize = fs(16),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) colors.brand else colors.textSecondary,
            )
        }
    }
}

@Composable
private fun FavSearchField(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = TpTheme.colors
    val focusRequester = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    LaunchedEffect(Unit) {
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        delay(120)
        runCatching { focusRequester.requestFocus() }
        runCatching { view.requestFocus() }
        delay(100)
        kb?.show()
    }
    SolidSurface(
        modifier = modifier.fillMaxWidth().height(44.dp),
        shape = RoundedCornerShape(22.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).tpClickable(CircleShape) { onExit() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(TpIcons.Back, "退出搜索", tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(2.dp))
            BasicTextField(
                value = keyword,
                onValueChange = onKeywordChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                cursorBrush = SolidColor(colors.brand),
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box {
                        if (keyword.isEmpty()) {
                            Text(
                                "搜索收藏帖子、吧或分类",
                                fontSize = fs(15),
                                color = colors.textTertiary,
                                maxLines = 1,
                            )
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.width(12.dp))
        }
    }
}

// ===== 视图 =====

@Composable
private fun SyncHintRow() {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(26.dp))
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = colors.brand, strokeWidth = 2.dp)
        Spacer(Modifier.width(Spacing.sm))
        Text("正在同步收藏…", fontSize = fs(12), color = colors.textSecondary)
    }
}

@Composable
private fun ForumsRootView(
    notLoggedIn: Boolean,
    loadState: FavLoadState,
    errorMsg: String,
    syncing: Boolean,
    folders: List<FolderItem>,
    avatarUrls: Map<String, String>,
    columns: Int,
    listState: LazyListState,
    gridState: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenLogin: () -> Unit,
    onRetry: () -> Unit,
    onFolderClick: (FolderItem) -> Unit,
    onFolderLongClick: (FolderItem) -> Unit,
) {
    when {
        notLoggedIn -> FavEmptyState(
            topPadding = topPadding,
            title = "请先登录后查看收藏",
            actionText = "去登录",
            onAction = onOpenLogin,
        )

        folders.isEmpty() && (loadState == FavLoadState.Error) -> FavErrorState(
            topPadding = topPadding,
            message = errorMsg,
            onRetry = onRetry,
        )

        folders.isEmpty() -> FavEmptyState(
            topPadding = topPadding,
            title = "还没有收藏的帖子",
            subtitle = "去帖子详情页点「收藏」试试",
        )

        columns > 1 -> LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (syncing) {
                item(key = "sync_hint", span = { GridItemSpan(maxLineSpan) }) { SyncHintRow() }
            }
            items(folders, key = { it.forumName }) { folder ->
                FavFolderCard(
                    folder = folder,
                    avatarUrl = avatarUrls[folder.forumName].orEmpty(),
                    onClick = { onFolderClick(folder) },
                    onLongClick = { onFolderLongClick(folder) },
                )
            }
        }

        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (syncing) {
                item(key = "sync_hint") { SyncHintRow() }
            }
            items(folders, key = { it.forumName }) { folder ->
                FavFolderCard(
                    folder = folder,
                    avatarUrl = avatarUrls[folder.forumName].orEmpty(),
                    onClick = { onFolderClick(folder) },
                    onLongClick = { onFolderLongClick(folder) },
                )
            }
        }
    }
}

@Composable
private fun CustomRootView(
    syncing: Boolean,
    columns: Int,
    listState: LazyListState,
    gridState: LazyGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    categories: List<FavCategory>,
    categoryCount: (String) -> Int,
    categoryInputVisible: Boolean,
    categoryInputValue: String,
    onCategoryInputChange: (String) -> Unit,
    onStartCreateCategory: () -> Unit,
    onCancelCategoryInput: () -> Unit,
    onSaveCategoryInput: () -> Unit,
    onCategoryClick: (FavCategory) -> Unit,
    onCategoryManage: (FavCategory) -> Unit,
    onCategoryLongPress: (() -> Unit)?,
    onCategoryReorder: (List<FavCategory>) -> Unit,
) {
    val newCategoryContent: @Composable () -> Unit = {
        if (categoryInputVisible) {
            FavNewCategoryInput(
                value = categoryInputValue,
                onValueChange = onCategoryInputChange,
                onCancel = onCancelCategoryInput,
                onSave = onSaveCategoryInput,
            )
        } else {
            FavNewCategoryCard(onStartCreateCategory)
        }
    }

    if (columns > 1) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (syncing) {
                item(key = "sync_hint", span = { GridItemSpan(maxLineSpan) }) { SyncHintRow() }
            }
            item(key = "new_category") { newCategoryContent() }
            item(key = "cat_all") {
                FavCategoryCard(
                    name = "全部",
                    count = categoryCount(CATEGORY_ALL_ID),
                    icon = TpIcons.FolderOpen,
                    editable = false,
                    onClick = { onCategoryClick(FavCategory(CATEGORY_ALL_ID, "全部")) },
                    onManage = null,
                    onLongClick = onCategoryLongPress,
                )
            }
            item(key = "cat_default") {
                FavCategoryCard(
                    name = "未分类",
                    count = categoryCount(CATEGORY_DEFAULT_ID),
                    icon = TpIcons.FolderOpen,
                    editable = false,
                    onClick = { onCategoryClick(FavCategory(CATEGORY_DEFAULT_ID, "未分类")) },
                    onManage = null,
                    onLongClick = onCategoryLongPress,
                )
            }
            items(categories, key = { it.id }) { cat ->
                FavCategoryCard(
                    name = cat.name,
                    count = categoryCount(cat.id),
                    icon = TpIcons.Folder,
                    editable = true,
                    onClick = { onCategoryClick(cat) },
                    onManage = { onCategoryManage(cat) },
                    onLongClick = onCategoryLongPress,
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (syncing) {
                item(key = "sync_hint") { SyncHintRow() }
            }
            item(key = "new_category") { newCategoryContent() }
            item(key = "cat_all") {
                FavCategoryCard(
                    name = "全部",
                    count = categoryCount(CATEGORY_ALL_ID),
                    icon = TpIcons.FolderOpen,
                    editable = false,
                    onClick = { onCategoryClick(FavCategory(CATEGORY_ALL_ID, "全部")) },
                    onManage = null,
                    onLongClick = null,
                )
            }
            item(key = "cat_default") {
                FavCategoryCard(
                    name = "未分类",
                    count = categoryCount(CATEGORY_DEFAULT_ID),
                    icon = TpIcons.FolderOpen,
                    editable = false,
                    onClick = { onCategoryClick(FavCategory(CATEGORY_DEFAULT_ID, "未分类")) },
                    onManage = null,
                    onLongClick = null,
                )
            }
            if (categories.isNotEmpty()) {
                item(key = "categories_drag") {
                    FavDraggableColumn(
                        items = categories,
                        keyOf = { it.id },
                        onReorder = { ordered -> onCategoryReorder(ordered) },
                    ) { cat, _ ->
                        FavCategoryCard(
                            name = cat.name,
                            count = categoryCount(cat.id),
                            icon = TpIcons.Folder,
                            editable = true,
                            onClick = { onCategoryClick(cat) },
                            onManage = { onCategoryManage(cat) },
                            onLongClick = null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * LazyColumn 拖拽控制器：拖拽开始时快照可见项的**原始** offset/size，拖拽中只累计手指位移，
 * 目标位在原始槽位里取「中心离视觉中心最近」者（单调、不回弹），避免用换位后的实时布局造成来回闪。
 */
private class FavLazyDragController(private val listState: LazyListState) {
    var activeKey by mutableStateOf<String?>(null)
        private set
    var order by mutableStateOf<List<String>?>(null)
        private set
    var transY by mutableStateOf(0f)
        private set

    private var slots = HashMap<String, Pair<Int, Int>>()
    private var keys: List<String> = emptyList()
    private var startTop = 0
    private var startHeight = 0
    private var totalDy = 0f

    fun start(key: String, allKeys: List<String>): Boolean {
        val visible = listState.layoutInfo.visibleItemsInfo
        val info = visible.firstOrNull { it.key == key } ?: return false
        val map = HashMap<String, Pair<Int, Int>>()
        visible.forEach { vi -> (vi.key as? String)?.let { map[it] = vi.offset to vi.size } }
        if (!map.containsKey(key)) return false
        slots = map
        keys = allKeys
        activeKey = key
        order = allKeys
        startTop = info.offset
        startHeight = info.size
        totalDy = 0f
        transY = 0f
        return true
    }

    fun move(dy: Float) {
        val active = activeKey ?: return
        totalDy += dy
        val visualTop = startTop + totalDy
        val visualCenter = visualTop + startHeight / 2f
        var bestKey: String? = null
        var best = Float.MAX_VALUE
        for ((k, s) in slots) {
            if (k == active) continue
            val c = s.first + s.second / 2f
            val d = kotlin.math.abs(c - visualCenter)
            if (d < best) {
                best = d
                bestKey = k
            }
        }
        val targetIdx = bestKey?.let { keys.indexOf(it) } ?: keys.indexOf(active)
        val next = keys.toMutableList()
        next.remove(active)
        next.add(targetIdx.coerceIn(0, next.size), active)
        if (next != order) order = next
        val live = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == active }?.offset
        transY = visualTop - (live ?: startTop)
    }

    fun end(): List<String>? {
        val o = order
        reset()
        return o
    }

    fun reset() {
        activeKey = null
        order = null
        transY = 0f
        slots = HashMap()
        totalDy = 0f
    }
}

/** 通用拖拽重排列表（整列渲染 + 跟手平移 + 目标位实时交换；分类卡与帖子卡共用；长按触发使用系统长按检测） */
@Composable
private fun <T> FavDraggableColumn(
    items: List<T>,
    keyOf: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onReorder: (List<T>) -> Unit,
    content: @Composable (T, Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val bounds = remember { HashMap<String, Pair<Float, Float>>() }
    var dragOrder by remember { mutableStateOf<List<String>?>(null) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    // 拖拽开始时快照的原始槽位（下标对应 keys 顺序）：拖拽中不再读实时布局，避免换位反馈环导致来回闪
    var dragSlots by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var dragStartIndex by remember { mutableStateOf(-1) }
    var dragTotalDy by remember { mutableStateOf(0f) }
    var dragTransY by remember { mutableStateOf(0f) }
    val keys = items.map(keyOf)
    val itemByKey = items.associateBy(keyOf)
    val displayKeys = dragOrder ?: keys
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        displayKeys.forEach { itemKey ->
            val item = itemByKey[itemKey] ?: return@forEach
            val isDragging = dragKey == itemKey
            // 按业务 key 保持节点身份：拖拽中顺序变化时不会因「同位置 key 变了」而重建 pointerInput → 手势不被取消
            key(itemKey) {
                Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragTransY else 0f
                        val s = if (isDragging) 1.02f else 1f
                        scaleX = s
                        scaleY = s
                    }
                    .onGloballyPositioned { coords ->
                        bounds[itemKey] = coords.positionInParent().y to coords.size.height.toFloat()
                    }
                    .pointerInput(itemKey, enabled) {
                        if (!enabled) return@pointerInput
                        detectDragGesturesAfterLongPress(
                            onDragStart = { _ ->
                                val slots = keys.map { bounds[it] }
                                if (slots.any { it == null }) return@detectDragGesturesAfterLongPress
                                val start = keys.indexOf(itemKey)
                                if (start < 0) return@detectDragGesturesAfterLongPress
                                dragKey = itemKey
                                dragOrder = keys
                                dragSlots = slots.map { it!! }
                                dragStartIndex = start
                                dragTotalDy = 0f
                                dragTransY = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = dg@{ change, amount ->
                                change.consume()
                                val activeKey = dragKey ?: return@dg
                                val slots = dragSlots
                                val start = dragStartIndex
                                if (start < 0 || slots.isEmpty()) return@dg
                                dragTotalDy += amount.y
                                val startSlot = slots[start]
                                // 卡片严格跟手：视觉 top = 原始槽位 top + 手指累计位移
                                val visualTop = startSlot.first + dragTotalDy
                                val visualCenter = visualTop + startSlot.second / 2f
                                // 目标位：原始槽位里「中心离视觉中心最近」的下标（手指单调移动 → 结果单调，不会来回跳）
                                var targetIdx = start
                                var best = Float.MAX_VALUE
                                slots.forEachIndexed { i, s ->
                                    val c = s.first + s.second / 2f
                                    val d = kotlin.math.abs(c - visualCenter)
                                    if (d < best) {
                                        best = d
                                        targetIdx = i
                                    }
                                }
                                val next = keys.toMutableList()
                                next.remove(activeKey)
                                next.add(targetIdx.coerceIn(0, next.size), activeKey)
                                if (next != dragOrder) dragOrder = next
                                dragTransY = visualTop - slots[targetIdx].first
                            },
                            onDragEnd = {
                                val order = dragOrder
                                val active = dragKey
                                dragKey = null
                                dragOrder = null
                                dragSlots = emptyList()
                                dragStartIndex = -1
                                dragTotalDy = 0f
                                dragTransY = 0f
                                if (order != null && active != null && order != keys) {
                                    val ordered = order.mapNotNull { itemByKey[it] }
                                    if (ordered.size == items.size) onReorder(ordered)
                                }
                            },
                            onDragCancel = {
                                dragKey = null
                                dragOrder = null
                                dragSlots = emptyList()
                                dragStartIndex = -1
                                dragTotalDy = 0f
                                dragTransY = 0f
                            },
                        )
                    },
            ) {
                content(item, isDragging)
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavFolderCard(
    folder: FolderItem,
    avatarUrl: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpCombinedClickable(
                shape = RoundedCornerShape(Radius.card),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            Box(
                modifier = Modifier.fillMaxSize().clip(CircleShape).background(colors.skeletonBase),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl.isNotEmpty()) {
                    TpAsyncImage(
                        url = avatarUrl,
                        contentDescription = folder.forumName,
                        targetWidth = 48.dp,
                        allowPlaceholder = true,
                        modifier = Modifier.fillMaxSize(),
                        fallback = { AvatarPlaceholder(48.dp) },
                    )
                } else {
                    AvatarPlaceholder(48.dp)
                }
            }
            if (folder.pinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-2).dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.brand)
                        .border(2.dp, colors.bgCard, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TpIcons.Pin, "已置顶", tint = Color.White, modifier = Modifier.size(9.dp))
                }
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                folder.forumName,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("${folder.count} 个收藏", fontSize = fs(13), color = colors.textSecondary)
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
    }
}

/** 新建分类就地输入行（对齐上游 NewCategoryCard 展开态：名称输入 + 取消 + 保存，校验非空/≤12 字/重名） */
@Composable
private fun FavNewCategoryInput(
    value: String,
    onValueChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = TpTheme.colors
    val focusRequester = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    LaunchedEffect(Unit) {
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        delay(120)
        runCatching { focusRequester.requestFocus() }
        runCatching { view.requestFocus() }
        delay(100)
        kb?.show()
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = fs(14), color = colors.textPrimary),
            cursorBrush = SolidColor(colors.brand),
            modifier = Modifier.weight(1f).height(40.dp).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bgCard, CircleShape)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text("分类名称", fontSize = fs(14), color = colors.textTertiary)
                    }
                    inner()
                }
            },
        )
        SolidSurface(
            modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onCancel() },
            shape = CircleShape,
        ) {
            Box(Modifier.height(40.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text("取消", fontSize = fs(13), color = colors.textSecondary)
            }
        }
        Box(
            modifier = Modifier
                .height(40.dp)
                .background(colors.brand, CircleShape)
                .tpClickable(CircleShape) { onSave() }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("保存", fontSize = fs(13), color = Color.White)
        }
    }
}

@Composable
private fun FavNewCategoryCard(onClick: () -> Unit) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpClickableCard(onClick)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.bgElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(TpIcons.Plus, null, tint = colors.brand, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Text(
            "新建分类",
            fontSize = fs(15),
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(TpIcons.Plus, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavCategoryCard(
    name: String,
    count: Int,
    icon: ImageVector,
    editable: Boolean,
    onClick: () -> Unit,
    onManage: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    val clickModifier = if (onLongClick != null) {
        Modifier.tpCombinedClickable(
            shape = RoundedCornerShape(Radius.card),
            onLongClick = onLongClick,
            onClick = onClick,
        )
    } else {
        Modifier.tpClickableCard(onClick)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .then(clickModifier)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.bgElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = colors.brand, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                name,
                fontSize = fs(16),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("$count 个收藏", fontSize = fs(11), color = colors.textTertiary)
        }
        if (editable) {
            // 「≡」管理入口：独立点击区（重命名/删除），与整卡点击进分类互不干扰
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .tpClickable(CircleShape) { onManage?.invoke() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(TpIcons.More, "管理分类", tint = colors.textTertiary, modifier = Modifier.size(20.dp))
            }
        } else {
            Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun FavSkeletonList(topPadding: Dp) {
    val colors = TpTheme.colors
    val transition = rememberInfiniteTransition(label = "favSkeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.SKELETON_BREATH_MS, easing = Motion.EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "favSkeletonAlpha",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPadding)
            .padding(horizontal = Spacing.lg)
            .graphicsLayer { this.alpha = alpha },
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        repeat(6) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgCard, RoundedCornerShape(Radius.card))
                    .padding(Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.skeletonBase),
                )
                Spacer(Modifier.width(Spacing.md))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .background(colors.skeletonBase, RoundedCornerShape(7.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(10.dp)
                            .background(colors.skeletonBase, RoundedCornerShape(5.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun FavEmptyState(
    topPadding: Dp,
    title: String,
    subtitle: String? = null,
    icon: ImageVector = TpIcons.Star,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier.fillMaxSize().padding(top = topPadding).padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = colors.textTertiary, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(Spacing.md))
            Text(title, fontSize = fs(14), color = colors.textSecondary)
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(subtitle, fontSize = fs(12), color = colors.textTertiary)
            }
            if (actionText != null && onAction != null) {
                Spacer(Modifier.height(Spacing.lg))
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .background(colors.brand, CircleShape)
                        .tpClickable(CircleShape) { onAction() }
                        .padding(horizontal = Spacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(actionText, fontSize = fs(14), fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun FavErrorState(topPadding: Dp, message: String, onRetry: () -> Unit) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier.fillMaxSize().padding(top = topPadding).padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                message.ifBlank { "收藏加载失败，请稍后重试" },
                fontSize = fs(14),
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(Spacing.md))
            FavTextPill("重试", onRetry)
        }
    }
}

@Composable
private fun FavSearchResultsView(
    keyword: String,
    items: List<PostItem>,
    avatarUrls: Map<String, String>,
    extraCategoryCountOf: (String) -> Int,
    columns: Int,
    listState: LazyListState,
    wideGridState: LazyStaggeredGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenThread: (PostItem) -> Unit,
    onShare: (PostItem) -> Unit,
    onLongPress: (PostItem) -> Unit,
) {
    when {
        keyword.isBlank() -> FavCenterHint(topPadding, TpIcons.Search, "搜索收藏帖子、吧或分类")
        items.isEmpty() -> FavCenterHint(topPadding, TpIcons.Search, "未找到相关收藏")
        columns > 1 -> FavPostGrid(
            items = items,
            columns = columns,
            state = wideGridState,
            topPadding = topPadding,
            bottomPadding = bottomPadding,
            showSyncHint = false,
            showForumBadge = true,
            avatarUrls = avatarUrls,
            extraCategoryCountOf = extraCategoryCountOf,
            editMode = false,
            selectedTidsSet = emptySet(),
            loadingMore = false,
            onOpenThread = { onOpenThread(it) },
            onShare = { onShare(it) },
            onToggleSelect = { },
            onLongClick = { onLongPress(it) },
        )
        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = topPadding,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(items, key = { it.thread.tid }) { item ->
                FavPostCard(
                    item = item,
                    showForumBadge = true,
                    forumAvatarUrl = avatarUrls[item.thread.forumName].orEmpty(),
                    extraCategoryCount = extraCategoryCountOf(item.thread.tid),
                    editMode = false,
                    selected = false,
                    onClick = { onOpenThread(item) },
                    onToggleSelect = { },
                    onLongClick = { onLongPress(item) },
                    onShare = { onShare(item) },
                )
            }
        }
    }
}

/** 帖子多列（平板档）：LazyVerticalStaggeredGrid 虚拟化瀑布流（只组合可见卡，避免整列全量渲染导致进入大分类卡顿） */
@Composable
private fun FavPostGrid(
    items: List<PostItem>,
    columns: Int,
    state: LazyStaggeredGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    showSyncHint: Boolean,
    showForumBadge: Boolean,
    avatarUrls: Map<String, String>,
    extraCategoryCountOf: (String) -> Int,
    editMode: Boolean,
    selectedTidsSet: Set<String>,
    loadingMore: Boolean,
    onOpenThread: (PostItem) -> Unit,
    onShare: (PostItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongClick: (PostItem) -> Unit,
) {
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = topPadding,
            bottom = bottomPadding,
        ),
        verticalItemSpacing = Spacing.md,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (showSyncHint) {
            item(key = "sync_hint", span = StaggeredGridItemSpan.FullLine) { SyncHintRow() }
        }
        items(items, key = { it.thread.tid }) { item ->
            FavPostCard(
                item = item,
                showForumBadge = showForumBadge,
                forumAvatarUrl = avatarUrls[item.thread.forumName].orEmpty(),
                extraCategoryCount = extraCategoryCountOf(item.thread.tid),
                editMode = editMode,
                selected = selectedTidsSet.contains(item.thread.tid),
                onClick = { onOpenThread(item) },
                onToggleSelect = { onToggleSelect(item.thread.tid) },
                onLongClick = { onLongClick(item) },
                onShare = { onShare(item) },
            )
        }
        if (loadingMore) {
            item(key = "loading_more", span = StaggeredGridItemSpan.FullLine) { FavLoadingMoreFooter() }
        }
    }
}

@Composable
private fun FavCenterHint(topPadding: Dp, icon: ImageVector, text: String) {
    val colors = TpTheme.colors
    Box(
        modifier = Modifier.fillMaxSize().padding(top = topPadding).padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = colors.textTertiary, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(Spacing.md))
            Text(text, fontSize = fs(14), color = colors.textSecondary)
        }
    }
}

/**
 * 吧内帖子子页（对齐上游 ForumThreadsView）：
 * 帖子卡纯文字（无图）、置顶恒顶、当前排序模式排序、下拉刷新（F4？见 §16.8.5）、
 * 触底分页（页大小 20、800ms 冷却）、空态「这个吧还没有收藏的帖子」、滚动位置会话恢复。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForumThreadsPage(
    forumName: String,
    threads: List<FavoriteThread>,
    pinnedThreads: List<PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
    syncing: Boolean,
    refreshing: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    columns: Int,
    listState: LazyListState,
    wideGridState: LazyStaggeredGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    editMode: Boolean,
    selectedTidsSet: Set<String>,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenThread: (FavoriteThread) -> Unit,
    onShare: (FavoriteThread) -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongPress: (FavoriteThread) -> Unit,
) {
    val colors = TpTheme.colors
    val items = remember(threads, forumName, pinnedThreads, sortMode, collectTimes) {
        buildForumThreads(threads, forumName, pinnedThreads, sortMode, collectTimes)
    }
    val narrowNearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    val wideNearEnd by remember {
        derivedStateOf {
            val info = wideGridState.layoutInfo
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    LaunchedEffect(if (columns > 1) wideNearEnd else narrowNearEnd, items.size, hasMore) {
        val nearEnd = if (columns > 1) wideNearEnd else narrowNearEnd
        if (nearEnd && items.isNotEmpty() && hasMore && !loadingMore) onLoadMore()
    }
    if (items.isEmpty()) {
        FavEmptyState(
            topPadding = topPadding,
            title = "这个吧还没有收藏的帖子",
            subtitle = "去帖子详情页点「收藏」试试",
        )
    } else {
        TpPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = topPadding + Spacing.xs,
        ) {
            if (columns > 1) {
                FavPostGrid(
                    items = items,
                    columns = columns,
                    state = wideGridState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    showSyncHint = syncing,
                    showForumBadge = false,
                    avatarUrls = emptyMap(),
                    extraCategoryCountOf = { 0 },
                    editMode = editMode,
                    selectedTidsSet = selectedTidsSet,
                    loadingMore = loadingMore,
                    onOpenThread = { onOpenThread(it.thread) },
                    onShare = { onShare(it.thread) },
                    onToggleSelect = { onToggleSelect(it) },
                    onLongClick = { onLongPress(it.thread) },
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = topPadding,
                        bottom = bottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (syncing) {
                        item(key = "sync_hint") { SyncHintRow() }
                    }
                    items(items, key = { it.thread.tid }) { item ->
                        FavPostCard(
                            item = item,
                            showForumBadge = false,
                            forumAvatarUrl = "",
                            extraCategoryCount = 0,
                            editMode = editMode,
                            selected = selectedTidsSet.contains(item.thread.tid),
                            onClick = { onOpenThread(item.thread) },
                            onToggleSelect = { onToggleSelect(item.thread.tid) },
                            onLongClick = { onLongPress(item.thread) },
                            onShare = { onShare(item.thread) },
                        )
                    }
                    if (loadingMore) {
                        item(key = "loading_more") { FavLoadingMoreFooter() }
                    }
                }
            }
        }
    }
}

/** 分类内帖子子页（对齐上游 CategoryThreadsView：全部/未分类/自定义；带吧标签行；移入面板后计数/归属实时反映） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryThreadsPage(
    categoryId: String,
    threads: List<FavoriteThread>,
    mappings: List<CategoryMapping>,
    pinnedThreads: List<PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
    threadOrders: Map<String, List<String>>,
    syncing: Boolean,
    refreshing: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    columns: Int,
    listState: LazyListState,
    wideGridState: LazyStaggeredGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    editMode: Boolean,
    selectedTidsSet: Set<String>,
    avatarUrls: Map<String, String>,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenThread: (FavoriteThread) -> Unit,
    onShare: (FavoriteThread) -> Unit,
    onToggleSelect: (String) -> Unit,
    onLongPress: (FavoriteThread) -> Unit,
    onThreadOrderChange: (List<String>) -> Unit,
) {
    val colors = TpTheme.colors
    val items = remember(threads, categoryId, mappings, pinnedThreads, sortMode, collectTimes, threadOrders) {
        buildCategoryThreads(threads, categoryId, mappings, pinnedThreads, sortMode, collectTimes, threadOrders)
    }
    val dragEnabled = columns == 1 && sortMode == FavSortMode.CUSTOM && !editMode && categoryId != CATEGORY_ALL_ID
    val haptic = LocalHapticFeedback.current
    val dragCtl = remember(listState) { FavLazyDragController(listState) }
    val originalKeys = remember(items) { items.map { it.thread.tid } }
    val displayItems = remember(items, dragCtl.order) {
        val order = dragCtl.order
        if (order == null) {
            items
        } else {
            val pos = order.withIndex().associate { it.value to it.index }
            items.sortedBy { pos[it.thread.tid] ?: Int.MAX_VALUE }
        }
    }
    val extraCategoryCountOf: (String) -> Int = { tid ->
        maxOf(0, mappings.count { it.tid == tid && it.categoryId != CATEGORY_DEFAULT_ID } - 1)
    }
    val narrowNearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 3
        }
    }
    val wideNearEnd by remember {
        derivedStateOf {
            val info = wideGridState.layoutInfo
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 4
        }
    }
    val useScroll = columns > 1
    LaunchedEffect(if (useScroll) wideNearEnd else narrowNearEnd, items.size, hasMore) {
        val nearEnd = if (useScroll) wideNearEnd else narrowNearEnd
        if (nearEnd && items.isNotEmpty() && hasMore && !loadingMore) onLoadMore()
    }
    if (items.isEmpty()) {
        FavEmptyState(
            topPadding = topPadding,
            title = "这个收藏夹还没有帖子",
            subtitle = "在帖子编辑态点「移入」\n即可把帖子收藏到这个夹子里",
        )
    } else {
        TpPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = topPadding + Spacing.xs,
        ) {
            if (columns > 1) {
                FavPostGrid(
                    items = items,
                    columns = columns,
                    state = wideGridState,
                    topPadding = topPadding,
                    bottomPadding = bottomPadding,
                    showSyncHint = syncing,
                    showForumBadge = true,
                    avatarUrls = avatarUrls,
                    extraCategoryCountOf = extraCategoryCountOf,
                    editMode = editMode,
                    selectedTidsSet = selectedTidsSet,
                    loadingMore = loadingMore,
                    onOpenThread = { onOpenThread(it.thread) },
                    onShare = { onShare(it.thread) },
                    onToggleSelect = { onToggleSelect(it) },
                    onLongClick = { onLongPress(it.thread) },
                )
            } else {
                // 手机单列恒走 LazyColumn 虚拟化（即使自定义排序拖拽模式也不整列渲染，保证点「全部/未分类」秒进）
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = topPadding,
                        bottom = bottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (syncing) {
                        item(key = "sync_hint") { SyncHintRow() }
                    }
                    items(displayItems, key = { it.thread.tid }) { item ->
                        val tid = item.thread.tid
                        val isDragging = dragCtl.activeKey == tid
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 1f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragCtl.transY else 0f
                                    val s = if (isDragging) 1.02f else 1f
                                    scaleX = s
                                    scaleY = s
                                }
                                .then(
                                    if (dragEnabled) {
                                        Modifier.pointerInput(tid, dragEnabled) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { _ ->
                                                    if (dragCtl.start(tid, originalKeys)) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragCtl.move(amount.y)
                                                },
                                                onDragEnd = {
                                                    val order = dragCtl.end()
                                                    if (order != null && order != originalKeys) {
                                                        onThreadOrderChange(order)
                                                    }
                                                },
                                                onDragCancel = { dragCtl.reset() },
                                            )
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            FavPostCard(
                                item = item,
                                showForumBadge = true,
                                forumAvatarUrl = avatarUrls[item.thread.forumName].orEmpty(),
                                extraCategoryCount = extraCategoryCountOf(tid),
                                editMode = editMode,
                                selected = selectedTidsSet.contains(tid),
                                onClick = { onOpenThread(item.thread) },
                                onToggleSelect = { onToggleSelect(tid) },
                                onLongClick = if (dragEnabled) null else ({ onLongPress(item.thread) }),
                                onShare = { onShare(item.thread) },
                            )
                        }
                    }
                    if (loadingMore) {
                        item(key = "loading_more") { FavLoadingMoreFooter() }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavLoadingMoreFooter() {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = colors.brand,
        )
        Spacer(Modifier.width(Spacing.sm))
        Text("加载中...", fontSize = fs(12), color = colors.textTertiary)
    }
}

/** 收藏帖卡（对齐上游 PostCard + 设计规范 §4.5：圆角 26 / 内距 16 / 标题 17 Bold / 摘要 14 / 作者 15 / 元信息 12） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavPostCard(
    item: PostItem,
    showForumBadge: Boolean,
    forumAvatarUrl: String,
    extraCategoryCount: Int,
    editMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onLongClick: (() -> Unit)?,
    onShare: () -> Unit,
) {
    val colors = TpTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(Radius.card))
            .tpCombinedClickable(
                shape = RoundedCornerShape(Radius.card),
                onClick = { if (editMode) onToggleSelect() else onClick() },
                onLongClick = if (editMode) {
                    { onToggleSelect() }
                } else {
                    onLongClick
                },
            )
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (item.pinned) {
                Row(
                    modifier = Modifier
                        .height(22.dp)
                        .background(colors.badgePin, RoundedCornerShape(8.dp))
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(TpIcons.Pin, null, tint = Color.White, modifier = Modifier.size(10.dp))
                    Text("置顶", fontSize = fs(10), color = Color.White)
                }
                Spacer(Modifier.width(Spacing.sm))
            }
            Text(
                item.thread.title.ifEmpty { "楼主暂无标题" },
                fontSize = fs(17),
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (editMode) {
                Spacer(Modifier.width(Spacing.sm))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.brand else Color.Transparent)
                        .border(
                            width = 2.dp,
                            color = if (selected) Color.Transparent else colors.textTertiary,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(TpIcons.Check, "已选中", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        if (item.thread.abstractText.isNotEmpty()) {
            Text(
                item.thread.abstractText,
                fontSize = fs(14),
                color = colors.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.thread.author.ifEmpty { "贴吧用户" },
                fontSize = fs(15),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("${item.thread.replyNum} 回复", fontSize = fs(12), color = colors.textTertiary)
            if (!editMode) {
                Spacer(Modifier.width(Spacing.sm))
                Box(
                    modifier = Modifier
                        .background(colors.bgElevated, CircleShape)
                        .tpClickable(CircleShape) { onShare() }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("分享", fontSize = fs(13), color = colors.brand)
                }
            }
        }
        if (showForumBadge) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(colors.skeletonBase),
                    contentAlignment = Alignment.Center,
                ) {
                    if (forumAvatarUrl.isNotEmpty()) {
                        TpAsyncImage(
                            url = forumAvatarUrl,
                            contentDescription = item.thread.forumName,
                            targetWidth = 20.dp,
                            allowPlaceholder = true,
                            modifier = Modifier.fillMaxSize(),
                            fallback = { AvatarPlaceholder(20.dp) },
                        )
                    } else {
                        AvatarPlaceholder(20.dp)
                    }
                }
                Text(
                    item.thread.forumName,
                    fontSize = fs(13),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (extraCategoryCount > 0) {
                    Text("+$extraCategoryCount 个收藏夹", fontSize = fs(12), color = colors.textTertiary)
                }
            }
        }
    }
}

/**
 * 二次确认浮层（删除收藏 / 删除分类 / 置顶收纳夹；页内覆盖层，对齐上游 ConfirmDialogCard 几何）：
 * 遮罩 #06000000 / 底部锚点 -110 / 圆角 32 / 卡片 scale 0.92 + translateY 24 + opacity 220ms EaseOut。
 */
@Composable
private fun FavConfirmOverlay(
    model: FavConfirmData?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = TpTheme.colors
    var shown by remember { mutableStateOf<FavConfirmData?>(null) }
    LaunchedEffect(model) {
        if (model != null) shown = model
    }
    val offsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedVisibility(
        visible = model != null,
        enter = fadeIn(tween(200, easing = Motion.EaseInOut)),
        exit = fadeOut(tween(200, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.06f))
                .tpClickable { onCancel() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val target = model ?: shown
            if (target != null) {
                val title = target.title
                val message = target.message
                val confirmLabel = target.confirmLabel
                // 卡片独立动效：scale 0.92 + translateY 24 + opacity 0 → 220ms EaseOut（遮罩仅淡入淡出）
                AnimatedVisibility(
                    visible = model != null,
                    enter = fadeIn(tween(220, easing = Motion.EaseOut)) +
                        scaleIn(tween(220, easing = Motion.EaseOut), initialScale = 0.92f) +
                        slideInVertically(tween(220, easing = Motion.EaseOut)) { offsetPx },
                    exit = fadeOut(tween(200, easing = Motion.EaseInOut)) +
                        scaleOut(tween(200, easing = Motion.EaseInOut), targetScale = 0.92f) +
                        slideOutVertically(tween(200, easing = Motion.EaseInOut)) { offsetPx },
                ) {
                    Column(
                        modifier = Modifier
                            .padding(start = 24.dp, end = 24.dp, bottom = 110.dp)
                            .widthIn(max = 400.dp)
                            .fillMaxWidth()
                            .background(colors.bgElevated, RoundedCornerShape(32.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { }
                            .padding(Spacing.lg),
                    ) {
                        Text(
                            title,
                            fontSize = fs(17),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            message,
                            fontSize = fs(13),
                            color = colors.textSecondary,
                            lineHeight = fs(18),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(Spacing.lg))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            SolidSurface(
                                modifier = Modifier.weight(1f).height(44.dp).tpClickable(CircleShape) { onCancel() },
                                shape = CircleShape,
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "取消",
                                        fontSize = fs(15),
                                        fontWeight = FontWeight.Medium,
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .background(if (target.danger) colors.danger else colors.brand, CircleShape)
                                    .tpClickable(CircleShape) { onConfirm() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    confirmLabel,
                                    fontSize = fs(15),
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavCardDivider() {
    val colors = TpTheme.colors
    Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(colors.divider))
    }
}

@Composable
private fun FavActionRow(icon: ImageVector, title: String, danger: Boolean, onClick: () -> Unit) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm)
            .tpClickable(RoundedCornerShape(12.dp)) { onClick() }
            .padding(horizontal = Spacing.sm, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Icon(
            icon,
            null,
            tint = if (danger) colors.danger else colors.textPrimary,
            modifier = Modifier.size(19.dp),
        )
        Text(
            title,
            fontSize = fs(15),
            fontWeight = FontWeight.Medium,
            color = if (danger) colors.danger else colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
    }
}

/**
 * 分类管理弹窗（页内覆盖层，对齐上游 CategoryManageDialog）：
 * 信息行（封面 + 名称/数量）/ 原地重命名（不关弹窗）/ 删除分类（关窗后 300ms 弹二次确认）/ 取消。
 */
@Composable
private fun FavManageCategoryOverlay(
    model: FavCategory?,
    count: Int,
    renaming: Boolean,
    inputValue: String,
    onInputChange: (String) -> Unit,
    onStartRename: () -> Unit,
    onCancelRename: () -> Unit,
    onCommitRename: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = TpTheme.colors
    var shown by remember { mutableStateOf<FavCategory?>(null) }
    var shownCount by remember { mutableStateOf(0) }
    LaunchedEffect(model, count) {
        if (model != null) {
            shown = model
            shownCount = count
        }
    }
    val offsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedVisibility(
        visible = model != null,
        enter = fadeIn(tween(200, easing = Motion.EaseInOut)),
        exit = fadeOut(tween(200, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.06f))
                .tpClickable { onCancel() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            val target = model ?: shown
            val displayCount = if (model != null) count else shownCount
            if (target != null) {
                AnimatedVisibility(
                    visible = model != null,
                    enter = fadeIn(tween(220, easing = Motion.EaseOut)) +
                        scaleIn(tween(220, easing = Motion.EaseOut), initialScale = 0.92f) +
                        slideInVertically(tween(220, easing = Motion.EaseOut)) { offsetPx },
                    exit = fadeOut(tween(200, easing = Motion.EaseInOut)) +
                        scaleOut(tween(200, easing = Motion.EaseInOut), targetScale = 0.92f) +
                        slideOutVertically(tween(200, easing = Motion.EaseInOut)) { offsetPx },
                ) {
                    val focusRequester = remember { FocusRequester() }
                    LaunchedEffect(renaming) {
                        if (renaming) {
                            delay(100)
                            runCatching { focusRequester.requestFocus() }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .padding(start = 24.dp, end = 24.dp, bottom = 110.dp)
                            .widthIn(max = 400.dp)
                            .fillMaxWidth()
                            .background(colors.bgElevated, RoundedCornerShape(32.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { }
                            .padding(top = Spacing.md),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp).clip(CircleShape).background(colors.bgCard),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (target.id == CATEGORY_DEFAULT_ID) TpIcons.FolderOpen else TpIcons.Folder,
                                    null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            if (renaming) {
                                BasicTextField(
                                    value = inputValue,
                                    onValueChange = onInputChange,
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = fs(14), color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.brand),
                                    modifier = Modifier.weight(1f).height(40.dp).focusRequester(focusRequester),
                                    decorationBox = { inner ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(colors.bgCard, CircleShape)
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.CenterStart,
                                        ) {
                                            if (inputValue.isEmpty()) {
                                                Text("分类名称", fontSize = fs(14), color = colors.textTertiary)
                                            }
                                            inner()
                                        }
                                    },
                                )
                                SolidSurface(
                                    modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onCancelRename() },
                                    shape = CircleShape,
                                ) {
                                    Box(
                                        modifier = Modifier.height(40.dp).padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("取消", fontSize = fs(13), color = colors.textSecondary)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .background(colors.brand, CircleShape)
                                        .tpClickable(CircleShape) { onCommitRename() }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("保存", fontSize = fs(13), color = Color.White)
                                }
                            } else {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        target.name,
                                        fontSize = fs(16),
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text("$displayCount 个收藏", fontSize = fs(12), color = colors.textTertiary)
                                }
                            }
                        }
                        FavCardDivider()
                        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
                            FavActionRow(TpIcons.Edit, "重命名分类", danger = false) { onStartRename() }
                            FavCardDivider()
                            FavActionRow(TpIcons.Trash, "删除分类", danger = true) { onRemove() }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.lg)
                                .height(44.dp)
                                .background(colors.bgCard, CircleShape)
                                .tpClickable(CircleShape) { onCancel() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "取消",
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class MoveRow(val id: String, val name: String, val isDefault: Boolean, val included: Int)

/** 移入分类面板（页内半屏浮层 75%）：搜索分类 + 未分类/各分类（已含 N/M）+ 常驻新建分类 + 完成 */
@Composable
private fun FavMovePanelOverlay(
    visible: Boolean,
    targets: List<String>,
    categories: List<FavCategory>,
    mappings: List<CategoryMapping>,
    checked: List<String>,
    query: String,
    creating: Boolean,
    newName: String,
    onQueryChange: (String) -> Unit,
    onToggle: (String) -> Unit,
    onStartCreate: () -> Unit,
    onCancelCreate: () -> Unit,
    onNewNameChange: (String) -> Unit,
    onCommitCreate: () -> Unit,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    var lastTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(visible, targets) {
        if (visible) lastTargets = targets
    }
    val displayTargets = if (visible) targets else lastTargets
    val allRows = remember(categories, mappings, displayTargets) {
        val list = ArrayList<MoveRow>()
        val defaultIncluded = displayTargets.count { tid ->
            mappings.any { it.tid == tid && it.categoryId == CATEGORY_DEFAULT_ID }
        }
        list.add(MoveRow(CATEGORY_DEFAULT_ID, "未分类", true, defaultIncluded))
        for (c in categories) {
            val inc = displayTargets.count { tid -> mappings.any { it.tid == tid && it.categoryId == c.id } }
            list.add(MoveRow(c.id, c.name, false, inc))
        }
        list
    }
    val q = query.trim().lowercase()
    val filtered = remember(allRows, q) {
        if (q.isEmpty()) allRows else allRows.filter { it.name.lowercase().contains(q) }
    }
    val noMatch = !creating && q.isNotEmpty() && filtered.isEmpty()
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = Motion.EaseInOut)) +
            slideInVertically(tween(220, easing = Motion.EaseOut)) { it },
        exit = fadeOut(tween(180, easing = Motion.EaseInOut)) +
            slideOutVertically(tween(180, easing = Motion.EaseInOut)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .tpClickable { onDismiss() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .background(colors.bg, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { }
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(top = Spacing.lg),
            ) {
                SolidSurface(
                    modifier = Modifier
                        .padding(horizontal = Spacing.lg)
                        .fillMaxWidth()
                        .height(40.dp),
                    shape = CircleShape,
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Icon(TpIcons.Search, null, tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(fontSize = fs(15), color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.brand),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                Box {
                                    if (query.isEmpty()) {
                                        Text("搜索分类", fontSize = fs(14), color = colors.textTertiary)
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "移入分类",
                        fontSize = fs(17),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (displayTargets.size == 1) "当前帖子" else "${displayTargets.size} 条已选",
                        fontSize = fs(12),
                        color = colors.textTertiary,
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = 8.dp,
                        bottom = 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (noMatch) {
                        item(key = "move_no_match") {
                            Column(
                                modifier = Modifier.fillMaxWidth().height(160.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(TpIcons.Search, null, tint = colors.textTertiary, modifier = Modifier.size(40.dp))
                                Spacer(Modifier.height(Spacing.md))
                                Text("未找到相关分类", fontSize = fs(14), color = colors.textSecondary)
                            }
                        }
                    }
                    items(filtered, key = { "move_${it.id}" }) { row ->
                        val isChecked = checked.contains(row.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.bgCard, RoundedCornerShape(20.dp))
                                .tpClickable(RoundedCornerShape(20.dp)) { onToggle(row.id) }
                                .padding(Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (isChecked) colors.brand else Color.Transparent)
                                    .border(
                                        width = 2.dp,
                                        color = if (isChecked) Color.Transparent else colors.textTertiary,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isChecked) {
                                    Icon(TpIcons.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.brandBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (row.isDefault) TpIcons.FolderOpen else TpIcons.Folder,
                                    null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                row.name,
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (row.included > 0) {
                                Text(
                                    "已含 ${row.included}/${displayTargets.size}",
                                    fontSize = fs(11),
                                    color = colors.textTertiary,
                                )
                            }
                        }
                    }
                    item(key = "move_new") {
                        if (creating) {
                            FavMoveNewInput(
                                value = newName,
                                onValueChange = onNewNameChange,
                                onCancel = onCancelCreate,
                                onSave = onCommitCreate,
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.bgCard, RoundedCornerShape(20.dp))
                                    .tpClickable(RoundedCornerShape(20.dp)) { onStartCreate() }
                                    .padding(Spacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                Box(Modifier.size(20.dp).height(44.dp), contentAlignment = Alignment.Center) {
                                    Icon(TpIcons.Plus, null, tint = colors.brand, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    "新建分类",
                                    fontSize = fs(15),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.md, bottom = 24.dp)
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(colors.brand, CircleShape)
                        .tpClickable(CircleShape) { onDone() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("完成", fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun FavMoveNewInput(
    value: String,
    onValueChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = TpTheme.colors
    val focusRequester = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    LaunchedEffect(Unit) {
        val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        delay(120)
        runCatching { focusRequester.requestFocus() }
        runCatching { view.requestFocus() }
        delay(100)
        kb?.show()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgCard, RoundedCornerShape(20.dp))
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = fs(14), color = colors.textPrimary),
            cursorBrush = SolidColor(colors.brand),
            modifier = Modifier.weight(1f).height(40.dp).focusRequester(focusRequester),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bg, CircleShape)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text("分类名称", fontSize = fs(14), color = colors.textTertiary)
                    }
                    inner()
                }
            },
        )
        SolidSurface(
            modifier = Modifier.height(40.dp).tpClickable(CircleShape) { onCancel() },
            shape = CircleShape,
        ) {
            Box(
                modifier = Modifier.height(40.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", fontSize = fs(13), color = colors.textSecondary)
            }
        }
        Box(
            modifier = Modifier
                .height(40.dp)
                .background(colors.brand, CircleShape)
                .tpClickable(CircleShape) { onSave() }
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("保存", fontSize = fs(13), color = Color.White)
        }
    }
}

/** 编辑态底部操作栏（全选/取消全选 + 移入 + 删除(N)；顶部滑入 220ms EaseOut、退 180ms EaseIn） */
@Composable
private fun FavEditBarOverlay(
    visible: Boolean,
    allSelected: Boolean,
    selectedCount: Int,
    onToggleAll: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = TpTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220, easing = Motion.EaseOut)) +
            slideInVertically(tween(220, easing = Motion.EaseOut)) { it },
        exit = fadeOut(tween(180, easing = Motion.EaseInOut)) +
            slideOutVertically(tween(180, easing = Motion.EaseInOut)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.lg, end = Spacing.lg, top = 6.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SolidSurface(
                    modifier = Modifier.height(44.dp).tpClickable(CircleShape) { onToggleAll() },
                    shape = CircleShape,
                ) {
                    Box(
                        modifier = Modifier.height(44.dp).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (allSelected) "取消全选" else "全选",
                            fontSize = fs(15),
                            fontWeight = if (allSelected) FontWeight.Medium else FontWeight.Normal,
                            color = colors.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                SolidSurface(
                    modifier = Modifier.height(44.dp).tpClickable(CircleShape) { onMove() },
                    shape = CircleShape,
                ) {
                    Box(
                        modifier = Modifier.height(44.dp).padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("移入", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    }
                }
                Spacer(Modifier.width(Spacing.sm))
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .background(colors.danger, CircleShape)
                        .tpClickable(CircleShape) { onDelete() }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("删除 ($selectedCount)", fontSize = fs(15), color = Color.White)
                }
            }
        }
    }
}

/** 排序菜单（5 项：名称正序 / 名称倒序 / 最早添加 / 最新添加 / 自定义排序；锚定顶栏右侧） */
@Composable
private fun FavSortMenuOverlay(
    visible: Boolean,
    sortMode: FavSortMode,
    canCustom: Boolean,
    menuTopPadding: Dp,
    onSelect: (FavSortMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = TpTheme.colors
    val modes = listOf(
        FavSortMode.NAME_ASC,
        FavSortMode.NAME_DESC,
        FavSortMode.TIME_ASC,
        FavSortMode.TIME_DESC,
        FavSortMode.CUSTOM,
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseOut)) +
            scaleIn(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseOut), initialScale = 0.96f),
        exit = fadeOut(tween(Motion.FADE_MINOR_MS, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().tpClickable { onDismiss() })
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = menuTopPadding, end = Spacing.lg)
                    .width(210.dp)
                    .shadow(10.dp, RoundedCornerShape(16.dp))
                    .background(colors.bgElevated, RoundedCornerShape(16.dp))
                    .border(1.dp, colors.divider, RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { }
                    .padding(vertical = 6.dp),
            ) {
                modes.forEach { mode ->
                    val disabled = mode == FavSortMode.CUSTOM && !canCustom
                    val selected = sortMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .tpClickable(RoundedCornerShape(12.dp)) { onSelect(mode) }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            mode.label,
                            fontSize = fs(14),
                            fontWeight = FontWeight.Medium,
                            color = if (disabled) {
                                colors.textTertiary
                            } else if (selected) {
                                colors.brand
                            } else {
                                colors.textPrimary
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(TpIcons.Check, null, tint = colors.brand, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 排序半屏面板（62%，平板自定义排序 / 长按分类卡打开）：面板内长按拖拽分类卡或帖子调整顺序 */
@Composable
private fun FavSortPanelOverlay(
    visible: Boolean,
    selectedCategoryId: String,
    selectedCategoryName: String,
    categories: List<FavCategory>,
    categoryCount: (String) -> Int,
    threads: List<FavoriteThread>,
    mappings: List<CategoryMapping>,
    pinnedThreads: List<PinRecord>,
    sortMode: FavSortMode,
    collectTimes: Map<String, Long>,
    threadOrders: Map<String, List<String>>,
    avatarUrls: Map<String, String>,
    onCategoryReorder: (List<FavCategory>) -> Unit,
    onThreadReorder: (List<String>) -> Unit,
    onOpenThread: (FavoriteThread) -> Unit,
    onShare: (FavoriteThread) -> Unit,
    onDone: () -> Unit,
) {
    val colors = TpTheme.colors
    val inCategory = selectedCategoryId.isNotEmpty()
    val threadItems = remember(threads, selectedCategoryId, mappings, pinnedThreads, sortMode, collectTimes, threadOrders) {
        if (!inCategory) {
            emptyList()
        } else {
            buildCategoryThreads(threads, selectedCategoryId, mappings, pinnedThreads, sortMode, collectTimes, threadOrders)
        }
    }
    val panelListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val panelDragCtl = remember(panelListState) { FavLazyDragController(panelListState) }
    val panelOriginalKeys = remember(threadItems) { threadItems.map { it.thread.tid } }
    val displayThreads = remember(threadItems, panelDragCtl.order) {
        val order = panelDragCtl.order
        if (order == null) {
            threadItems
        } else {
            val pos = order.withIndex().associate { it.value to it.index }
            threadItems.sortedBy { pos[it.thread.tid] ?: Int.MAX_VALUE }
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.SCRIM_MS, easing = Motion.EaseInOut)) +
            slideInVertically(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) { it },
        exit = fadeOut(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) +
            slideOutVertically(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .tpClickable { onDone() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.62f)
                    .background(colors.bg, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { }
                    .navigationBarsPadding()
                    .padding(top = Spacing.lg),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "自定义排序",
                            fontSize = fs(17),
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        )
                        Text(
                            if (inCategory) "长按拖动帖子调整顺序" else "长按拖动分类卡调整顺序",
                            fontSize = fs(12),
                            color = colors.textTertiary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .padding(horizontal = 12.dp)
                            .tpClickable(CircleShape) { onDone() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("完成", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.brand)
                    }
                }
                if (inCategory) {
                    // 面板内帖子列表同样走 LazyColumn 虚拟化（自定义排序常见几百帖，避免整列全量渲染卡顿）
                    LazyColumn(
                        state = panelListState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            bottom = Spacing.xl,
                        ),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        items(displayThreads, key = { it.thread.tid }) { item ->
                            val tid = item.thread.tid
                            val isDragging = panelDragCtl.activeKey == tid
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragging) panelDragCtl.transY else 0f
                                        val s = if (isDragging) 1.02f else 1f
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .pointerInput(tid) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { _ ->
                                                if (panelDragCtl.start(tid, panelOriginalKeys)) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                panelDragCtl.move(amount.y)
                                            },
                                            onDragEnd = {
                                                val order = panelDragCtl.end()
                                                if (order != null && order != panelOriginalKeys) {
                                                    onThreadReorder(order)
                                                }
                                            },
                                            onDragCancel = { panelDragCtl.reset() },
                                        )
                                    },
                            ) {
                                FavPostCard(
                                    item = item,
                                    showForumBadge = true,
                                    forumAvatarUrl = avatarUrls[item.thread.forumName].orEmpty(),
                                    extraCategoryCount = maxOf(
                                        0,
                                        mappings.count {
                                            it.tid == tid && it.categoryId != CATEGORY_DEFAULT_ID
                                        } - 1,
                                    ),
                                    editMode = false,
                                    selected = false,
                                    onClick = { onOpenThread(item.thread) },
                                    onToggleSelect = { },
                                    onLongClick = null,
                                    onShare = { onShare(item.thread) },
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.xl),
                    ) {
                        FavDraggableColumn(
                            items = categories,
                            keyOf = { it.id },
                            onReorder = { ordered -> onCategoryReorder(ordered) },
                        ) { cat, _ ->
                            FavCategoryCard(
                                name = cat.name,
                                count = categoryCount(cat.id),
                                icon = TpIcons.Folder,
                                editable = true,
                                onClick = { },
                                onManage = null,
                                onLongClick = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 分类备份弹窗（页内覆盖层，F4 几何：底部锚点 -110 / 圆角 32 / 遮罩 #06000000） */
@Composable
private fun FavBackupDialogOverlay(
    visible: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = TpTheme.colors
    val offsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.SCRIM_MS, easing = Motion.EaseInOut)),
        exit = fadeOut(tween(Motion.SCRIM_MS, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.06f))
                .tpClickable { onCancel() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) +
                    scaleIn(tween(Motion.POPUP_MS, easing = Motion.EaseOut), initialScale = 0.92f) +
                    slideInVertically(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) { offsetPx },
                exit = fadeOut(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) +
                    scaleOut(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut), targetScale = 0.92f) +
                    slideOutVertically(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) { offsetPx },
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 24.dp, end = 24.dp, bottom = 110.dp)
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .background(colors.bgElevated, RoundedCornerShape(32.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { }
                        .padding(Spacing.lg),
                ) {
                    Text(
                        "分类备份",
                        fontSize = fs(17),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "备份包含自定义分类及帖子映射，以及本地收藏的表情；收藏本体在云端不受影响。",
                        fontSize = fs(13),
                        color = colors.textSecondary,
                        lineHeight = fs(18),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        FavBackupActionRow(
                            title = "导出备份",
                            subtitle = "将自定义分类、分类内帖子及本地收藏表情保存为 JSON 文件",
                            onClick = onExport,
                        )
                        FavBackupActionRow(
                            title = "导入备份",
                            subtitle = "从本地 JSON 文件恢复分类、帖子映射与本地表情",
                            onClick = onImport,
                        )
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    SolidSurface(
                        modifier = Modifier.fillMaxWidth().height(44.dp).tpClickable(CircleShape) { onCancel() },
                        shape = CircleShape,
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "取消",
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavBackupActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = TpTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg, RoundedCornerShape(16.dp))
            .tpClickable(RoundedCornerShape(16.dp)) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = fs(15),
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary,
            )
            Text(
                subtitle,
                fontSize = fs(12),
                color = colors.textTertiary,
                lineHeight = fs(16),
            )
        }
        Icon(TpIcons.Chevron, null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
    }
}

/** 导出备份授权弹窗（页内覆盖层，与二次确认同款 F4 几何/动效） */
@Composable
private fun FavExportConfirmOverlay(
    visible: Boolean,
    categoryCount: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = TpTheme.colors
    val offsetPx = with(LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(Motion.SCRIM_MS, easing = Motion.EaseInOut)),
        exit = fadeOut(tween(Motion.SCRIM_MS, easing = Motion.EaseInOut)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.06f))
                .tpClickable { onCancel() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) +
                    scaleIn(tween(Motion.POPUP_MS, easing = Motion.EaseOut), initialScale = 0.92f) +
                    slideInVertically(tween(Motion.POPUP_MS, easing = Motion.EaseOut)) { offsetPx },
                exit = fadeOut(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) +
                    scaleOut(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut), targetScale = 0.92f) +
                    slideOutVertically(tween(Motion.OVERLAY_HINT_MS, easing = Motion.EaseInOut)) { offsetPx },
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = 24.dp, end = 24.dp, bottom = 110.dp)
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .background(colors.bgElevated, RoundedCornerShape(32.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { }
                        .padding(Spacing.lg),
                ) {
                    Text(
                        "导出备份",
                        fontSize = fs(17),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "将导出 $categoryCount 个自定义分类及分类内帖子为 JSON 文件。",
                        fontSize = fs(13),
                        color = colors.textSecondary,
                        lineHeight = fs(18),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(Spacing.lg))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        SolidSurface(
                            modifier = Modifier.weight(1f).height(44.dp).tpClickable(CircleShape) { onCancel() },
                            shape = CircleShape,
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "取消",
                                    fontSize = fs(15),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .background(colors.brand, CircleShape)
                                .tpClickable(CircleShape) { onConfirm() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "导出",
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}
