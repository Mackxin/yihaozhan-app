package xyz.yihaozhan.app.ui

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.yihaozhan.app.data.Clip
import xyz.yihaozhan.app.data.Clips
import xyz.yihaozhan.app.data.InboxItem
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.Notes
import xyz.yihaozhan.app.data.SpaceFiles
import xyz.yihaozhan.app.data.TimelineStore
import xyz.yihaozhan.app.data.Todos
import java.util.Calendar
import java.util.Date

/* =========================================================================
   App 2.9.32：空间页签（收集箱 / 笔记 / 剪藏 / 时间线 / 标签）
   —— 对齐网页端 #/space/<tab> 的功能，数据仍只存本机。
   ========================================================================= */

/* ------------------------------ 标签工具 ------------------------------ */

private val SP_TAG_RE = Regex("#([\\u4e00-\\u9fa5A-Za-z0-9_]{1,20})")

fun spHashtags(text: String): List<String> =
    SP_TAG_RE.findAll(text).map { it.groupValues[1] }.distinct().take(8).toList()

fun spParseTags(s: String): List<String> =
    s.split(Regex("[,，、;；#\\s]+")).map { it.trim().take(20) }.filter { it.isNotEmpty() }.distinct().take(8)

fun spHostOf(u: String): String = spHost(u)

/* ------------------------------ 事件聚合（时间线 / 近期活动） ------------------------------ */

data class SpEvent(val store: String, val tab: String, val icon: String, val text: String, val at: Long)

fun spEvents(
    local: Local, notes: Notes, todos: Todos, clips: Clips, timeline: TimelineStore, days: Int
): List<SpEvent> {
    val from = if (days <= 0) 0L else System.currentTimeMillis() - days * 86400000L
    val out = ArrayList<SpEvent>()
    fun add(store: String, tab: String, icon: String, text: String, at: Long) {
        if (at > 0 && at >= from) out += SpEvent(store, tab, icon, text, at)
    }
    local.inbox.forEach { r ->
        add("inbox", "inbox", "📥", "收集：" + r.title.ifBlank { spClean(r.text).take(40) }, r.ts)
    }
    local.ideas.forEach { r ->
        add("idea", "notes", "🧠", "记下随记：" + spClean(r.text).take(40), r.ts)
    }
    local.extracts.forEach { r ->
        add("extract", "notes", "✂️", "摘录：" + spClean(r.text).take(40), r.ts)
    }
    notes.active.forEach { n ->
        val title = n.title.ifBlank { spClean(n.content).take(40) }.ifBlank { "（空）" }
        add("notes", "notes", if (n.kind == "article") "📝" else "📝", "起草" + spKindLabel(n.kind) + "：" + title, n.createdAt)
    }
    todos.items.forEach { t ->
        add("todo", "todos", "✅", "添加待办：" + t.text, t.at)
        if (t.done && t.doneAt > 0) add("todo", "todos", "🎉", "完成待办：" + t.text, t.doneAt)
    }
    clips.items.forEach { c ->
        add("clip", "clips", "✂️", "保存剪藏：" + c.title.ifBlank { c.url.ifBlank { "未命名剪藏" } }, c.createdAt)
    }
    timeline.items.forEach { t ->
        add("timeline", "timeline", "📌", t.text.take(40), t.at)
    }
    return out.sortedByDescending { it.at }
}

/* =========================================================================
   收集箱
   ========================================================================= */

@Composable
fun SpaceInboxTab(local: Local, notes: Notes, todos: Todos, clips: Clips) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current

    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("auto") }
    var title by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }
    var pendingImg by rememberSaveable { mutableStateOf("") }

    var q by rememberSaveable { mutableStateOf("") }
    var statusF by rememberSaveable { mutableStateOf("new") }
    var kindF by rememberSaveable { mutableStateOf("all") }
    var tagF by rememberSaveable { mutableStateOf("") }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var editId by rememberSaveable { mutableStateOf("") }

    val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val p = SpaceFiles.saveUri(ctx, uri, null)
            if (p != null) pendingImg = p else Toast.makeText(ctx, "图片读取失败", Toast.LENGTH_SHORT).show()
        }
    }

    val kinds = listOf("all" to "全部类型", "text" to "文本", "link" to "链接", "image" to "图片",
        "video" to "视频", "code" to "代码", "file" to "文件")
    val kindLabels = mapOf("text" to "文本", "link" to "链接", "image" to "图片", "video" to "视频",
        "code" to "代码", "file" to "文件")
    val statusLabels = mapOf("new" to "未整理", "done" to "已整理", "archived" to "已归档")

    val allTags = remember(local.inbox) {
        local.inbox.flatMap { it.tags }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
    }
    val list = remember(local.inbox, q, statusF, kindF, tagF) {
        val kw = q.trim().lowercase()
        local.inbox.filter { r ->
            (statusF == "all" || r.status == statusF) &&
                (kindF == "all" || r.kind == kindF) &&
                (tagF.isBlank() || r.tags.contains(tagF)) &&
                (kw.isBlank() || (r.title + "\n" + r.text + "\n" + r.url + "\n" + r.tags.joinToString(" "))
                    .lowercase().contains(kw))
        }.sortedByDescending { it.ts }
    }
    val nNew = local.inbox.count { it.status == "new" }

    fun inboxTitle(r: InboxItem): String {
        if (r.title.isNotBlank()) return r.title
        val first = r.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (first.isNotBlank()) return first.take(40)
        val h = spHost(r.url)
        return if (h.isNotBlank()) h else "未命名"
    }

    fun convert(r: InboxItem, to: String) {
        when (to) {
            "note", "article" -> {
                val body = buildString {
                    if (r.img.isNotBlank()) append("![图片](").append(r.img).append(")\n\n")
                    if (r.text.isNotBlank()) append(r.text)
                    if (r.url.isNotBlank()) {
                        if (isNotEmpty()) append("\n\n")
                        append("[原链接](").append(r.url).append(")")
                    }
                }
                val n = notes.create(if (to == "article") "article" else "note")
                notes.save(n.id, body, r.tags)
                notes.rename(n.id, inboxTitle(r))
                local.markInboxConverted(r.id, to)
                Toast.makeText(ctx, if (to == "article") "已转为文章草稿" else "已转为笔记", Toast.LENGTH_SHORT).show()
            }
            "todo" -> {
                todos.add(inboxTitle(r), pri = 0, notes = r.text, tags = r.tags)
                local.markInboxConverted(r.id, "todo")
                Toast.makeText(ctx, "已转为待办", Toast.LENGTH_SHORT).show()
            }
            "clip" -> {
                clips.add(r.url, title = inboxTitle(r), desc = spClean(r.text).take(600), tags = r.tags)
                local.markInboxConverted(r.id, "clip")
                Toast.makeText(ctx, "已转为剪藏", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item("in-add") {
            CardBox(padding = PaddingValues(14.dp)) {
                SpCardHead("📥", "收集箱", "先把想到的、看到的丢进来")
                Spacer(Modifier.height(8.dp))
                SpField(text, { text = it }, "收集任何东西：一句话、一个链接、一段代码…", minHeight = 62)
                if (pendingImg.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🖼 已选图片", fontSize = 12.sp, color = pal.inkA1, modifier = Modifier.weight(1f))
                        SpBtn("移除") { pendingImg = "" }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SpChipRow(kind, listOf("auto" to "自动识别") + kinds.drop(1)) { kind = it }
                Spacer(Modifier.height(6.dp))
                SpField(title, { title = it }, "标题（可选）", singleLine = true)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f)) { SpField(tags, { tags = it }, "标签，逗号分隔", singleLine = true) }
                    Spacer(Modifier.width(6.dp))
                    SpBtn("🖼 加图片") { imgPicker.launch("image/*") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpBtn("📥 收集", primary = true) {
                        val ok = local.addInboxItem(
                            text = text, img = pendingImg, kind = kind,
                            title = title, tags = spParseTags(tags)
                        )
                        if (ok) {
                            text = ""; title = ""; tags = ""; pendingImg = ""; kind = "auto"
                            Toast.makeText(ctx, "已收集，待整理", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(ctx, "先写点内容或加一张图片", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        item("in-filters") {
            Column {
                SpChipRow(statusF, listOf(
                    "new" to "未整理 $nNew", "done" to "已整理", "archived" to "已归档", "all" to "全部"
                )) { statusF = it }
                Spacer(Modifier.height(8.dp))
                SearchField(value = q, onValueChange = { q = it }, placeholder = "搜收集箱")
                Spacer(Modifier.height(8.dp))
                SpChipRow(kindF, kinds) { kindF = it }
                if (allTags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (tagF.isNotBlank()) TagChip("#$tagF ✕", onClick = { tagF = "" }, active = true)
                        allTags.forEach { t -> TagChip("#$t", onClick = { tagF = if (tagF == t) "" else t }, active = tagF == t) }
                    }
                }
            }
        }

        if (sel.isNotEmpty()) {
            item("in-batch") {
                CardBox(padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("已选 ${sel.size} 条", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = pal.dim, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SpBtn("标记已整理") {
                            sel.forEach { local.setInboxStatus(it, "done") }; sel = emptySet()
                        }
                        SpBtn("归档") {
                            sel.forEach { local.setInboxStatus(it, "archived") }; sel = emptySet()
                        }
                        SpBtn("删除", danger = true) {
                            sel.forEach { local.removeInbox(it) }; sel = emptySet()
                            Toast.makeText(ctx, "已删除", Toast.LENGTH_SHORT).show()
                        }
                        SpBtn("清除选择") { sel = emptySet() }
                    }
                }
            }
        }

        if (list.isEmpty()) {
            item("in-empty") {
                EmptyState("📥", "这里还是空的", if (q.isNotBlank() || tagF.isNotBlank() || kindF != "all" || statusF != "new") "换个筛选条件看看。" else "把想到的、看到的先丢进来，回头再分类。")
            }
        }

        items(list, key = { it.id }) { r ->
            CardBox(padding = PaddingValues(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(
                            if (sel.contains(r.id)) pal.inkA1 else pal.glassHi
                        ).clickable {
                            sel = if (sel.contains(r.id)) sel - r.id else sel + r.id
                        },
                        contentAlignment = Alignment.Center
                    ) { if (sel.contains(r.id)) Text("✓", fontSize = 11.sp, color = XY_INK) }
                    Spacer(Modifier.width(7.dp))
                    Text(kindLabels[r.kind] ?: "文本", fontSize = 10.sp, color = pal.inkA1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(pal.glassHi).padding(horizontal = 5.dp, vertical = 2.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        inboxTitle(r), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(statusLabels[r.status] ?: r.status, fontSize = 10.sp, color = if (r.status == "new") pal.inkA1 else pal.mute)
                }
                Spacer(Modifier.height(3.dp))
                Text(spFmtTime(r.ts), fontSize = 10.5.sp, color = pal.mute, modifier = Modifier.padding(start = 25.dp))
                if (r.img.isNotBlank()) {
                    val bmp = remember(r.img) { runCatching { BitmapFactory.decodeFile(r.img) }.getOrNull() }
                    if (bmp != null) {
                        Spacer(Modifier.height(6.dp))
                        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                    }
                }
                if (r.text.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text(r.text, fontSize = 12.5.sp, lineHeight = 19.sp, color = pal.dim, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                if (r.url.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(r.url, fontSize = 11.5.sp, color = pal.inkA1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { openUrl(ctx, r.url) })
                }
                if (r.tags.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.tags.forEach { t -> TagChip("#$t", onClick = { tagF = t }, active = tagF == t) }
                    }
                }
                if (r.convertedTo.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "已转为" + when (r.convertedTo) {
                            "todo" -> "待办"; "clip" -> "剪藏"; "article" -> "文章"; else -> "笔记"
                        },
                        fontSize = 11.sp, color = pal.mute
                    )
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpBtn("→ 笔记", primary = true) { convert(r, "note") }
                    SpBtn("→ 待办") { convert(r, "todo") }
                    SpBtn("→ 剪藏") { convert(r, "clip") }
                    SpBtn("→ 文章") { convert(r, "article") }
                    SpBtn("编辑") { editId = r.id }
                    when (r.status) {
                        "new" -> SpBtn("标记已整理") { local.setInboxStatus(r.id, "done") }
                        "done" -> SpBtn("退回未整理") { local.setInboxStatus(r.id, "new") }
                        "archived" -> SpBtn("退回未整理") { local.setInboxStatus(r.id, "new") }
                    }
                    if (r.status != "archived" && r.status != "new") {
                        SpBtn("归档") { local.setInboxStatus(r.id, "archived") }
                    }
                    SpBtn("删除", danger = true) {
                        local.removeInbox(r.id)
                        Toast.makeText(ctx, "已删除", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val editing = local.inbox.firstOrNull { it.id == editId }
    if (editing != null) {
        SpInboxEditDialog(editing, onDismiss = { editId = "" }) { k, t, u, tg, body ->
            local.updateInbox(editing.id, kind = k, title = t, url = u, tags = spParseTags(tg), text = body)
            editId = ""
            Toast.makeText(ctx, "已保存", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun SpInboxEditDialog(
    item: InboxItem,
    onDismiss: () -> Unit,
    onSave: (kind: String, title: String, url: String, tags: String, text: String) -> Unit
) {
    val pal = LocalXyPal.current
    var kind by remember { mutableStateOf(item.kind) }
    var title by remember { mutableStateOf(item.title) }
    var url by remember { mutableStateOf(item.url) }
    var tags by remember { mutableStateOf(item.tags.joinToString(", ")) }
    var text by remember { mutableStateOf(item.text) }
    val kindOpts = listOf("text" to "文本", "link" to "链接", "image" to "图片", "video" to "视频", "code" to "代码", "file" to "文件")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.bgSoft,
        title = { Text("编辑收集", color = pal.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SpChipRow(kind, kindOpts) { kind = it }
                SpField(title, { title = it }, "标题（可留空）", singleLine = true)
                SpField(url, { url = it }, "链接（可留空）", singleLine = true)
                SpField(tags, { tags = it }, "标签，逗号分隔", singleLine = true)
                SpField(text, { text = it }, "正文", minHeight = 80)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(kind, title, url, tags, text) }) { Text("保存", color = pal.inkA1) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = pal.mute) } }
    )
}

/* =========================================================================
   笔记（对齐网页端：笔记 / 灵感 / 摘录 / 文章 的统一清单）
   ========================================================================= */

private data class SpNoteRow(
    val id: String, val kind: String, val title: String, val excerpt: String,
    val tags: List<String>, val at: Long, val pinned: Boolean, val source: String
)

@Composable
fun SpaceNotesTab(
    local: Local,
    notes: Notes,
    onOpenNote: (String?) -> Unit,
    onOpenIdeas: () -> Unit,
    onOpenExtracts: () -> Unit
) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    var kind by rememberSaveable { mutableStateOf("all") }
    var q by rememberSaveable { mutableStateOf("") }
    var tagF by rememberSaveable { mutableStateOf("") }

    val allRows = remember(local.ideas, local.extracts, notes.notes) {
        val out = ArrayList<SpNoteRow>()
        notes.active.forEach { n ->
            out += SpNoteRow(
                id = n.id, kind = n.kind, title = n.title,
                excerpt = spClean(n.content).take(140), tags = n.tags,
                at = n.updatedAt.takeIf { it > 0 } ?: n.createdAt, pinned = n.pinned, source = "note"
            )
        }
        local.sortedIdeas.forEach { i ->
            out += SpNoteRow(
                id = i.id, kind = "idea", title = spClean(i.text).take(36).ifBlank { "（空）" },
                excerpt = i.text.replace(Regex("\\s+"), " ").take(140), tags = spHashtags(i.text),
                at = i.ts, pinned = i.pinned, source = "idea"
            )
        }
        local.sortedExtracts.forEach { e ->
            out += SpNoteRow(
                id = e.id, kind = "excerpt", title = e.postTitle.ifBlank { spClean(e.text).take(30) }.ifBlank { "摘录" },
                excerpt = spClean(e.text).take(140), tags = emptyList(),
                at = e.ts, pinned = false, source = "extract"
            )
        }
        out
    }
    val allTags = remember(allRows) {
        allRows.flatMap { it.tags }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }.take(20)
    }
    val shown = remember(allRows, kind, q, tagF) {
        val kw = q.trim().lowercase()
        allRows.filter { r ->
            (kind == "all" || r.kind == kind) &&
                (tagF.isBlank() || r.tags.contains(tagF)) &&
                (kw.isBlank() || (r.title + "\n" + r.excerpt + "\n" + r.tags.joinToString(" "))
                    .lowercase().contains(kw))
        }.sortedWith(compareByDescending<SpNoteRow> { it.pinned }.thenByDescending { it.at })
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item("nt-head") {
            CardBox(padding = PaddingValues(14.dp)) {
                SpCardHead("📝", "笔记", "共 ${allRows.size} 条 · 只存本机")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SpBtn("＋ 新建笔记", primary = true) {
                        val n = notes.create("note")
                        onOpenNote(n.id)
                    }
                    SpBtn("＋ 灵感随记") { onOpenIdeas() }
                    SpBtn("摘录本") { onOpenExtracts() }
                }
            }
        }
        item("nt-filters") {
            Column {
                SpChipRow(kind, listOf(
                    "all" to "全部", "note" to "笔记", "idea" to "灵感", "excerpt" to "摘录", "article" to "文章"
                )) { kind = it }
                Spacer(Modifier.height(8.dp))
                SearchField(value = q, onValueChange = { q = it }, placeholder = "搜标题 / 正文 / 标签")
                if (allTags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagChip("全部", onClick = { tagF = "" }, active = tagF.isBlank())
                        allTags.forEach { t -> TagChip("#$t", onClick = { tagF = if (tagF == t) "" else t }, active = tagF == t) }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item("nt-empty") {
                EmptyState("📝", "还没有笔记", if (allRows.isEmpty()) "写一条，或者从收集箱把一条转成笔记。" else "换个筛选条件看看。")
            }
        }
        items(shown, key = { it.source + ":" + it.id }) { r ->
            CardBox(padding = PaddingValues(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        spKindLabel(r.kind), fontSize = 10.sp, color = pal.inkA1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(pal.glassHi).padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    if (r.pinned) {
                        Spacer(Modifier.width(5.dp))
                        Text("置顶", fontSize = 10.sp, color = pal.star,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(pal.glassHi).padding(horizontal = 5.dp, vertical = 2.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        r.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(spFmtTime(r.at), fontSize = 10.5.sp, color = pal.mute)
                if (r.excerpt.isNotBlank() && r.excerpt != r.title) {
                    Spacer(Modifier.height(4.dp))
                    Text(r.excerpt, fontSize = 12.5.sp, lineHeight = 19.sp, color = pal.dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (r.tags.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        r.tags.forEach { t -> TagChip("#$t", onClick = { tagF = t }, active = tagF == t) }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (r.source) {
                        "note" -> {
                            SpBtn("编辑", primary = true) { onOpenNote(r.id) }
                            if (r.kind != "article") SpBtn("转为文章") { notes.setKind(r.id, "article"); Toast.makeText(ctx, "已转为文章", Toast.LENGTH_SHORT).show() }
                            else SpBtn("转回笔记") { notes.setKind(r.id, "note") }
                            SpBtn(if (r.pinned) "取消置顶" else "置顶") { notes.togglePin(r.id) }
                            SpBtn("删除", danger = true) {
                                notes.toTrash(r.id)
                                Toast.makeText(ctx, "已移进回收站", Toast.LENGTH_SHORT).show()
                            }
                        }
                        "idea" -> {
                            SpBtn("打开随记", primary = true) { onOpenIdeas() }
                            SpBtn(if (r.pinned) "取消置顶" else "置顶") { local.togglePinIdea(r.id) }
                            SpBtn("删除", danger = true) { local.removeIdea(r.id) }
                        }
                        else -> {
                            SpBtn("打开摘录本", primary = true) { onOpenExtracts() }
                            SpBtn("删除", danger = true) { local.removeExtract(r.id) }
                        }
                    }
                }
            }
        }
    }
}

/* =========================================================================
   剪藏
   ========================================================================= */

@Composable
fun SpaceClipsTab(clips: Clips, notes: Notes) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current

    var url by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var desc by rememberSaveable { mutableStateOf("") }
    var excerpt by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }

    var q by rememberSaveable { mutableStateOf("") }
    var statusF by rememberSaveable { mutableStateOf("") }
    var tagF by rememberSaveable { mutableStateOf("") }
    var editId by rememberSaveable { mutableStateOf("") }

    val stLabels = mapOf("unread" to "未读", "reading" to "在读", "done" to "已读")
    val allTags = remember(clips.items) {
        clips.items.flatMap { it.tags }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }
    }
    val list = remember(clips.items, q, statusF, tagF) {
        val kw = q.trim().lowercase()
        clips.active.filter { c ->
            (statusF.isBlank() || c.status == statusF) &&
                (tagF.isBlank() || c.tags.contains(tagF)) &&
                (kw.isBlank() || (c.title + "\n" + c.desc + "\n" + c.excerpt + "\n" + c.note + "\n" + c.url + "\n" + c.tags.joinToString(" "))
                    .lowercase().contains(kw))
        }
    }

    fun clipToNote(c: Clip) {
        val body = buildString {
            if (c.desc.isNotBlank()) append(c.desc).append("\n\n")
            if (c.excerpt.isNotBlank()) append("> ").append(c.excerpt).append("\n\n")
            if (c.note.isNotBlank()) append(c.note).append("\n\n")
            if (c.url.isNotBlank()) append("[原链接](").append(c.url).append(")")
        }.trim()
        val n = notes.create("note")
        notes.save(n.id, body.ifBlank { c.title.ifBlank { c.url } }, c.tags)
        if (c.title.isNotBlank()) notes.rename(n.id, c.title)
        Toast.makeText(ctx, "已转为笔记", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item("cl-add") {
            CardBox(padding = PaddingValues(14.dp)) {
                SpCardHead("✂️", "剪藏", "看到好文章先存着，回头再读")
                Spacer(Modifier.height(8.dp))
                SpField(url, { url = it }, "粘贴网址 https://…", singleLine = true)
                Spacer(Modifier.height(6.dp))
                SpField(title, { title = it }, "标题（可留空）", singleLine = true)
                Spacer(Modifier.height(6.dp))
                SpField(desc, { desc = it }, "一句话描述 / 为什么想留着（可留空）")
                Spacer(Modifier.height(6.dp))
                SpField(excerpt, { excerpt = it }, "摘录原文片段（可留空）", singleLine = true)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SpField(tags, { tags = it }, "标签，逗号分隔", singleLine = true) }
                    Spacer(Modifier.width(8.dp))
                    SpBtn("✂️ 保存剪藏", primary = true) {
                        val r = clips.add(url, title, desc, excerpt, spParseTags(tags))
                        if (r != null) {
                            url = ""; title = ""; desc = ""; excerpt = ""; tags = ""
                            Toast.makeText(ctx, "已保存剪藏", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(ctx, "网址、标题、描述至少填一样", Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text("受跨域限制，网页正文不会自动抓取；标题、描述、摘录顺手贴一下就行。", fontSize = 11.sp, lineHeight = 16.sp, color = pal.mute)
            }
        }
        item("cl-filters") {
            Column {
                SpChipRow(statusF, listOf("" to "全部", "unread" to "未读", "reading" to "在读", "done" to "已读")) { statusF = it }
                Spacer(Modifier.height(8.dp))
                SearchField(value = q, onValueChange = { q = it }, placeholder = "搜剪藏")
                if (allTags.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (tagF.isNotBlank()) TagChip("#$tagF ✕", onClick = { tagF = "" }, active = true)
                        allTags.forEach { t -> TagChip("#$t", onClick = { tagF = if (tagF == t) "" else t }, active = tagF == t) }
                    }
                }
            }
        }
        if (list.isEmpty()) {
            item("cl-empty") {
                EmptyState("✂️", "还没有剪藏", "看到好文章，把链接和一句摘录存进来，回头再读。")
            }
        }
        items(list, key = { it.id }) { c ->
            var drag by remember(c.id) { mutableStateOf<Float?>(null) }
            CardBox(padding = PaddingValues(13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stLabels[c.status] ?: "未读", fontSize = 10.sp, color = if (c.status == "unread") pal.inkA1 else pal.mute,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(pal.glassHi).padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        c.title.ifBlank { spHost(c.url).ifBlank { "未命名剪藏" } },
                        fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(spFmtTime(c.createdAt), fontSize = 10.5.sp, color = pal.mute)
                }
                if (c.url.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        spHost(c.url).ifBlank { c.url } + " · " + c.url,
                        fontSize = 11.sp, color = pal.inkA1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { openUrl(ctx, c.url) }
                    )
                }
                if (c.desc.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(c.desc, fontSize = 12.5.sp, lineHeight = 19.sp, color = pal.dim)
                }
                if (c.excerpt.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Text("“" + c.excerpt + "”", fontSize = 12.sp, lineHeight = 19.sp, color = pal.dim)
                }
                if (c.tags.isNotEmpty()) {
                    Spacer(Modifier.height(5.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        c.tags.forEach { t -> TagChip("#$t", onClick = { tagF = t }, active = tagF == t) }
                    }
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    stLabels.keys.forEach { s ->
                        SpBtn(stLabels[s] ?: s, primary = c.status == s) { clips.setStatus(c.id, s) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("进度 ${drag?.toInt() ?: c.progress}%", fontSize = 11.sp, color = pal.mute, modifier = Modifier.width(62.dp))
                    Slider(
                        value = drag ?: c.progress.toFloat(),
                        onValueChange = { drag = it },
                        onValueChangeFinished = {
                            drag?.let { clips.setProgress(c.id, it.toInt()) }
                            drag = null
                        },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                SpField(c.note, { clips.setNote(c.id, it) }, "个人备注…", singleLine = true)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpBtn("→ 转为笔记", primary = true) { clipToNote(c) }
                    SpBtn("编辑") { editId = c.id }
                    SpBtn("删除", danger = true) {
                        clips.remove(c.id)
                        Toast.makeText(ctx, "已删除", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val editing = clips.items.firstOrNull { it.id == editId }
    if (editing != null) {
        SpClipEditDialog(editing, onDismiss = { editId = "" }) { t, u, d, e, tg ->
            clips.update(editing.id, title = t, url = u, desc = d, excerpt = e, tags = spParseTags(tg))
            editId = ""
            Toast.makeText(ctx, "已保存", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun SpClipEditDialog(
    c: Clip,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, desc: String, excerpt: String, tags: String) -> Unit
) {
    val pal = LocalXyPal.current
    var title by remember { mutableStateOf(c.title) }
    var url by remember { mutableStateOf(c.url) }
    var desc by remember { mutableStateOf(c.desc) }
    var excerpt by remember { mutableStateOf(c.excerpt) }
    var tags by remember { mutableStateOf(c.tags.joinToString(", ")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.bgSoft,
        title = { Text("编辑剪藏", color = pal.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SpField(title, { title = it }, "标题", singleLine = true)
                SpField(url, { url = it }, "网址", singleLine = true)
                SpField(tags, { tags = it }, "标签，逗号分隔", singleLine = true)
                SpField(desc, { desc = it }, "描述", minHeight = 60)
                SpField(excerpt, { excerpt = it }, "摘录原文", minHeight = 60)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, url, desc, excerpt, tags) }) { Text("保存", color = pal.inkA1) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = pal.mute) } }
    )
}

/* =========================================================================
   时间线
   ========================================================================= */

@Composable
fun SpaceTimelineTab(
    local: Local, notes: Notes, todos: Todos, clips: Clips, timeline: TimelineStore,
    onGoTab: (String) -> Unit
) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    var draft by rememberSaveable { mutableStateOf("") }
    var range by rememberSaveable { mutableStateOf("30") }   // 7 / 30 / all

    val days = when (range) { "7" -> 7; "30" -> 30; else -> 0 }
    val events = remember(local.inbox, local.ideas, local.extracts, notes.notes, todos.items, clips.items, timeline.items, range) {
        spEvents(local, notes, todos, clips, timeline, days)
    }
    val groups = remember(events) {
        val order = ArrayList<String>()
        val map = HashMap<String, MutableList<SpEvent>>()
        events.forEach { e ->
            val d = spTodayStr(e.at)
            if (!map.containsKey(d)) { map[d] = ArrayList(); order.add(d) }
            map[d]!!.add(e)
        }
        order.map { it to (map[it] ?: emptyList()) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item("tl-add") {
            CardBox(padding = PaddingValues(14.dp)) {
                SpCardHead("🕰", "时间线", "各模块动作自动汇总 + 手动记一笔")
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SpField(draft, { draft = it }, "例：读完某篇文章、和谁聊了一个想法…", singleLine = true) }
                    Spacer(Modifier.width(8.dp))
                    SpBtn("记下", primary = true) {
                        if (timeline.add(draft)) {
                            draft = ""
                            Toast.makeText(ctx, "已记下", Toast.LENGTH_SHORT).show()
                        } else Toast.makeText(ctx, "先写点什么", Toast.LENGTH_SHORT).show()
                    }
                }
                Spacer(Modifier.height(8.dp))
                SpChipRow(range, listOf("7" to "近 7 天", "30" to "近 30 天", "all" to "全部")) { range = it }
            }
        }
        if (groups.isEmpty()) {
            item("tl-empty") {
                EmptyState("🕰", "这段时间还没有活动", "写一条笔记、加一个待办，或者在上面手动记一笔。")
            }
        }
        groups.forEach { (day, evs) ->
            item("tl-g-" + day) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(day, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        spWeekday(runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).parse(day)!!.time }.getOrDefault(0L))
                            + " · ${evs.size} 件",
                        fontSize = 11.sp, color = pal.mute
                    )
                }
            }
            item("tl-c-" + day) {
                CardBox(padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    evs.forEach { e ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onGoTab(e.tab) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(spHm(e.at), fontSize = 11.sp, color = pal.mute, modifier = Modifier.width(44.dp))
                            Text(e.icon, fontSize = 13.sp)
                            Spacer(Modifier.width(6.dp))
                            Text(e.text, fontSize = 12.5.sp, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

/* =========================================================================
   标签
   ========================================================================= */

data class SpTagRef(val tab: String, val label: String, val title: String, val id: String)

@Composable
fun SpaceTagsTab(local: Local, notes: Notes, todos: Todos, clips: Clips, onGoTab: (String) -> Unit) {
    val pal = LocalXyPal.current
    var cur by rememberSaveable { mutableStateOf("") }

    val map = remember(local.inbox, local.ideas, notes.notes, todos.items, clips.items) {
        val m = LinkedHashMap<String, MutableList<SpTagRef>>()
        fun add(tag: String, ref: SpTagRef) {
            val t = tag.trim().take(20)
            if (t.isEmpty()) return
            if (!m.containsKey(t)) m[t] = ArrayList()
            m[t]!!.add(ref)
        }
        local.inbox.forEach { r ->
            val title = r.title.ifBlank { spClean(r.text).take(36) }.ifBlank { "（空）" }
            r.tags.forEach { add(it, SpTagRef("inbox", "收集箱", title, r.id)) }
        }
        notes.active.forEach { n ->
            val title = n.title.ifBlank { spClean(n.content).take(36) }.ifBlank { "（空）" }
            n.tags.forEach { add(it, SpTagRef("notes", spKindLabel(n.kind), title, n.id)) }
        }
        local.ideas.forEach { i ->
            spHashtags(i.text).forEach { add(it, SpTagRef("notes", "灵感", spClean(i.text).take(36).ifBlank { "（空）" }, i.id)) }
        }
        todos.items.forEach { t ->
            t.tags.forEach { add(it, SpTagRef("todos", "待办", t.text, t.id)) }
        }
        clips.items.forEach { c ->
            val title = c.title.ifBlank { c.url.ifBlank { "未命名剪藏" } }
            c.tags.forEach { add(it, SpTagRef("clips", "剪藏", title, c.id)) }
        }
        m.toList().sortedByDescending { it.second.size }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (map.isEmpty()) {
            item("tg-empty") {
                EmptyState("🏷", "还没有标签", "在收集、笔记、待办或剪藏里写上标签，这里会自动汇总。")
            }
        } else {
            item("tg-cloud") {
                CardBox(padding = PaddingValues(14.dp)) {
                    SpCardHead("🏷", "标签", "共 ${map.size} 个")
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        map.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                row.forEach { (t, refs) ->
                                    Box(Modifier.weight(1f)) {
                                        TagChip("#$t ${refs.size}", onClick = { cur = if (cur == t) "" else t }, active = cur == t)
                                    }
                                }
                                repeat(3 - row.size) { Box(Modifier.weight(1f)) {} }
                            }
                        }
                    }
                }
            }
            val sel = map.firstOrNull { it.first == cur }
            if (sel == null) {
                item("tg-hint") {
                    Text("点一个标签，看看跨模块的同标签内容。", fontSize = 12.sp, color = pal.mute,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            } else {
                item("tg-head") {
                    Text("#${sel.first} · ${sel.second.size} 条", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
                }
                items(sel.second, key = { it.tab + ":" + it.id }) { ref ->
                    CardBox(padding = PaddingValues(horizontal = 13.dp, vertical = 11.dp), onClick = { onGoTab(ref.tab) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ref.label, fontSize = 10.sp, color = pal.inkA1,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(pal.glassHi).padding(horizontal = 5.dp, vertical = 2.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(ref.title, fontSize = 13.sp, color = pal.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
