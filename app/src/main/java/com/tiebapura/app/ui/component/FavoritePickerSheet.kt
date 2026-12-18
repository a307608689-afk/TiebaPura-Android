package com.tiebapura.app.ui.component

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tiebapura.app.data.repository.CATEGORY_DEFAULT_ID
import com.tiebapura.app.data.repository.CategoryMapping
import com.tiebapura.app.data.repository.FavCategory
import com.tiebapura.app.data.repository.FavoriteStore
import com.tiebapura.app.ui.theme.Motion
import com.tiebapura.app.ui.theme.SolidSurface
import com.tiebapura.app.ui.theme.Spacing
import com.tiebapura.app.ui.theme.TpIcons
import com.tiebapura.app.ui.theme.TpTheme
import com.tiebapura.app.ui.theme.fs
import com.tiebapura.app.ui.theme.tpClickable

/**
 * 收藏并归类面板（页内半屏覆盖层 75%，从收藏页移入面板同款交互抽到公共组件）：
 * 顶部搜索分类 + 未分类 / 各分类（已含 N/M）+ 常驻新建分类 + 完成（替换式落库由宿主执行）。
 */
@Composable
fun FavoritePickerSheet(
    visible: Boolean,
    accountId: String,
    tid: String,
    onDismiss: () -> Unit,
    onApply: (checked: List<String>, categories: List<FavCategory>) -> Unit,
) {
    val colors = TpTheme.colors
    val context = LocalContext.current
    val screenWidthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    // 宽屏（平板/横屏）固定宽度 400dp 居中，避免拉伸；手机保持原全宽
    val panelWidth = if (screenWidthDp >= 600) 400.dp else screenWidthDp.dp
    var categories by remember { mutableStateOf<List<FavCategory>>(emptyList()) }
    var mappings by remember { mutableStateOf<List<CategoryMapping>>(emptyList()) }
    var checked by remember { mutableStateOf<List<String>>(listOf(CATEGORY_DEFAULT_ID)) }
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    LaunchedEffect(visible, accountId, tid) {
        if (!visible) return@LaunchedEffect
        val cats = FavoriteStore.loadCategories(accountId)
        val maps = FavoriteStore.loadMappings(accountId)
        categories = cats
        mappings = maps
        val owned = maps.filter { it.tid == tid && it.categoryId != CATEGORY_DEFAULT_ID }.map { it.categoryId }
        checked = if (owned.isNotEmpty()) owned else listOf(CATEGORY_DEFAULT_ID)
        query = ""
        creating = false
        newName = ""
    }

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
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .width(panelWidth)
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
                // 搜索框
                SolidSurface(
                    modifier = Modifier.padding(horizontal = Spacing.lg).fillMaxWidth().height(40.dp),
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
                            onValueChange = { query = it },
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
                    Text("收藏并归类", fontSize = fs(17), fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Spacer(Modifier.weight(1f))
                    Text("当前帖子", fontSize = fs(12), color = colors.textTertiary)
                }
                val rows = remember(categories, mappings, tid) {
                    val list = ArrayList<Triple<String, String, Int>>()
                    val defaultInc = if (mappings.any { it.tid == tid && it.categoryId == CATEGORY_DEFAULT_ID }) 1 else 0
                    list.add(Triple(CATEGORY_DEFAULT_ID, "未分类", defaultInc))
                    for (c in categories) {
                        val inc = if (mappings.any { it.tid == tid && it.categoryId == c.id }) 1 else 0
                        list.add(Triple(c.id, c.name, inc))
                    }
                    list
                }
                val q = query.trim().lowercase()
                val filtered = if (q.isEmpty()) rows else rows.filter { it.second.lowercase().contains(q) }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (filtered.isEmpty() && !creating) {
                        item(key = "no_match") {
                            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                                Text("未找到相关分类", fontSize = fs(14), color = colors.textSecondary)
                            }
                        }
                    }
                    items(filtered, key = { it.first }) { (id, name, _) ->
                        val isChecked = checked.contains(id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.bgCard, RoundedCornerShape(20.dp))
                                .tpClickable(RoundedCornerShape(20.dp)) {
                                    if (id == CATEGORY_DEFAULT_ID) {
                                        checked = if (isChecked) emptyList() else listOf(CATEGORY_DEFAULT_ID)
                                    } else {
                                        val next = checked.filter { it != CATEGORY_DEFAULT_ID }.toMutableList()
                                        if (next.contains(id)) next.remove(id) else next.add(id)
                                        checked = next
                                    }
                                }
                                .padding(Spacing.lg),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (isChecked) colors.brand else Color.Transparent)
                                    .border(2.dp, if (isChecked) Color.Transparent else colors.textTertiary, CircleShape),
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
                                    if (id == CATEGORY_DEFAULT_ID) TpIcons.FolderOpen else TpIcons.Folder,
                                    null,
                                    tint = colors.brand,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                name,
                                fontSize = fs(15),
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item(key = "create") {
                        if (creating) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.bgCard, RoundedCornerShape(20.dp))
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            ) {
                                BasicTextField(
                                    value = newName,
                                    onValueChange = { if (it.length <= 12) newName = it },
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = fs(14), color = colors.textPrimary),
                                    cursorBrush = SolidColor(colors.brand),
                                    modifier = Modifier.weight(1f),
                                    decorationBox = { inner ->
                                        Box {
                                            if (newName.isEmpty()) {
                                                Text("分类名称", fontSize = fs(14), color = colors.textTertiary)
                                            }
                                            inner()
                                        }
                                    },
                                )
                                Text(
                                    "取消",
                                    fontSize = fs(13),
                                    color = colors.textSecondary,
                                    modifier = Modifier.tpClickable(RoundedCornerShape(8.dp)) {
                                        creating = false
                                        newName = ""
                                    }.padding(6.dp),
                                )
                                Text(
                                    "保存",
                                    fontSize = fs(13),
                                    fontWeight = FontWeight.Medium,
                                    color = colors.brand,
                                    modifier = Modifier.tpClickable(RoundedCornerShape(8.dp)) {
                                        val name = newName.trim()
                                        if (name.isEmpty()) {
                                            Toast.makeText(context, "请输入分类名称", Toast.LENGTH_SHORT).show()
                                        } else if (name.length > 12) {
                                            Toast.makeText(context, "分类名称最多 12 个字", Toast.LENGTH_SHORT).show()
                                        } else if (categories.any { it.name == name }) {
                                            Toast.makeText(context, "该分类已存在", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val created = FavoriteStore.addCategory(accountId, name, "📁")
                                            categories = created
                                            val newCat = created.lastOrNull()
                                            if (newCat != null) {
                                                val next = checked.filter { it != CATEGORY_DEFAULT_ID }.toMutableList()
                                                if (!next.contains(newCat.id)) next.add(newCat.id)
                                                checked = next
                                            }
                                            creating = false
                                            newName = ""
                                            Toast.makeText(context, "已新建并选中", Toast.LENGTH_SHORT).show()
                                        }
                                    }.padding(6.dp),
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.bgCard, RoundedCornerShape(20.dp))
                                    .tpClickable(RoundedCornerShape(20.dp)) {
                                        creating = true
                                        newName = ""
                                    }
                                    .padding(Spacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                            ) {
                                Box(
                                    modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.bgElevated),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(TpIcons.Plus, null, tint = colors.brand, modifier = Modifier.size(20.dp))
                                }
                                Text("新建分类", fontSize = fs(15), fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            }
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md)
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(colors.brand)
                        .tpClickable(RoundedCornerShape(23.dp)) { onApply(checked, categories) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("完成", fontSize = fs(15), fontWeight = FontWeight.Medium, color = Color.White)
                }
            }
        }
    }
}
