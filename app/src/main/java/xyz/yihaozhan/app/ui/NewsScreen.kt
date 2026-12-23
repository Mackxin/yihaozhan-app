package xyz.yihaozhan.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import xyz.yihaozhan.app.reader.data.net.Http
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * App 2.9.30：今日新闻（原生内置页）—— 站点 #/news 的 Compose 版
 * 数据来自 60s API（MIT）：先走同站 api/news.php，失败本次退回直连。
 * 只放内存（NewsCache，10 分钟内切回不重拉）；不写任何本地存储。
 */

private const val NEWS_TTL = 10 * 60 * 1000L
private const val NEWS_SRC = "https://60s.viki.moe/v2/"

private data class NewsFeed(
    val date: String = "",
    val week: String = "",
    val lunar: String = "",
    val tip: String = "",
    val link: String = "",
    val news: List<String> = emptyList()
)

private data class HistItem(
    val year: String = "",
    val title: String = "",
    val desc: String = "",
    val link: String = ""
)

private data class HistData(
    val date: String = "",
    val items: List<HistItem> = emptyList()
)

private data class HotItem(
    val n: Int = 0,
    val title: String = "",
    val sub: String = "",
    val url: String = ""
)

private data class HotData(
    val list: List<HotItem> = emptyList(),
    val at: Long = 0L
)

private data class NewsResult(
    val data: Any? = null,
    val err: String = ""
)

/** 内存缓存，不落盘 */
private object NewsCache {
    var feed: NewsFeed? = null
    var hist: HistData? = null
    val hots: MutableMap<String, HotData> = mutableMapOf()
    var lastHot: String = "baidu"
    var at: Long = 0L

    fun reset() {
        feed = null
        hist = null
        hots.clear()
        at = 0L
    }
}

private val HOT_TABS = listOf(
    Triple("baidu", "百度热搜", "🔎"),
    Triple("weibo", "微博热搜", "🌤"),
    Triple("douyin", "抖音热点", "🎵")
)

private fun cleanText(s: String?): String =
    (s ?: "").replace(Regex("\\s+"), " ").trim()

private fun safeUrl(u: String?): String {
    val s = (u ?: "").trim()
    return if (s.startsWith("http://") || s.startsWith("https://")) s else ""
}

private fun directPath(key: String): String = when (key) {
    "60s" -> "60s"
    "history" -> "today-in-history"
    "baidu" -> "baidu/hot"
    else -> key
}

private fun fmtHotNum(v: Long): String = when {
    v >= 100_000_000L -> String.format(Locale.CHINA, "%.1f 亿", v / 100_000_000.0)
    v >= 10_000L -> String.format(Locale.CHINA, "%.1f 万", v / 10_000.0)
    else -> v.toString()
}

private fun hhmmss(ts: Long): String {
    if (ts <= 0L) return ""
    return SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date(ts))
}

private suspend fun httpJson(url: String): Pair<Int, JSONObject?> =
    withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("Accept", "application/json").build()
            Http.client.newCall(req).execute().use { resp ->
                val code = resp.code
                val txt = resp.body?.string().orEmpty()
                val obj = if (txt.trimStart().startsWith("{")) {
                    runCatching { JSONObject(txt) }.getOrNull()
                } else null
                code to obj
            }
        } catch (e: Exception) {
            0 to null
        }
    }

/** 拉一个源：先同源代理，再直连 60s */
private class NewsRepo(private val base: String) {

    var proxyDead: Boolean = false

    suspend fun load(key: String): NewsResult {
        if (!proxyDead && base.isNotBlank()) {
            val url = base + "/api/news.php?p=" + android.net.Uri.encode(key)
            val (st, obj) = httpJson(url)
            if (st == 200 && obj != null && obj.optInt("code", -1) == 200) {
                return NewsResult(obj.opt("data"), "")
            }
            val jc = obj?.optInt("code", -1) ?: -1
            if (st == 0 || st == 404 || st == 405 || st == 400 ||
                jc == 404 || jc == 405 || jc == 400 || (st == 200 && obj == null)
            ) {
                proxyDead = true
            }
            if (st == 429 || jc == 429) return NewsResult(null, "busy")
        }
        var res = httpJson(NEWS_SRC + directPath(key))
        if (res.first == 429) {
            delay(1500)
            res = httpJson(NEWS_SRC + directPath(key))
        }
        val obj = res.second
        if (res.first == 200 && obj != null && obj.optInt("code", -1) == 200) {
            return NewsResult(obj.opt("data"), "")
        }
        val busy = res.first == 429 || (obj != null && obj.optInt("code", -1) == 429)
        return NewsResult(null, if (busy) "busy" else "fail")
    }
}

private fun parseFeed(o: JSONObject): NewsFeed {
    val arr = o.optJSONArray("news")
    val list = ArrayList<String>()
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val t = cleanText(arr.optString(i))
            if (t.isNotEmpty()) list.add(t)
        }
    }
    return NewsFeed(
        date = o.optString("date"),
        week = cleanText(o.optString("day_of_week")),
        lunar = cleanText(o.optString("lunar_date")),
        tip = cleanText(o.optString("tip")),
        link = safeUrl(o.optString("link")),
        news = list
    )
}

private fun parseHist(o: JSONObject): HistData {
    val list = ArrayList<HistItem>()
    val arr = o.optJSONArray("items")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val it = HistItem(
                year = x.optString("year"),
                title = cleanText(x.optString("title")),
                desc = cleanText(x.optString("description")),
                link = safeUrl(x.optString("link"))
            )
            if (it.title.isNotEmpty()) list.add(it)
        }
    }
    return HistData(o.optString("date"), list)
}

private fun parseHot(o: JSONArray): List<HotItem> {
    val list = ArrayList<HotItem>()
    for (i in 0 until o.length()) {
        val x = o.optJSONObject(i) ?: continue
        val title = cleanText(
            if (x.has("title")) x.optString("title") else x.optString("name")
        )
        if (title.isEmpty()) continue
        var sub = ""
        if (x.has("score_desc")) {
            sub = cleanText(x.optString("score_desc"))
        } else if (x.has("hot_value") || x.has("hot")) {
            val v = if (x.has("hot_value")) x.optLong("hot_value", 0L)
            else x.optLong("hot", 0L)
            sub = fmtHotNum(v)
        }
        val urlRaw = when {
            x.has("url") -> x.optString("url")
            x.has("link") -> x.optString("link")
            else -> x.optString("mobileUrl")
        }
        val rank = if (x.optInt("rank", 0) > 0) x.optInt("rank", 0) else i + 1
        list.add(HotItem(rank, title, sub, safeUrl(urlRaw)))
        if (list.size >= 30) break
    }
    return list
}

@Composable
fun NewsScreen(
    base: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    val pal = LocalXyPal.current
    val scope = rememberCoroutineScope()
    val repo = remember(base) { NewsRepo(base) }

    /* 朗读（2.9.33）：复用文章页那套系统 TTS（Speak.kt），不引第三方、不联网。
       readScope 记当前念的是整篇("all")还是某一条("item:i")，只为了按钮/高亮跟着变。 */
    val spk = rememberSpeaker()
    var readScope by remember { mutableStateOf("") }

    var feed by remember { mutableStateOf(NewsCache.feed) }
    var hist by remember { mutableStateOf(NewsCache.hist) }
    var hots by remember { mutableStateOf(NewsCache.hots.toMap()) }
    var hotTab by remember { mutableStateOf(NewsCache.lastHot) }
    var stamp by remember { mutableStateOf(NewsCache.at) }
    var histOpen by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }
    var force by remember { mutableStateOf(false) }
    var feedErr by remember { mutableStateOf("") }
    var histErr by remember { mutableStateOf("") }
    var feedBusy by remember { mutableStateOf(false) }
    var histBusy by remember { mutableStateOf(false) }
    var hotErr by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var hotBusy by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    /* 整篇朗读：日期开场 + 逐条要闻 + 每日一句（拼成纯文本交给系统 TTS） */
    fun speakAllNews() {
        val f = feed ?: return
        if (f.news.isEmpty()) return
        val body = buildString {
            append("今日要闻")
            if (f.date.isNotBlank()) append("，").append(f.date)
            append("。\n")
            f.news.forEachIndexed { i, t -> append(i + 1).append("、").append(t).append("\n") }
            if (f.tip.isNotBlank()) append("每日一句：").append(f.tip)
        }
        readScope = "all"
        spk.speak(body)
    }

    fun loadFeed() {
        if (feedBusy) return
        feedBusy = true
        feedErr = ""
        scope.launch {
            val r = repo.load("60s")
            feedBusy = false
            val d = r.data as? JSONObject
            if (d != null) {
                val f = parseFeed(d)
                feed = f
                NewsCache.feed = f
            } else {
                feedErr = r.err.ifBlank { "fail" }
            }
        }
    }

    fun loadHist() {
        if (histBusy) return
        histBusy = true
        histErr = ""
        scope.launch {
            val r = repo.load("history")
            histBusy = false
            val d = r.data as? JSONObject
            if (d != null) {
                val h = parseHist(d)
                hist = h
                NewsCache.hist = h
            } else {
                histErr = r.err.ifBlank { "fail" }
            }
        }
    }

    fun loadHot(tab: String) {
        if (hotBusy[tab] == true) return
        hotBusy = hotBusy + (tab to true)
        hotErr = hotErr - tab
        scope.launch {
            val r = repo.load(tab)
            hotBusy = hotBusy + (tab to false)
            val arr = r.data as? JSONArray
            if (arr != null) {
                val hd = HotData(parseHot(arr), System.currentTimeMillis())
                hots = hots + (tab to hd)
                NewsCache.hots[tab] = hd
            } else {
                hotErr = hotErr + (tab to r.err.ifBlank { "fail" })
            }
        }
    }

    fun selectHot(tab: String) {
        if (tab == hotTab || HOT_TABS.none { it.first == tab }) return
        hotTab = tab
        NewsCache.lastHot = tab
        if (hots[tab] == null && hotBusy[tab] != true && hotErr[tab] == null) {
            loadHot(tab)
        }
    }

    fun reload() {
        if (feedBusy || histBusy || hotBusy.values.any { it }) return
        force = true
        reloadKey++
    }

    LaunchedEffect(reloadKey) {
        val now = System.currentTimeMillis()
        val expired = stamp > 0L && now - stamp > NEWS_TTL
        if (force || expired) {
            force = false
            spk.stop()
            readScope = ""
            NewsCache.reset()
            feed = null
            hist = null
            hots = emptyMap()
            feedErr = ""
            histErr = ""
            hotErr = emptyMap()
            histOpen = false
            stamp = 0L
        }
        if (stamp == 0L) {
            stamp = now
            NewsCache.at = now
        }
        if (feed == null && !feedBusy) {
            loadFeed()
            delay(350)
        }
        if (hots[hotTab] == null && hotErr[hotTab] == null && hotBusy[hotTab] != true) {
            loadHot(hotTab)
            delay(350)
        }
        if (hist == null && !histBusy) loadHist()
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = pal.text)
            }
            Text(
                "今日新闻",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = pal.dim,
                modifier = Modifier.weight(1f)
            )
            val allPlaying = spk.speaking && readScope == "all"
            val canRead = feed?.news?.isNotEmpty() == true
            IconButton(
                onClick = {
                    if (allPlaying) {
                        spk.stop()
                        readScope = ""
                    } else {
                        speakAllNews()
                    }
                },
                enabled = allPlaying || canRead
            ) {
                Icon(
                    if (allPlaying) Icons.Rounded.StopCircle else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (allPlaying) "停止朗读" else "朗读今日要闻",
                    tint = when {
                        allPlaying -> pal.inkA3
                        canRead -> pal.dim
                        else -> pal.mute
                    }
                )
            }
        }
        /* 朗读中才出来的那排胶囊：语速四档 + 定时停止（跟文章阅读页共用 VoiceChips） */
        if (spk.speaking) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (readScope == "all") "🔊 朗读中" else "🔊 单条朗读",
                    fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = pal.inkA3
                )
                VoiceChips(spk)
            }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp)
        ) {
            item(key = "head") {
                PageHeader(
                    "看看今天",
                    "每天 60 秒的天下大事、大家正在搜的热榜，还有历史上的今天。只看看标题，点一条再去原文细读；内容直接来自网上的公开接口，本站不保存。",
                    eyebrow = "News · 今日新闻",
                    inset = 0.dp,
                    side = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "📡 来自 60s API · " +
                                    if (stamp > 0) "更新于 " + hhmmss(stamp) else "不存本站",
                                fontSize = 11.5.sp, color = pal.mute
                            )
                            Spacer(Modifier.width(10.dp))
                            HeadPill("↻ 刷新") { reload() }
                        }
                    }
                )
            }
            item(key = "feed") {
                val f = feed
                val fe = feedErr
                NewsSectionCard(
                    "📰 今日要闻",
                    when {
                        f != null -> listOf(f.date, f.week, f.lunar)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        fe.isNotEmpty() -> "每天 60 秒读懂世界"
                        else -> "正在拉取…"
                    }
                ) {
                    when {
                        f == null -> if (fe.isNotEmpty()) NewsEmpty(fe) { loadFeed() } else NewsPlaceholder(8)
                        f.news.isEmpty() -> NewsEmpty("fail") { loadFeed() }
                        else -> {
                            f.news.forEachIndexed { i, t ->
                                val oneOn = spk.speaking && readScope == "item:$i"
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                    Text(
                                        if (i < 9) "0" + (i + 1) else "" + (i + 1),
                                        fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                                        color = if (i < 3) pal.inkA1 else pal.mute,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Text(
                                        t, fontSize = 13.5.sp, lineHeight = 21.sp,
                                        color = if (oneOn) pal.inkA1 else pal.text,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        if (oneOn) "⏹" else "🔊",
                                        fontSize = 12.sp,
                                        color = if (oneOn) pal.inkA3 else pal.mute,
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                if (oneOn) {
                                                    spk.stop()
                                                    readScope = ""
                                                } else {
                                                    readScope = "item:$i"
                                                    spk.speak(t)
                                                }
                                            }
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (f.tip.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "💬 " + f.tip,
                                    fontSize = 12.sp, lineHeight = 19.sp,
                                    fontStyle = FontStyle.Italic, color = pal.dim
                                )
                            }
                            if (f.link.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                HeadPill("看原文 ↗") { onOpen(f.link) }
                            }
                        }
                    }
                }
            }

            item(key = "hist") {
                val h = hist
                val he = histErr
                NewsSectionCard(
                    "🕰 历史上的今天",
                    if (h != null && h.date.isNotBlank()) h.date + " · 奇闻与旧事" else "翻翻旧日历"
                ) {
                    when {
                        h == null -> if (he.isNotEmpty()) NewsEmpty(he) { loadHist() } else NewsPlaceholder(5)
                        h.items.isEmpty() -> NewsEmpty("fail") { loadHist() }
                        else -> {
                            val shown = if (histOpen) h.items else h.items.take(6)
                            shown.forEach { it ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    Text(
                                        it.year.ifBlank { "—" },
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        color = pal.inkA1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(pal.glassHi)
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            it.title,
                                            fontSize = 13.5.sp, lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (it.link.isNotBlank()) pal.inkA1 else pal.text,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (it.link.isNotBlank()) {
                                                        Modifier.clickable { onOpen(it.link) }
                                                    } else Modifier
                                                )
                                        )
                                        if (it.desc.isNotBlank()) {
                                            Text(
                                                it.desc,
                                                fontSize = 11.5.sp, lineHeight = 18.sp,
                                                color = pal.dim,
                                                maxLines = if (histOpen) Int.MAX_VALUE else 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(top = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (h.items.size > 6) {
                                Spacer(Modifier.height(8.dp))
                                HeadPill(
                                    if (histOpen) "收起，只看前 6 条"
                                    else "展开全部 " + h.items.size + " 条"
                                ) { histOpen = !histOpen }
                            }
                        }
                    }
                }
            }

            item(key = "hot") {
                val cur = hots[hotTab]
                val err = hotErr[hotTab]
                NewsSectionCard(
                    "🔥 热搜榜",
                    if (cur != null && cur.at > 0) {
                        "看个热闹 · " + hhmmss(cur.at) + " 拉的"
                    } else "大家正在搜什么"
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HOT_TABS.forEach { t ->
                            HeadPill("${t.third} ${t.second}", active = t.first == hotTab) {
                                selectHot(t.first)
                            }
                        }
                    }
                    Spacer(Modifier.height(11.dp))
                    when {
                        cur == null -> {
                            if (err != null) NewsEmpty(err) { loadHot(hotTab) }
                            else NewsPlaceholder(8)
                        }
                        cur.list.isEmpty() -> NewsEmpty("fail") { loadHot(hotTab) }
                        else -> {
                            cur.list.forEach { it ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        "" + it.n,
                                        fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                                        color = if (it.n <= 3) pal.inkA1 else pal.mute,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            it.title,
                                            fontSize = 13.5.sp, lineHeight = 20.sp,
                                            color = if (it.url.isNotBlank()) pal.inkA1 else pal.text,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(
                                                    if (it.url.isNotBlank()) {
                                                        Modifier.clickable { onOpen(it.url) }
                                                    } else Modifier
                                                )
                                        )
                                        if (it.sub.isNotBlank()) {
                                            Text(
                                                it.sub,
                                                fontSize = 10.5.sp, color = pal.mute,
                                                modifier = Modifier.padding(top = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "foot") {
                Text(
                    "新闻标题、热榜与历史上的今天来自 60s API 公开接口（MIT），本站只做展示、不在本站存储；标题与链接版权归原平台所有。",
                    fontSize = 11.sp, lineHeight = 17.sp, color = pal.mute,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun NewsSectionCard(
    title: String,
    meta: String,
    content: @Composable () -> Unit
) {
    val pal = LocalXyPal.current
    CardBox(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
            Spacer(Modifier.width(8.dp))
            Text(
                meta, fontSize = 10.5.sp, color = pal.mute,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun NewsPlaceholder(n: Int) {
    val pal = LocalXyPal.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(n) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(13.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(pal.glassHi)
            )
        }
    }
}

@Composable
private fun NewsEmpty(err: String, onRetry: () -> Unit) {
    val pal = LocalXyPal.current
    val busy = err == "busy"
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (busy) "\u23F3" else "\uD83D\uDCE1", fontSize = 24.sp)
        Text(
            if (busy) "\u65B0\u95FB\u63A5\u53E3\u6709\u70B9\u5FD9\uFF08\u5B83\u6309 IP \u9650\u6D41\uFF09\uFF0C\u7B49\u51E0\u79D2\u518D\u62C9\u4E00\u6B21\u5C31\u597D\u3002"
            else "\u6CA1\u62C9\u5230\u5185\u5BB9\uFF0C\u53EF\u80FD\u662F\u7F51\u7EDC\u6216\u63A5\u53E3\u4E34\u65F6\u62BD\u98CE\u3002",
            fontSize = 12.sp, lineHeight = 19.sp, color = pal.dim,
            modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
        )
        HeadPill("\u21BB \u518D\u8BD5\u4E00\u6B21") { onRetry() }
    }
}
