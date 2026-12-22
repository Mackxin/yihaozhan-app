package xyz.yihaozhan.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import xyz.yihaozhan.app.data.SiteLink
import xyz.yihaozhan.app.data.TopCfg

/** 顶栏右侧那颗筛选胶囊的文案与动作（导航=分类，分享/文章=标签） */
data class TopFilter(val emoji: String, val label: String, val onClick: () -> Unit)

/** 自定义链接一行最多摆几个（小宝 2026-11-28：「一行显示，最多显示五个链接」） */
private const val MAX_TOP_LINKS = 5

/**
 * 顶栏：站点手机版 `<header>` 那一套（390px 视口量出来的）。
 *
 *   一张圆角 26 的玻璃卡，内边距 7/8/12，上下两块间隔 10：
 *   ① 品牌行：站名 16.5sp/700/字距 .06em，右侧三颗 38dp 动作键（刷新 / 稍后读 / 白天黑夜）
 *   ② 搜索行：40dp 全圆角搜索条（左图标 + 占位文案），右边一颗同样高的筛选胶囊
 *
 * 三颗动作键对应站点顶栏那几颗：💬 聊天室、↻ 刷新、🕐 稍后读、🌙 白天/黑夜。
 * 搜索框在 App 里不就地展开结果，点了打开全屏搜索层 —— 手机上键盘一起来就占半屏，
 * 下拉浮层在键盘上面只剩一条缝，不如整屏给结果。
 */
@Composable
fun TopBar(
    siteName: String,
    dark: Boolean,
    searchText: String,
    links: List<SiteLink> = emptyList(),
    onBrandTap: () -> Unit,
    onLink: (SiteLink) -> Unit = {},
    onSaved: () -> Unit,
    onTheme: () -> Unit,
    /* 2.9.14：聊天室入口，跟网页端同一位置（站名之后的第一颗 38dp 键） */
    onChat: () -> Unit = {},
    /* 2.9.18：足迹入口 —— 紧挨聊天室右边，跟网页端 #footBtn 同一位置
       （小宝 2026-12-07：「足迹的入口放在聊天室的旁边」）。 */
    onFoot: () -> Unit = {},
    /* 2.9.30：空间入口 —— 紧挨足迹右边，跟网页端 #spaceBtn 同一位置（四格工作台图标）。
       后台「顶栏显示 → 我的空间」可关。 */
    onSpace: () -> Unit = {},
    onOpenSearch: () -> Unit,
    filter: TopFilter? = null,
    /* 2.9.5：下拉刷新改成搜索框右侧一颗**显式按钮**（小宝 2026-11-28：
       「app端和移动端的下拉刷新改成图中那里增加一个刷新按钮」）。
       下拉手势连同顶部那圈进度弧一起去掉了，refreshing 只用来让这颗按钮转圈。 */
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    /* 刷新结果那句「已是最新 / 连不上」现在由页面顶部的胶囊统一提示（MainActivity 的 tip），
       这里只留参数不动，免得调用方还要跟着改 */
    refreshTip: String = "",
    /* 后台「站点信息 → 顶栏显示」那组开关；缺省全开 */
    top: TopCfg = TopCfg()
) {
    val pal = LocalXyPal.current
    /* 2.9.30：右边现在是六颗键（聊天室 / 足迹 / 空间 / 刷新 / 稍后读 / 主题）。
       38dp × 6 会把 360dp 的机器挤出屏幕，跟网页端手机断点一个规格收到 34dp（≤350dp 再收 31dp） */
    val screenW = LocalConfiguration.current.screenWidthDp
    val tiny = screenW <= 350
    val keyDp = if (tiny) 31.dp else 34.dp
    val keyGap = if (tiny) 3.dp else 5.dp
    /* 六块全关就整块不画 —— 留一个空玻璃壳当「装饰」比没有更怪。
       留 8dp 顶隙，免得页面标题直接贴住状态栏 */
    if (!top.brandRowVisible && !top.searchRowVisible) {
        Spacer(Modifier.height(8.dp))
        return
    }
    /* 下留 14 而不是 10：站点是 header 之后 .app 还有 20px 上内边距，
       这里对不上就会觉得页头贴着顶栏 */
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(pal.glass)
                .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
        ) {
            if (top.brandRowVisible) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                /* 品牌：**只剩站名，不再画左边那颗「栈」方牌**（小宝 2026-11-01：
                   「app端的这个图标不要了，壹号栈点击可以跳转到页面底部再点返回顶部」）。
                   2.6.4 起它**在哪个页签上都只是「到底 / 回顶」**，不再兼任「回首页」
                   （小宝：「不再返回首页，只要点击就是滑动到页面底部和返回顶部」）。
                   具体滚哪一条列表由 MainActivity 按当前页传进来。
                   2.9.18 起收到 112dp：这一行现在有五颗键（足迹也上来了）=222dp，
                   390dp 的机器扣掉两层边距只剩 338dp，品牌再宽就把键挤出去 */
                if (top.brand) {
                Row(
                    Modifier
                        .widthIn(max = 112.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onBrandTap() }
                        /* 只剩文字，左右各补一点内边距，点按区域才不至于只有字那么窄 */
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        siteName,
                        fontSize = if (tiny) 15.5.sp else 16.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = if (tiny) 0.03.em else 0.06.em,
                        color = pal.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
                /* 自定义入口 2.9.5 起**不再放这里** —— 挪到搜索框下面单独一行（见下面的链接行），
                   以前和稍后读 / 主题挤在一起，条目一多就横滑，看不全。
                   2.9.12 起这一行有三块固定内容：刷新、稍后读、白天/黑夜。 */
                Spacer(Modifier.weight(1f))
                /* 2.9.12：刷新键从搜索行搬到这里（小宝：「app 的刷新按钮可以移动到顶部的收藏旁边」）。
                   它原本钉在搜索框右边，但那一行是「搜索 + 筛选」的地盘，多一颗键显得挤；
                   而这一行右侧本来就只有收藏 / 主题两颗 38dp 方键，刷新跟它们同尺寸、同一排，
                   手指落点也更容易摸到。
                   ⚠️ 尺寸必须跟 [TopAction] 一致（38dp / 圆角 12 / 图标 18），
                   早先它是贴着搜索条的 40dp，混排会看出高低差。 */
                /* 2.9.14：聊天室（最左那颗）—— 网页端顶栏同一位置，点开是站点 #/chat。 */
                if (top.chat) {
                    TopAction(icon = Icons.Rounded.ChatBubbleOutline, size = keyDp) { onChat() }
                    Spacer(Modifier.width(keyGap))
                }
                /* 2.9.18：足迹（#/insight）—— 聊天室右边，跟网页端那一排同一个顺序。
                   它以前只是链接行里第 5 条胶囊（👣 足迹），五条一均分只剩省略号。 */
                if (top.foot) {
                    FootAction(boxSize = keyDp) { onFoot() }
                    Spacer(Modifier.width(keyGap))
                }
                /* 2.9.30：空间（四格工作台）—— 网页端 #spaceBtn 同一个位置，点开底部「空间」页签 */
                if (top.space) {
                    TopAction(icon = Icons.Rounded.GridView, size = keyDp) { onSpace() }
                    Spacer(Modifier.width(keyGap))
                }
                if (top.refresh) {
                    RefreshAction(refreshing, onRefresh, size = keyDp)
                }
                if (top.saved) {
                    Spacer(Modifier.width(keyGap))
                    TopAction(icon = Icons.Rounded.Schedule, size = keyDp) { onSaved() }
                }
                if (top.theme) {
                    Spacer(Modifier.width(keyGap))
                    TopAction(
                        icon = if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        size = keyDp
                    ) { onTheme() }
                }
            }
            }
            if (top.brandRowVisible && top.searchRowVisible) Spacer(Modifier.height(10.dp))
            if (top.searchRowVisible) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (top.search) {
                    /* 2.9.12：刷新键已搬到上面品牌行（收藏左边），这一行只剩搜索 + 筛选 */
                    SearchPill(searchText, Modifier.weight(1f), onOpenSearch)
                }
                if (top.filter && filter != null) FilterPill(filter)
            }
            }
            /* 自定义链接行（2.9.5）：搜索框下面单独一行，一行最多 5 个、不横滑。
               2.9.18：每一格先量一遍「图标 + 名字」要多宽，再决定摆什么 —— 见 [TopLinkRow]。 */
            if (top.links && links.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                TopLinkRow(links.take(MAX_TOP_LINKS), onLink)
            }
        }
    }
}

/** 顶栏动作键：38dp 方键、圆角 12、玻璃底、18dp 图标 */
@Composable
private fun TopAction(
    icon: ImageVector? = null,
    emoji: String? = null,
    size: Dp = 34.dp,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = pal.dim, modifier = Modifier.size(18.dp))
        } else {
            Text(emoji ?: "", fontSize = 15.sp)
        }
    }
}

/**
 * 顶栏那颗刷新键（2.9.5 起，2.9.12 挪到品牌行收藏左边）。
 *
 * 取代原来的「下拉刷新」：以前要滚到顶再往下拽，现在点一下就行，
 * 手机壳厚、贴了膜、或者列表本来就在顶部的时候都不会白拉。
 *
 * 尺寸 38dp / 圆角 12 / 图标 18dp —— 跟同一行的 [TopAction] 一个规格。
 * （2.9.5 它是 40dp / 14dp 圆角，因为当时贴着 40dp 的搜索条；搬走后没有那个参照物了，
 *  再留着就会跟收藏、主题那两颗差 2dp，一排看过去明显不齐。）
 */
@Composable
private fun RefreshAction(refreshing: Boolean, onClick: () -> Unit, size: Dp = 34.dp) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (!refreshing) onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (refreshing) {
            Spinner16(progress = 1f, spinning = true)
        } else {
            Icon(Icons.Rounded.Refresh, "刷新", tint = pal.dim, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * 自定义链接行的排版（2.9.5 出生，2.9.18 改了摆法）。
 *
 * 以前每条硬塞「emoji + 名字」再均分宽度：站点默认 5 条，390dp 的机器上每条只剩 61dp，
 * 名字全被削成「…」——一排五颗 emoji 加五个省略号，等于什么都没说
 * （小宝 2026-12-07：「要么就显示图标，要么就显示文字，要是位置够就图标和文字一起，
 *  要求不能换行」）。
 *
 * 现在先按行宽量一遍：每格分到多少、这条的「图标 + 名字」实际要多宽，
 * 够就一起摆，只够名字就只留文字，都不够就只留图标。**任何情况都不出省略号、都不换行。**
 *
 * 量宽度用 [rememberTextMeasurer]（Compose 的文本测量），比按字数估算准 ——
 * emoji 在系统字体里比汉字宽，四个汉字和四个 emoji 不是一回事。
 */
@Composable
private fun TopLinkRow(links: List<SiteLink>, onLink: (SiteLink) -> Unit) {
    if (links.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val nameStyle = remember { TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium) }
    val icoStyle = remember { TextStyle(fontSize = 13.sp) }
    /* 每格的左右内边距 / 图标与文字之间的间距，跟 [TopLinkChip] 里那两处必须一致 */
    val padH = 7.dp
    val gapIn = 5.dp
    val gap = 8.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val n = links.size
        val per = (maxWidth - gap * (n - 1)) / n
        /* 留 2dp 余量：测量取整、字体 hinting 都可能让实际宽一点点，量到刚好就会蹭边 */
        val fit = per - 2.dp
        /* 形态按**整行**统一挑，不逐条各挑各的 ——
           否则会出现「三条只有文字、第四条带个 emoji」，一排里混着两种样子，
           看着比统一少显示一个图标更乱。取最宽的那条当标准：它塞得下，别条也塞得下。 */
        var widestName = 0.dp
        var widestIco = 0.dp
        links.forEach { l ->
            val nameW = with(density) { measurer.measure(l.name, nameStyle, maxLines = 1).size.width.toDp() }
            val icoW = with(density) {
                measurer.measure(l.icon.ifBlank { l.name.take(1) }, icoStyle, maxLines = 1).size.width.toDp()
            }
            if (nameW > widestName) widestName = nameW
            if (icoW > widestIco) widestIco = icoW
        }
        val mode = when {
            padH * 2 + widestIco + gapIn + widestName <= fit -> ChipMode.Both
            padH * 2 + widestName <= fit -> ChipMode.Text
            else -> ChipMode.Icon
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            links.forEach { l ->
                /* 3 条及以上才均分撑满（一排看着齐）；1~2 条按内容宽，别拉成两条长条 */
                TopLinkChip(l, mode, Modifier.weight(1f, fill = n >= 3)) { onLink(l) }
            }
        }
    }
}

/** 链接格子的三种摆法，由 [TopLinkRow] 按可用宽度定 */
private enum class ChipMode { Both, Text, Icon }

/**
 * 搜索框下面那一行里的自定义链接格子（2.9.5）。
 *
 * 一条一个 34dp 小胶囊；里面摆什么由 [mode] 决定 —— 图标 + 名字 / 只有名字 / 只有图标。
 * 不用省略号：排不下就早一步退成下一档，而不是把名字削成「灵…」。
 */
@Composable
private fun TopLinkChip(link: SiteLink, mode: ChipMode, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    val ico = link.icon.ifBlank { link.name.take(1) }
    Row(
        modifier
            .height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = if (mode == ChipMode.Icon) 0.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (mode != ChipMode.Text) {
            Text(ico, fontSize = 13.sp, maxLines = 1, softWrap = false)
        }
        if (mode == ChipMode.Both) Spacer(Modifier.width(5.dp))
        if (mode != ChipMode.Icon) {
            Text(
                link.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = pal.dim,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/* 足迹图标（跟网页端 #footBtn 同一份路径）：一只脚掌 + 三个脚趾。
   没走 Material 图标 —— Material 里没有脚印，最接近的 DirectionsWalk 是个人在走，
   跟「我走过的记录」不是一回事。曲线来自 24 网格的 SVG，按 18dp / 24 缩放画。 */
private const val FOOT_SOLE =
    "M12 20.6c-2.6 0-4.2-1.4-4.2-3.5 0-1.4.6-2.2.6-3.5 0-1.3-.9-2-.9-3.6 " +
    "0-2.1 1.8-3.7 4.5-3.7s4.5 1.6 4.5 3.7c0 1.6-.9 2.3-.9 3.6 0 1.3.6 2.1.6 3.5 0 2.1-1.6 3.5-4.2 3.5z"
private val FOOT_TOES = listOf(Triple(8.6f, 4.6f, 1.05f), Triple(12f, 3.8f, 1.05f), Triple(15.4f, 4.6f, 1.05f))

/** 顶栏那颗足迹键：38dp 方键、跟 [TopAction] 同规格，图标是自绘的线稿 */
@Composable
private fun FootAction(boxSize: Dp = 34.dp, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    val sole = remember { PathParser().parsePathString(FOOT_SOLE).toPath() }
    Box(
        Modifier
            .size(boxSize)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            /* 自绘的图形没有文字，读屏（TalkBack）需要一句名字 */
            .semantics { contentDescription = "我的足迹" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(18.dp)) {
            val k = size.width / 24f
            scale(k, k, pivot = Offset.Zero) {
                drawPath(sole, color = pal.dim, style = Stroke(width = 1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                FOOT_TOES.forEach { (cx, cy, r) -> drawCircle(color = pal.dim, radius = r, center = Offset(cx, cy)) }
            }
        }
    }
}

/** 搜索条：40dp 高、全圆角，只当入口用（点了开全屏搜索层） */
@Composable
private fun SearchPill(
    text: String,
    modifier: Modifier,
    onClick: () -> Unit,
    tail: @Composable RowScope.() -> Unit = {}
) {
    val pal = LocalXyPal.current
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(pal.glassHi)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() }
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, null, tint = pal.mute, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(9.dp))
        Text(
            text.ifBlank { "搜全站：站点、分类、分享、文章…" },
            fontSize = 14.sp,
            color = if (text.isBlank()) pal.mute else pal.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            /* fill = false：占位文案短的时候别把右边撑满，尾巴（刷新状态）才好贴右 */
            modifier = Modifier.weight(1f, fill = false)
        )
        tail()
    }
}

/* 2.9.5：原先钉在搜索框右端的 RefreshTail（下拉进度弧 / 转圈 / ✓ ⚠️）整段删掉了 ——
   下拉手势取消，那一格换成了可点的 RefreshAction。刷完的提示仍由页面顶部胶囊负责，
   所以这里不需要「再画一个小尾巴」。Spinner16 留着，刷新键转圈时用。 */

/** 顶栏里那颗 16dp 的小圈：刷新中一直转 */
@Composable
private fun Spinner16(progress: Float, spinning: Boolean) {
    val pal = LocalXyPal.current
    val spin = if (spinning) {
        val t = rememberInfiniteTransition(label = "topspin")
        t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(820, easing = LinearEasing)),
            label = "topspinDeg"
        ).value
    } else 0f
    Canvas(Modifier.padding(horizontal = 6.dp).size(16.dp)) {
        val sw = 1.8.dp.toPx()
        if (spinning) {
            rotate(spin) {
                drawArc(
                    color = pal.inkA1, startAngle = 0f, sweepAngle = 260f,
                    useCenter = false, style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        } else {
            drawArc(
                color = pal.inkA1, startAngle = -90f, sweepAngle = 300f * progress,
                useCenter = false, style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}

/** 筛选胶囊：40dp 高、左右 13dp、图标 + 文案 + 下拉箭头 */
@Composable
private fun FilterPill(filter: TopFilter) {
    val pal = LocalXyPal.current
    Row(
        Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(pal.glassHi)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { filter.onClick() }
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(filter.emoji, fontSize = 13.sp)
        Spacer(Modifier.width(7.dp))
        Text(
            filter.label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = pal.text,
            maxLines = 1
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Rounded.KeyboardArrowDown, null,
            tint = pal.mute,
            modifier = Modifier.size(15.dp)
        )
    }
}
