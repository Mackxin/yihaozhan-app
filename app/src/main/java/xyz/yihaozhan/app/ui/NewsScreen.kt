package xyz.yihaozhan.app.ui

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
private const val HZ_FEED = "https://thysrael.github.io/Horizon/feed-zh.xml"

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
    val at: Long = 0L,
    val meta: String = ""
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
    /* 多选中的源；默认三家同看，切页/刷新保持本次会话里的勾选 */
    var sel: List<String> = DEFAULT_HOT_SEL
    var at: Long = 0L

    fun reset() {
        feed = null
        hist = null
        hots.clear()
        at = 0L
    }
}

/* 多源热榜（2.9.34）：8 个源来自 60s API；id 同时是 api/news.php 的 p 参数，与站点 news.js 对齐。
   2.9.35：加 6 个 WhatsHot（whatshot.top，MIT）聚合源，走 api/news.php?ws=<id>（RSS 无 CORS，只走同源代理）。
   2.9.36：加 Horizon（thysrael.github.io/Horizon，MIT）AI 每日速递，直接拉 GitHub Pages 的 Atom（CORS 全开）。 */
private data class HotSource(
    val id: String,
    val label: String,
    val icon: String,
    val path: String,
    val ws: Boolean = false,
    val hz: Boolean = false
)

private val HOT_SOURCES = listOf(
    HotSource("baidu", "百度热搜", "🔎", "baidu/hot"),
    HotSource("weibo", "微博热搜", "🌤", "weibo"),
    HotSource("douyin", "抖音热点", "🎵", "douyin"),
    HotSource("zhihu", "知乎热榜", "💡", "zhihu"),
    HotSource("toutiao", "今日头条", "📰", "toutiao"),
    HotSource("tieba", "贴吧热议", "💬", "baidu/tieba"),
    HotSource("itnews", "IT之家", "💻", "it-news"),
    HotSource("hacker", "Hacker News", "🟠", "hacker-news/top"),
    HotSource("cls", "财联社电报", "📈", "", true),
    HotSource("kr36", "36氪", "🚀", "", true),
    HotSource("github", "GitHub 日榜", "🐙", "", true),
    HotSource("juejin", "稀土掘金", "⛏️", "", true),
    HotSource("v2ex", "V2EX", "🌐", "", true),
    HotSource("bilibili", "哔哩哔哩", "📺", "", true),
    HotSource("horizon", "Horizon 速递", "🌅", "", hz = true)
)
private val HOT_SRC_PATH = HOT_SOURCES.associate { it.id to it.path }
private val HOT_SRC_WS = HOT_SOURCES.filter { it.ws }.map { it.id }.toSet()
private const val HOT_LIMIT = 15
private val DEFAULT_HOT_SEL = listOf("baidu", "weibo", "douyin")

/** 今日新闻朗读的全局状态（2.9.34）：离开新闻页也继续念，迷你条和新闻页共用这份 scope */
object NewsVoice {
    /** "all" = 整篇要闻；"item:i" = 第 i 条单条；"" = 没在播 */
    var scope by mutableStateOf("")
}

/** 停止新闻朗读：顺手把 scope 清掉，按钮 / 迷你条一起复位 */
fun stopNewsVoice(spk: Speaker) {
    spk.stop()
    NewsVoice.scope = ""
}

private fun cleanText(s: String?): String =
    (s ?: "").replace(Regex("\\s+"), " ").trim()

private fun safeUrl(u: String?): String {
    val s = (u ?: "").trim()
    return if (s.startsWith("http://") || s.startsWith("https://")) s else ""
}

private fun directPath(key: String): String = HOT_SRC_PATH[key] ?: when (key) {
    "60s" -> "60s"
    "history" -> "today-in-history"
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

/** RSS pubDate（GMT 字符串）→ 本地 HH:MM；解析不了就空串 */
private fun rssTime(s: String): String {
    if (s.isBlank()) return ""
    return runCatching {
        val d = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.ENGLISH).parse(s) ?: return@runCatching ""
        SimpleDateFormat("HH:mm", Locale.CHINA).format(d)
    }.getOrDefault("")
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

private suspend fun httpText(url: String): Pair<Int, String> =
    withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("Accept", "application/atom+xml, application/xml, text/xml").build()
            Http.client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (e: Exception) {
            0 to ""
        }
    }

/** 去掉 HTML 标签 + 常见实体，压成一行纯文本 */
private fun stripHtml(s: String): String = cleanText(
    s.replace(Regex("<[^>]+>"), " ")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&nbsp;", " ")
)

/**
 * Horizon 每日速递（2.9.36）：Atom 最新一条 entry 的正文 HTML → {date, news:[{title, source, link}]}
 * （形状与旧「AI 资讯」一致，parseHot 直接能吃）。每条 = 分类 + 标题（原文链接）+ AI 评分 + 来源时间。
 */
private fun parseHorizonFeed(xml: String): JSONObject? {
    val entry = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        .find(xml)?.groupValues?.get(1) ?: return null
    val date = Regex("(\\d{4}-\\d{2}-\\d{2})").find(entry)?.groupValues?.get(1).orEmpty()
    val content = Regex("<content[^>]*>\\s*<!\\[CDATA\\[(.*?)\\]\\]>\\s*</content>", RegexOption.DOT_MATCHES_ALL)
        .find(entry)?.groupValues?.get(1) ?: return null
    val heads = Regex("<(h2|h3)[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(content).toList()
    val news = ArrayList<JSONObject>()
    var cat = ""
    for ((i, m) in heads.withIndex()) {
        val inner = m.groupValues[2]
        if (m.groupValues[1] == "h2") {
            cat = stripHtml(inner)
            continue
        }
        val a = Regex("<a[^>]*href=\"([^\"]*)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL).find(inner)
        val title = cleanText(stripHtml(a?.groupValues?.get(2) ?: inner)).replace(Regex("\\s*⭐.*$"), "")
        if (title.isBlank()) continue
        val score = Regex("(\\d+(?:\\.\\d+)?)\\s*/\\s*10").find(stripHtml(inner))?.groupValues?.get(1).orEmpty()
        val blockEnd = if (i + 1 < heads.size) heads[i + 1].range.first else content.length
        val block = content.substring(m.range.last + 1, blockEnd)
        val time = Regex("\\d+月\\d+日\\s*\\d{1,2}:\\d{2}").find(stripHtml(block))?.value.orEmpty()
        val sub = listOf(cat, if (score.isNotBlank()) "⭐ $score/10" else "", time)
            .filter { it.isNotBlank() }.joinToString(" · ")
        news.add(
            JSONObject()
                .put("title", title)
                .put("source", sub)
                .put("link", safeUrl((a?.groupValues?.get(1) ?: "").replace("&amp;", "&")))
        )
    }
    if (news.isEmpty()) return null
    return JSONObject().put("date", date).put("news", JSONArray(news))
}

private suspend fun loadHorizon(): NewsResult {
    val (st, txt) = httpText(HZ_FEED)
    if (st != 200 || txt.isBlank()) return NewsResult(null, "fail")
    val obj = parseHorizonFeed(txt) ?: return NewsResult(null, "fail")
    return NewsResult(obj, "")
}

/** 拉一个源：先同源代理，再直连 60s（WhatsHot RSS 源只走同源代理；Horizon 直接拉 GitHub Pages 的 Atom） */
private class NewsRepo(private val base: String) {

    var proxyDead: Boolean = false

    suspend fun load(key: String, ws: Boolean = false, hz: Boolean = false): NewsResult {
        if (hz) return loadHorizon()
        if (!proxyDead && base.isNotBlank()) {
            val url = base + (if (ws) "/api/news.php?ws=" else "/api/news.php?p=") +
                android.net.Uri.encode(key)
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
        if (ws) return NewsResult(null, "fail")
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

/** 热榜/资讯统一成 HotItem：兼容各源不同字段（zhihu/hacker/itnews/ai 各不一样） */
private fun parseHot(key: String, data: Any?): List<HotItem> {
    val list = ArrayList<HotItem>()
    if (data is JSONObject && data.optJSONArray("news") != null) {
        /* AI 资讯：{date, news:[{title, detail, link, source}]} */
        val arr = data.optJSONArray("news")!!
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val title = cleanText(x.optString("title"))
            if (title.isEmpty()) continue
            list.add(HotItem(i + 1, title, cleanText(x.optString("source")), safeUrl(x.optString("link"))))
            if (list.size >= HOT_LIMIT) break
        }
        return list
    }
    val arr = data as? JSONArray ?: return list
    for (i in 0 until arr.length()) {
        val x = arr.optJSONObject(i) ?: continue
        val title = cleanText(
            when {
                x.has("title") -> x.optString("title")
                x.has("name") -> x.optString("name")
                else -> x.optString("word")
            }
        )
        if (title.isEmpty()) continue
        val sub = when {
            x.has("score_desc") -> cleanText(x.optString("score_desc"))
            x.has("hot_value_desc") -> cleanText(x.optString("hot_value_desc"))
            x.has("hot_value") -> fmtHotNum(x.optLong("hot_value", 0L))
            x.has("hot") -> fmtHotNum(x.optLong("hot", 0L))
            key == "hacker" -> {
                val by = cleanText(x.optString("author"))
                x.optLong("score", 0L).toString() + " points" + if (by.isNotBlank()) " · $by" else ""
            }
            x.has("score") -> cleanText(x.optString("score"))
            key == "itnews" && x.optString("created").isNotBlank() ->
                x.optString("created").drop(5).take(11)
            x.has("at") -> rssTime(x.optString("at"))
            x.has("cat") -> cleanText(x.optString("cat"))
            else -> ""
        }
        val urlRaw = when {
            x.has("url") -> x.optString("url")
            x.has("link") -> x.optString("link")
            else -> x.optString("mobileUrl")
        }
        val rank = if (x.optInt("rank", 0) > 0) x.optInt("rank", 0) else i + 1
        list.add(HotItem(rank, title, sub, safeUrl(urlRaw)))
        if (list.size >= HOT_LIMIT) break
    }
    return list
}

@Composable
fun NewsScreen(
    base: String,
    spk: Speaker,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    val pal = LocalXyPal.current
    val scope = rememberCoroutineScope()
    val repo = remember(base) { NewsRepo(base) }

    /* 朗读（2.9.33，2.9.34 改全局）：spk 由 AppRoot 持有，离开页面 / 切页不会释放 TTS；
       朗读状态 scope 放在 NewsVoice，迷你条和这里共用。 */
    var feed by remember { mutableStateOf(NewsCache.feed) }
    var hist by remember { mutableStateOf(NewsCache.hist) }
    var hots by remember { mutableStateOf(NewsCache.hots.toMap()) }
    var sel by remember { mutableStateOf(NewsCache.sel) }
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
        NewsVoice.scope = "all"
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

    fun loadHot(id: String) {
        if (hotBusy[id] == true || HOT_SRC_PATH[id] == null) return
        hotBusy = hotBusy + (id to true)
        hotErr = hotErr - id
        scope.launch {
            val r = repo.load(id, id in HOT_SRC_WS, id == "horizon")
            hotBusy = hotBusy + (id to false)
            if (r.data != null) {
                val list = parseHot(id, r.data)
                val meta = if (id == "horizon") {
                    val d = (r.data as? JSONObject)?.optString("date").orEmpty()
                    (if (d.isNotBlank()) "$d · " else "") + "AI 精选 ${list.size} 条"
                } else ""
                val hd = HotData(list, System.currentTimeMillis(), meta)
                hots = hots + (id to hd)
                NewsCache.hots[id] = hd
            } else {
                hotErr = hotErr + (id to r.err.ifBlank { "fail" })
            }
        }
    }

    fun toggleHot(id: String) {
        if (HOT_SRC_PATH[id] == null) return
        val cur = sel
        if (id in cur) {
            if (cur.size <= 1) return
            sel = cur - id
            NewsCache.sel = sel
            return
        }
        sel = cur + id
        NewsCache.sel = sel
        if (hots[id] == null && hotBusy[id] != true) loadHot(id)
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
            /* 只有手动刷新才掐断朗读；10 分钟过期自动重拉时，后台正在念的别顺手停掉 */
            if (force) stopNewsVoice(spk)
            force = false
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
            delay(300)
        }
        sel.forEach { id ->
            if (hots[id] == null && hotErr[id] == null && hotBusy[id] != true) {
                loadHot(id)
                delay(300)
            }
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
            val allPlaying = spk.speaking && NewsVoice.scope == "all"
            val canRead = feed?.news?.isNotEmpty() == true
            IconButton(
                onClick = {
                    if (allPlaying) {
                        stopNewsVoice(spk)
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
                    if (NewsVoice.scope == "all") "🔊 朗读中" else "🔊 单条朗读",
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
                    "每天 60 秒的天下大事、几个平台的实时热榜、Horizon 的 AI 每日精选，还有历史上的今天。只看看标题，点一条再去原文细读；内容直接来自网上的公开接口，本站不保存。",
                    eyebrow = "News · 今日新闻",
                    inset = 0.dp,
                    side = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "📡 来自 60s / WhatsHot / Horizon · " +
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
                                val oneOn = spk.speaking && NewsVoice.scope == "item:$i"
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
                                                    stopNewsVoice(spk)
                                                } else {
                                                    NewsVoice.scope = "item:$i"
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

            item(key = "hot-head") {
                NewsSectionCard(
                    "🔥 热榜 · 多源同看",
                    "点选新闻源可多选，同时看多家（已选 ${sel.size} / ${HOT_SOURCES.size}）"
                ) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HOT_SOURCES.forEach { s ->
                            HeadPill("${s.icon} ${s.label}", active = s.id in sel) {
                                toggleHot(s.id)
                            }
                        }
                    }
                }
            }

            /* 每个选中的源单独一张卡，上下排开同时看（2.9.34） */
            items(sel, key = { id -> "hot-$id" }) { id ->
                val s = HOT_SOURCES.firstOrNull { it.id == id } ?: return@items
                val cur = hots[id]
                val err = hotErr[id]
                NewsSectionCard(
                    "${s.icon} ${s.label}",
                    when {
                        cur != null && cur.at > 0 ->
                            if (cur.meta.isNotBlank()) cur.meta else "看个热闹 · " + hhmmss(cur.at) + " 拉的"
                        s.hz -> "AI 每日精选"
                        else -> "大家正在搜什么"
                    }
                ) {
                    when {
                        cur == null -> {
                            if (err != null) NewsEmpty(err) { loadHot(id) }
                            else NewsPlaceholder(8)
                        }
                        cur.list.isEmpty() -> NewsEmpty("fail") { loadHot(id) }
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
                    "新闻标题、热榜与历史上的今天来自 60s API、WhatsHot 与 Horizon 公开接口（均 MIT），本站只做展示、不在本站存储；标题与链接版权归原平台所有。",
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

/**
 * 离开新闻页后的迷你播报条（2.9.34）：贴在底栏上方（同 MiniMusicBar）。
 * 新闻朗读的 TTS 升到 AppRoot 级别，切页不会停止；这里给三个快捷动作：
 * 点整条回新闻页 / 点 🔊 循环音量（30→50→70→100%）/ 点停止。
 */
@Composable
fun MiniNewsBar(spk: Speaker, onOpen: () -> Unit, navPad: Boolean = false) {
    if (!spk.speaking) return
    val pal = LocalXyPal.current
    val sc = NewsVoice.scope
    val sub = when {
        sc.startsWith("item:") ->
            "正在朗读第 " + ((sc.removePrefix("item:").toIntOrNull() ?: 0) + 1) + " 条 · 今日新闻"
        sc == "all" -> "正在播报今日要闻 · 切页也能听"
        else -> "正在播报今日新闻"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (navPad) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(pal.bgSoft.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onOpen() }
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("📰", fontSize = 18.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "今日新闻",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = pal.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                sub,
                fontSize = 11.sp,
                color = pal.mute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(pal.glassHi)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { spk.cycleVolume() }
                .padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            Text("🔊 " + ((spk.volume * 100).toInt()) + "%", fontSize = 11.sp, color = pal.dim)
        }
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(pal.glassHi)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { stopNewsVoice(spk) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.StopCircle, "停止播报", Modifier.size(18.dp), tint = pal.inkA1)
        }
    }
}
