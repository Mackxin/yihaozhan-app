package xyz.yihaozhan.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import xyz.yihaozhan.app.data.Post
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.MusicPlay
import xyz.yihaozhan.app.data.Clips
import xyz.yihaozhan.app.data.Notes
import xyz.yihaozhan.app.data.Prefs
import xyz.yihaozhan.app.data.Repo
import xyz.yihaozhan.app.data.SpaceBackup
import xyz.yihaozhan.app.data.SpaceFiles
import xyz.yihaozhan.app.data.SpaceStore
import xyz.yihaozhan.app.data.TimelineStore
import xyz.yihaozhan.app.data.Todos
import xyz.yihaozhan.app.data.UpdateRepo
import xyz.yihaozhan.app.chat.ChatHub
import xyz.yihaozhan.app.ui.AboutScreen
import xyz.yihaozhan.app.ui.AuroraBackground
import xyz.yihaozhan.app.ui.ChangelogScreen
import xyz.yihaozhan.app.ui.ChatOverlay
import xyz.yihaozhan.app.ui.CheckScreen
import xyz.yihaozhan.app.ui.LocalOpenTag
import xyz.yihaozhan.app.ui.TagScreen
import xyz.yihaozhan.app.ui.FeedScreen
import xyz.yihaozhan.app.ui.ExtractScreen
import xyz.yihaozhan.app.ui.FootprintScreen
import xyz.yihaozhan.app.ui.HelpScreen
import xyz.yihaozhan.app.ui.HomeScreen
import xyz.yihaozhan.app.ui.IdeaScreen
import xyz.yihaozhan.app.ui.NewsScreen
import xyz.yihaozhan.app.ui.SpaceScreen
import xyz.yihaozhan.app.ui.LinksScreen
import xyz.yihaozhan.app.ui.LocalXyPal
import xyz.yihaozhan.app.ui.MusicScreen
import xyz.yihaozhan.app.ui.MiniMusicBar
import xyz.yihaozhan.app.ui.MiniNewsBar
import xyz.yihaozhan.app.ui.Speaker
import xyz.yihaozhan.app.ui.NoteScreen
import xyz.yihaozhan.app.ui.PickItem
import xyz.yihaozhan.app.ui.PickerSheet
import xyz.yihaozhan.app.ui.PostDetailScreen
import xyz.yihaozhan.app.ui.PregnancyScreen
import xyz.yihaozhan.app.ui.DiceScreen
import xyz.yihaozhan.app.ui.SmokeScreen
import xyz.yihaozhan.app.ui.PullRefresh
import xyz.yihaozhan.app.ui.QuickCaptureDialog
import xyz.yihaozhan.app.ui.SearchOverlay
import xyz.yihaozhan.app.ui.TopBar
import xyz.yihaozhan.app.ui.TopFilter
import xyz.yihaozhan.app.ui.UpdateDialog
import xyz.yihaozhan.app.ui.PostsScreen
import xyz.yihaozhan.app.ui.SavedScreen
import xyz.yihaozhan.app.ui.SettingsScreen
import xyz.yihaozhan.app.ui.WebScreen
import xyz.yihaozhan.app.ui.TodoScreen
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import xyz.yihaozhan.app.reader.ui.YuewenRoot
import xyz.yihaozhan.app.ui.YiTheme
import xyz.yihaozhan.app.ui.toggleEnd
import xyz.yihaozhan.app.ui.rememberOpener
import xyz.yihaozhan.app.ui.enterRise
import xyz.yihaozhan.app.ui.orderedPosts

/**
 * 从 Activity 外面递进来的一件事：进来要直接打开哪一页。
 *
 * 为什么需要这一层：分享（`ACTION_SEND`）和长按图标的快捷方式都只到得了 Activity 的
 * intent，而「打开随记页 / 搜索 / 稍后读」这些状态活在 Compose 里面，两边够不着。
 * 于是 Activity 把「要做的事」写进 [MainActivity.hook]，`AppRoot` 里的
 * `LaunchedEffect` 取走一次再置空 —— 不能直接改 Compose 状态，也不能用标志位不清。
 */
data class BootAction(val page: String, val url: String = "")

class MainActivity : ComponentActivity() {

    /** 一次性信使：`AppRoot` 消费完就置空，所以旋转屏幕/重组不会重复跳页 */
    private val hook = mutableStateOf<BootAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        /* 冷启动也要看一眼：可能是「分享到壹号栈」或者快捷方式把 App 拉起来的 */
        takeIntent(intent)
        val prefs = Prefs.of(this)
        setContent {
            /* vm 提到主题外面：站点后台「主题」页选的那套外观得在铺底色之前就知道，
               不然会先画一帧内置配色、再跳成站点配色（闪一下） */
            val vm: MainVm = viewModel()
            /* 主题跟着设置走：跟随系统 / 浅色 / 深色 */
            val dark = when (prefs.theme) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }
            YiTheme(dark = dark, cfg = vm.ui.data?.theme) {
                /* 极光背景铺在最底下，整页（含状态栏、底栏后面）都是那三团光 */
                AuroraBackground {
                    AppRoot(vm, prefs, dark, hook)
                }
            }
        }
    }

    /**
     * App 已经在后台时，分享进来/点快捷方式走这里（Manifest 里设了 singleTask）。
     * 以前没重写它 —— 那样系统会另起一个实例，收下东西的是新的一份，很不像话。
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeIntent(intent)
    }

    /**
     * 认两种 intent：
     *  1. `ACTION_SEND` —— 别的 App「分享到」的一段文字（多半带个网址），存进「待整理」；
     *  2. 带 `page` extra 的 —— 长按图标那三个快捷方式，直接跳到对应页面。
     *
     * 处理完就把标记抹掉（action 置空 / 删 extra）：进程被系统回收后，会拿同一个 Intent
     * 重建 Activity，不抹就会把同一条分享重复收一遍。
     */
    private fun takeIntent(i: Intent?) {
        if (i == null) return

        if (i.action == Intent.ACTION_SEND) {
            val text = i.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val type = i.type.orEmpty()
            /* App 3.0：带图片/文件流的分享（EXTRA_STREAM）。Android 13 起读 Parcelable 要带类型 */
            @Suppress("DEPRECATION")
            val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                i.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            i.action = null
            i.removeExtra(Intent.EXTRA_STREAM)
            setIntent(i)
            val local = Local.of(this)
            if (stream != null && !type.startsWith("text/")) {
                /* 图片/文件流 → 拷进私有目录 filesDir/space_files，再收进「待整理」 */
                val path = SpaceFiles.saveUri(this, stream, type)
                if (path != null && local.addInbox(text, img = path)) {
                    Toast.makeText(this, "已收进「待整理」（图片已存本机）", Toast.LENGTH_SHORT).show()
                    hook.value = BootAction("idea")
                } else {
                    Toast.makeText(this, "这个文件没读进来，换个方式再试一次", Toast.LENGTH_SHORT).show()
                }
            } else if (text.isNotEmpty() && local.addInbox(text)) {
                Toast.makeText(this, "已收进「待整理」", Toast.LENGTH_SHORT).show()
                hook.value = BootAction("idea")
            }
            return
        }

        /* 2.9.9：阅闻桌面小组件用的是自定义 scheme
           `yuewen://widget/article?u=<文章链接>` / `yuewen://widget/open`。
           不接住的话，点小组件会落到首页 —— 看着像小组件坏了。 */
        val scheme = i.data?.scheme
        if (scheme == "yuewen") {
            val u = i.data?.getQueryParameter("u").orEmpty()
            i.data = null
            setIntent(i)
            hook.value = BootAction("reader", u)
            return
        }

        val page = i.getStringExtra("page")
        val url = i.getStringExtra("open_url")
        if (page == null && url == null) return
        i.removeExtra("page")
        i.removeExtra("open_url")
        setIntent(i)
        /* 小组件点某一行带的是网址：直接进 App 内预览那一页，不甩给浏览器 */
        hook.value = if (!url.isNullOrBlank()) BootAction("web", url) else BootAction(page.orEmpty())
    }
}

/**
 * 这条链接是不是站点那个「本地音乐」页。
 *
 * `app.json` 的导航里它是一条完整网址（`https://mackxin.github.io/xingyu/#/music`），
 * 后台自定义入口里也可能写成相对的 `#/music` —— 两种都算，统一认 `#/music` 这一段。
 * 认出来就开内置页，不再塞进 WebView。
 */
private fun isMusicUrl(u: String): Boolean = u.contains("#/music")

/**
 * 这条链接是不是站点那个「随手记」页。
 *
 * 跟 [isMusicUrl] 一个道理：导航里是完整网址（`…/xingyu/#/note`），
 * 后台自定义入口里也可能只写 `#/note`。认出来就开原生页，别塞 WebView。
 */
private fun isNoteUrl(u: String): Boolean = u.contains("#/note")

/**
 * 这条链接是不是站点那个「待办清单」页（v2.9）。
 *
 * 跟 [isMusicUrl] / [isNoteUrl] 一样：导航里是完整网址，后台自定义入口里也可能是
 * 相对的 `#/todo`，认 `#/todo` 这一段就开原生页。
 */
private fun isTodoUrl(u: String): Boolean = u.contains("#/todo")

/**
 * 站点那个「灵感随记」页 —— App 里有原生版（[IdeaScreen]），导航里点到就别再开网页了。
 *
 * 之前只有顶栏那颗自定义入口认这条，导航页里那条还是塞进 WebView 走 Pages，
 * 结果同一个页面在 App 里有两个样子：一处是原生的、一处是转圈等半天的网页。
 */
private fun isIdeaUrl(u: String): Boolean = u.contains("#/idea")

/** 站点那个「今日新闻」页（#/news，2.9.30）：App 有原生版 [NewsScreen]，导航「万物归一」里点到就开内置页 */
private fun isNewsUrl(u: String): Boolean {
    val at = u.indexOf("#/news")
    if (at < 0) return false
    val rest = u.substring(at + "#/news".length)
    return rest.isEmpty() || rest[0] == '?' || rest[0] == '/' || rest[0] == '&'
}

/** 站点那个「关于」页 —— 同上，App 有原生版（[AboutScreen]），正文从 `app.json` 的 about 段来。 */
private fun isAboutUrl(u: String): Boolean = u.contains("#/about")

/**
 * 导航「万物归一」第一条「壹号讯息」—— 站点上是 `#/share`，App 里就是底栏那个「分享」页签。
 *
 * 以前它塞进 WebView：同一个列表，网页里一份、App 原生一份，样子还不一样。
 * 现在认出来直接切页签，不再开网页。
 */
private fun isShareUrl(u: String): Boolean {
    val at = u.indexOf("#/share")
    if (at < 0) return false
    /* 后面只允许是结尾 / 问号 / 斜杠 —— 免得把将来某个 #/share-xxx 也吃进来 */
    val rest = u.substring(at + "#/share".length)
    return rest.isEmpty() || rest[0] == '?' || rest[0] == '/' || rest[0] == '&'
}

/**
 * 导航「万物归一」里那条「孕期全程管理」（`assets/tools/yuchanqi.html`）。
 *
 * 2.9.6 起 App 有原生版（[PregnancyScreen]），不再拿 WebView 打开那个 92KB 的单页应用。
 */
private fun isPregnantUrl(u: String): Boolean = u.contains("yuchanqi.html")

/**
 * 导航「万物归一」里那条「赛博抽烟」（`assets/tools/smoke.html`）。
 *
 * 2.9.21 起 App 有原生版（[SmokeScreen]），不再拿 WebView 打开 —— 那个页面是
 * 一块全屏 canvas，套在 WebView 里既拿不到手势也没法跟着 App 的主题变量走。
 */
private fun isSmokeUrl(u: String): Boolean = u.contains("smoke.html")

/**
 * 导航「万物归一」里那条「摇骰子」（`assets/tools/dice.html`）。
 *
 * 2.9.24 起 App 有原生版（[DiceScreen]）：一屋子人围着手机轮流传，套在 WebView 里
 * 既听不到声、也跟不上 App 的主题变量。
 */
private fun isDiceUrl(u: String): Boolean = u.contains("dice.html")

/**
 * 导航「万物归一」里那条「电池跑单」（`assets/tools/dianchipaodan.html`）。
 *
 * 这一条**不在 App 里重写**，认出来就一跳。
 *
 * 为什么不原生：站上那个网页工具是 6000 多行的单页应用，同样的功能早就在另一个
 * 原生 App「骑手跑单」（`com.riderdesk.app`，riderdesk v1.41）里做过 —— 24 个页面、
 * 29635 行 Kotlin、Room + WorkManager 提醒 + Gist 同步 + 报表导出。
 * 再抄一份进这里，等于让同一笔账有两套各自漂移的实现，以后改一边就得记着另一边。
 * 所以这里只负责「把人送到那个 App」，没装就送到下载。
 */
private fun isBatteryUrl(u: String): Boolean = u.contains("dianchipaodan.html")

/** 「骑手跑单」的包名与下载地址（下载地址挂在站点上，跟 App 自己的 apk 一个目录） */
private const val RIDER_PKG = "com.riderdesk.app"
private const val RIDER_APK_URL = "http://yihaozhan.bond/api/riderdesk.apk"

/**
 * 打开「骑手跑单」：装了就直接调起，没装就开浏览器下载。
 *
 * 用 `getLaunchIntentForPackage` 而不是写死 Activity 名 —— 那个 App 自己的启动页
 * 以后可能换（它已经迭代到 41 版），写死 class 名迟早会失效。
 */
private fun launchRiderDesk(ctx: android.content.Context) {
    val go = ctx.packageManager.getLaunchIntentForPackage(RIDER_PKG)
    if (go != null) {
        runCatching { ctx.startActivity(go.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    Toast.makeText(ctx, "还没装「骑手跑单」，已经帮你打开下载", Toast.LENGTH_LONG).show()
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse(RIDER_APK_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * 站点文章页 `#/post/<id>` 里的那个 id（不是文章页就是空串）。
 *
 * App 有原生阅读页（[PostDetailScreen]），文章正文就在 `app.json` 的 `posts` 里，
 * 没必要为点一篇文章去 WebView 里把整站 JS 跑一遍。
 */
private fun postIdOf(u: String): String {
    val at = u.indexOf("#/post/")
    if (at < 0) return ""
    return u.substring(at + "#/post/".length)
        .substringBefore('#').substringBefore('?').substringBefore('&')
        .trim().trimEnd('/')
}

/**
 * 站点自己的几个地址前缀（Pages 子目录 + 镜像域名，大小写都算）。
 *
 * `api/app.json` 里的导航是写死的绝对地址，用的就是这几个前缀之一。
 */
private val OWN_BASES = listOf(
    "https://mackxin.github.io/xingyu",
    "http://mackxin.github.io/xingyu",
    /* 2026-12-14 起 FTP 换绑到 .bond（.xyz 的 DNS 已撤，别再往那写） */
    "http://yihaozhan.bond",
    "http://www.yihaozhan.bond",
    /* 老域名只留给「老数据里的历史链接」，不用于新内容 */
    "https://yihaozhan.xyz",
    "http://yihaozhan.xyz",
    "https://www.yihaozhan.xyz",
    "http://www.yihaozhan.xyz"
)

/**
 * 把「自己站」的绝对地址改到 [root] 上，路径和 `#/xxx` 原样留着。
 *
 * 为什么必须改：导航里那些站内页写的是 `https://mackxin.github.io/xingyu/#/share`，
 * 国内直连 Pages 经常转十几秒甚至干脆打不开；可同样的页面镜像上明明有一份。
 * 配了镜像却还走最慢的那条路，表现就是「点进去一直白屏」。
 * 只认自己这几个前缀，外站链接一个字都不动。
 */
private fun retargetOwn(u: String, root: String): String {
    if (root.isEmpty() || u.isEmpty()) return u
    for (b in OWN_BASES) {
        if (u.length >= b.length && u.regionMatches(0, b, 0, b.length, ignoreCase = true)) {
            return root + u.substring(b.length)
        }
    }
    return u
}

/* 2.9.9：阅闻占用的底栏页签 id。写死成常量，别在代码里散着写 5 */
private const val TAB_READER = 5

private data class Tab(val id: Int, val label: String, val icon: ImageVector)/* id 就是「底栏排序 / 显隐」设置里存的那个数字，别改 */
private val TABS = listOf(
    Tab(0, "首页", Icons.Rounded.Home),
    Tab(1, "分享", Icons.Rounded.Bolt),
    Tab(2, "文章", Icons.AutoMirrored.Rounded.MenuBook),
    Tab(3, "导航", Icons.Rounded.GridView),
    Tab(4, "设置", Icons.Rounded.Settings),
    /* 1.8 新加的一页，原本是「收藏 + 稍后读」。2.9.9 起这一格换成**阅闻**（RSS 阅读器），
       原来的收藏页降级成内置页，从顶栏自定义入口进 —— 数据一个字没动。
       id 5 不改：老用户底栏排序 / 显隐是按 id 存的，换了数字他们的设置就全乱。
       2.5 曾把「足迹」塞成 id 6 的底栏页签，2.6 又挪回顶栏自定义入口了 —— id 6 空着不复用。 */
    Tab(5, "阅闻", Icons.Rounded.RssFeed),
    /* 2.9.30：空间（私人数据总览）—— id 6 以前空着，现在归它 */
    Tab(6, "空间", Icons.Rounded.GridView)
)

fun tabLabel(id: Int): String = TABS.firstOrNull { it.id == id }?.label ?: "?"

/* 底部那个筛选面板打开的是哪一份清单 */
private const val PICK_NONE = 0
private const val PICK_CAT = 1
private const val PICK_FEED_TAG = 2
private const val PICK_POST_TAG = 3

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AppRoot(vm: MainVm, prefs: Prefs, dark: Boolean, hook: MutableState<BootAction?>) {
    val context = LocalContext.current
    /* 收藏 / 稍后读 / 最近打开 / 读到哪：本机数据，一份单例 */
    val local = remember { Local.of(context) }
    /* 播放器也在这儿挂一次：万一从通知栏回来时页面还没搭起来，服务那边也有上下文 */
    LaunchedEffect(Unit) { MusicPlay.attach(context) }
    val ui = vm.ui
    val data = ui.data
    /* 只在设置里改过顺序/显隐时才重算：visibleTabs 是 getter，
       不 remember 的话每次重组都新造一个 List，底栏和无障碍树跟着白刷一遍。 */
    val visible = remember(prefs.tabOrder, prefs.tabHidden) { prefs.visibleTabs }
    var openPost by remember { mutableStateOf<Post?>(null) }
    var webUrl by rememberSaveable { mutableStateOf<String?>(null) }
    /* 灵感随记：原生整屏（不再拿 WebView 打开站点那页） */
    var ideaOpen by rememberSaveable { mutableStateOf(false) }
    /* 关于这一页：站点的 #/about 现在有原生版了，正文从 app.json 的 about 段来 */
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    /* 2.9.9：收藏页从底栏页签降级成内置页（那一格让给阅闻了），
       入口是站点后台「自定义链接」里的 #/saved、#/later，以及顶栏那颗星星 */
    var savedOpen by rememberSaveable { mutableStateOf(false) }
    /* 足迹（站点 #/insight）：内置页，从顶栏自定义入口那条「👣 足迹」进。
       2.6 起不再占底栏页签 —— 底栏只放四个主页面 + 收藏 + 设置。 */
    var footOpen by rememberSaveable { mutableStateOf(false) }
    /* 设置里那两份说明书（2.6.5 加的）：都是整屏内置页，跟灵感随记/关于/足迹一个待遇 ——
       进去之后底栏还在、返回键只退这一页。 */
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    var logOpen by rememberSaveable { mutableStateOf(false) }
    /* 标签页：点任何一个 #标签 打开它，空串 = 没开 */
    var tagOpen by rememberSaveable { mutableStateOf("") }
    /* 摘录本（2.6.7）：阅读页长按存下来的段落，从随记页工具条或设置里进 */
    var exOpen by rememberSaveable { mutableStateOf(false) }
    /* 站点巡检（2.6.7）：设置里进去抽查站点通不通 */
    var checkOpen by rememberSaveable { mutableStateOf(false) }
    /* 本地音乐（2.6.9）：从导航页「万物归一 → 本地音乐」进来。
       以前这条链接指向网页版 #/music（WebView 里跑），现在换成本内置页。 */
    var musicOpen by rememberSaveable { mutableStateOf(false) }
    /* 随手记（2.7.7）：以前也是拿 WebView 打开站点 #/note，现在原生了。
       数据在 Notes 里（字段跟网页版同形），第一次进来会把网页版攒的搬过来。 */
    var noteOpen by rememberSaveable { mutableStateOf(false) }
    /* App 2.9.32：从空间「笔记」页签点某条，直接打开那条的编辑器 */
    var noteStartId by rememberSaveable { mutableStateOf<String?>(null) }
    /* 待办清单（2.9）：导航「万物归一 → 待办清单」那条 `#/todo` 认领成这一页。
       数据在 Todos 里（字段跟网页版同形，导出的 JSON 两边能互相导入）。 */
    var todoOpen by rememberSaveable { mutableStateOf(false) }
    /* 孕期全程管理（2.9.6）：以前是 WebView 打开站点那个单页工具，现在原生了 */
    var pregOpen by rememberSaveable { mutableStateOf(false) }
    /* 赛博抽烟（2.9.21）：站点那个工具页的 Compose 原生版 */
    var smokeOpen by rememberSaveable { mutableStateOf(false) }
    /* 摇骰子（2.9.24）：站点那个工具页的 Compose 原生版 */
    var diceOpen by rememberSaveable { mutableStateOf(false) }
    /* App 3.0：快速记录弹窗（长按图标「快速记录」/ 快捷记录小组件 / page=quick） */
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    /* 2.9.30：今日新闻（站点 #/news 的原生版，导航「万物归一」那条认领到这儿） */
    var newsOpen by rememberSaveable { mutableStateOf(false) }

    /* 2.9.15：聊天室不再是「跳到网页」，改成内置浮窗 ——
       点顶栏那颗气泡，右下角浮出来，翻页也不消失（连接不断）。
       min = 收成小胶囊，zoom = 放大到接近整屏。 */
    var chatOpen by rememberSaveable { mutableStateOf(false) }
    var chatMin by rememberSaveable { mutableStateOf(false) }
    var chatZoom by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { ChatHub.loadName(context) }

    val notes = remember { Notes.of(context) }
    val todos = remember { Todos.of(context) }
    val space = remember { SpaceStore.of(context) }
    /* 今日新闻朗读（2.9.34）：TTS 提到 AppRoot 这一层，切页 / 离开新闻页都不释放，
       声音接着念；迷你条和新闻页共用同一个 Speaker。 */
    val newsVoice = remember { Speaker(context.applicationContext) }
    DisposableEffect(newsVoice) { onDispose { newsVoice.release() } }
    val clips = remember { Clips.of(context) }
    val timeline = remember { TimelineStore.of(context) }
    LaunchedEffect(Unit) { notes.migrateFromWeb(context) }

    /* App 3.0：私人数据统一镜像 —— 随记 / 收集箱 / 摘录 / 笔记 / 待办 一有变化就写进 Room `space_items` */
    LaunchedEffect(Unit) {
        space.ensureLoaded()
        snapshotFlow {
            listOf(local.ideas, local.inbox, local.extracts, notes.notes, todos.items, clips.items, timeline.items)
        }.collect { space.syncFrom(local, notes, todos, clips, timeline) }
    }
    /* App 3.0：自动备份（12 小时一次，写 filesDir/space_backups，保留最近 5 份） */
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(1500)
        runCatching { SpaceBackup.maybeAuto(context, prefs, local, notes, todos, space) }
    }

    /*
     * 回到前台时对一次内容。
     *
     * 为什么非加不可：ViewModel 活着的时候 boot() 只跑一次 —— 早上打开过、晚上切回来，
     * 看到的还是早上那份数据（除非自己往下拉）。用户对「App 不更新」的抱怨多半来自这里。
     * 节流放在 vm 里（60 秒），锁屏解锁、切出去回个消息不会每次发请求。
     */
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    vm.onForeground()
                    /* 2.9.15：回到前台，聊天的 WebSocket 要是不在了就重连 */
                    ChatHub.reconnectIfNeeded()
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    /* 真退到后台才断（下拉通知栏、分屏切一下都还该连着）。
                       聊天本来就不存历史，回来重连时漏掉的几条没法补 —— 这是这套设计的代价。
                       切主题会重建 Activity，那也算 ON_STOP —— 但人还看着同一页，
                       这时候断线要多等好几秒重连，没必要，跳过。 */
                    val act = context as? android.app.Activity
                    if (act?.isChangingConfigurations != true) ChatHub.pause()
                }
                else -> {}
            }
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }

    /* 手动刷新（下拉）之后的一句话反馈：转完两秒什么都没变，会被当成没反应。
       2.7.8 起不再用 Toast —— 它弹在屏幕最下面，正好被底栏压住半截；改成顶部滑下来的小胶囊。 */
    var tip by remember { mutableStateOf("") }
    /* 下拉进度（0~1）。2.9.5 起下拉手势已经关掉、顶栏也不再画那圈进度弧，
       这个状态只剩 PullRefresh 的 onPull 在写 —— 留着是因为拆掉它要连着改
       PullRefresh 的签名和 pager 的布局，等按钮版跑稳了再一起清。 */
    val pullProgress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(ui.note) {
        ui.note?.let { n ->
            tip = n
            vm.clearNote()
        }
    }
    /* 收回倒计时单独一条。
       ⚠️ 千万别把 delay 写进上面那条：`clearNote()` 会把 note 变回 null，
       `LaunchedEffect(ui.note)` 立刻被取消重启，倒计时跟着一起取消 ——
       胶囊就再也收不回去了（2.7.8 自己踩过这个坑）。 */
    LaunchedEffect(tip) {
        if (tip.isNotBlank()) {
            kotlinx.coroutines.delay(1800)
            tip = ""
        }
    }

    /* 每个页签各有一条滚动状态，统统提到这儿持有。
       为什么：顶栏那颗「壹号栈」要能在**任意页签**上做「到底 / 回顶」（小宝 2.6.4 的要求：
       「不再返回首页，只要点击就是滑动到页面底部和返回顶部」），所以它必须在点击那一刻
       拿到「当前这一页」的 state —— 页面自己 remember 的话外层根本摸不到。
       顺带好处：翻页回来滚动位置还在（state 是外层的，不随页面组合销毁）。 */
    val homeList = rememberLazyListState()
    val feedList = rememberLazyListState()
    val postList = rememberLazyListState()
    val navList = rememberLazyListState()
    val savedList = rememberLazyListState()
    val setList = rememberLazyListState()
    val listForTab = remember(homeList, feedList, postList, navList, savedList, setList) {
        mapOf(0 to homeList, 1 to feedList, 2 to postList, 3 to navList, 4 to setList, 5 to savedList)
    }

    /* 顶栏那套：搜索词是全局的（导航/分享/文章都拿它筛），三个筛选各自独立 */
    var query by rememberSaveable { mutableStateOf("") }
    var feedTag by rememberSaveable { mutableStateOf("") }
    var postTag by rememberSaveable { mutableStateOf("") }
    var navCat by rememberSaveable { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(PICK_NONE) }
    /* 顶栏自定义入口点 #/later 时，要「进去就停在稍后读那一段」。
       一次性 hint：SavedScreen 用掉就回调清掉，不然以后每次重组都会被拽回去 */
    var savedSegHint by remember { mutableStateOf<Int?>(null) }

    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    /* 站外链接：默认 App 内预览；设置里关掉「链接在 App 内打开」就直接丢给浏览器 */
    val external = rememberOpener()
    /* 「这条链接在 App 里打开时要不要留底栏」——后台可以逐条关（默认开）。
       做成 url -> dock 的查找表，open() 里就近查一次就行，
       不用把这个开关一层层穿到导航页、首页卡片那些调用点上。 */
    val dockByUrl = remember(data) {
        val m = HashMap<String, Boolean>()
        data?.cats?.forEach { c -> c.links.forEach { l -> m[l.url] = l.dock } }
        m
    }
    var webDock by rememberSaveable { mutableStateOf(true) }
    /* 「这条链接开网页时要不要留底栏」。做成 lambda 是因为 open() 里有两处要用：
       正文那条分支和各个兜底分支，抽出来省得抄三遍。 */
    val dockOf: (String, String, String) -> Boolean = { rawU, built, u ->
        dockByUrl[rawU] ?: dockByUrl[built] ?: dockByUrl[u] ?: dockByUrl[u.trimEnd('/')] ?: true
    }
    /* 导航里点「壹号讯息」要切到「分享」页签，可 pager / goPage 在这个 lambda 之后才建出来，
       所以先记一笔，由下面那条 LaunchedEffect 去消费。 */
    var pendingTab by remember { mutableStateOf<Int?>(null) }
    val open: (String) -> Unit = { rawU ->
        /* 站点里的相对路径（assets/tools/yuchanqi.html 这种独立工具页）WebView 没法直接加载，
           统一拼到站点根地址上；#/ 开头的站内路由也在这里兜一下，调用点自己拼过也不会重复。
           站点根地址用的是数据源里那个 —— 配了镜像就是镜像，没配就是 Pages。 */
        /* 站点根地址：优先「这次真拉到数据的那台机器」（配了镜像就是镜像），
           冷启动读缓存时 Repo.lastBase 还是空的，退回数据里那份 site.url。
           这个值不只用来拼相对路径，站内绝对地址也要靠它改道，见 retargetOwn。 */
        val root = (Repo.lastBase.ifBlank { data?.site?.url.orEmpty() }).trimEnd('/')
        val built = when {
            rawU.isBlank() -> rawU
            rawU.startsWith("app://") || rawU.startsWith("http://") ||
                rawU.startsWith("https://") || rawU.startsWith("mailto:") ||
                rawU.startsWith("tel:") -> rawU
            rawU.startsWith("#") -> if (root.isEmpty()) rawU else root + "/" + rawU
            root.isEmpty() -> rawU
            else -> root + "/" + rawU.trimStart('/')
        }
        /* 自己站的绝对地址改走 root：Pages 在国内太慢，镜像上同样的页面却没人用 */
        val u = retargetOwn(built, root)
        if (u.isNotBlank()) {
            /* 导航页那条「本地音乐」在 app.json 里是完整网址（…/#/music）。
               认出来就开内置页，别再塞进 WebView —— 那正是「怎么不是内置的」那个问题。 */
            /* 导航页「万物归一」里那两条 App 专属入口（摘录本 / 站点巡检）用 app:// 前缀：
               它们不是网址、站点上也没有对应页面，只能在这儿认领成内置页。
               故意用 app:// 而不是 #/xxx —— 万一哪天被复制出去，也不会把站点打开一个 404。 */
            if (u.startsWith("app://")) {
                when (u.removePrefix("app://").trimEnd('/')) {
                    "extract" -> exOpen = true
                    "check" -> checkOpen = true
                    "note" -> { noteStartId = null; noteOpen = true }
                }
            } else if (isNewsUrl(u)) {
                newsOpen = true
            } else if (isMusicUrl(u)) {
                musicOpen = true
            } else if (isNoteUrl(u)) {
                noteStartId = null; noteOpen = true
            } else if (isTodoUrl(u)) {
                todoOpen = true
            } else if (isIdeaUrl(u)) {
                ideaOpen = true
            } else if (isAboutUrl(u)) {
                aboutOpen = true
            } else if (isPregnantUrl(u)) {
                pregOpen = true
            } else if (isSmokeUrl(u)) {
                smokeOpen = true
            } else if (isDiceUrl(u)) {
                diceOpen = true
            } else if (isBatteryUrl(u)) {
                /* 电池跑单：跳到「骑手跑单」那个独立 App（没装就给下载），不在 WebView 里跑 */
                launchRiderDesk(context)
            } else if (isShareUrl(u)) {
                /* 「壹号讯息」= 底栏的分享页签。被人从底栏关掉了就退回网页，总比点了没反应强 */
                if (visible.contains(1)) pendingTab = 1
                else {
                    webDock = dockOf(rawU, built, u)
                    webUrl = u
                }
            } else if (postIdOf(u).isNotEmpty()) {
                /* 三篇文章：data 里有这篇就开原生阅读页；还没拉到数据才退回网页 */
                val p = data?.posts?.firstOrNull { it.id == postIdOf(u) }
                if (p != null) openPost = p
                else {
                    webDock = dockOf(rawU, built, u)
                    webUrl = u
                }
            } else if (prefs.linkInApp) {
                /* 后台把这条链接的底栏关掉了就跟着关；查不到（比如首页推荐位、巡检结果里的
                   裸网址）一律按默认开着 */
                webDock = dockOf(rawU, built, u)
                webUrl = u
            } else {
                external(u)
            }
        }
    }

    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(
        initialPage = visible.indexOf(prefs.startTab).coerceAtLeast(0),
        pageCount = { visible.size }
    )
    val curId = visible.getOrElse(pager.currentPage) { visible.first() }
    /* 连续位置（当前页 + 拖到一半的偏移）：底栏那颗高亮胶囊靠它跟着手指平滑走。
       翻页翻过去的瞬间 currentPage 加一、offsetFraction 正好变成 -0.5，两边接得上，不会跳。
       ⚠️ 包成 lambda 再传（2.8.2）：直接传 Float 的话这里每帧都在读，滑动时整个 AppRoot
       （连同里面的 HorizontalPager）会被逐帧重组，滑起来发涩、回弹动画还容易被打断。
       传 lambda 后读发生在 BottomDock 内部，只重组那颗底栏。 */
    val dockPos = remember(pager) { { pager.currentPage + pager.currentPageOffsetFraction } }

    /* 底栏被改过（隐藏/换序）之后页数会变，把位置夹回范围内 */
    LaunchedEffect(prefs.tabOrder, prefs.tabHidden) {
        if (pager.currentPage > visible.lastIndex) pager.scrollToPage(visible.lastIndex)
    }

    /* 换页就把输入法收掉：搜索框已经不在了，键盘还杵着挡半屏最烦 */
    LaunchedEffect(curId) {
        focus.clearFocus()
        keyboard?.hide()
    }

    /* 隔了一页以上就瞬移，不 animate —— 动画会把中间那几页拖过去一遍，
       肉眼看就是「闪一下」；相邻页才用滑的，才自然。 */
    val goPage: (Int) -> Unit = { i ->
        if (i in visible.indices && i != pager.currentPage) {
            scope.launch {
                if (kotlin.math.abs(i - pager.currentPage) > 1) pager.scrollToPage(i)
                else pager.animateScrollToPage(i)
            }
        }
    }

    /* keepQuery：从搜索结果「看全部 N 个」跳过去时要留着关键词（那一页正好用它筛），
       而直接点底栏就是重新开始，关键词清掉。 */
    /* 目标页被藏在设置里时不能「点了毫无反应」（顶栏那颗 🕐 稍后读最容易撞上）：
       先把它放回底栏，等重组把页数改好，再由下面那个 effect 翻过去。
       ⚠️ 这个状态声明在 open() 之前 —— 「壹号讯息」那条链接也要用它切到分享页签。 */
    val jump: (Int, Boolean) -> Unit = { id, keepQuery ->
        openPost = null
        webUrl = null
        ideaOpen = false
        aboutOpen = false
        footOpen = false
        helpOpen = false
        logOpen = false
        tagOpen = ""
        exOpen = false
        checkOpen = false
        /* 内置页（整页盖在底栏上的那几页）也要一起关 —— 少一个就会出现
           「内置页开着，点底栏毫无反应」（2026-12-12 赛博抽烟页踩到过）。 */
        musicOpen = false
        noteOpen = false
        todoOpen = false
        pregOpen = false
        savedOpen = false
        smokeOpen = false
        diceOpen = false
        quickOpen = false
        newsOpen = false
        if (!keepQuery) query = ""
        picker = PICK_NONE
        val i = visible.indexOf(id)
        if (i >= 0) {
            goPage(i)
        } else {
            prefs.setTabHidden(id, false)
            pendingTab = id
            Toast.makeText(
                context, "已把「" + tabLabel(id) + "」放回底栏", Toast.LENGTH_SHORT
            ).show()
        }
    }

    /* 底栏放回来之后再翻页：pager 的页数读的是 visible，
       直接 scrollToPage 一个新区间外的下标会被夹回原位 */
    LaunchedEffect(pendingTab, visible) {
        val id = pendingTab ?: return@LaunchedEffect
        val i = visible.indexOf(id)
        if (i >= 0) {
            pendingTab = null
            goPage(i)
        }
    }

    val goTab: (Int) -> Unit = { id -> jump(id, false) }

    /* Activity 递进来的一件事（外部分享 / 长按快捷方式）：取走一次就置空。
       置空这一步不能省 —— 留着一个非空值的话，以后每次重组都会再跳一遍那一页。 */
    val boot by hook
    LaunchedEffect(boot) {
        val b = boot ?: return@LaunchedEffect
        hook.value = null
        when (b.page) {
            /* 分享进来的东西存在「待整理」里，人先落到随记页把它收拾掉；
               顺手把阅读页/网页预览关掉，不然底栏按 openPost/webUrl 判显隐会一起消失 */
            "idea" -> {
                openPost = null
                webUrl = null
                ideaOpen = true
            }
            "search" -> {
                openPost = null
                webUrl = null
                searchOpen = true
            }
            "later" -> {
                savedSegHint = 1
                savedOpen = true
            }
            "post" -> jump(2, false)
            "nav" -> jump(3, false)
            "saved" -> {
                savedSegHint = 0
                savedOpen = true
            }
            /* 2.9.9：阅闻桌面小组件点进来。带了文章链接就先记到 Application 上，
               阅闻界面起来后会自己打开那一篇（见 YiApp.pendingOpenLink）。 */
            "reader" -> {
                openPost = null
                webUrl = null
                jump(TAB_READER, false)
                if (b.url.isNotBlank()) {
                    (context.applicationContext as? YiApp)?.requestOpenArticle(b.url)
                }
            }
            /* 桌面小组件点了某一站：进 App 内的网页预览，不跳去浏览器 */
            "web" -> {
                openPost = null
                webUrl = b.url
            }
            "home" -> jump(0, false)
            /* 通知栏点回来的（Intent extra page=music）：直接落到本地音乐 */
            "music" -> {
                openPost = null
                webUrl = null
                musicOpen = true
            }
            /* 赛博抽烟：给快捷方式 / 调试留一个入口，不必先绕到导航页 */
            "smoke" -> {
                openPost = null
                webUrl = null
                smokeOpen = true
            }
            /* 摇骰子：同上，给快捷方式 / 调试用 */
            "dice" -> {
                openPost = null
                webUrl = null
                diceOpen = true
            }
            /* App 3.0：快速记录（快捷方式 / 快捷记录小组件） */
            "quick" -> {
                openPost = null
                webUrl = null
                quickOpen = true
            }
        }
    }

    /* 返回键：先退网页预览，再退阅读页 / 内置页，退完才退出 App。
       2.6 修：灵感随记、足迹、关于这三个内置页以前没进这个判断，
       按返回直接把 App 干掉（用户报的就是灵感随记那个）。 */
    BackHandler(
        enabled = webUrl != null || openPost != null || quickOpen || ideaOpen || aboutOpen || footOpen ||
            helpOpen || logOpen || tagOpen.isNotBlank() || exOpen || checkOpen || musicOpen ||
            noteOpen || todoOpen || pregOpen || smokeOpen || diceOpen || savedOpen || newsOpen || curId == TAB_READER
    ) {
        when {
            /* 阅闻页：返回键先回站点首页，不直接退 App ——
               （阅闻自己的子页（设置 / 闻件 里的分栏）由 MainScreen 内部的 BackHandler
               先逐级退回它自己的首页，退到首页后才轮到这一条） */
            webUrl == null && openPost == null && !quickOpen && !ideaOpen && !aboutOpen && !footOpen &&
                !helpOpen && !logOpen && !exOpen && !checkOpen && !musicOpen &&
                !noteOpen && !todoOpen && !pregOpen && !smokeOpen && !diceOpen && !savedOpen && curId == TAB_READER -> goTab(0)
            newsOpen -> newsOpen = false
            quickOpen -> quickOpen = false
            webUrl != null -> webUrl = null
            ideaOpen -> ideaOpen = false
            aboutOpen -> aboutOpen = false
            footOpen -> footOpen = false
            helpOpen -> helpOpen = false
            logOpen -> logOpen = false
            tagOpen.isNotBlank() -> tagOpen = ""
            exOpen -> exOpen = false
            checkOpen -> checkOpen = false
            /* 音乐页退出去**不**停播 —— 它是个控制面板，不是播放开关 */
            musicOpen -> musicOpen = false
            noteOpen -> noteOpen = false
            todoOpen -> todoOpen = false
            pregOpen -> pregOpen = false
            smokeOpen -> smokeOpen = false
            diceOpen -> diceOpen = false
            savedOpen -> savedOpen = false
            else -> openPost = null
        }
    }

    /* 顶栏那颗胶囊：导航页换分类、分享/文章页换标签 */
    val catName = remember(navCat, data) {
        data?.cats?.firstOrNull { it.id == navCat }?.name.orEmpty()
    }
    val filter = when (curId) {
        3 -> TopFilter("🗂", catName.ifBlank { "全部分类" }) { picker = PICK_CAT }
        1 -> TopFilter("🏷", feedTag.ifBlank { "全部标签" }) { picker = PICK_FEED_TAG }
        2 -> TopFilter("🏷", postTag.ifBlank { "全部标签" }) { picker = PICK_POST_TAG }
        else -> null
    }

    /* 标签胶囊散在分享卡 / 文章卡 / 阅读页三处，中间隔着好几层，
       与其一路传回调，不如在这儿提供一次「点标签开哪一页」。*/
    /* 标签胶囊散在分享卡 / 文章卡 / 阅读页三处，中间隔着好几层，
       与其一路传回调，不如在这儿提供一次「点标签开哪一页」。 */
    /* 整屏浮层（搜索结果 / 分类标签面板）要盖住顶栏和底栏，
       所以跟 Scaffold 平级放在这个 Box 里，而不是塞进 Scaffold 的内容区。
       以前它们是 Dialog（另开一个窗口）—— 那个窗口只铺到状态栏下沿，
       浅色主题下会在状态栏那条露出一道压暗的灰带，状态栏图标也会变成白的看不清。 */
    /* 迷你播放条点回来（2.8.3）：整屏浮层在 when 里排在音乐页前面，
       只置 musicOpen 是看不见的 —— 得先把占着屏的那几个收掉。 */
    val openMusicPage: () -> Unit = {
        webUrl = null
        openPost = null
        ideaOpen = false
        aboutOpen = false
        footOpen = false
        helpOpen = false
        logOpen = false
        tagOpen = ""
        exOpen = false
        checkOpen = false
        noteOpen = false
        newsOpen = false
        musicOpen = true
    }

    /* 迷你播报条点回来（2.9.34）：同音乐那条，先把占屏的浮层收掉再开新闻页 */
    val openNewsPage: () -> Unit = {
        webUrl = null
        openPost = null
        ideaOpen = false
        aboutOpen = false
        footOpen = false
        helpOpen = false
        logOpen = false
        tagOpen = ""
        exOpen = false
        checkOpen = false
        noteOpen = false
        musicOpen = false
        newsOpen = true
    }

    /* 2.9.15：顶栏那颗气泡 —— 没开就开、展开中就收成胶囊、收着就重新展开。
       2.9.16：整个 lambda 用 remember 钉住 —— 每次重组新建一个 lambda 会让
       ChatOverlay 跟着白重组一遍（它参数一变就跳过不了）。 */
    val toggleChat: () -> Unit = remember {
        {
            when {
                chatOpen && !chatMin -> chatMin = true
                chatOpen && chatMin -> chatMin = false
                else -> {
                    chatOpen = true
                    chatMin = false
                    chatZoom = false
                    val n = ChatHub.name.value
                    /* 名字还没填的先不连 —— 交给浮窗里的「取个名字」，填完再进大厅，
                       免得大厅里先冒出一个「匿名」又改名。 */
                    if (n.isNotBlank() && ChatHub.state.value != "open") {
                        ChatHub.join(ChatHub.LOBBY, n)
                    }
                }
            }
        }
    }
    /* 浮窗那几个回调同样钉住：不然内容区每重组一次，浮窗就跟着重画一次 */
    val onChatMin: () -> Unit = remember { { chatMin = true } }
    val onChatRestore: () -> Unit = remember { { chatMin = false } }
    val onChatZoom: (Boolean) -> Unit = remember { { v -> chatZoom = v } }
    val onChatClose: () -> Unit = remember {
        {
            chatOpen = false
            chatMin = false
            chatZoom = false
            /* 走之前喊 bye，别人的在线列表立刻少一个 */
            ChatHub.leave()
        }
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalOpenTag provides { t -> tagOpen = t }) {
            Scaffold(
                /* 透明：底色交给下面那层极光，不然会把光晕盖住 */
                containerColor = Color.Transparent,
                bottomBar = {
                    Column {
                        /* 底栏这会儿在不在（网页预览与阅读页可以让位）—— 迷你条要据此决定
                           自己是不是最底下那个元素、要不要让开系统手势条 */
                        val dockOn = (webUrl == null || webDock) &&
                            (openPost == null || prefs.dockInReader)
                        /* 2.9.10：阅闻页不再让位 —— 它自己那条「首页 / 闻件 / 阅源 / 设置」
                           已经搬到屏幕顶部，底部这个位置就该是 App 的 dock。
                           （2.9.9 时它还是一条浮动胶囊，两条叠一起会挤，所以当时让位了。） */
                        /* 音乐还在放、人已经离开音乐页 —— 底栏上面贴一条迷你条（2.8.3）。
                           放进 bottomBar 而不是做成浮层：它占的高度会被 Scaffold 算进内容区
                           padding，不管在哪个页面都不会盖住正文最后一行。 */
                        if (!musicOpen) MiniMusicBar(onOpen = openMusicPage, navPad = !dockOn)
                        /* 今日新闻还在念、人已经切去别的页 —— 底栏上面贴一条迷你播报条（2.9.34） */
                        if (!newsOpen) MiniNewsBar(spk = newsVoice, onOpen = openNewsPage, navPad = !dockOn)
                        /* 底栏在「站外网页预览」时让位 —— 但后台给那条链接开了「显示底栏」就留着
                           （2.7.6 新增：逐条可控，默认开着）。
                           阅读页看设置：`dockInReader` 打开就留着（2.6.9 新增的开关），
                           关着就是原样整屏看正文。
                           内置页（灵感随记 / 关于 / 足迹 / 手册 / 版本更新 / 本地音乐）一律留着底栏 ——
                           用户明确要求：「之后要是还有内置页面都要显示 tab 栏出来」。 */
                        if (dockOn) {
                            BottomDock(
                                position = dockPos,
                                current = curId,
                                tabs = visible,
                                showIcons = prefs.dockIcons
                            ) { id ->
                                val i = visible.indexOf(id)
                                if (i >= 0) jump(id, false)
                            }
                        }
                    }
                }
            ) { pad ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(pad)
                        /* 点空白处就收键盘：这里能收到 tap 只说明「没人认领这次点击」——
                           输入框、卡片这些自己会消费按下事件，所以不会误伤 */
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = {
                                focus.clearFocus()
                                keyboard?.hide()
                            })
                        }
                ) {
                    when {
                        data == null && ui.booting -> Booting()
                        data == null -> Failed(ui.error ?: "加载失败") { vm.refresh() }
                        webUrl != null -> Box(Modifier.fillMaxSize().enterRise()) {
                            WebScreen(webUrl!!, { webUrl = null }, external, dark)
                        }
                        ideaOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            IdeaScreen(
                                local, open,
                                onExtracts = { exOpen = true }
                            ) { ideaOpen = false }
                        }
                        savedOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            Column(Modifier.fillMaxSize()) {
                                /* 收藏原来是底栏页签，自带页头就够了；现在整屏推开，
                                   得自己给一条返回 —— 样式跟关于页那条对齐 */
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { savedOpen = false }) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack, "返回",
                                            tint = LocalXyPal.current.text
                                        )
                                    }
                                    Text(
                                        "收藏",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = LocalXyPal.current.dim,
                                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                                    )
                                }
                                SavedScreen(
                                    data, local,
                                    onOpenPost = { openPost = it },
                                    onOpenUrl = { u -> open(u) },
                                    segHint = savedSegHint,
                                    onSegHint = { savedSegHint = null },
                                    listState = savedList
                                )
                            }
                        }
                        aboutOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            AboutScreen(data, { aboutOpen = false }, open)
                        }
                        footOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            FootprintScreen(data, local, open) { footOpen = false }
                        }
                        helpOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            HelpScreen(data) { helpOpen = false }
                        }
                        logOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            ChangelogScreen(data) { logOpen = false }
                        }
                        tagOpen.isNotBlank() -> Box(Modifier.fillMaxSize().enterRise()) {
                            TagScreen(
                                data = data,
                                tag = tagOpen,
                                onBack = { tagOpen = "" },
                                onOpenUrl = { u -> open(u) },
                                onOpenPost = { p -> openPost = p }
                            )
                        }
                        exOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            ExtractScreen(
                                local = local,
                                posts = data.posts,
                                onOpenPost = { p ->
                                    exOpen = false
                                    openPost = p
                                },
                                onBack = { exOpen = false }
                            )
                        }
                        checkOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            CheckScreen(
                                data = data,
                                local = local,
                                onOpen = { u -> open(u) },
                                onBack = { checkOpen = false }
                            )
                        }
                        musicOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            MusicScreen { musicOpen = false }
                        }
                        noteOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            NoteScreen(notes = notes, onBack = { noteOpen = false; noteStartId = null }, startNoteId = noteStartId)
                        }
                        todoOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            TodoScreen { todoOpen = false }
                        }
                        pregOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            PregnancyScreen { pregOpen = false }
                        }
                        smokeOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            SmokeScreen { smokeOpen = false }
                        }
                        diceOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            DiceScreen { diceOpen = false }
                        }
                        newsOpen -> Box(Modifier.fillMaxSize().enterRise()) {
                            NewsScreen(
                                base = (Repo.lastBase.ifBlank { data.site.url }).trimEnd('/'),
                                spk = newsVoice,
                                onOpen = { u -> open(u) },
                                onBack = { newsOpen = false }
                            )
                        }
                        openPost != null -> {
                            /* 阅读页也走 pager：左右滑动就是上一篇 / 下一篇，跟站点 POSTS 邻页一个体验。
                               顺序跟文章列表共用 orderedPosts()，滑到的下一篇一定是列表里挨着的那篇。 */
                            val reader = remember(data) { orderedPosts(data.posts) }
                            val idx = reader.indexOfFirst { it.id == openPost!!.id }
                            if (idx < 0) {
                                /* 兜底：这篇不在列表里（比如刚被删掉）就单篇渲染，不然 pager 建不起来 */
                                Box(Modifier.fillMaxSize().enterRise()) {
                                    PostDetailScreen(
                                        openPost!!, { openPost = null }, open, prefs.fontScale,
                                        prefs.lineHeightFactor / 1.95f, prefs.readFont == "serif",
                                        local = local, rememberPos = prefs.rememberPos,
                                        chatOn = chatOpen, chatMin = chatMin
                                    )
                                }
                            } else {
                                val postPager = rememberPagerState(initialPage = idx) { reader.size }
                                /* 手指滑到哪一篇，openPost 就跟着变 —— 返回键、标题栏都读它 */
                                LaunchedEffect(postPager.currentPage) {
                                    val p = reader.getOrNull(postPager.currentPage)
                                    if (p != null && p.id != openPost?.id) openPost = p
                                }
                                Box(Modifier.fillMaxSize().enterRise()) {
                                    HorizontalPager(
                                        state = postPager,
                                        modifier = Modifier.fillMaxSize(),
                                        /* Compose foundation 1.7（BOM 2024.10.01）把这个参数改名成 beyondViewportPageCount */
                                        beyondViewportPageCount = 1,
                                        key = { i -> reader.getOrElse(i) { Post() }.id }
                                    ) { page ->
                                        val p = reader.getOrNull(page) ?: return@HorizontalPager
                                        PostDetailScreen(
                                            post = p,
                                            onBack = { openPost = null },
                                            onOpen = open,
                                            fontScale = prefs.fontScale,
                                            lineFactor = prefs.lineHeightFactor / 1.95f,
                                            serif = prefs.readFont == "serif",
                                            local = local,
                                            rememberPos = prefs.rememberPos,
                                            /* 列表是新的在前：下一格更早，上一格更新 */
                                            older = reader.getOrNull(page + 1),
                                            newer = reader.getOrNull(page - 1),
                                            onJump = { t ->
                                                val j = reader.indexOfFirst { it.id == t.id }
                                                if (j >= 0) scope.launch { postPager.animateScrollToPage(j) }
                                            },
                                            chatOn = chatOpen,
                                            chatMin = chatMin
                                        )
                                    }
                                }
                            }
                        }
                        else -> Column(Modifier.fillMaxSize()) {
                            /* 2.9.9：阅闻页有自己的顶栏（标题 + 搜索/筛选/布局/刷新一整排），
                               再叠站点这套搜索框就重复成两条了 —— 这一页不画顶栏。 */
                            if (curId != TAB_READER) {
                            /* 顶栏在所有页签之上，翻页它不动 —— 跟站点那个 sticky header 一样 */
                            TopBar(
                                siteName = data.site.name.ifBlank { "壹号栈" },
                                dark = dark,
                                searchText = query,
                                /* 自定义入口跟网页端同一份：站点后台「自定义链接」配几条这儿就有几颗 */
                                links = data.links,
                                /* 品牌（左上角「壹号栈」）：任何页签上都是「到底 / 回顶」，不再回首页。
                                   滚的是当前页那条列表 —— 换成别的页就是滚那一页。 */
                                onBrandTap = { listForTab[curId]?.let { toggleEnd(scope, it) } },
                                onLink = { l ->
                                    /* 站内路由优先跳原生页，剩下的一律交给内置浏览器。
                                       站点后台「自定义链接」里常见的就是 #/later、#/about、#/tag/设计 这些，
                                       以前只认五个，别的全甩给 WebView —— 明明是同一个站点却像换了个 App。 */
                                    val raw = l.url.substringAfter("#/", "").substringBefore('?').trimEnd('/')
                                    when {
                                        raw.startsWith("idea") -> ideaOpen = true
                                        raw.startsWith("nav") -> goTab(3)
                                        raw.startsWith("share") -> goTab(1)
                                        raw.startsWith("post") -> goTab(2)
                                        raw.startsWith("home") || raw.isEmpty() -> goTab(0)
                                        /* 收藏页三段的定位：#/later 落在「稍后读」，#/saved|#/fav 落在「收藏」 */
                                        raw.startsWith("later") -> { savedSegHint = 1; savedOpen = true }
                                        raw.startsWith("saved") || raw.startsWith("fav") -> {
                                            savedSegHint = 0; savedOpen = true
                                        }
                                        raw.startsWith("about") -> aboutOpen = true
                                        /* 本地音乐：站点的 #/music 在 App 里是内置页 */
                                        raw.startsWith("music") -> musicOpen = true
                                        /* 随手记：站点的 #/note 也是内置页了（2.7.7） */
                                        raw.startsWith("note") -> { noteStartId = null; noteOpen = true }
                                        /* 待办清单：站点的 #/todo（2.9） */
                                        raw.startsWith("todo") -> todoOpen = true
                                        /* 数据洞察 = 足迹页。2.6 起是内置整屏页（不再占底栏页签），
                                           跟网页端顶栏那条「👣 足迹」一个去处 */
                                        raw.startsWith("insight") -> footOpen = true
                                        raw.startsWith("tag/") -> {
                                            val t = runCatching {
                                                java.net.URLDecoder.decode(
                                                    raw.removePrefix("tag/"), "UTF-8"
                                                )
                                            }.getOrDefault(raw.removePrefix("tag/"))
                                            /* 标签页在站点里是「分享 + 文章」一起筛，App 分两页 —— 
                                               哪边有这个标签就去哪边，两边都有就先去分享 */
                                            when {
                                                t.isBlank() -> goTab(1)
                                                data.feed.any { it.tags.contains(t) } -> {
                                                    feedTag = t; jump(1, true)
                                                }
                                                data.posts.any { it.tags.contains(t) } -> {
                                                    postTag = t; jump(2, true)
                                                }
                                                else -> open(
                                                    data.site.url.trimEnd('/') + "/#/tag/" + t
                                                )
                                            }
                                        }
                                        else -> open(
                                            if (l.url.startsWith("#")) {
                                                data.site.url.trimEnd('/') + "/" + l.url
                                            } else l.url
                                        )
                                    }
                                },
                                /* 2.9.9：那颗星星现在开内置的收藏页 —— 底栏那一格已经是阅闻了 */
                                onSaved = { savedOpen = true },
                                /* 2.9.15：聊天室（顶栏最左那颗）改成本内置浮窗。
                                   2.9.14 时是拿 WebView 打开站点 #/chat —— 那是「跳走一页」，
                                   聊完还得返回，不像聊天窗；而且 WebView 里 Pages 的
                                   index.html 有 10 分钟缓存，新版常常看不到。
                                   现在协议照旧（公共 MQTT、同一个 topic），只是界面原生画，
                                   跟网页端的人能互相看见。 */
                                onChat = { toggleChat() },
                                /* 2.9.18：足迹（顶栏第二颗，聊天室右边）—— 网页端同一位置。
                                   这页 2.6 起就是内置整屏页，入口一直只藏在链接行那条胶囊里；
                                   链接行现在按宽度只显示图标或文字，它更该有自己的键。 */
                                onFoot = { footOpen = true },
                                /* 2.9.30：空间（四格那颗）—— 切到底栏「空间」页签 */
                                onSpace = { goTab(6) },
                                onTheme = { prefs.updateTheme(if (dark) "light" else "dark") },
                                onOpenSearch = { searchOpen = true },
                                filter = filter,
                                /* 2.9.5：刷新入口改成搜索框右边那颗按钮（小宝：「下拉刷新改成
                                   图中那里增加一个刷新按钮」），下拉手势在这一版已经关掉 */
                                refreshing = ui.refreshing,
                                onRefresh = { vm.refresh() },
                                refreshTip = tip,
                                /* 顶栏各块显隐：站点后台「站点信息 → 顶栏显示」说了算 */
                                top = data.top
                            )
                            }
                            /* 2.9.5：下拉刷新关掉了 —— 刷新只走搜索框右边那颗按钮。
                               保留这层包裹是因为它同时是 pager 的 weight(1f) 容器，
                               拆掉得连着调布局；enabled = false 时手势节点不接管任何事件，
                               效果就是「拉不动」。想恢复下拉，把 enabled 改回原来的条件即可。 */
                            PullRefresh(
                                refreshing = ui.refreshing,
                                onRefresh = { vm.refresh() },
                                modifier = Modifier.weight(1f),
                                enabled = false,
                                onPull = { pullProgress.floatValue = it }
                            ) {
                                HorizontalPager(
                                    state = pager,
                                    modifier = Modifier.fillMaxSize(),
                                    /* 预取相邻一页：滑到一半才开始搭下一页会顿一下 */
                                    /* Compose foundation 1.7（BOM 2024.10.01）把这个参数改名成 beyondViewportPageCount */
                                        beyondViewportPageCount = 1,
                                    /* 底栏藏/换序之后 visible 会变短，而 pager 在换页数的那一帧
                                       仍可能拿旧下标来问 key —— 直接下标会 IndexOutOfBounds（就是
                                       「设置里关掉一个标签就闪退」那个崩溃）。getOrElse 兜住 */
                                    key = { i -> visible.getOrElse(i) { -1 } }
                                ) { page ->
                                    when (visible.getOrElse(page) { -1 }) {
                                        0 -> Box(Modifier.fillMaxSize().enterRise()) {
                                            HomeScreen(
                                                blocks = prefs.homeBlockList,
                                                data = data,
                                                offline = ui.offline,
                                                onOpen = open,
                                                onGoTab = goTab,
                                                onOpenPost = { openPost = it },
                                                onOpenAbout = { aboutOpen = true },
                                                listState = homeList
                                            )
                                        }
                                        1 -> Box(Modifier.fillMaxSize().enterRise()) {
                                            FeedScreen(
                                                data, query, feedTag, open,
                                                /* 点标签不再原地筛，而是打开「这个标签的全部内容」那一页 */
                                                onPickTag = { tagOpen = it },
                                                listState = feedList
                                            )
                                        }
                                        2 -> Box(Modifier.fillMaxSize().enterRise()) {
                                            PostsScreen(data, query, postTag, { openPost = it }, postList)
                                        }
                                        3 -> Box(Modifier.fillMaxSize().enterRise()) {
                                            LinksScreen(
                                                data, query, navCat, open, prefs.navCollapsed, local,
                                                navList
                                            )
                                        }
                                        5 -> Box(
                                            Modifier
                                                .fillMaxSize()
                                                /* 2.9.11：外层 Scaffold 的 `pad` 已经让过状态栏了
                                                   （`contentWindowInsets` 默认就是 systemBars），
                                                   而阅闻自己的顶部条又 `statusBarsPadding()` 一次 ——
                                                   两段叠在一起就是「胶囊上面一大块空白」。
                                                   这里先把状态栏这一段标成「已消费」，
                                                   阅闻里再问就都是 0，留白只剩外层那一次。
                                                   ⚠️ 不能改阅闻里的 statusBarsPadding 删掉了事：
                                                   那四页里还有别处（HomeScreen 顶栏等）在读同一个 inset。 */
                                                .consumeWindowInsets(WindowInsets.statusBars)
                                                .enterRise()
                                        ) {
                                            /* 2.9.9：阅闻（RSS 阅读器）整块搬进来的主界面。
                                               配色由 YuewenRoot 用壹号栈的调色板生成，
                                               所以它看起来和站内其它页是同一套风格。 */
                                            YuewenRoot(pal = LocalXyPal.current, dark = dark)
                                        }
                                        6 -> Box(Modifier.fillMaxSize().enterRise()) {
                                            SpaceScreen(
                                                local = local,
                                                notes = notes,
                                                todos = todos,
                                                clips = clips,
                                                timeline = timeline,
                                                space = space,
                                                prefs = prefs,
                                                backendMods = data?.space?.widgets?.map { it.id to it.on } ?: emptyList(),
                                                onOpenIdeas = { ideaOpen = true },
                                                onOpenNote = { id -> noteStartId = id; noteOpen = true },
                                                onOpenExtracts = { exOpen = true }
                                            )
                                        }
                                        else -> Box(Modifier.fillMaxSize().enterRise()) {
                                            SettingsScreen(
                                                prefs, vm, open, local, setList,
                                                onHelp = { helpOpen = true },
                                                onLog = { logOpen = true },
                                                onExtracts = { exOpen = true },
                                                onCheck = { checkOpen = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    /* 2.9.15：聊天浮窗 —— 贴内容区右下角。
                       放在内容区（已经让过状态栏和底栏）里，就不会压住底栏那排页签；
                       它在 `when` 外面：翻页时页面整块换掉，浮窗不重新组合，连接也就断不了。 */
                    ChatOverlay(
                        open = chatOpen,
                        min = chatMin,
                        zoom = chatZoom,
                        onMinimize = onChatMin,
                        onRestore = onChatRestore,
                        onZoomChange = onChatZoom,
                        onClose = onChatClose
                    )
                }
            }
        }

        /* 全站搜索：整屏铺开，键盘起来也够放结果 */
        if (searchOpen && data != null) {
            SearchOverlay(
                data = data,
                query = query,
                onQuery = { query = it },
                onClose = {
                    /* 取消时把关键词一起清掉：否则退回去的列表还被这个词筛着，
                       页面上又没有清除入口，只剩一个「找到 0 个」的空态看着像丢数据 */
                    query = ""
                    searchOpen = false
                    focus.clearFocus()
                    keyboard?.hide()
                },
                onOpenUrl = { u -> query = ""; searchOpen = false; open(u) },
                onOpenPost = { p -> searchOpen = false; openPost = p },
                onCategory = { c ->
                    /* 从搜索里点分类：要的是「这一类的全部」，关键词清掉 —— 两个字叠着筛只剩几条，反而像没数据 */
                    query = ""
                    navCat = c.id
                    searchOpen = false
                    jump(3, true)
                },
                onTab = { id ->
                    /* 「看全部 N 个」那串数字是按全站算的，跳过去必须把该页自己的分类/标签筛清掉 ——
                       两个筛叠着只剩几条，跟刚才看到的 N 对不上，看着像丢了数据 */
                    when (id) {
                        1 -> feedTag = ""
                        2 -> postTag = ""
                        3 -> navCat = ""
                    }
                    searchOpen = false
                    jump(id, true)
                },
                /* App 3.0：本地私人数据命中后跳到对应内置页 */
                onOpenLocal = { kind ->
                    query = ""
                    searchOpen = false
                    focus.clearFocus()
                    keyboard?.hide()
                    webUrl = null
                    openPost = null
                    ideaOpen = false
                    savedOpen = false
                    when (kind) {
                        "note" -> { noteStartId = null; noteOpen = true }
                        "todo" -> todoOpen = true
                        else -> ideaOpen = true
                    }
                }
            )
        }

        /* App 3.0：快速记录弹窗（全局盖在最上面） */
        if (quickOpen) {
            QuickCaptureDialog(onClose = { quickOpen = false })
        }

        /* 底部筛选面板：分类 / 标签，三处共用 */
        if (picker != PICK_NONE && data != null) {
            val (title, allLabel, items, current, set) = when (picker) {
                PICK_CAT -> Quint(
                    "全部分类", "全部分类",
                    /* emoji 跟「分类图标」那个开关走 —— 网页端面板里关掉就是纯名字，
                       App 这儿以前无条件带 emoji，两边对不上 */
                    data.cats.map {
                        PickItem(it.id, if (data.nav.catIcon) it.icon else "", it.name, it.links.size)
                    },
                    navCat, { v: String -> navCat = v }
                )
                PICK_FEED_TAG -> Quint(
                    "按标签筛选", "全部标签",
                    data.feed.flatMap { it.tags }.groupingBy { it }.eachCount()
                        .entries.sortedByDescending { it.value }
                        .map { PickItem(it.key, "", it.key, it.value) },
                    feedTag, { v: String -> feedTag = v }
                )
                else -> Quint(
                    "按标签筛选", "全部标签",
                    data.posts.flatMap { it.tags }.groupingBy { it }.eachCount()
                        .entries.sortedByDescending { it.value }
                        .map { PickItem(it.key, "", it.key, it.value) },
                    postTag, { v: String -> postTag = v }
                )
            }
            PickerSheet(
                title = title,
                allLabel = allLabel,
                items = items,
                current = current,
                /* 选完就把面板收掉 —— 站点那边点分类 / 标签也是「选中即关」，
                   App 以前只改了筛选、面板还支在那儿，得再点一次「完成」才看得到结果 */
                onPick = { v -> set(v); picker = PICK_NONE },
                onClose = { picker = PICK_NONE },
                /* 分类后面的站点数跟站点后台那个开关走；标签数照旧一直显示 */
                showCount = if (picker == PICK_CAT) data.nav.count else true
            )
        }
    }

    /* 发现新版就弹一次；点「稍后」会把 latest 清掉，这次打开不再打扰（下次启动还会问） */
    if (vm.upd.latest != null) {
        UpdateDialog(
            upd = vm.upd,
            myVersion = vm.myVersion,
            onLater = { vm.dismissUpdate() },
            onDownload = { vm.downloadUpdate() },
            onInstall = {
                val apk = vm.upd.apk
                if (apk != null) {
                    if (UpdateRepo.canInstall(context)) UpdateRepo.install(context, apk)
                    else UpdateRepo.openInstallSetting(context)
                }
            }
        )
    }
}

/** 面板参数凑成一包，省得在 when 里写四份重复的具名参数 */
private data class Quint(
    val title: String,
    val allLabel: String,
    val items: List<PickItem>,
    val current: String,
    val set: (String) -> Unit
)

/**
 * 底部标签栏：照站点手机端的 .dock —— 一颗**悬浮药丸**，不是通到底的横栏。
 *
 * 图标默认不显示（设置里能开）：只留文字时药丸只有 ~39dp、连外边距整条 ~51dp，
 * 几乎不抢内容（2.6.4 又收了一档：行内留白 9dp→6dp、外边距 10/6dp→8/4dp）；
 * 想一眼认出来再去设置里打开图标。按钮的先后顺序和显示隐藏也在设置里改。
 *
 * 高亮是一颗**会滑的胶囊**，位置取 pager 的连续位置（`position`），
 * 所以左右翻页时它跟内容一起走，而不是到页了才「啪」地跳过去。
 */
@Composable
private fun BottomDock(
    /* 连续位置用 lambda 传（2.8.2）：调用方不在外面读这个值，滑动时才不会每帧整棵树重组 */
    position: () -> Float,
    current: Int,
    tabs: List<Int>,
    showIcons: Boolean,
    onPick: (Int) -> Unit
) {
    val pal = LocalXyPal.current
    val pos = position()
    val gap = 1.dp
    val density = LocalDensity.current
    /* 按屏宽和 tab 数自适应，别写死 64dp —— 一开到「收藏」变六项，固定宽度会超出屏幕、
       最后一个被裁掉。留出左右各 12dp 外边距 + 药丸内边距 5dp*2，再减去项间距后平均分。 */
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val count = tabs.size.coerceAtLeast(1)
    val maxItemW = if (showIcons) 58.dp else 64.dp
    val avail = screenW - 24.dp - 10.dp - gap * (count - 1)
    val itemW = (avail / count.toFloat()).coerceAtMost(maxItemW).coerceAtLeast(38.dp)
    /* 胶囊高度取整行的实测高度：图标开关会让行变高，写死数字迟早对不上 */
    var rowH by remember { mutableStateOf(0) }

    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp, top = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(pal.bgSoft.copy(alpha = 0.94f))
                .padding(5.dp)
        ) {
            if (rowH > 0) {
                /* 高亮块有两种样式，按「底栏显不显示图标」分开（小宝 2026-11-01 定的）：
                   · 带图标的这一版 —— 圆角按位置来：贴着药丸两端的格子才跟着药丸的弧走，
                     第一项只圆**左边**两角、最后一项只圆**右边**两角、中间一律直角；
                   · 纯文字的那一版 —— 保持原来的整颗胶囊（四项都是 99dp 全圆角），
                     字少、每格窄，胶囊看着更整。
                   两种情况都跟着 pager 的连续位置滑，只是形状不同。 */
                val at = pos.roundToInt().coerceIn(0, count - 1)
                val hlShape = if (!showIcons) {
                    RoundedCornerShape(99.dp)
                } else when {
                    count <= 1 -> RoundedCornerShape(99.dp)
                    at == 0 -> RoundedCornerShape(topStart = 99.dp, bottomStart = 99.dp)
                    at == count - 1 -> RoundedCornerShape(topEnd = 99.dp, bottomEnd = 99.dp)
                    else -> RoundedCornerShape(0.dp)
                }
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (itemW + gap) * pos)
                        .width(itemW)
                        .height(with(density) { rowH.toDp() })
                        .background(pal.glassHi, hlShape)
                )
            }
            Row(
                Modifier.onSizeChanged { rowH = it.height },
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { id ->
                    val t = TABS.firstOrNull { it.id == id } ?: return@forEach
                    val on = current == id
                    Column(
                        Modifier
                            /* 固定宽度：不然选中项字重变粗会让整颗药丸左右微跳 */
                            .width(itemW)
                            .clip(RoundedCornerShape(99.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onPick(id) }
                            /* 上下留白两种模式统一 6dp：2.6.4 之前纯文字版是 9dp，
                               小宝说「图标不显示时 tab 栏可以再矮一点」→ 收掉 3dp，
                               整条底栏从 ~61dp 降到 ~50dp */
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (showIcons) {
                            Icon(
                                t.icon, null,
                                Modifier.size(19.dp),
                                tint = if (on) pal.inkA1 else pal.mute
                            )
                            Spacer(Modifier.height(2.dp))
                        }
                        Text(
                            t.label,
                            fontSize = if (showIcons) 9.5.sp else 12.5.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) pal.inkA1 else pal.mute
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Booting() {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
        Text(
            "正在同步内容…",
            fontSize = 13.sp,
            color = LocalXyPal.current.dim,
            modifier = Modifier.padding(top = 14.dp)
        )
    }
}

@Composable
private fun Failed(msg: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("📡", fontSize = 34.sp)
        Text(
            msg,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
            color = LocalXyPal.current.dim,
            modifier = Modifier.padding(vertical = 14.dp)
        )
        Button(onClick = onRetry) {
            Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
            Text("重试", modifier = Modifier.padding(start = 6.dp))
        }
    }
}
