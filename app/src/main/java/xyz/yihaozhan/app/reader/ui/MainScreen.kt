package xyz.yihaozhan.app.reader.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.yihaozhan.app.YiApp
import xyz.yihaozhan.app.reader.ui.components.YuewenTabBar
import xyz.yihaozhan.app.reader.ui.navigation.Screen
import xyz.yihaozhan.app.reader.ui.screens.AboutScreen
import xyz.yihaozhan.app.reader.ui.screens.AddSourceScreen
import xyz.yihaozhan.app.reader.ui.screens.DetailScreen
import xyz.yihaozhan.app.reader.ui.screens.GuideScreen
import xyz.yihaozhan.app.reader.ui.screens.HomeScreen
import xyz.yihaozhan.app.reader.ui.screens.RssHubScreen
import xyz.yihaozhan.app.reader.ui.screens.SearchPane
import xyz.yihaozhan.app.reader.ui.screens.SettingsScreen
import xyz.yihaozhan.app.reader.ui.screens.SourcesScreen
import xyz.yihaozhan.app.reader.ui.screens.StatsScreen
import xyz.yihaozhan.app.reader.ui.screens.StorageScreen
import xyz.yihaozhan.app.reader.ui.screens.WenjianScreen
import xyz.yihaozhan.app.reader.ui.util.rememberImeDismiss
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

// 2.9.10：原来的 `BAR_INSET = 64.dp`（底部胶囊自身占位）随「导航条搬去顶部」一起删掉了。
// 页面底部现在只需要给「朗读悬浮条」让位，见 [TTS_BAR_HEIGHT] / `contentInset`。

/** 「正在朗读」悬浮条自身的高度（含上下留白），用于动态加大页面底部空隙。 */
private val TTS_BAR_HEIGHT = 54.dp

/**
 * 点底栏切页时，**相邻两页**之间滑一次的时长（毫秒）。
 *
 * 240 和底栏高亮块（`PILL_ANIM_MS = 280`）、闻件标签栏（`PillTabRow` 260）同一档 ——
 * 三处「滑过去」必须是同一种手感，否则同一屏里会有两种速度。
 * 再长就会觉得「点了半天没反应」，再短就看不出是在滑。
 */
private const val PAGE_SLIDE_MS = 240

/**
 * 每多跨一页，额外补多少时长（毫秒）。
 *
 * 跨 2 页 = 240 + 90 = 330ms，跨 3 页 = 420ms。
 * 为什么要按距离加时：不补的话，跨 3 页和跨 1 页都只给 240ms，
 * 内容要以 3 倍速横穿 —— 观感是一道糊掉的白影，等于又回到「啪」地一闪。
 * 补到「每页约 140ms」之后，途经的页面才**看得出是一个一个过去的**。
 */
private const val PAGE_SLIDE_PER_STEP_MS = 90

/**
 * 一次切页最长给多久（毫秒）。超过就压回来。
 *
 * 上限的作用是保底「点了立刻有反应」：4 个 Tab 最多跨 3 页，
 * 420ms 是实测的上限 —— 再长用户会觉得手指点下去以后有延迟。
 * 这不是「动画时长」，是「最坏情况下还能忍多久」。
 */
private const val PAGE_SLIDE_MAX_MS = 420

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as YiApp
    // 记住列表实例：原来每次重组都新建一份，白白带着底栏一起重组
    val tabs = remember { Screen.bottomTabs() }

    // v2.7：「液态玻璃」整套设计语言已按用户要求撤掉（Glass / GlassSurface 两个文件一并删除），
    // 这里不再有 glass 开关，顶栏与闻件标签栏都退回实色。

    // 2.9.10 起不再需要 `navBarInset`：底部那条自己的导航条已经搬到顶部，
    // 系统手势条由壹号栈 Scaffold 的 bottom dock 统一让位（见 MainActivity 的 dockOn）。
    var detailLink by remember { mutableStateOf<String?>(null) }
    var showAddSource by remember { mutableStateOf(false) }
    var showRssHub by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showStorage by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    // v2.4：首页顶栏放大镜进来的全屏搜索浮层
    var showSearch by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()

    /**
     * 正在跑的那一段切页动画（v2.13）。
     *
     * 连点两个不同的 Tab 时，两段动画会同时在跑、互相拉扯，最后停在哪一页完全看运气。
     * 记着它，下一次点击先 `cancel()` 掉上一次。
     * 用 `mutableStateOf` 只是当个可变盒子用，**没有人在组合里读它**，不会引起重组。
     */
    val navJob = remember { mutableStateOf<Job?>(null) }

    /**
     * 当前 Tab —— **从 Pager 派生**，不再单独存一份 state（v2.5）。
     *
     * 以前是「两个状态互相回写」：`selectedTab` 变了去滚 pager，pager 停下又回写
     * `selectedTab`。这套双向同步在跳页动画**被打断**时会振荡 —— 用户点「设置」，
     * 动画途经「阅源」时 pager 停下并回写 `selectedTab = 阅源`，于是又发起一次
     * 从阅源出发的跳转，看到的就是「先跳到阅源、再弹到设置」。
     *
     * 现在只有一份真相（Pager 自己），`selectedTab` 是它的投影，振荡从结构上消失。
     */
    val selectedTab: Screen by remember {
        derivedStateOf { tabs.getOrNull(pagerState.currentPage) ?: Screen.Home }
    }

    /**
     * 切到某个 Tab。
     *
     * ## 跨页也要真滑过去（v2.13）
     *
     * 这里前后试过错三个版本，把弯路记全，免得再走回去：
     *
     * | 版本 | 跨页跳转怎么做 | 用户看到的结果 |
     * |---|---|---|
     * | v2.5 | `scrollToPage` 瞬切 | 「内容啪地一闪」，底栏高亮块还落后 280ms 才追上来 |
     * | v2.13 初版 | 先瞬移到**目标前一页**，再滑一步 | 瞬移那一下会**露出中间那一页**整整一屏，然后才滑走 —— 比瞬切更生硬 |
     * | **现在** | 一路 `animateScrollToPage` 滑过去 | 「唰」地连续滑，高亮块全程跟手 |
     *
     * ## 为什么现在敢一路滑过去
     *
     * 之前不敢，是因为 Pager 只会组合视口内的页面：滑行途经的第 1、2 页要**现场组合**
     * （建 ViewModel、订阅 Room、跑排序、量一屏卡片）。一屏动画里塞三页的组合量，
     * 必然掉帧 —— 而且目标页在数据没到之前会先闪一下**空状态**
     * （「阅源」页一闪「0 个订阅源」就是它）。
     *
     * 现在 [beyondViewportPageCount] 给了 `tabs.size`，四个页**全都常驻组合**，
     * 滑行时只剩纯位移，一帧组合都不用做。代价是四个页面各挂一份 Room 订阅，
     * 对一个只有 4 个 Tab 的 App 来说这笔开销完全可以接受 ——
     * 换来的是「每一次点击都顺」。
     *
     * ⚠️ 时长按距离递增（见 [PAGE_SLIDE_PER_STEP_MS]）：跨 3 页若也只给 240ms，
     * 内容要以 3 倍速横穿，观感是一道糊掉的白影，等于白改。
     */
    val goTo: (Screen) -> Unit = { tab ->
        val from = pagerState.currentPage
        val idx = tabs.indexOf(tab)
        if (idx >= 0 && idx != from) {
            // 连点不同 Tab 时，后一次要把前一次的动画掐掉，否则两段动画互相拉扯，
            // 最后停在哪一页完全看运气
            navJob.value?.cancel()
            navJob.value = scope.launch {
                val distance = abs(idx - from)
                val durationMs = (PAGE_SLIDE_MS + (distance - 1) * PAGE_SLIDE_PER_STEP_MS)
                    .coerceAtMost(PAGE_SLIDE_MAX_MS)
                pagerState.animateScrollToPage(
                    page = idx,
                    animationSpec = tween(durationMs, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    // 收键盘：打开文章、切底栏 Tab 之前先收掉，否则输入法会跟着飘到新页面上
    val dismissIme = rememberImeDismiss()

    /**
     * 打开某篇文章。
     *
     * v2.4：顺手收掉输入法。搜索浮层点结果、「闻件」里点结果都会走这里 ——
     * 但详情页本身不带输入框，键盘跟过去只会挡住正文。
     */
    val openArticle: (String) -> Unit = { link ->
        dismissIme()
        detailLink = link
    }

    // 底部导航的未读徽标：直接订阅未读数，不去打扰各个页面的 ViewModel
    val unreadFlow = remember { app.newsRepository.observeUnreadCount() }
    val unread by unreadFlow.collectAsStateWithLifecycle(0)

    // v1.6.1：徽标默认关（数字会把图标顶偏、底栏显吵），设置里可开
    val showUnreadBadge by app.settingsRepository.unreadBadgeFlow
        .collectAsStateWithLifecycle(false)

    // v2.11：底栏图标默认关（只留「首页 / 闻件 / 阅源 / 设置」四个短词），设置里可开
    val showBarIcons by app.settingsRepository.barIconsFlow
        .collectAsStateWithLifecycle(false)

    // 朗读状态：点底栏离开文章时用它决定要不要提示「还在后台念」
    val ttsSpeaking by app.tts.speaking.collectAsStateWithLifecycle()
    val ttsPaused by app.tts.paused.collectAsStateWithLifecycle()
    val ttsTitle by app.tts.title.collectAsStateWithLifecycle()
    val ttsLink by app.tts.link.collectAsStateWithLifecycle()

    // v1.5：阅读文章时是否仍然显示底栏（设置里可关，默认显示）
    val showBarInReader by app.settingsRepository.showBarInReaderFlow.collectAsStateWithLifecycle(true)
    val reading = detailLink != null
    val barVisible = !reading || showBarInReader

    /**
     * v2.0：后台朗读时给一条「一键回到文章」的悬浮条。
     *
     * 判据是「正在朗读」且「当前没有在看那一篇」——
     * 人已经在文章里的时候不需要这条，白占地方。
     */
    val showTtsBar = ttsSpeaking && !ttsLink.isNullOrBlank() && detailLink != ttsLink
    /**
     * 页面底部要让出的高度（v2.9.10）。
     *
     * 以前是 `BAR_INSET + navBarInset + 朗读条` —— 因为那时底部挂着一条自己的胶囊栏。
     * 现在那条搬到了顶部，底部只剩 [showTtsBar] 时临时浮起来的朗读条，
     * 所以只需要在它出现时让位。App 自己那条 dock 在 Scaffold 里，由外层扣高度，这里不用管。
     */
    val contentInset = if (showTtsBar) TTS_BAR_HEIGHT else 0.dp

    /**
     * 关闭阅读浮层。
     *
     * 朗读**刻意不停**：引擎挂在 Application 上（v1.8），离开文章后声音继续念，
     * 用户才能边听边去别的 Tab 办事。给一句 toast 让他知道去哪停，不然会一头雾水。
     * （v2.0 起还可以直接点悬浮条回到文章 / 点通知栏的按钮控制。）
     */
    val closeReader: () -> Unit = {
        detailLink = null
        if (ttsSpeaking) {
            Toast.makeText(context, "朗读继续在后台播放，顶部可一键回到文章", Toast.LENGTH_SHORT).show()
        }
    }

    // 通知栏 / 悬浮条要求打开某篇文章
    val pendingOpenLink by app.pendingOpenLink.collectAsStateWithLifecycle()
    LaunchedEffect(pendingOpenLink) {
        val link = pendingOpenLink
        if (!link.isNullOrBlank()) {
            detailLink = link
            app.consumeOpenArticle()
        }
    }

    // 拦截系统返回（边缘手势 / 返回键）：在 App 内逐级返回，而不是直接退出
    BackHandler(
        enabled = reading || showAddSource || showRssHub || showAbout || showStats || showStorage || showGuide ||
                showSearch || selectedTab != Screen.Home
    ) {
        when {
            // ⚠️ 顺序 = 「谁画在最上面谁先关」。
            // [reading]（详情浮层）永远盖在所有东西之上，所以放在最前面 ——
            // v2.4 起搜索浮层是可以和它共存的：从搜索结果点进文章，详情压在搜索上面，
            // 返回键应该先退文章、再退搜索，而不是反过来。
            reading -> closeReader()                               // 详情浮层 → 关
            showRssHub -> showRssHub = false                         // RSSHub 订阅页 → 关
            showGuide -> showGuide = false                        // 新手指南 → 关
            showStorage -> showStorage = false                     // 缓存管理 → 关
            showStats -> showStats = false                         // 阅读统计 → 关
            showAbout -> showAbout = false                         // 关于页 → 关
            showAddSource -> showAddSource = false                 // 加源页 → 关
            showSearch -> showSearch = false                        // 搜索浮层 → 关
            else -> goTo(Screen.Home)                              // 非首页 Tab → 回首页
        }
    }

    // 注：这里**不再需要**「pager ↔ selectedTab 双向同步」那两段 LaunchedEffect。
    // 底栏的**视觉位置**本来就是把 pagerState 直接交给底栏、由滑动进度连续驱动的
    // （拖动时跟手，不会等停下来才跳）；而「当前在哪一页」现在也直接派生自 pagerState。
    // 谁都不需要回写谁，就没有动画被打断时来回弹跳的余地了。

    /**
     * v2.9.10：两层结构 —— 顶部一条自己的导航胶囊，下面一整块内容区。
     *
     * 为什么从「Box + 浮动底栏」改成「Column + 顶部条」：这四个 Tab 搬进壹号栈之后，
     * 屏幕底部的位置要整个让给 App 自己的 dock（导航 / 阅闻 / 文章 / 链接 / 我的）。
     * 两条栏挤在底部又矮又容易点错，所以这一条上移到顶部。
     *
     * 三个关键细节：
     * ① 顶部条**不进** `imePadding()` —— 键盘弹起时它必须原地不动；
     *    会被顶起来的只有下面那块内容区，所以 `imePadding()` 从根节点挪了进去。
     * ② 内容区 `consumeWindowInsets(WindowInsets.statusBars)`：状态栏那一段已经被顶部条吃掉，
     *    四个页面里各自的 `statusBarsPadding()`（v2.6 留下的）从此读到 0 ——
     *    否则会出现「顶部条下面又空一块」的双重留白。
     * ③ 全屏浮层（关于 / 加源 / 统计 / 缓存 / 指南 / RSSHub）仍留在 Column **之外**，
     *    这样才能盖住顶部条、真正做到整屏。
     *
     * 系统栏在 MainActivity 里被设成透明，那两条区域透出来的就是这一层背景色。
     */
    /* 2.9.19：这层**不铺底色**了。壹号栈整页底色是「极光」（AuroraBackground，
       三团蓝紫青光晕），以前阅闻在这里又铺了一层纯色 background，正好把那三团光盖死 ——
       于是同一个 App 里，别的页是「浮在光上的玻璃」，这一页是「干板上的卡片」。
       现在让它透出来，卡片才是同一块玻璃。 */
    Box(modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {

            // ---------------- 顶部导航（v2.9.10，原底部胶囊） ----------------
            if (barVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 状态栏留白铺在**这里**（不是组件内）：组件只负责自己那一行，
                        // 以后换挂载位置不必再改它的 inset 逻辑
                        .statusBarsPadding()
                        /* 2.9.19：透出极光。列表从这一条下面开始画（contentPadding 顶到位），
                           不会从状态栏底下穿出来，所以不需要再拿实色把这层封住。 */
                ) {
                    YuewenTabBar(
                        items = tabs,
                        pagerState = pagerState,
                        onSelect = { tab ->
                            // v1.8：阅读时点导航 = 离开文章。
                            // 以前只改 selectedTab，而详情浮层还严严实实盖在最上面，
                            // 用户看到的就是「点了没反应」。现在顺手把浮层关掉。
                            if (reading) closeReader()
                            // v2.4：搜索浮层同理 —— 它盖在 Pager 上，不关掉点了也像「没反应」
                            if (showSearch) showSearch = false
                            dismissIme()
                            goTo(tab)
                        },
                        unreadCount = if (showUnreadBadge) unread else 0,
                        showIcons = showBarIcons,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                // 「阅读文章时也显示」关掉了 → 顶部不画导航，但状态栏那一段照样让开
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            }

            // ---------------- 内容区 ----------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    // 状态栏已被上面那条吃掉了：告诉四个页面「别再自己让一次」
                    .consumeWindowInsets(WindowInsets.statusBars)
                    // ⚠️ 键盘让位移到这一层：顶部导航不跟着往上跑
                    .imePadding()
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    // v2.13：从 0（v2.5 是 1）改成 `tabs.size` —— **四个页全部常驻组合**。
                    //
                    // 这笔账 v2.5 算反了方向：压到 0 省下的是「看不见的页面的待机开销」，
                    // 付出的却是**切换那一瞬间**的主线程成本 —— 目标页要在拖拽/滑行过程中现场组合
                    // （建 ViewModel、订阅 Room、跑排序、量一屏卡片）。
                    // 更糟的是数据没到位之前它会先画**空状态**：切到「阅源」会先闪一下
                    // 「0 个订阅源 / 还没有任何阅源」，几百毫秒后才变成真的 12 个源。
                    // 用户看到的就是「卡 + 闪」，而这一下正是他眼睛盯着的那一下。
                    //
                    // 中间试过 1（左右各养一页）：只有相邻两页受益，跨页跳转依然要现场组合。
                    // 既然是 4 个固定 Tab、跨页是常见操作（首页 → 设置一步到位），
                    // 干脆全养：滑行时零组合，只剩纯位移。
                    //
                    // ⚠️ 别因为「怕费电」再把它压回去 —— 4 个页面常驻是这个 App 的既定成本，
                    // 压下去省的那点待机开销，会以「每次点击都掉帧」的形式还给用户。
                    beyondViewportPageCount = tabs.size,
                    // ⚠️ key 必须是「可存进 Bundle 的类型」（String/Int/Parcelable/Serializable）。
                    // 之前写成 key = { tabs[it] }，传的是 Screen 对象（Home/Search…），
                    // Pager 底层会拿它去注册 SaveableStateProvider → 抛
                    // IllegalArgumentException: Type of the key ... is not supported → 一打开就闪退。
                    // 用 route（"home"/"wenjian"/…）这个稳定唯一字符串即可。
                    key = { page -> tabs.getOrNull(page)?.route ?: "page_$page" }
                ) { page ->
                    // ---------------- v2.9.10：四个页面顶部一律交给顶部导航 ----------------
                    //
                    // 以前这里按页分两路：首页 / 闻件自己处理「列表穿过状态栏」的沉浸效果，
                    // 阅源 / 设置补一层 `statusBarsPadding()`。现在状态栏那一段已经被
                    // 顶部导航吃过（`consumeWindowInsets`），四个页面里再问一次都是 0 ——
                    // 那个分支已经没有意义，统一成 `fillMaxSize()`，
                    // 以后加页面也不必记得选边。
                    //
                    // ⚠️ 底部留白仍由**每一页自己**承担（列表的 `contentPadding` 或末尾 `Spacer`），
                    // 四个页面都收到了 `bottomInset = contentInset` —— 现在它只在朗读条出现时 > 0。
                    Box(Modifier.fillMaxSize()) {
                        when (tabs[page]) {
                            Screen.Home -> HomeScreen(
                                app = app,
                                onOpenArticle = openArticle,
                                // v2.4：顶栏放大镜 → 全屏搜索浮层
                                onOpenSearch = { showSearch = true },
                                bottomInset = contentInset
                            )
                            Screen.Wenjian -> WenjianScreen(
                                app = app,
                                onOpenArticle = openArticle,
                                bottomInset = contentInset
                            )
                            Screen.Sources -> SourcesScreen(
                                app = app,
                                onOpenAddSource = { showAddSource = true },
                                onOpenRssHub = { showRssHub = true },
                                bottomInset = contentInset
                            )
                            Screen.Settings -> SettingsScreen(
                                app = app,
                                onOpenAddSource = { showAddSource = true },
                                onOpenAbout = { showAbout = true },
                                onOpenStats = { showStats = true },
                                onOpenStorage = { showStorage = true },
                                onOpenGuide = { showGuide = true },
                                bottomInset = contentInset,
                                // 「我的阅源」入口：直接切到「阅源」Tab（不新开页面，
                                // 因为那个页面本来就是底部第三个 Tab，再叠一层浮层反而怪）
                                onOpenSources = { goTo(Screen.Sources) }
                            )
                            else -> Unit
                        }
                    }
                }

                // ---------------- v2.4：首页放大镜进来的全屏搜索 ----------------
                //
                // 刻意画在 Pager **之上、详情浮层之下**，而且底栏保持可见：
                // 这样「搜索 → 点结果看文章 → 返回」能退回搜索结果继续翻，
                // 同时底栏还在，用户随时可以点别的 Tab 走人（点 Tab 会顺手关掉它）。
                if (showSearch) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .statusBarsPadding()
                            .padding(bottom = contentInset)
                    ) {
                        SearchPane(
                            app = app,
                            onOpenArticle = openArticle,
                            onBack = { showSearch = false },
                            // 用户点放大镜就是来打字的，直接把键盘弹出来
                            autoFocus = true
                        )
                    }
                }

                // 详情浮层：只在朗读条浮起来时让出底部那一段。
                // 正常状态下屏幕底部是 App 自己的 dock，它的高度已经在 Scaffold 外层扣掉了，
                // 这里再让一次会白白多出一条空白。
                if (reading) {
                    DetailScreen(
                        app = app,
                        initialLink = detailLink!!,
                        onBack = { detailLink = null },
                        bottomInset = contentInset
                    )
                }

                // ---------------- v2.0：后台朗读悬浮条 ----------------
                if (showTtsBar) {
                    TtsNowPlayingBar(
                        title = ttsTitle,
                        paused = ttsPaused,
                        onToggle = { app.tts.toggle() },
                        onOpen = { ttsLink?.let { detailLink = it } },
                        onStop = { app.tts.stop() },
                        // 2.9.10：底部那条自己的导航条搬到顶部了，朗读条直接贴着 App 的 dock 浮起来
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    )
                }
            }   // ← 内容区（weight(1f) 那个 Box）结束
        }       // ← Column 结束
        // 全屏浮层：关于 / 添加阅源 / 阅读统计 / 缓存管理 / 新手指南
        //
        // 放在 Column **之外**（v2.9.10）：它们要盖住顶部那条导航，才能算真的「整屏」。
        // 也因此根节点不再套 `imePadding()`（那是给内容区的），这里每层自己补一份 ——
        // 「添加阅源」「RSSHub」里都有输入框，不补的话键盘会把底部按钮顶出去。
        //
        // v2.6：每层都套一个 `systemBarsPadding()` 的 Box —— 沉浸式之后窗口不再自动避让系统栏，
        // 不补这一层的话浮层标题会被状态栏压住、底部的按钮会被手势条压住。
        // 这些页面的底色本来就是 `colorScheme.background`，和根容器完全一致，
        // 所以上下两条空出来的地方看不出接缝。
        if (showStats) Box(Modifier.systemBarsPadding().imePadding()) { StatsScreen(app = app, onBack = { showStats = false }) }
        if (showStorage) Box(Modifier.systemBarsPadding().imePadding()) { StorageScreen(app = app, onBack = { showStorage = false }) }
        if (showAbout) Box(Modifier.systemBarsPadding().imePadding()) { AboutScreen(app = app, onBack = { showAbout = false }) }
        if (showGuide) Box(Modifier.systemBarsPadding().imePadding()) { GuideScreen(app = app, onBack = { showGuide = false }) }
        if (showAddSource) Box(Modifier.systemBarsPadding().imePadding()) { AddSourceScreen(app = app, onBack = { showAddSource = false }) }
        // 放在最后 = 画在最上层；从「添加阅源」页里也能进 RSSHub 而不被盖住
        if (showRssHub) Box(Modifier.systemBarsPadding().imePadding()) { RssHubScreen(app = app, onBack = { showRssHub = false }) }
    }
}

/**
 * 「正在朗读」悬浮条。
 *
 * 解决的具体痛点：朗读可以在后台继续，但用户去别的 Tab 转一圈之后，
 * 想回到那篇文章得自己再找一遍——很烦。
 * 这条常驻显示「正在念什么」，点一下直接跳回去；顺手把暂停/继续/停止也放在这里，
 * 不用为了停一段声音专门跑回文章页。
 */
@Composable
private fun TtsNowPlayingBar(
    title: String,
    paused: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.primary,
        shape = MaterialTheme.shapes.large,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
                tint = cs.onPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(9.dp))
            Column(
                modifier = Modifier.weight(1f).clickable(onClick = onOpen)
            ) {
                Text(
                    if (paused) "已暂停" else "正在朗读",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onPrimary.copy(alpha = 0.8f)
                )
                Text(
                    title.ifBlank { "（未命名文章）" },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = cs.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = if (paused) "继续朗读" else "暂停朗读",
                    tint = cs.onPrimary
                )
            }
            IconButton(onClick = onOpen, modifier = Modifier.size(36.dp)) {
                Text(
                    "回到\n文章",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onPrimary
                )
            }
            IconButton(onClick = onStop, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "停止朗读", tint = cs.onPrimary)
            }
        }
    }
}
