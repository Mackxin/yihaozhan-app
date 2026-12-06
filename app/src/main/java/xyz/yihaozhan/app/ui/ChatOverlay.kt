package xyz.yihaozhan.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Send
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.yihaozhan.app.chat.ChatHub
import xyz.yihaozhan.app.chat.ChatMsg

/**
 * App 内置聊天窗（2.9.15 起，2.9.16 加动画与房间面板）
 *
 * 跟网页端那个右下角浮窗是同一个东西，只是这里用原生 Compose 画：
 *  - 点顶栏那颗气泡 → 右下角浮出聊天窗，**不跳页**，翻页也不消失
 *  - 左上 ✚ 放大 / 还原；右上 — 收成小胶囊；✕ 关闭并断开
 *  - 点标题抽出房间面板：开新房间 / 输房间码 / 回公共大厅（2.9.16）
 *  - 收成胶囊时别人说话会冒红角标，并轻弹一下
 *
 * 2.9.16 三件事：
 *  ① 开合 / 放大 / 收胶囊全都走动画，不再是一帧换尺寸（用户原话「所有动效都要有时间平滑过渡」）；
 *  ② 房间面板补上网页端早就有的能力，不用再回网页开房间；
 *  ③ 顺手拆了几处会掉帧的地方：渐变 Brush 缓存、滚动只在贴底时动画、时间只格式化一次。
 *
 * 消息不落任何存储：`ChatHub.msgs` 是唯一副本，关掉就没了。
 */

private val ChatShape = RoundedCornerShape(20.dp)
private val CapsuleShape = RoundedCornerShape(14.dp)
private val CardShape = RoundedCornerShape(12.dp)

/* 窗口从右下角「长出来」的锚点：缩放都从右下角起，跟网页端 transform-origin:100% 100% 一致 */
private val BottomRight = TransformOrigin(1f, 1f)

@Composable
fun ChatOverlay(
    open: Boolean,
    min: Boolean,
    zoom: Boolean,
    onMinimize: () -> Unit,
    onRestore: () -> Unit,
    onZoomChange: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current

    /* 名字闸门（2.9.16 修）：以前用 `remember { name.isBlank() }` 只算一次，
       而名字是从 SharedPreferences 异步读进来的 —— 第一次组合时还是空串，
       闸门就被钉成「要取名字」，哪怕名字其实早就有。现在改成派生态：
       名字一旦读进来，闸门自己就散了；点「改名字」时用 forceName 强行拉起来。 */
    var forceName by remember { mutableStateOf(false) }
    val needName = forceName || ChatHub.name.value.isBlank()
    var draft by remember { mutableStateOf(ChatHub.name.value) }
    /* 房间面板（开新房间 / 输码）是不是抽出来了 */
    var showRoom by remember { mutableStateOf(false) }

    LaunchedEffect(open) {
        if (open) draft = ChatHub.name.value
    }

    LaunchedEffect(open, min) {
        ChatHub.minimized.value = min
        if (open && !min) ChatHub.unread.value = 0
        /* 收成胶囊时把面板收起：胶囊里没有面板的位置 */
        if (min) showRoom = false
    }

    /* 返回键：展开 → 收成胶囊；胶囊 → 关闭。优先于外层那个「退页面」 */
    BackHandler(enabled = open && !min) { onMinimize() }
    BackHandler(enabled = open && min) { onClose() }

    /* 键盘底边离屏幕底还有多高（dp）。键盘没弹是 0。
       ⚠️ ime 的 inset 是「到屏幕底」算的，里面已经含了系统导航条那一段；
       而这块浮窗住在 Scaffold 内容区里，内容区底边只是「底栏顶」。
       两个基准不一样，直接 imePadding() 会多让一条导航条的高度出来（实测约 30dp），
       表现就是「窗口被顶太高、跟键盘之间露出一条页面」。所以这里把导航条减掉。 */
    val density = LocalDensity.current
    val imeDp = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    val navDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val extraBottom = (imeDp - navDp).coerceAtLeast(0.dp)

    /* 进出场：不加这个的话，点气泡是「啪」地蹦出来一整块。
       进场 200ms 淡入 + 从右下稍微放大；退场更短一点（150ms），点 ✕ 有即时反馈。 */
    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(200)) +
            scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = .96f, transformOrigin = BottomRight) +
            slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 8 },
        exit = fadeOut(tween(150)) +
            scaleOut(tween(180, easing = FastOutSlowInEasing), targetScale = .97f, transformOrigin = BottomRight) +
            slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 10 }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                /* 从顶栏下面开始铺：放大态本来会顶到品牌那一行，压住聊天 / 刷新 / 时钟 / 主题
                   那排图标。留 56dp，浮窗再大也不碰顶栏。 */
                .padding(top = 56.dp)
                /* 键盘避让（2.9.16 修）：
                   这块浮窗住在 Scaffold 的内容区里，而内容区已经按「底栏高度」把底部缩掉了。
                   键盘弹出时底栏被顶走，那段缩掉的高度没人用 —— 于是窗口和键盘之间
                   会露出一条页面文字。
                   所以这里补的是「键盘高度 - 已经让出去的那段」：键盘没弹就补 0，
                   键盘弹了正好补到贴着键盘。比直接 imePadding() 稳，
                   后者会在底栏那段上再扣一次，键盘一弹窗口就被顶太高。 */
                .padding(end = 12.dp, bottom = extraBottom + 12.dp)
        ) {
            /* 尺寸动画（2.9.16）：不再自己算 `maxHeight * 0.8f` 再喂给 animateDpAsState ——
               那样键盘弹出改变可用高度时，窗口会按旧高度画，底部被裁掉一截、还跟键盘
               之间留条缝。这里改成让**比例**动起来：fillMaxWidth/Height(frac) 每次都按
               父级真实约束算，窗口永远落在可用区里，缩放照样是逐帧平滑的。 */
            val wFrac by animateFloatAsState(
                if (zoom) .98f else .92f,
                tween(360, easing = FastOutSlowInEasing),
                label = "chatW"
            )
            val hFrac by animateFloatAsState(
                if (zoom) .95f else .8f,
                tween(360, easing = FastOutSlowInEasing),
                label = "chatH"
            )

            /* 展开态：整扇窗。收成胶囊的时候从这里「塌」下去。
               注意右边/下边那 12dp 的留白要加在**外层 Box** 上，不能挂在 AnimatedVisibility
               自己身上 —— 挂在它身上会让「可用高度」先少 12dp，窗口按 80% 算完再贴底，
               最后那条输入行就被切掉一截（实测少了 8dp，正好是输入行的下内边距）。 */
            AnimatedVisibility(
                visible = !min,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = fadeIn(tween(180)) +
                    scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = .9f, transformOrigin = BottomRight),
                exit = fadeOut(tween(170)) +
                    scaleOut(tween(220, easing = FastOutSlowInEasing), targetScale = .84f, transformOrigin = BottomRight)
            ) {
                /* 窗口本体改成 Box：输入行**绝对贴在窗口底**，不再当 Column 的最后一个孩子。
                   原因：Column 高度是按比例算的，输入行作为最后一个孩子时，只要它比预估
                   多长几 dp，就会把自己挤出窗口底边、被圆角裁掉一截（实测在键盘弹出
                   这种可用高度很小的时候最明显）。
                   现在列表只占「窗口高 - 56dp」，输入行自己钉在底部，无论窗口多矮都在里面。 */
                Box(
                    Modifier
                        .widthIn(max = if (zoom) 720.dp else 392.dp)
                        .fillMaxWidth(wFrac)
                        .fillMaxHeight(hFrac)
                        .shadow(
                            elevation = if (zoom) 30.dp else 26.dp,
                            shape = ChatShape,
                            ambientColor = Color.Black.copy(alpha = .35f),
                            spotColor = Color.Black.copy(alpha = .45f)
                        )
                        .clip(ChatShape)
                        .background(if (pal.dark) Color(0xFF0B0F1A) else Color(0xFFF7F9FF))
                        .border(1.dp, pal.outline, ChatShape)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            /* 名字那页没有输入行，就不用让位置 */
                            .padding(bottom = if (needName) 0.dp else 56.dp)
                    ) {
                        ChatHead(
                            zoom = zoom,
                            roomOpen = showRoom,
                            onZoomChange = onZoomChange,
                            onMinimize = onMinimize,
                            onClose = onClose,
                            onRename = { draft = ChatHub.name.value; forceName = true },
                            onToggleRoom = { showRoom = !showRoom }
                        )

                        /* 房间面板：从头部下面「抽」出来，推着消息列表往下走 */
                        AnimatedVisibility(
                            visible = showRoom && !needName,
                            enter = expandVertically(tween(300, easing = FastOutSlowInEasing), expandFrom = Alignment.Top) +
                                fadeIn(tween(220)),
                            exit = shrinkVertically(tween(240, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Top) +
                                fadeOut(tween(140))
                        ) {
                            RoomPanel(
                                room = ChatHub.room.value,
                                onNewRoom = {
                                    ChatHub.join(ChatHub.newRoom(), ChatHub.name.value)
                                    showRoom = false
                                },
                                onLobby = {
                                    if (ChatHub.room.value != ChatHub.LOBBY) {
                                        ChatHub.join(ChatHub.LOBBY, ChatHub.name.value)
                                    }
                                    showRoom = false
                                },
                                onJoin = { code ->
                                    ChatHub.join(code, ChatHub.name.value)
                                    showRoom = false
                                },
                                onCopied = { msg ->
                                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                                }
                            )
                        }

                        if (needName) {
                            NameGate(
                                draft = draft,
                                onChange = { draft = it.take(16) },
                                onGo = {
                                    val n = draft.trim()
                                    if (n.isNotEmpty()) {
                                        forceName = false
                                        ChatHub.saveName(ctx, n)
                                        ChatHub.join(ChatHub.LOBBY, n)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            ChatList(Modifier.weight(1f))
                        }
                    }

                    if (!needName) {
                        ChatInput(
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enabled = ChatHub.state.value == "open",
                            hint = when (ChatHub.state.value) {
                                "open" -> "说点什么…"
                                "connecting" -> "正在连上，稍等一下…"
                                else -> "断开了，正在重连…"
                            }
                        ) { txt -> ChatHub.send(txt) }
                    }
                }
            }

            /* 胶囊态：交叉淡入。两个形态同时在场的那 200ms 就是「收起来」的手感。
               外层 Box 已经让出 12dp，这里只补到原来的 14/16，位置不变。 */
            AnimatedVisibility(
                visible = min,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp, bottom = 4.dp),
                enter = fadeIn(tween(200)) +
                    scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = .88f, transformOrigin = BottomRight),
                exit = fadeOut(tween(120))
            ) {
                MiniCapsule(onClick = onRestore)
            }
        }
    }
}

/* ---------------- 头部：放大 / 标题+状态 / 昵称 / 收起 / 关闭 ---------------- */

@Composable
private fun ChatHead(
    zoom: Boolean,
    roomOpen: Boolean,
    onZoomChange: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onRename: () -> Unit,
    onToggleRoom: () -> Unit
) {
    val pal = LocalXyPal.current
    /* 小箭头翻上去表示面板开着 —— 转的不是图标本身，是整个可点区域里的那一个 */
    val chev by animateFloatAsState(
        if (roomOpen) 180f else 0f,
        tween(280, easing = FastOutSlowInEasing),
        label = "chev"
    )

    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            /* 2.9.16：头部以前铺的是 pal.glass2 —— 深色主题下会浮出一块偏紫的蓝，
               跟窗口身子割裂。改成「极淡的同色提亮 + 一条分隔线」，
               跟网页端 .chat-dock__bar 一样朴素。 */
            .background(if (pal.dark) Color.White.copy(alpha = .055f) else Color.Black.copy(alpha = .028f))
            .drawBehind {
                val y = size.height - 1.dp.toPx() / 2
                drawLine(
                    color = pal.outline.copy(alpha = .55f),
                    start = androidx.compose.ui.geometry.Offset(0f, y),
                    end = androidx.compose.ui.geometry.Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeadIcon(
            icon = if (zoom) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
            label = if (zoom) "还原" else "放大",
            tint = pal.dim
        ) { onZoomChange(!zoom) }

        /* 标题 + 状态整块可点 = 开合房间面板（2.9.16）。不加第五颗按钮：
           392dp 的头已经挤满了，点标题最省地方，右边挂个小箭头提示能展开。 */
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(9.dp))
                .clickable(onClick = onToggleRoom)
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f, fill = false)) {
                Text(
                    if (ChatHub.room.value == ChatHub.LOBBY || ChatHub.room.value.isBlank())
                        "公共大厅" else "房间 " + ChatHub.room.value,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    /* 绿点只在真连上时亮 —— 连接中亮绿点等于骗人 */
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                when (ChatHub.state.value) {
                                    "open" -> Color(0xFF3FD08A)
                                    "connecting" -> Color(0xFFE0B04A)
                                    else -> Color(0xFFE06A6A)
                                }
                            )
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        when (ChatHub.state.value) {
                            "open" -> "已连接 · " + ChatHub.online.value + " 人在线"
                            "connecting" -> "正在连接…"
                            "closed" -> "断开了，重连中"
                            else -> "未连接"
                        },
                        fontSize = 10.5.sp,
                        color = pal.mute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                Icons.Rounded.ExpandMore, "切换房间",
                tint = pal.mute,
                modifier = Modifier.size(16.dp).rotate(chev)
            )
        }

        Text(
            ChatHub.name.value.ifBlank { "改名字" },
            fontSize = 11.sp,
            color = pal.inkA1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (pal.dark) Color.White.copy(alpha = .09f) else Color.Black.copy(alpha = .055f))
                .clickable(onClick = onRename)
                .padding(horizontal = 7.dp, vertical = 4.dp)
        )

        HeadIcon(Icons.Rounded.Remove, "收成小窗", pal.dim, onMinimize)
        HeadIcon(Icons.Rounded.Close, "关闭聊天", pal.dim, onClose)
    }
}

@Composable
private fun HeadIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(17.dp))
    }
}

/* ---------------- 房间面板：开新房间 / 输码 / 回大厅 ---------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomPanel(
    room: String,
    onNewRoom: () -> Unit,
    onLobby: () -> Unit,
    onJoin: (String) -> Unit,
    onCopied: (String) -> Unit
) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    var code by remember { mutableStateOf("") }
    val atLobby = room.isBlank() || room == ChatHub.LOBBY

    fun copyLink() {
        val url = "https://yihaozhan.xyz/#/chat/" + room
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("聊天室链接", url))
        onCopied(if (atLobby) "大厅链接已复制" else "邀请链接已复制")
    }

    fun fireJoin() {
        val c = ChatHub.normRoom(code)
        /* 少于 4 位就不放行：跟网页端 go() 同一个门槛，避免误触进到一个没人的码 */
        if (c.length < 4) return
        onJoin(c)
    }

    Column(
        Modifier
            .fillMaxWidth()
            /* 中性灰阶，不用 pal.glass —— 那套玻璃色带着主题色调，
               在半黑的窗口里叠出来是一整块偏紫的蓝，字都糊在上面。 */
            .background(if (pal.dark) Color.White.copy(alpha = .035f) else Color.Black.copy(alpha = .022f))
            .drawBehind {
                val y = size.height - 1.dp.toPx() / 2
                drawLine(
                    color = pal.outline.copy(alpha = .55f),
                    start = androidx.compose.ui.geometry.Offset(0f, y),
                    end = androidx.compose.ui.geometry.Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "当前房间",
            fontSize = 10.sp, color = pal.mute, letterSpacing = .6.sp
        )
        /* 当前房间 + 复制链接 */
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(if (pal.dark) Color.White.copy(alpha = .075f) else Color.Black.copy(alpha = .05f))
                .padding(start = 11.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (atLobby) "公共大厅" else room,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                /* 真房间码才用等宽：大厅那几个汉字用等宽会很生硬（跟网页端同一个规矩） */
                fontFamily = if (atLobby) FontFamily.Default else FontFamily.Monospace,
                letterSpacing = if (atLobby) 0.sp else 1.6.sp,
                color = pal.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            HeadIcon(Icons.Rounded.ContentCopy, "复制邀请链接", pal.dim) { copyLink() }
        }

        /* 在线成员（2.9.17）：自己排第一颗并带「我」标记，其余按最后一次说话从新到旧。
           最多铺 11 颗，多出来的折成「+N」—— 面板是 expandVertically 展开的，
           人一多就长成一堵墙，把下面的消息区整个顶下去。 */
        val others = ChatHub.members.value
        val shown = others.take(11)
        val more = others.size - shown.size

        Text(
            "在线成员 · " + (others.size + 1),
            fontSize = 10.sp, color = pal.mute, letterSpacing = .6.sp
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MemChip(ChatHub.name.value.ifBlank { "我" }, me = true)
            shown.forEach { MemChip(it, me = false) }
            if (more > 0) MemChip("还有 $more 人", me = false, dot = false)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            DockButton("开个新房间", primary = true, modifier = Modifier.weight(1f), onClick = onNewRoom)
            DockButton("回公共大厅", enabled = !atLobby, modifier = Modifier.weight(1f), onClick = onLobby)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .height(33.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (pal.dark) Color.White.copy(alpha = .05f) else Color.Black.copy(alpha = .03f))
                    .border(1.dp, pal.outline.copy(alpha = .55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (code.isEmpty()) Text("输入房间码进入", fontSize = 12.sp, color = pal.mute)
                BasicTextField(
                    value = code,
                    onValueChange = { code = it.take(24) },
                    singleLine = true,
                    textStyle = TextStyle(color = pal.text, fontSize = 12.5.sp, letterSpacing = .6.sp),
                    cursorBrush = SolidColor(pal.inkA1),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { fireJoin() }),
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.width(7.dp))
            DockButton(
                "进入",
                enabled = ChatHub.normRoom(code).length >= 4,
                width = 56.dp,
                onClick = { fireJoin() }
            )
        }

        Text(
            "房间码只有拿到链接的人知道。消息不保存，关掉窗口就没了。",
            fontSize = 10.sp, lineHeight = 15.sp, color = pal.mute
        )
    }
}

@Composable
private fun MemChip(text: String, me: Boolean, dot: Boolean = true) {
    val pal = LocalXyPal.current
    Row(
        Modifier
            .height(24.dp)
            .clip(CircleShape)
            .background(
                when {
                    me -> if (pal.dark) Color.White.copy(alpha = .11f) else Color.Black.copy(alpha = .07f)
                    else -> if (pal.dark) Color.White.copy(alpha = .05f) else Color.Black.copy(alpha = .03f)
                }
            )
            .border(1.dp, pal.outline.copy(alpha = .45f), CircleShape)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF3DDC8F))
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            fontSize = 11.5.sp,
            fontWeight = if (me) FontWeight.SemiBold else FontWeight.Medium,
            color = if (me) pal.text else pal.dim,
            maxLines = 1
        )
        if (me) {
            Spacer(Modifier.width(5.dp))
            Text(
                "我",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = pal.inkA1,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DockButton(
    text: String,
    enabled: Boolean = true,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp? = null,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    val m = if (width != null) modifier.width(width) else modifier
    val bg = when {
        !enabled -> if (pal.dark) Color.White.copy(alpha = .025f) else Color.Black.copy(alpha = .02f)
        primary -> if (pal.dark) Color.White.copy(alpha = .11f) else Color.Black.copy(alpha = .075f)
        else -> if (pal.dark) Color.White.copy(alpha = .06f) else Color.Black.copy(alpha = .04f)
    }
    Box(
        m
            .height(33.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                !enabled -> pal.mute.copy(alpha = .55f)
                primary -> pal.text
                else -> pal.dim
            },
            maxLines = 1
        )
    }
}

/* ---------------- 消息列表 ---------------- */

@Composable
private fun ChatList(modifier: Modifier = Modifier) {
    val pal = LocalXyPal.current
    val listState = rememberLazyListState()

    /* 贴底才自动滚。以前每来一条都 animateScrollToItem：
       连续几条消息时动画被反复打断，看着一卡一卡的；
       而且用户往上翻历史时会被硬拽回底部。 */
    val lastId = ChatHub.msgs.lastOrNull()?.id
    LaunchedEffect(lastId) {
        if (ChatHub.msgs.isEmpty()) return@LaunchedEffect
        val info = listState.layoutInfo
        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
        val size = ChatHub.msgs.size
        val stick = lastVisible >= size - 3 || size <= 3
        if (stick || ChatHub.msgs.last().mine) listState.animateScrollToItem(size - 1)
    }

    Box(modifier.fillMaxWidth()) {
        if (ChatHub.msgs.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("这里还没有人说话", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = pal.dim)
                Spacer(Modifier.height(6.dp))
                Text(
                    "打个招呼吧。消息不在服务器留底，关掉就没了。",
                    fontSize = 11.sp, color = pal.mute, lineHeight = 17.sp
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            itemsIndexed(ChatHub.msgs, key = { _, m -> m.id }) { i, m ->
                MsgRow(m, if (i > 0) ChatHub.msgs[i - 1] else null)
            }
        }
    }
}

@Composable
private fun MsgRow(m: ChatMsg, prev: ChatMsg?) {
    val pal = LocalXyPal.current
    val samePerson = prev != null && prev.userId == m.userId && (m.at - prev.at) < 5 * 60_000
    val showHead = !samePerson
    /* 时间只格式化一次：每帧 new 一个 SimpleDateFormat 是白扔的对象 */
    val stamp = remember(m.at) { DateFormat.format("HH:mm", m.at).toString() }
    /* 渐变 Brush 缓存：原来每一行重组都新建一个，滚动时几十个一起建 */
    val mineBrush = remember(pal.dark) { pal.grad() }

    Column(Modifier.fillMaxWidth().padding(top = if (showHead) 8.dp else 1.dp)) {
        if (showHead) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
            ) {
                Text(
                    (if (m.mine) "我" else m.name) + "  " + stamp,
                    fontSize = 9.5.sp,
                    color = pal.mute,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(3.dp))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
        ) {
            Box(
                Modifier
                    .widthIn(max = 268.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 13.dp, topEnd = 13.dp,
                            bottomStart = if (m.mine) 13.dp else 4.dp,
                            bottomEnd = if (m.mine) 4.dp else 13.dp
                        )
                    )
                    .background(
                        if (m.mine) mineBrush
                        else if (pal.dark) Brush.linearGradient(
                            listOf(Color.White.copy(alpha = .07f), Color.White.copy(alpha = .07f))
                        ) else Brush.linearGradient(
                            listOf(Color.Black.copy(alpha = .05f), Color.Black.copy(alpha = .05f))
                        )
                    )
                    .padding(horizontal = 11.dp, vertical = 8.dp)
            ) {
                Text(
                    m.text,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = if (m.mine) Color.White else pal.text
                )
            }
        }
    }
}

/* ---------------- 收起来的小胶囊 ---------------- */

@Composable
private fun MiniCapsule(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    val n = ChatHub.unread.value
    /* 收到消息时轻弹一下：改 target 让动画自己过去，比 Animatable 省一个协程 */
    val bump = remember { mutableStateOf(1f) }
    val scaleV by animateFloatAsState(bump.value, tween(260, easing = FastOutSlowInEasing), label = "bump")

    LaunchedEffect(n) {
        if (n > 0) {
            bump.value = 1.05f
            kotlinx.coroutines.delay(60)
            bump.value = 1f
        }
    }

    Row(
        modifier
            .scale(scaleV)
            .height(50.dp)
            .shadow(16.dp, CapsuleShape)
            .clip(CapsuleShape)
            .background(if (pal.dark) Color(0xFF0B0F1A) else Color(0xFFF7F9FF))
            .border(1.dp, pal.outline, CapsuleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ChatBubbleOutline, "聊天", tint = pal.inkA1, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            if (ChatHub.room.value == ChatHub.LOBBY) "公共大厅" else "聊天室",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = pal.text,
            maxLines = 1
        )
        Spacer(Modifier.width(7.dp))
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (ChatHub.state.value == "open") Color(0xFF3FD08A) else Color(0xFFE0B04A))
        )
        if (n > 0) {
            Spacer(Modifier.width(7.dp))
            Box(
                Modifier
                    .height(18.dp)
                    .widthIn(min = 18.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFFE24C4C))
                    .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (n > 99) "99+" else n.toString(),
                    fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/* ---------------- 名字闸门 ---------------- */

@Composable
private fun NameGate(
    draft: String,
    onChange: (String) -> Unit,
    onGo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pal = LocalXyPal.current
    val focus = remember { FocusRequester() }
    /* 不自动要焦点：一进来就顶起键盘，浮窗会被压矮一截，第一眼很难看。
       用户点输入框再弹，面板尺寸就是完整的。 */

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text("取个名字", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
        Spacer(Modifier.height(6.dp))
        Text(
            "不用注册，取个名字就能进公共大厅。所有人都能看到里面的话。",
            fontSize = 12.sp, color = pal.mute, lineHeight = 18.sp
        )
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(CardShape)
                .background(pal.glass)
                .border(1.dp, pal.outline, CardShape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (draft.isEmpty()) Text("比如 小宝", fontSize = 14.sp, color = pal.mute)
            BasicTextField(
                value = draft,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 14.sp),
                cursorBrush = SolidColor(pal.inkA1),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onGo() }),
                modifier = Modifier.fillMaxSize().focusRequester(focus)
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CardShape)
                .background(if (draft.trim().isEmpty()) pal.glassHi else pal.inkA1)
                .clickable(enabled = draft.trim().isNotEmpty(), onClick = onGo),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "进入公共大厅",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (draft.trim().isEmpty()) pal.mute else Color.White
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "想单独聊？进去之后点头部的房间名，可以开新房间或输入房间码。",
            fontSize = 11.sp, color = pal.mute, lineHeight = 16.sp
        )
    }
}

/* ---------------- 输入行 ---------------- */

@Composable
private fun ChatInput(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    hint: String,
    onSend: (String) -> Boolean
) {
    val pal = LocalXyPal.current
    var txt by remember { mutableStateOf("") }

    fun fire() {
        val t = txt.trim()
        if (t.isEmpty() || !enabled) return
        if (onSend(t)) txt = ""
    }

    Row(
        modifier
            .fillMaxWidth()
            /* 高度钉死 56dp（40 输入 + 上下各 8）：窗口把它钉在底边上，不让它按内容自己长 */
            .height(56.dp)
            /* 跟头部同一套：极淡提亮 + 顶部一条分隔线，不再用那块偏紫的 glass2 */
            .background(if (pal.dark) Color.White.copy(alpha = .04f) else Color.Black.copy(alpha = .022f))
            .drawBehind {
                drawLine(
                    color = pal.outline.copy(alpha = .45f),
                    start = androidx.compose.ui.geometry.Offset(0f, 1.dp.toPx() / 2),
                    end = androidx.compose.ui.geometry.Offset(size.width, 1.dp.toPx() / 2),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .clip(CardShape)
                .background(if (pal.dark) Color(0xFF141A2A) else Color.White.copy(alpha = .72f))
                .border(1.dp, pal.outline, CardShape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (txt.isEmpty()) Text(hint, fontSize = 13.sp, color = pal.mute, maxLines = 1)
            BasicTextField(
                value = txt,
                onValueChange = { if (it.length <= 800) txt = it },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 13.sp),
                cursorBrush = SolidColor(pal.inkA1),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { fire() }),
                /* 铺满整个 40dp：不然只有一条文字高能点，点在上下留白上会漏给
                   父级那个「点空白收键盘」的手势，输入框永远拿不到焦点 */
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(40.dp)
                .clip(CardShape)
                .background(if (txt.trim().isEmpty() || !enabled) pal.glassHi else pal.inkA1)
                .clickable(enabled = txt.trim().isNotEmpty() && enabled) { fire() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Send, "发送",
                tint = if (txt.trim().isEmpty() || !enabled) pal.mute else Color.White,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
