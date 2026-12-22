package xyz.yihaozhan.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.Notes
import xyz.yihaozhan.app.data.SpaceItem
import xyz.yihaozhan.app.data.SpaceStore
import xyz.yihaozhan.app.data.Todos
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App 2.9.30：底栏「空间」页签 —— 私人数据的原生总览页。
 *
 * 跟网页版 `#/space` 的「总览」一个定位：不替代各个小仓库，只做入口 + 全局数字 + 最近更新。
 * 真源仍是 Local（随记 / 收集箱 / 摘录）、Notes、Todos；这里读的是它们；
 * 「最近更新」读 Room 统一镜像 SpaceStore（随写随同步，只在本机）。
 */
@Composable
fun SpaceScreen(
    local: Local,
    notes: Notes,
    todos: Todos,
    space: SpaceStore,
    onOpenIdeas: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTodos: () -> Unit,
    onOpenExtracts: () -> Unit,
    onOpenQuick: () -> Unit
) {
    val pal = LocalXyPal.current
    LaunchedEffect(space) { space.ensureLoaded() }

    val nIdeas = local.ideas.size
    val nInbox = local.inbox.size
    val nNotes = notes.active.size
    val nTodoAll = todos.items.size
    val nTodoOpen = todos.items.count { !it.done }
    val nExtracts = local.extracts.size
    val total = nIdeas + nInbox + nNotes + nTodoAll + nExtracts
    val recent = space.active.sortedByDescending { it.updatedAt }.take(12)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp)
    ) {
        item(key = "head") {
            PageHeader(
                "我的空间",
                "收集箱、灵感随记、随手记、待办和摘录都攒在这台手机里 —— 只存本机，不上传、不联网。",
                eyebrow = "SPACE · 私人空间",
                inset = 0.dp,
                side = {
                    StatRow(inset = 0.dp) {
                        StatBox("$total", "条记录", Modifier.weight(1f))
                        StatBox("$nInbox", "条待整理", Modifier.weight(1f))
                        StatBox("$nTodoOpen", "项待办", Modifier.weight(1f))
                    }
                }
            )
        }

        item(key = "grid1") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceEntryCard(
                    "📥", "收集箱", "分享进来、待整理", "$nInbox", "条",
                    Modifier.weight(1f), onOpenIdeas
                )
                SpaceEntryCard(
                    "🧠", "灵感随记", "随手记下的念头", "$nIdeas", "条",
                    Modifier.weight(1f), onOpenIdeas
                )
            }
        }
        item(key = "grid2") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceEntryCard(
                    "📝", "随手记", "长一点的想法与笔记", "$nNotes", "篇",
                    Modifier.weight(1f), onOpenNotes
                )
                SpaceEntryCard(
                    "✅", "待办清单", "已做 ${nTodoAll - nTodoOpen} · 共 $nTodoAll", "$nTodoOpen", "项",
                    Modifier.weight(1f), onOpenTodos
                )
            }
        }
        item(key = "grid3") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceEntryCard(
                    "✂️", "摘录本", "文章里存下的段落", "$nExtracts", "段",
                    Modifier.weight(1f), onOpenExtracts
                )
                SpaceEntryCard(
                    "⚡", "快速记录", "一笔记下，自动归类", "去记", "",
                    Modifier.weight(1f), onOpenQuick
                )
            }
        }

        item(key = "recent-h") {
            Row(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "最近更新", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.01).em, color = pal.text,
                    modifier = Modifier.weight(1f)
                )
                Text("共 $total 条 · 只存本机", fontSize = 11.sp, color = pal.mute)
            }
        }

        if (recent.isEmpty()) {
            item(key = "recent-empty") {
                EmptyState("🍃", "还没有记录", "外面分享进来的、随手记的、待办和摘录，都会汇总在这儿。")
            }
        } else {
            recent.forEach { it ->
                item(key = "r-" + it.id) {
                    SpaceRecentRow(it) {
                        when (it.type) {
                            "note" -> onOpenNotes()
                            "todo" -> onOpenTodos()
                            "extract" -> onOpenExtracts()
                            else -> onOpenIdeas()
                        }
                    }
                }
            }
        }

        item(key = "foot") {
            Text(
                "自动备份 12 小时一次，保留最近 5 份（设置 → 私人空间 · 3.0 可立即备份）。",
                fontSize = 11.sp, lineHeight = 17.sp, color = pal.mute,
                modifier = Modifier.padding(top = 18.dp)
            )
        }
    }
}

/** 入口格子：emoji + 名字 + 一句说明 + 数字（或「去记」） */
@Composable
private fun SpaceEntryCard(
    emoji: String,
    title: String,
    desc: String,
    count: String,
    unit: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    CardBox(
        modifier = modifier,
        padding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(pal.glassHi),
                contentAlignment = Alignment.Center
            ) { Text(emoji, fontSize = 16.sp) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = pal.text, maxLines = 1
                )
                Text(
                    desc, fontSize = 10.5.sp, color = pal.mute,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                count, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em, color = pal.inkA1,
                maxLines = 1, softWrap = false
            )
            if (unit.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    unit, fontSize = 11.sp, color = pal.mute,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

/** 最近更新一行：类型胶囊 + 标题 + 预览（两行）+ 时间；点开对应小仓库 */
@Composable
private fun SpaceRecentRow(item: SpaceItem, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    val meta = when (item.type) {
        "idea" -> "🧠" to "随记"
        "inbox" -> "📥" to "待整理"
        "note" -> "📝" to "笔记"
        "todo" -> "✅" to "待办"
        "extract" -> "✂️" to "摘录"
        else -> "📄" to item.type
    }
    val firstLine = item.content.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    val title = item.title.ifBlank { firstLine }.ifBlank { "（空）" }
    val preview = item.content.replace('\n', ' ').replace('\r', ' ').trim()
    val done = remember(item.extra) {
        runCatching { JSONObject(item.extra).optBoolean("done") }.getOrDefault(false)
    }
    CardBox(
        padding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(pal.glassHi),
                contentAlignment = Alignment.Center
            ) { Text(meta.first, fontSize = 14.sp) }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (done) "✓ " + title else title,
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (done) pal.mute else pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        meta.second, fontSize = 10.sp, color = pal.inkA1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(pal.glassHi)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                if (preview.isNotBlank() && preview != title) {
                    Text(
                        preview, fontSize = 12.sp, lineHeight = 18.sp,
                        color = pal.dim, maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Text(
                    fmtStamp(item.updatedAt),
                    fontSize = 10.5.sp, color = pal.mute,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

private fun fmtStamp(ts: Long): String {
    if (ts <= 0L) return ""
    return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))
}
