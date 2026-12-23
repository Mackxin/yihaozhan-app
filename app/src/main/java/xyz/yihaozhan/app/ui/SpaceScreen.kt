package xyz.yihaozhan.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import xyz.yihaozhan.app.data.Clips
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.Notes
import xyz.yihaozhan.app.data.Prefs
import xyz.yihaozhan.app.data.SpaceStore
import xyz.yihaozhan.app.data.TimelineStore
import xyz.yihaozhan.app.data.Todos
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/* =========================================================================
   App 2.9.32：我的空间（对齐网页端 #/space 的 8 个页签）
   -------------------------------------------------------------------------
   · 总览：网页同款 7 个模块（日期时钟到秒 + 每日一句 / 快速记录 / 今日待办 /
     今日统计 / 最近新增 / 常用网站 / 近期活动）。模块默认顺序与显隐来自站点后台
     app.json 的 space.widgets；本机可在「⚙️ 管理」里另调（存 Prefs.spaceModules）。
   · 收集箱 / 笔记 / 创作 / 待办 / 剪藏 / 时间线 / 标签：原生页签。
   ========================================================================= */

data class SpMod(val id: String, val emoji: String, val label: String)

val SPACE_MODS: List<SpMod> = listOf(
    SpMod("quick", "⚡", "快速记录"),
    SpMod("date", "🕐", "今日日期时间"),
    SpMod("today", "✅", "今日待办"),
    SpMod("stats", "📊", "今日统计"),
    SpMod("recent", "🕰", "最近新增"),
    SpMod("common", "🧭", "常用网站"),
    SpMod("activity", "📌", "近期活动")
)
val SPACE_MOD_IDS: List<String> = SPACE_MODS.map { it.id }

/** 页签（跟网页端 8 个一致） */
val SPACE_TABS: List<Pair<String, String>> = listOf(
    "overview" to "总览", "inbox" to "收集箱", "notes" to "笔记", "write" to "创作",
    "todos" to "待办", "clips" to "剪藏", "timeline" to "时间线", "tags" to "标签"
)
val SPACE_TAB_ICON: Map<String, String> = mapOf(
    "overview" to "🧰", "inbox" to "📥", "notes" to "📝", "write" to "✍️",
    "todos" to "✅", "clips" to "✂️", "timeline" to "🕰", "tags" to "🏷"
)

/* ------------------------------ 小工具 ------------------------------ */

fun spPad(n: Int): String = if (n < 10) "0$n" else "$n"

fun spTodayStr(ts: Long = System.currentTimeMillis()): String {
    val d = Date(ts)
    val c = Calendar.getInstance().apply { time = d }
    return "${c.get(Calendar.YEAR)}-${spPad(c.get(Calendar.MONTH) + 1)}-${spPad(c.get(Calendar.DAY_OF_MONTH))}"
}

fun spHm(ts: Long): String {
    val c = Calendar.getInstance().apply { time = Date(ts) }
    return "${spPad(c.get(Calendar.HOUR_OF_DAY))}:${spPad(c.get(Calendar.MINUTE))}"
}

fun spHms(ts: Long): String {
    val c = Calendar.getInstance().apply { time = Date(ts) }
    return "${spPad(c.get(Calendar.HOUR_OF_DAY))}:${spPad(c.get(Calendar.MINUTE))}:${spPad(c.get(Calendar.SECOND))}"
}

fun spWeekday(ts: Long): String =
    arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[Calendar.getInstance().apply { time = Date(ts) }.get(Calendar.DAY_OF_WEEK) - 1]

/** 「12-23 09:12」—— 列表里的时间戳 */
fun spStamp(ts: Long): String {
    if (ts <= 0L) return ""
    val c = Calendar.getInstance().apply { time = Date(ts) }
    return "${spPad(c.get(Calendar.MONTH) + 1)}-${spPad(c.get(Calendar.DAY_OF_MONTH))} ${spHm(ts)}"
}

/** 「12月23日 09:12」—— 网页端 fmtTime 那个口径 */
fun spFmtTime(ts: Long): String {
    val c = Calendar.getInstance().apply { time = Date(ts) }
    return "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日 ${spHm(ts)}"
}

fun spClean(s: String?): String = (s ?: "").replace(Regex("\\s+"), " ").trim()

fun spHost(u: String): String = runCatching { Uri.parse(u).host.orEmpty().removePrefix("www.") }.getOrDefault("")

fun spKindLabel(kind: String): String = when (kind) {
    "article" -> "文章"
    "idea" -> "灵感"
    "excerpt" -> "摘录"
    else -> "笔记"
}

/* 每日一句：跟网页端 DAILY_HINTS 同一份（按本地正午天序号取模，一天一句、过零点自动换） */
val SP_DAILY_HINTS: List<String> = listOf(
    "今天也要慢慢来", "先把眼前这一件小事做好", "喝口水，再继续", "不着急，一天只做几件事就够",
    "想到什么就记一句", "允许自己今天只完成一半", "把难的那件拆成两步试试", "今天的风也不错",
    "少刷一会儿，多睡一会儿", "做完了就夸自己一句", "先把窗打开透透气", "今天适合把拖了很久的链接点开",
    "一步一步来，别和自己较劲", "慢一点也没关系，方向对了就行", "累了就歇，歇够再走", "今天只跟昨天的自己比",
    "把想说的话写下来，会清楚很多", "阳光好的话，出门走十分钟", "整理一下桌面，心里也会松一点", "能开始，就已经赢过昨天了",
    "今天不必事事都有答案", "好好吃饭，比什么都要紧", "留一点时间给没用但开心的事", "想不通就先放一放",
    "今天把一件小事做到底", "偶尔发呆也算正经事", "对自己说话也温柔一点", "少想一点，多做一些",
    "有点乱也没关系，慢慢理", "把今天过完，就是胜利", "别急，好事情要排队来", "给自己倒杯热水",
    "记得抬头看看天", "今天也在认真生活呀", "旧事翻篇，新页才写得开", "少熬一夜，多赚一天",
    "能笑一下就不算白过", "把心放稳，事情会顺的", "不用太满，刚刚好就行", "今天的你辛苦了",
    "别把明天的事提前发愁", "做完一件，划掉一件", "听听喜欢的歌再开工", "允许一切如其所是",
    "把步子放小一点，也能走到", "想放弃了就先休息十分钟"
)

fun spDayIndex(ts: Long): Long {
    val c = Calendar.getInstance().apply {
        time = Date(ts)
        set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    return Math.floorDiv(c.timeInMillis, 86400000L)
}

fun spDailyHint(ts: Long): String {
    val n = spDayIndex(ts) % SP_DAILY_HINTS.size
    return SP_DAILY_HINTS[((n + SP_DAILY_HINTS.size) % SP_DAILY_HINTS.size).toInt()]
}

/* ------------------------------ 共享小组件 ------------------------------ */

/** 输入框：玻璃底圆角，跟站内卡片一套风格 */
@Composable
fun SpField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minHeight: Int = 0
) {
    val pal = LocalXyPal.current
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = TextStyle(fontSize = 13.5.sp, lineHeight = 20.sp, color = pal.text),
            cursorBrush = SolidColor(pal.inkA1),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (minHeight > 0) Modifier.height(minHeight.dp) else Modifier),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(placeholder, fontSize = 13.sp, lineHeight = 20.sp, color = pal.mute)
                    }
                    inner()
                }
            }
        )
    }
}

/** 小胶囊按钮：主按钮走渐变底 + 深墨字（跟网页端 .sp-btn--pri 一个意思） */
@Composable
fun SpBtn(text: String, primary: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .then(if (primary) Modifier.background(pal.grad()) else Modifier.background(pal.glassHi))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                primary -> XY_INK
                danger -> pal.star
                else -> pal.dim
            }
        )
    }
}

/** 卡片小标题：emoji + 标题 + 右侧可选说明 */
@Composable
fun SpCardHead(emoji: String, title: String, trailing: String = "") {
    val pal = LocalXyPal.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text(
            title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold,
            color = pal.text, modifier = Modifier.weight(1f)
        )
        if (trailing.isNotBlank()) {
            Text(trailing, fontSize = 11.sp, color = pal.mute)
        }
    }
}

/** 胶囊页签行（横向滚动） */
@Composable
fun SpChipRow(active: String, items: List<Pair<String, String>>, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (k, label) -> TagChip(label, onClick = { onPick(k) }, active = active == k) }
    }
}

/* ------------------------------ 空间主入口 ------------------------------ */

@Composable
fun SpaceScreen(
    local: Local,
    notes: Notes,
    todos: Todos,
    clips: Clips,
    timeline: TimelineStore,
    space: SpaceStore,
    prefs: Prefs,
    backendMods: List<Pair<String, Boolean>>,
    onOpenIdeas: () -> Unit,
    onOpenNote: (String?) -> Unit,
    onOpenExtracts: () -> Unit
) {
    LaunchedEffect(space) { space.ensureLoaded() }
    var tab by rememberSaveable { mutableStateOf("overview") }
    val pal = LocalXyPal.current

    Column(Modifier.fillMaxSize()) {
        /* 页签条：总览 / 收集箱 / 笔记 / 创作 / 待办 / 剪藏 / 时间线 / 标签 */
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SPACE_TABS.forEach { (id, label) ->
                HeadPill(SPACE_TAB_ICON[id].orEmpty() + " " + label, tab == id) { tab = id }
            }
        }
        when (tab) {
            "inbox" -> SpaceInboxTab(local, notes, todos, clips)
            "notes" -> SpaceNotesTab(local, notes, onOpenNote = onOpenNote, onOpenIdeas = onOpenIdeas, onOpenExtracts = onOpenExtracts)
            "write" -> NoteScreen(notes = notes, onBack = { tab = "overview" }, heading = "创作")
            "todos" -> TodoScreen(onBack = { tab = "overview" })
            "clips" -> SpaceClipsTab(clips, notes)
            "timeline" -> SpaceTimelineTab(local, notes, todos, clips, timeline, onGoTab = { tab = it })
            "tags" -> SpaceTagsTab(local, notes, todos, clips, onGoTab = { tab = it })
            else -> SpaceOverview(
                local = local, notes = notes, todos = todos, clips = clips, timeline = timeline,
                prefs = prefs, backendMods = backendMods,
                onGoTab = { tab = it },
                onOpenIdeas = onOpenIdeas, onOpenNote = onOpenNote, onOpenExtracts = onOpenExtracts
            )
        }
    }
}

/** 本机最终生效的模块顺序：本机调过听本机的，否则跟后台默认；后台没给就内置默认（快速记录第一） */
fun spVisibleMods(prefs: Prefs, backendMods: List<Pair<String, Boolean>>): List<String> {
    val backend = backendMods.filter { it.second }.map { it.first }.filter { it in SPACE_MOD_IDS }.distinct()
    val saved = prefs.spaceModules.split(',').map { it.trim() }.filter { it in SPACE_MOD_IDS }.distinct()
    return if (saved.isNotEmpty()) saved else backend.ifEmpty { SPACE_MOD_IDS }
}

/* ------------------------------ 总览 ------------------------------ */

@Composable
private fun SpaceOverview(
    local: Local,
    notes: Notes,
    todos: Todos,
    clips: Clips,
    timeline: TimelineStore,
    prefs: Prefs,
    backendMods: List<Pair<String, Boolean>>,
    onGoTab: (String) -> Unit,
    onOpenIdeas: () -> Unit,
    onOpenNote: (String?) -> Unit,
    onOpenExtracts: () -> Unit
) {
    val pal = LocalXyPal.current
    var manage by rememberSaveable { mutableStateOf(false) }
    val visible = spVisibleMods(prefs, backendMods)
    val total = local.inbox.size + local.ideas.size + local.extracts.size + notes.active.size + todos.items.size + clips.items.size

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "sp-head") {
            CardBox(padding = PaddingValues(horizontal = 16.dp, vertical = 13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "我的空间", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.01).em, color = pal.text
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("共 $total 条内容 · 只存这台手机", fontSize = 11.5.sp, color = pal.mute)
                    }
                    SpBtn(if (manage) "完成" else "⚙️ 管理", primary = manage) { manage = !manage }
                }
            }
        }

        if (manage) {
            item(key = "sp-manage") {
                SpManageCard(prefs, backendMods, visible)
            }
        }

        if (visible.isEmpty()) {
            item(key = "sp-empty") {
                EmptyState("🧰", "模块都关掉了", "点右上角「⚙️ 管理」把想看的打开，或点「恢复后台默认」。")
            }
        }

        items(visible, key = { "sp-w-" + it }) { id ->
            when (id) {
                "quick" -> SpWidgetQuick(local, notes)
                "date" -> SpWidgetDate()
                "today" -> SpWidgetToday(todos, onGoTab)
                "stats" -> SpWidgetStats(local, notes, todos, clips, onGoTab)
                "recent" -> SpWidgetRecent(local, notes, todos, clips, onGoTab)
                "common" -> SpWidgetCommon(local)
                "activity" -> SpWidgetActivity(local, notes, todos, clips, timeline, onGoTab)
            }
        }

        item(key = "sp-foot") {
            Text(
                "自动备份 12 小时一次，保留最近 5 份（设置 → 私人空间 · 3.0 可立即备份）。",
                fontSize = 11.sp, lineHeight = 17.sp, color = pal.mute,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** 模块管理卡（本机覆盖）：开关 + 上下移动；「恢复后台默认」清掉本机设置 */
@Composable
private fun SpManageCard(prefs: Prefs, backendMods: List<Pair<String, Boolean>>, visible: List<String>) {
    val pal = LocalXyPal.current
    val backend = backendMods.filter { it.second }.map { it.first }.filter { it in SPACE_MOD_IDS }.distinct()
    val hidden = SPACE_MOD_IDS.filter { it !in visible }

    fun save(list: List<String>) = prefs.updateSpaceModules(list)

    CardBox(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "显示与排序（本机）", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                color = pal.dim, modifier = Modifier.weight(1f)
            )
            SpBtn("恢复后台默认") { prefs.clearSpaceModules() }
        }
        Spacer(Modifier.height(4.dp))
        Text("上面是显示出来的，按这个顺序排；↑↓ 挪位置，点关掉的就藏起来（至少留一个）。", fontSize = 11.sp, lineHeight = 16.sp, color = pal.mute)
        Spacer(Modifier.height(8.dp))

        visible.forEachIndexed { i, id ->
            val m = SPACE_MODS.first { it.id == id }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(pal.glassHi)
                        .clickable {
                            if (visible.size > 1) save(visible - id)
                        },
                    contentAlignment = Alignment.Center
                ) { Text("✓", fontSize = 12.sp, color = pal.inkA1) }
                Spacer(Modifier.width(8.dp))
                Text("${m.emoji} ${m.label}", fontSize = 13.sp, color = pal.text, modifier = Modifier.weight(1f))
                SpBtn("↑") { if (i > 0) { val l = visible.toMutableList(); val t = l[i]; l[i] = l[i - 1]; l[i - 1] = t; save(l) } }
                Spacer(Modifier.width(5.dp))
                SpBtn("↓") { if (i < visible.size - 1) { val l = visible.toMutableList(); val t = l[i]; l[i] = l[i + 1]; l[i + 1] = t; save(l) } }
            }
        }
        hidden.forEach { id ->
            val m = SPACE_MODS.first { it.id == id }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(pal.glassHi)
                        .clickable { save(visible + id) },
                    contentAlignment = Alignment.Center
                ) { Text("+", fontSize = 13.sp, color = pal.mute) }
                Spacer(Modifier.width(8.dp))
                Text("${m.emoji} ${m.label}", fontSize = 13.sp, color = pal.mute, modifier = Modifier.weight(1f))
                Text("已隐藏", fontSize = 11.sp, color = pal.mute)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "后台默认：" + (if (backend.isEmpty()) "（未配置，用内置默认）" else backend.joinToString(" → ") {
                (SPACE_MODS.firstOrNull { m -> m.id == it }?.label ?: it)
            }),
            fontSize = 11.sp, lineHeight = 16.sp, color = pal.mute
        )
    }
}

/* -------- 模块 1：快速记录 -------- */

@Composable
private fun SpWidgetQuick(local: Local, notes: Notes) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    var txt by rememberSaveable { mutableStateOf("") }

    fun save(kind: String) {
        val t = txt.trim()
        if (t.isEmpty()) { Toast.makeText(ctx, "先写点什么", Toast.LENGTH_SHORT).show(); return }
        when (kind) {
            "inbox" -> {
                local.addInboxItem(t, kind = "auto")
                Toast.makeText(ctx, "已收进收集箱", Toast.LENGTH_SHORT).show()
            }
            "note" -> {
                val n = notes.create("note")
                notes.save(n.id, t, emptyList())
                Toast.makeText(ctx, "已存为笔记", Toast.LENGTH_SHORT).show()
            }
            else -> {
                local.addIdea(t)
                Toast.makeText(ctx, "已存为灵感", Toast.LENGTH_SHORT).show()
            }
        }
        txt = ""
    }

    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("✍️", "快速记录")
        Spacer(Modifier.height(8.dp))
        SpField(txt, { txt = it }, "想到什么就先记下来… 可以贴链接、写一句、粘一段代码", minHeight = 62)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SpBtn("收进收集箱", primary = true) { save("inbox") }
            SpBtn("存为笔记") { save("note") }
            SpBtn("存为灵感") { save("idea") }
        }
    }
}

/* -------- 模块 2：今日日期时间（时钟到秒 + 每日一句） -------- */

@Composable
private fun SpWidgetDate() {
    val pal = LocalXyPal.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val c = Calendar.getInstance().apply { time = Date(now) }
    CardBox(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Text(spWeekday(now), fontSize = 12.sp, color = pal.mute, letterSpacing = 0.08.em)
        Spacer(Modifier.height(2.dp))
        Text(
            spHms(now),
            fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.02).em, color = pal.text
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "${c.get(Calendar.YEAR)} 年 ${c.get(Calendar.MONTH) + 1} 月 ${c.get(Calendar.DAY_OF_MONTH)} 日",
            fontSize = 12.5.sp, color = pal.dim
        )
        Spacer(Modifier.height(8.dp))
        Text(spDailyHint(now), fontSize = 12.5.sp, lineHeight = 19.sp, color = pal.inkA1)
    }
}

/* -------- 模块 3：今日待办 -------- */

@Composable
private fun SpWidgetToday(todos: Todos, onGoTab: (String) -> Unit) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    val today = spTodayStr()
    val list = remember(todos.items, today) {
        todos.items.filter { !it.done && (it.due.isEmpty() || it.due <= today) }
            .sortedWith(compareByDescending<xyz.yihaozhan.app.data.Todo> { it.pri }
                .thenBy { it.due.ifEmpty { "9999-99-99" } }
                .thenBy { it.at })
    }
    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("✅", "今日待办", "${list.size} 条")
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) {
            Text("今天没有到期的待办，轻松一下。", fontSize = 12.sp, color = pal.mute)
        } else {
            list.take(8).forEach { t ->
                val over = t.due.isNotEmpty() && t.due < today
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(pal.glassHi)
                            .clickable { todos.toggle(t.id) },
                        contentAlignment = Alignment.Center
                    ) {}
                    Spacer(Modifier.width(8.dp))
                    Text(
                        t.text, fontSize = 13.sp, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (over) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "逾期 ${t.due.takeLast(5)}", fontSize = 10.sp, color = pal.star,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(pal.glassHi)
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (list.size > 8) {
                Spacer(Modifier.height(4.dp))
                Text("还有 ${list.size - 8} 条，去待办页看", fontSize = 11.sp, color = pal.mute)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "打开待办 →", fontSize = 12.sp, color = pal.inkA1,
            modifier = Modifier.clickable { onGoTab("todos") }
        )
    }
}

/* -------- 模块 4：今日统计 -------- */

@Composable
private fun SpWidgetStats(local: Local, notes: Notes, todos: Todos, clips: Clips, onGoTab: (String) -> Unit) {
    val pal = LocalXyPal.current
    val today = spTodayStr()
    val nInbox = local.inbox.count { it.status == "new" }
    val nNotes = notes.active.size
    val doneToday = todos.items.count { it.done && it.doneAt > 0 && spTodayStr(it.doneAt) == today }
    val nClips = clips.items.count { it.status != "done" }
    val weekAgo = System.currentTimeMillis() - 7L * 86400000L
    val newWeek = local.inbox.count { it.ts >= weekAgo } +
        notes.notes.count { it.createdAt >= weekAgo } +
        todos.items.count { it.at >= weekAgo } +
        clips.items.count { it.createdAt >= weekAgo }

    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("📊", "今日统计")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpStatCell("$nInbox", "待整理", Modifier.weight(1f)) { onGoTab("inbox") }
            SpStatCell("$nNotes", "笔记", Modifier.weight(1f)) { onGoTab("notes") }
            SpStatCell("$doneToday", "今日完成", Modifier.weight(1f)) { onGoTab("todos") }
            SpStatCell("$nClips", "未读剪藏", Modifier.weight(1f)) { onGoTab("clips") }
        }
        Spacer(Modifier.height(8.dp))
        Text("近 7 天新增 $newWeek 条", fontSize = 11.sp, color = pal.mute)
    }
}

@Composable
private fun SpStatCell(value: String, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(pal.glassHi)
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = pal.inkA1)
        Spacer(Modifier.height(1.dp))
        Text(label, fontSize = 10.sp, color = pal.mute, maxLines = 1)
    }
}

/* -------- 模块 5：最近新增 -------- */

data class SpRecent(val tab: String, val icon: String, val label: String, val title: String, val at: Long)

fun spRecents(local: Local, notes: Notes, todos: Todos, clips: Clips): List<SpRecent> {
    val out = ArrayList<SpRecent>()
    local.inbox.forEach { r ->
        out += SpRecent("inbox", "📥", "收集箱", r.title.ifBlank { spClean(r.text).take(36).ifBlank { "（空）" } }, r.ts)
    }
    local.ideas.forEach { r ->
        out += SpRecent("notes", "🧠", "灵感", spClean(r.text).take(36).ifBlank { "（空）" }, r.ts)
    }
    local.extracts.forEach { r ->
        out += SpRecent("notes", "✂️", "摘录", r.text.replace(Regex("\\s+"), " ").take(36).ifBlank { "（空）" }, r.ts)
    }
    notes.active.forEach { n ->
        out += SpRecent("notes", "📝", spKindLabel(n.kind), n.title.ifBlank { spClean(n.content).take(36).ifBlank { "（空）" } }, n.updatedAt.takeIf { it > 0 } ?: n.createdAt)
    }
    todos.items.forEach { t ->
        out += SpRecent("todos", "✅", "待办", t.text.take(36), maxOf(t.at, t.doneAt))
    }
    clips.items.forEach { c ->
        out += SpRecent("clips", "✂️", "剪藏", c.title.ifBlank { c.url.ifBlank { "（未命名剪藏）" } }.take(36), c.updatedAt.takeIf { it > 0 } ?: c.createdAt)
    }
    out.sortByDescending { it.at }
    return out
}

@Composable
private fun SpWidgetRecent(local: Local, notes: Notes, todos: Todos, clips: Clips, onGoTab: (String) -> Unit) {
    val pal = LocalXyPal.current
    val list = spRecents(local, notes, todos, clips).take(6)
    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("🕰", "最近新增")
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) {
            Text("还没有内容。点上面「快速记录」记一条试试。", fontSize = 12.sp, color = pal.mute)
        } else {
            list.forEach { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onGoTab(r.tab) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(r.icon, fontSize = 13.sp)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        r.title, fontSize = 12.5.sp, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(r.label, fontSize = 10.sp, color = pal.inkA1)
                }
            }
        }
    }
}

/* -------- 模块 6：常用网站 -------- */

@Composable
private fun SpWidgetCommon(local: Local) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    val list = remember(local.visits) {
        local.visits.entries
            .filter { it.key.startsWith("http") }
            .sortedByDescending { it.value }
            .take(6)
            .map { e ->
                val name = local.recents.firstOrNull { it.url == e.key }?.name
                    ?.takeIf { it.isNotBlank() } ?: spHost(e.key).ifBlank { e.key }
                Triple(e.key, name, e.value)
            }
    }
    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("🧭", "常用网站")
        Spacer(Modifier.height(6.dp))
        if (list.isEmpty()) {
            Text("导航页多点几个站，这里会自动记住最常去的。", fontSize = 12.sp, color = pal.mute)
        } else {
            list.forEach { (url, name, n) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { openUrl(ctx, url) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(name, fontSize = 12.5.sp, color = pal.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(6.dp))
                    Text(spHost(url).ifBlank { "网站" } + " · $n 次", fontSize = 10.sp, color = pal.mute)
                }
            }
        }
    }
}

/* -------- 模块 7：近期活动 -------- */

@Composable
private fun SpWidgetActivity(
    local: Local, notes: Notes, todos: Todos, clips: Clips, timeline: TimelineStore,
    onGoTab: (String) -> Unit
) {
    val pal = LocalXyPal.current
    val ev = spEvents(local, notes, todos, clips, timeline, 7).take(6)
    CardBox(padding = PaddingValues(15.dp)) {
        SpCardHead("📌", "近期活动")
        Spacer(Modifier.height(6.dp))
        if (ev.isEmpty()) {
            Text("这一周还没有活动记录。", fontSize = 12.sp, color = pal.mute)
        } else {
            ev.forEach { e ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onGoTab(e.tab) }
                        .padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(e.icon, fontSize = 13.sp)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        e.text, fontSize = 12.5.sp, color = pal.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(spStamp(e.at).take(5), fontSize = 10.sp, color = pal.mute)
                }
            }
        }
    }
}
