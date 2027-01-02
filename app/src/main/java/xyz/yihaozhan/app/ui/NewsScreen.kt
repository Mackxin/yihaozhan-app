package xyz.yihaozhan.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import xyz.yihaozhan.app.data.Prefs
import xyz.yihaozhan.app.reader.data.net.Http
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.TimeZone

/*
 * App 2.9.30：今日新闻（原生内置页）—— 站点 #/news 的 Compose 版
 * 数据来自 60s API（MIT）：先走同站 api/news.php，失败本次退回直连。
 * 2.9.40 / 2.9.41：热榜加热摸爽（remoshuang.com）RSS，经 api/news.php?rm=all 转发（主机读本地镜像 api/remoshuang.xml）；
 *   主机失败时 App 直读 api/remoshuang.xml → 源站 feed → rss2json。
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

/** 2.9.38：要闻列表的一条 —— 60s 要闻只有标题；Horizon 速递带原文链接 + 来源小字 */
private data class FeedEntry(
    val title: String = "",
    val url: String = "",
    val sub: String = ""
)

private fun titleKey(t: String): String = cleanText(t).replace(Regex("\\s+"), "").lowercase()

/** 2.9.38：展示列表 = 60s 要闻 + Horizon 速递（去重）补到 cnt 条 */
private fun feedEntries(f: NewsFeed, extra: List<HotItem>?, cnt: Int): List<FeedEntry> {
    val out = ArrayList<FeedEntry>()
    f.news.forEach { out.add(FeedEntry(it)) }
    if (out.size < cnt && !extra.isNullOrEmpty()) {
        val seen = f.news.map { titleKey(it) }.toHashSet()
        for (x in extra) {
            val k = titleKey(x.title)
            if (k.isEmpty() || !seen.add(k)) continue
            out.add(FeedEntry(x.title, x.url, x.sub))
            if (out.size >= cnt) break
        }
    }
    return if (out.size > cnt) out.subList(0, cnt).toList() else out
}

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
    /** 2.9.38：要闻补源（Horizon 每日速递，去重后的条目） */
    var feedHz: List<HotItem>? = null
    val hots: MutableMap<String, HotData> = mutableMapOf()
    /* 多选中的源；默认三家同看，切页/刷新保持本次会话里的勾选 */
    var sel: List<String> = DEFAULT_HOT_SEL
    var at: Long = 0L

    fun reset() {
        feed = null
        feedHz = null
        hots.clear()
        at = 0L
    }
}

/* 多源热榜（2.9.34）：8 个源来自 60s API；id 同时是 api/news.php 的 p 参数，与站点 news.js 对齐。
   2.9.35：加 6 个 WhatsHot（whatshot.top，MIT）聚合源，走 api/news.php?ws=<id>（RSS 无 CORS，只走同源代理）。
   2.9.36：加 Horizon（thysrael.github.io/Horizon，MIT）AI 每日速递，直接拉 GitHub Pages 的 Atom（CORS 全开）。
   2.9.40：加热摸爽（remoshuang.com）热点事件 RSS，走 api/news.php?rm=all（主机读本地镜像 api/remoshuang.xml）。 */
private data class HotSource(
    val id: String,
    val label: String,
    val icon: String,
    val path: String,
    val ws: Boolean = false,
    val hz: Boolean = false,
    val rm: Boolean = false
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
    HotSource("horizon", "Horizon 速递", "🌅", "", hz = true),
    HotSource("remoshuang", "热摸爽", "🌡️", "", rm = true)
)
private val HOT_SRC_PATH = HOT_SOURCES.associate { it.id to it.path }
private val HOT_SRC_WS = HOT_SOURCES.filter { it.ws }.map { it.id }.toSet()
private val HOT_SRC_RM = HOT_SOURCES.filter { it.rm }.map { it.id }.toSet()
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

/* 2.9.43：新闻接口专用客户端 —— 主机缓存过期时要逐个实例重试 60s 上游（每个还会 429 退避 1.2s 再试），
   冷缓存一次可能要十几二十秒；默认 15s 读超时直接判「没拉到」。这里放宽到 30s 读 / 45s 总时长。 */
private val newsHttp: okhttp3.OkHttpClient by lazy {
    Http.client.newBuilder()
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()
}

private suspend fun httpJson(url: String): Pair<Int, JSONObject?> =
    withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("Accept", "application/json").build()
            newsHttp.newCall(req).execute().use { resp ->
                val code = resp.code
                val txt = resp.body?.string().orEmpty()
                val obj = if (txt.trimStart().startsWith("{")) {
                    runCatching { JSONObject(txt) }.getOrNull()
                } else null
                code to obj
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            0 to null
        }
    }

private suspend fun httpText(url: String): Pair<Int, String> =
    withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("Accept", "application/atom+xml, application/xml, text/xml").build()
            newsHttp.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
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
 * Horizon 单条 entry 的正文 HTML → 新闻条目（分类 + 标题 + 原文链接 + AI 评分 + 来源时间）。
 * 2.9.36 热榜卡片用第 1 条；2.9.38 今日要闻补源把所有 entry 摊平复用这个。
 * 2.9.39：拆出 parseHorizonHtml —— 直连 Atom 的 <content> 和 api/news.php?hz=1 兜底返回的
 * HTML 走同一份解析。
 */
private fun parseHorizonEntryNews(entry: String): List<HotItem> {
    val content = Regex("<content[^>]*>\\s*<!\\[CDATA\\[(.*?)\\]\\]>\\s*</content>", RegexOption.DOT_MATCHES_ALL)
        .find(entry)?.groupValues?.get(1) ?: return emptyList()
    return parseHorizonHtml(content)
}

private fun parseHorizonHtml(content: String): List<HotItem> {
    val heads = Regex("<(h2|h3)[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(content).toList()
    val news = ArrayList<HotItem>()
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
            HotItem(
                n = news.size + 1,
                title = title,
                sub = sub,
                url = safeUrl((a?.groupValues?.get(1) ?: "").replace("&amp;", "&"))
            )
        )
    }
    return news
}

/**
 * Horizon 每日速递（2.9.36）：Atom 最新一条 entry → {date, news:[{title, source, link}]}
 * （形状与旧「AI 资讯」一致，parseHot 直接能吃）。
 */
private fun parseHorizonFeed(xml: String): JSONObject? {
    val entry = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        .find(xml)?.groupValues?.get(1) ?: return null
    val date = Regex("(\\d{4}-\\d{2}-\\d{2})").find(entry)?.groupValues?.get(1).orEmpty()
    val news = parseHorizonEntryNews(entry)
    if (news.isEmpty()) return null
    val arr = JSONArray()
    news.forEach { x -> arr.put(JSONObject().put("title", x.title).put("source", x.sub).put("link", x.url)) }
    return JSONObject().put("date", date).put("news", arr)
}

/** 2.9.38：今日要闻补源 —— 把 feed 里所有 entry 摊平（按标题去重），最多 20 条 */
private fun parseHorizonAll(xml: String): List<HotItem> {
    val out = ArrayList<HotItem>()
    val seen = HashSet<String>()
    for (m in Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml)) {
        for (x in parseHorizonEntryNews(m.groupValues[1])) {
            val k = titleKey(x.title)
            if (k.isEmpty() || !seen.add(k)) continue
            out.add(x)
            if (out.size >= 20) return out
        }
    }
    return out
}

/**
 * 2.9.39：Horizon 直连兜底 —— 站点 api/news.php?hz=1 主机代拉的形状：
 * {code:200, data:[{d:"2026-12-31", h:"<正文 HTML>"}…]} → List(date to html)
 */
private fun parseHzJson(o: JSONObject): List<Pair<String, String>>? {
    if (o.optInt("code", -1) != 200) return null
    val arr = o.optJSONArray("data") ?: return null
    val out = ArrayList<Pair<String, String>>()
    for (i in 0 until arr.length()) {
        val x = arr.optJSONObject(i) ?: continue
        val d = cleanText(x.optString("d"))
        val h = x.optString("h")
        if (h.isNotBlank()) out.add(d to h)
    }
    return out
}

private fun parseHorizonFeedJson(o: JSONObject): JSONObject? {
    val first = parseHzJson(o)?.firstOrNull() ?: return null
    val news = parseHorizonHtml(first.second)
    if (news.isEmpty()) return null
    val arr = JSONArray()
    news.forEach { x -> arr.put(JSONObject().put("title", x.title).put("source", x.sub).put("link", x.url)) }
    return JSONObject().put("date", first.first).put("news", arr)
}

private fun parseHorizonAllJson(o: JSONObject): List<HotItem> {
    val out = ArrayList<HotItem>()
    val seen = HashSet<String>()
    for ((_, h) in parseHzJson(o).orEmpty()) {
        for (x in parseHorizonHtml(h)) {
            val k = titleKey(x.title)
            if (k.isEmpty() || !seen.add(k)) continue
            out.add(x)
            if (out.size >= 20) return out
        }
    }
    return out
}

/** 拉一个源：先同源代理，再直连 60s（WhatsHot RSS 源只走同源代理；Horizon 先直连 GitHub Pages，失败再走 ?hz=1 兜底） */
private class NewsRepo(private val base: String) {

    var proxyDead: Boolean = false

    /* 2.9.39：主机代拉 Horizon（api/news.php?hz=1），直连 github.io 失败时才用 */
    private suspend fun fetchHzFallback(): JSONObject? {
        if (base.isBlank()) return null
        val (st, obj) = httpJson(base + "/api/news.php?hz=1")
        if (st != 200 || obj == null) return null
        val c = obj.optInt("code", -1)
        if (c == 404 || c == 405 || c == 400) return null
        return obj
    }

    private suspend fun loadHorizon(): NewsResult {
        val (st, txt) = httpText(HZ_FEED)
        if (st == 200 && txt.isNotBlank()) {
            val obj = parseHorizonFeed(txt)
            if (obj != null) return NewsResult(obj, "")
        }
        val obj = fetchHzFallback()?.let { parseHorizonFeedJson(it) }
        return if (obj != null) NewsResult(obj, "") else NewsResult(null, "fail")
    }

    /** 2.9.38：要闻补源（Horizon 所有 entry 摊平去重，最多 20 条）；2.9.39 加主机兜底 */
    suspend fun loadHzExtra(): NewsResult {
        val (st, txt) = httpText(HZ_FEED)
        if (st == 200 && txt.isNotBlank()) {
            val list = parseHorizonAll(txt)
            if (list.isNotEmpty()) return NewsResult(list, "")
        }
        val list = fetchHzFallback()?.let { parseHorizonAllJson(it) }.orEmpty()
        return if (list.isEmpty()) NewsResult(null, "fail") else NewsResult(list, "")
    }

    /* 2.9.40 / 2.9.41：热摸爽的 App 端直连兜底 —— 主机代理失败时依次试：
       ① 站点自己的镜像文件 api/remoshuang.xml（GitHub Actions 每 10 分钟 FTP 更新的那份，同主机代理读的一样）
       ② https://remoshuang.com/feed.xml 源站（App 网络没有 CORS 限制）
       都拼成跟 api/news.php 一样的 {title,link,desc,cat,at} 数组；再不行问 rss2json（免费限额常 429）。 */
    private suspend fun loadRemoDirect(): NewsResult {
        val mirrorUrl = if (base.isNotBlank()) base.trimEnd('/') + "/api/remoshuang.xml" else ""
        val feeds = arrayOf(
            mirrorUrl,
            "https://remoshuang.com/feed.xml"
        )
        for (feed in feeds) {
            if (feed.isBlank()) continue
            val (st, txt) = httpText(feed)
            if (st == 200 && txt.contains("<item>")) {
                val arr = JSONArray()
                val items = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(txt)
                for (m in items) {
                    val b = m.groupValues[1]
                    val t = Regex("<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(b)?.groupValues?.get(1) ?: continue
                    val l = Regex("<link>(.*?)</link>", RegexOption.DOT_MATCHES_ALL).find(b)?.groupValues?.get(1).orEmpty()
                    val p = Regex("<pubDate>(.*?)</pubDate>", RegexOption.DOT_MATCHES_ALL).find(b)?.groupValues?.get(1).orEmpty()
                    val title = cleanText(stripHtml(xmlUnescape(t)))
                    if (title.isNotEmpty()) {
                        arr.put(
                            JSONObject().put("title", title).put("link", xmlUnescape(l).trim())
                                .put("desc", "").put("cat", "").put("at", xmlUnescape(p).trim())
                        )
                    }
                    if (arr.length() >= HOT_LIMIT) break
                }
                if (arr.length() > 0) return NewsResult(arr, "")
            }
        }
        val jUrl = "https://api.rss2json.com/v1/api.json?rss_url=" +
            android.net.Uri.encode("http://remoshuang.com/feed.xml") + "&count=30"
        val (st2, obj) = httpJson(jUrl)
        if (st2 == 200 && obj != null && obj.optString("status") == "ok") {
            val its = obj.optJSONArray("items") ?: return NewsResult(null, "fail")
            val arr = JSONArray()
            for (i in 0 until its.length()) {
                val x = its.optJSONObject(i) ?: continue
                arr.put(
                    JSONObject().put("title", cleanText(x.optString("title")))
                        .put("link", x.optString("link"))
                        .put("desc", cleanText(x.optString("description")))
                        .put("cat", "")
                        .put("at", r2jDateToRfc(x.optString("pubDate")))
                )
                if (arr.length() >= HOT_LIMIT) break
            }
            if (arr.length() > 0) return NewsResult(arr, "")
        }
        return NewsResult(null, "fail")
    }

    private fun xmlUnescape(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")

    private fun r2jDateToRfc(pd: String): String {
        if (pd.isBlank()) return ""
        return runCatching {
            val inFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
            val d = inFmt.parse(pd) ?: return@runCatching pd
            val outFmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.ENGLISH)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
            outFmt.format(d)
        }.getOrDefault(pd)
    }

    suspend fun load(key: String, ws: Boolean = false, hz: Boolean = false, rm: Boolean = false): NewsResult {
        if (hz) return loadHorizon()
        if (!proxyDead && base.isNotBlank()) {
            val url = base + (if (rm) "/api/news.php?rm=" else if (ws) "/api/news.php?ws=" else "/api/news.php?p=") +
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
        /* 2.9.41：热摸爽主机代理失败时 App 直连：站点镜像 api/remoshuang.xml → remoshuang feed → rss2json */
        if (rm) return loadRemoDirect()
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

@OptIn(ExperimentalLayoutApi::class)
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
    val ctx = LocalContext.current
    val prefs = remember { Prefs.of(ctx) }

    /* 朗读（2.9.33，2.9.34 改全局）：spk 由 AppRoot 持有，离开页面 / 切页不会释放 TTS；
       朗读状态 scope 放在 NewsVoice，迷你条和这里共用。 */
    var feed by remember { mutableStateOf(NewsCache.feed) }
    var hots by remember { mutableStateOf(NewsCache.hots.toMap()) }
    var sel by remember { mutableStateOf(NewsCache.sel) }
    var stamp by remember { mutableStateOf(NewsCache.at) }
    var reloadKey by remember { mutableStateOf(0) }
    var force by remember { mutableStateOf(false) }
    /* 2.9.43：多久算过期 —— 平时 10 分钟；从后台切回来只要放了 1 分钟就触发重拉（见 autoReloadIfStale） */
    var minFresh by remember { mutableStateOf(NEWS_TTL) }
    var feedErr by remember { mutableStateOf("") }
    var feedBusy by remember { mutableStateOf(false) }
    var hotErr by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var hotBusy by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    /* 2.9.38：要闻补源（Horizon 每日速递，选 20 / 30 条时才拉） */
    var hzExtra by remember { mutableStateOf(NewsCache.feedHz) }
    var hzBusy by remember { mutableStateOf(false) }
    var hzErr by remember { mutableStateOf(false) }

    /* 整篇朗读：日期开场 + 逐条要闻 + 每日一句（拼成纯文本交给系统 TTS）；
       2.9.38：按当前展示条数念（15 / 20 / 30，含 Horizon 补源） */
    fun speakAllNews() {
        val f = feed ?: return
        if (f.news.isEmpty()) return
        val entries = feedEntries(f, hzExtra, prefs.newsCnt)
        val body = buildString {
            append("今日要闻")
            if (f.date.isNotBlank()) append("，").append(f.date)
            append("。\n")
            entries.forEachIndexed { i, e -> append(i + 1).append("、").append(e.title).append("\n") }
            if (f.tip.isNotBlank()) append("每日一句：").append(f.tip)
        }
        NewsVoice.scope = "all"
        spk.speak(body)
    }

    suspend fun loadFeedNow() {
        if (feedBusy) return
        feedBusy = true
        feedErr = ""
        try {
            val r = repo.load("60s")
            val d = r.data as? JSONObject
            if (d != null) {
                val f = parseFeed(d)
                feed = f
                NewsCache.feed = f
            } else {
                feedErr = r.err.ifBlank { "fail" }
            }
        } finally {
            feedBusy = false
        }
    }
    fun loadFeed() {
        if (feedBusy) return
        scope.launch { loadFeedNow() }
    }

    /* 2.9.38：要闻补源（Horizon 全部 entry 摊平去重，最多 20 条） */
    fun loadHzExtra() {
        if (hzBusy) return
        hzBusy = true
        hzErr = false
        scope.launch {
            val r = repo.loadHzExtra()
            hzBusy = false
            @Suppress("UNCHECKED_CAST")
            val items = r.data as? List<HotItem>
            if (!items.isNullOrEmpty()) {
                hzExtra = items
                NewsCache.feedHz = items
            } else {
                hzErr = true
            }
        }
    }

    suspend fun loadHotNow(id: String) {
        if (hotBusy[id] == true || HOT_SRC_PATH[id] == null) return
        hotBusy = hotBusy + (id to true)
        hotErr = hotErr - id
        try {
            val r = repo.load(id, id in HOT_SRC_WS, id == "horizon", id in HOT_SRC_RM)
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
        } finally {
            hotBusy = hotBusy + (id to false)
        }
    }
    fun loadHot(id: String) {
        if (hotBusy[id] == true || HOT_SRC_PATH[id] == null) return
        scope.launch { loadHotNow(id) }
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
        if (feedBusy || hotBusy.values.any { it }) return
        force = true
        reloadKey++
    }

    /* 2.9.43：自动过期重拉 —— 页面一直开着超过 10 分钟，或者从后台回来数据已经放了 1 分钟以上，
       就悄悄重拉一次（原来只有手点「↻ 刷新」或重进本页才会过期重拉，放着不动时间就停在第一次拉的时刻） */
    fun autoReloadIfStale(minAge: Long) {
        val t = NewsCache.at
        if (t <= 0L || System.currentTimeMillis() - t < minAge) return
        if (feedBusy || hotBusy.values.any { it }) return
        minFresh = minAge
        reloadKey++
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) autoReloadIfStale(60_000L)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            autoReloadIfStale(NEWS_TTL)
        }
    }

    LaunchedEffect(reloadKey) {
        val now = System.currentTimeMillis()
        val expired = stamp > 0L && now - stamp > minFresh
        if (force || expired) {
            /* 只有手动刷新才掐断朗读；10 分钟过期自动重拉时，后台正在念的别顺手停掉 */
            if (force) stopNewsVoice(spk)
            force = false
            minFresh = NEWS_TTL
            NewsCache.reset()
            feed = null
            hzExtra = null
            hzErr = false
            hots = emptyMap()
            feedErr = ""
            hotErr = emptyMap()
            stamp = 0L
        }
        if (stamp == 0L) {
            stamp = now
            NewsCache.at = now
        }
        if (feed == null && !feedBusy) loadFeedNow()
        /* 2.9.39：Horizon 速递 / WhatsHot 转发不占 60s 的配额，不再排在 60s 后面干等 */
        if (prefs.newsCnt > 15 && hzExtra == null && !hzBusy && !hzErr) loadHzExtra()
        /* 2.9.43：60s 系的源（要闻 + 它的热榜）排成一条队列 —— 等上一个回来再隔 300ms 发下一个，
           跟网页端 queue60 一样。以前只是「隔 300ms 就发」不管前一个回没回，三四条一起撞主机，
           缓存一过期就集体 429 / 变慢，App 这边就变成「没拉到内容」。
           WhatsHot / 热摸爽 / Horizon 不占 60s 配额，照旧并发 */
        val pending = sel.filter { hots[it] == null && hotErr[it] == null && hotBusy[it] != true }
        pending.filter { it in HOT_SRC_WS || it in HOT_SRC_RM || it == "horizon" }
            .forEach { id -> scope.launch { loadHotNow(id) } }
        for (id in pending) {
            if (id in HOT_SRC_WS || id in HOT_SRC_RM || id == "horizon") continue
            delay(300)
            loadHotNow(id)
        }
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
                    "每天 60 秒的天下大事、十几个平台的实时热榜（60s + WhatsHot + Horizon + 热摸爽）。只看看标题，点一条再去原文细读；内容直接来自网上的公开接口，本站不保存。",
                    eyebrow = "News · 今日新闻",
                    inset = 0.dp,
                    side = {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "📡 来自 60s / WhatsHot / Horizon / 热摸爽 · " +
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
                            val cnt = prefs.newsCnt
                            val entries = feedEntries(f, hzExtra, cnt)
                            val extraShown = (entries.size - f.news.size).coerceAtLeast(0)
                            /* 2.9.38：条数胶囊（15 / 20 / 30；60s 只给 15 条，多的用 Horizon 速递补） */
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(15, 20, 30).forEach { n ->
                                    HeadPill("$n 条", active = cnt == n) {
                                        if (cnt != n) {
                                            if (spk.speaking && NewsVoice.scope == "all") stopNewsVoice(spk)
                                            prefs.updateNewsCnt(n)
                                            if (n > 15 && hzExtra == null && !hzBusy && !hzErr) loadHzExtra()
                                        }
                                    }
                                }
                                Text(
                                    "共 ${entries.size} 条",
                                    fontSize = 11.sp, color = pal.mute,
                                    modifier = Modifier.padding(start = 2.dp)
                                )
                            }
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                if (maxWidth >= 600.dp) {
                                    /* 宽屏（平板 / 横屏）两列：单数序号在左、双数在右，跟网页版一致 */
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Column(Modifier.weight(1f)) {
                                            entries.forEachIndexed { i, e -> if (i % 2 == 0) FeedItemRow(i, e, spk, onOpen) }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            entries.forEachIndexed { i, e -> if (i % 2 == 1) FeedItemRow(i, e, spk, onOpen) }
                                        }
                                    }
                                } else {
                                    Column(Modifier.fillMaxWidth()) {
                                        entries.forEachIndexed { i, e -> FeedItemRow(i, e, spk, onOpen) }
                                    }
                                }
                            }
                            if (cnt > 15) {
                                Spacer(Modifier.height(6.dp))
                                when {
                                    hzErr && extraShown == 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Horizon 速递没拉到，现在只有 ${entries.size} 条",
                                            fontSize = 11.sp, color = pal.mute
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        HeadPill("↻ 重试") { loadHzExtra() }
                                    }
                                    hzExtra == null -> Text(
                                        "⏳ 正在补 Horizon 速递…",
                                        fontSize = 11.sp, color = pal.mute
                                    )
                                    extraShown > 0 -> Text(
                                        "第 ${f.news.size + 1} 条起来自 Horizon 每日速递（共补 $extraShown 条），点标题看原文",
                                        fontSize = 11.sp, lineHeight = 17.sp, color = pal.mute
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

            item(key = "hot-head") {
                /* 2.9.43：跟网页端对齐 —— 说明文字单独一行（原来塞在标题右边被挤成「已选 3…」），
                   16 个源胶囊自动换行全摆出来（原来一行横滑只露出 3 个半，后面 12 个要划才知道） */
                CardBox(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("🔥 热榜 · 多源同看", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "点一下选源，可以同时看多家（已选 ${sel.size} / ${HOT_SOURCES.size}）",
                        fontSize = 11.5.sp, color = pal.mute
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            if (cur.meta.isNotBlank()) cur.meta else hhmmss(cur.at) + " 拉的"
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
                    "新闻标题与热榜来自 60s API、WhatsHot、Horizon（均 MIT）与热摸爽（remoshuang.com）公开接口，本站只做展示、不在本站存储；标题与链接版权归原平台所有。",
                    fontSize = 11.sp, lineHeight = 17.sp, color = pal.mute,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }
        }
    }
}

/** 2.9.38：要闻列表的一条（60s 要闻只有标题；Horizon 速递带原文链接 + 来源小字，点标题开原文） */
@Composable
private fun FeedItemRow(idx: Int, e: FeedEntry, spk: Speaker, onOpen: (String) -> Unit) {
    val pal = LocalXyPal.current
    val oneOn = spk.speaking && NewsVoice.scope == "item:$idx"
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            if (idx < 9) "0" + (idx + 1) else "" + (idx + 1),
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
            color = if (idx < 3) pal.inkA1 else pal.mute,
            modifier = Modifier.width(24.dp)
        )
        Column(
            Modifier.weight(1f).then(
                if (e.url.isNotBlank()) Modifier.clickable { onOpen(e.url) } else Modifier
            )
        ) {
            Text(
                e.title, fontSize = 13.5.sp, lineHeight = 21.sp,
                color = if (oneOn || e.url.isNotBlank()) pal.inkA1 else pal.text
            )
            if (e.sub.isNotBlank()) {
                Text(
                    e.sub, fontSize = 10.5.sp, color = pal.mute,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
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
                        NewsVoice.scope = "item:$idx"
                        spk.speak(e.title)
                    }
                }
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )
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
