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
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import xyz.yihaozhan.app.chat.ChatHub
import xyz.yihaozhan.app.chat.ChatMsg

/**
 * App 内置聊天室（2.9.15 起；2.9.42 按 App 自己的设计语言整页重做）
 *
 * 2.9.42 为什么要重做：老版本照着网页端右下角那个浮窗抄 ——
 * 深色实心块 + 1dp 描边 + 重投影 + 一排 34dp 小键，跟 App 的
 * 「极光底 / 玻璃卡（pal.glass）/ 圆角 26（pal.rLg）/ 不描边不投影 / 渐变只给强调」
 * 完全不是一家人（小宝：「弹出来的框的设计跟 app 的设计毫不相干」）。
 *
 * 现在是**整屏一页**（跟本地音乐、今日新闻、足迹这些内置页同一个规格）：
 *  - 底：整页极光（AuroraBackground），跟首页同一个背景；
 *  - 顶：一张玻璃卡（rLg），左边 38dp 圆角方键返回（收成胶囊）、中间房间名 + 连接状态、
 *        右边名字胶囊 + 「房间」胶囊 + 38dp 关闭键 —— 跟 TopBar 的品牌行一个做法；
 *  - 房：面板是一张玻璃卡（rLg）从顶栏下面展开，成员是胶囊（自己是渐变 + 墨字）；
 *  - 聊：自己的气泡是渐变 + 墨字（XY_INK，跟选中态胶囊同一个规矩），
 *        别人的是玻璃底；不加描边、不加投影；
 *  - 输：底部一颗全圆角玻璃输入条 + 一颗 46dp 渐变发送圆键；
 *  - 收：收起来还是右下角那颗胶囊，改成跟底部 dock 同款的药丸（bgSoft 94% + 渐变圆标）。
 *
 * 交互规则没变：
 *  - 顶栏气泡：没开就开、展开中收成胶囊、收着就重新展开；
 *  - 返回键：展开 → 收成胶囊；胶囊 → 关闭并断开；
 *  - 收成胶囊时别人说话会冒红角标，并轻弹一下；
 *  - 消息不落任何存储：`ChatHub.msgs` 是唯一副本，关掉就没了。
 */

@Composable
private fun pressNoRipple(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    return Modifier.clickable(interactionSource = src, indication = null, onClick = onClick)
}

private val StatusOk = Color(0xFF3FD08A)
private val StatusWait = Color(0xFFE0B04A)
private val StatusErr = Color(0xFFE06A6A)

@Composable
fun ChatOverlay(
    open: Boolean,
    min: Boolean,
    onMinimize: () -> Unit,
    onRestore: () -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current

    /* 名字闸门：以前用 `remember { name.isBlank() }` 只算一次，名字是异步读进来的会钉死。
       现在改成派生态：名字一旦读进来，闸门自己就散了；点「改名字」时用 forceName 强行拉起来。 */
    var forceName by remember { mutableStateOf(false) }
    val needName = forceName || ChatHub.name.value.isBlank()
    var draft by remember { mutableStateOf(ChatHub.name.value) }
    /* 房间面板是不是抽出来了 */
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

    AnimatedVisibility(
        visible = open,
        enter = fadeIn(tween(220)) +
            slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 16 },
        exit = fadeOut(tween(160)) +
            slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 20 }
    ) {
        Box(Modifier.fillMaxSize()) {
            /* ---------------- 整页聊天 ---------------- */
            AnimatedVisibility(
                visible = !min,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                AuroraBackground {
                    val keyboard = LocalSoftwareKeyboardController.current
                    val focus = LocalFocusManager.current
                    Column(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                            .windowInsetsPadding(
                                WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)
                            )
                            /* 点空白收键盘（跟 App 其他整页一样） */
                            .pointerInput(Unit) {
                                detectTapGestures(onTap = {
                                    focus.clearFocus()
                                    keyboard?.hide()
                                })
                            }
                    ) {
                        ChatTop(
                            roomOpen = showRoom,
                            canSwitchRoom = !needName,
                            onBack = onMinimize,
                            onClose = onClose,
                            onRename = { draft = ChatHub.name.value; forceName = true },
                            onToggleRoom = { if (!needName) showRoom = !showRoom }
                        )

                        /* 房间面板：从顶栏下面展开，推着消息列表往下走 */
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

                        if (!needName) {
                            ChatInput(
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
            }

            /* ---------------- 收起来的药丸 ---------------- */
            AnimatedVisibility(
                visible = min,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    /* 给底部 dock 留位：根级浮层盖在 Scaffold 外面，不让位会压在页签上 */
                    .padding(end = 14.dp, bottom = 68.dp),
                enter = fadeIn(tween(200)) +
                    scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = .88f),
                exit = fadeOut(tween(120))
            ) {
                MiniCapsule(onClick = onRestore)
            }
        }
    }
}

/* ---------------- 顶栏：返回 / 房间名 + 状态 / 名字 / 房间胶囊 / 关闭 ---------------- */

@Composable
private fun ChatTop(
    roomOpen: Boolean,
    canSwitchRoom: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onRename: () -> Unit,
    onToggleRoom: () -> Unit
) {
    val pal = LocalXyPal.current
    val chev by animateFloatAsState(
        if (roomOpen) 180f else 0f,
        tween(280, easing = FastOutSlowInEasing),
        label = "chev"
    )
    val room = ChatHub.room.value
    val atLobby = room == ChatHub.LOBBY || room.isBlank()
    val state = ChatHub.state.value

    /* 跟 TopBar 一样：一张 rLg 玻璃卡，里面左边返回键、中间两行、右边几颗键 */
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pal.rLg.dp))
                .background(pal.glass)
                .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChatKey(Icons.AutoMirrored.Rounded.ArrowBack, "收起聊天", onClick = onBack)
            Spacer(Modifier.width(10.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    if (atLobby) "公共大厅" else "房间 " + room,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.06.em,
                    color = pal.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    /* 绿点只在真连上时亮 —— 连接中亮绿点等于骗人 */
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                when (state) {
                                    "open" -> StatusOk
                                    "connecting" -> StatusWait
                                    else -> StatusErr
                                }
                            )
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        when (state) {
                            "open" -> "已连接 · " + ChatHub.online.value + " 人在线"
                            "connecting" -> "正在连接…"
                            "closed" -> "断开了，重连中"
                            else -> "未连接"
                        },
                        fontSize = 11.sp,
                        color = pal.mute,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            /* 名字胶囊：点一下可以改 */
            Text(
                ChatHub.name.value.ifBlank { "改名字" },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = pal.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 64.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(pal.glassHi)
                    .then(pressNoRipple(onRename))
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            )
            Spacer(Modifier.width(6.dp))

            /* 房间胶囊：点开/收起房间面板（展开时小箭头翻上去） */
            Row(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(pal.glassHi)
                    .then(pressNoRipple { if (canSwitchRoom) onToggleRoom() })
                    .padding(start = 11.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("房间", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = pal.dim, maxLines = 1)
                Icon(
                    Icons.Rounded.ExpandMore, "切换房间",
                    tint = pal.dim,
                    modifier = Modifier.size(16.dp).rotate(chev)
                )
            }
            Spacer(Modifier.width(6.dp))
            ChatKey(Icons.Rounded.Close, "退出聊天", onClick = onClose)
        }
    }
}

/** App 的 38dp 圆角方键（跟 TopBar 动作键一个规格：圆角 12、玻璃底、18dp 图标） */
@Composable
private fun ChatKey(
    icon: ImageVector,
    label: String,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(pal.glassHi)
            .then(pressNoRipple(onClick)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = if (tint == Color.Unspecified) pal.dim else tint, modifier = Modifier.size(18.dp))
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
        val url = "http://yihaozhan.bond/#/chat/" + room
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

    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pal.rLg.dp))
                .background(pal.glass)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Eyebrow("ROOM · 房间")

            /* 当前房间 + 复制链接 */
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("当前房间", fontSize = 11.sp, letterSpacing = 0.12.em, color = pal.mute)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (atLobby) "公共大厅" else room,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        /* 真房间码才用等宽：大厅那几个汉字用等宽会很生硬（跟网页端同一个规矩） */
                        fontFamily = if (atLobby) FontFamily.Default else FontFamily.Monospace,
                        letterSpacing = if (atLobby) 0.sp else 1.4.sp,
                        color = pal.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(pal.glassHi)
                        .then(pressNoRipple { copyLink() })
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, tint = pal.inkA1, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("复制链接", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = pal.inkA1, maxLines = 1)
                }
            }

            /* 在线成员（2.9.17）：自己排第一颗并带「我」，其余按最后一次说话从新到旧。
               最多铺 11 颗，多出来的折成「+N」—— 面板展开会顶掉消息区，人一多就成墙。 */
            val others = ChatHub.members.value
            val shown = others.take(11)
            val more = others.size - shown.size
            Text("在线成员 · " + (others.size + 1), fontSize = 11.sp, letterSpacing = 0.12.em, color = pal.mute)

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MemberChip(ChatHub.name.value.ifBlank { "我" } + " · 我", me = true)
                shown.forEach { MemberChip(it, me = false) }
                if (more > 0) MemberChip("还有 $more 人", me = false, dot = false)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradPill("开个新房间", modifier = Modifier.weight(1f)) { onNewRoom() }
                SoftPill("回公共大厅", enabled = !atLobby, modifier = Modifier.weight(1f)) { onLobby() }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(pal.glassHi)
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (code.isEmpty()) Text("输入房间码进入", fontSize = 13.sp, color = pal.mute)
                    BasicTextField(
                        value = code,
                        onValueChange = { code = it.take(24) },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = pal.text, fontSize = 13.sp,
                            fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp
                        ),
                        cursorBrush = SolidColor(pal.inkA1),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { fireJoin() }),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(Modifier.width(8.dp))
                GradPill(
                    "进入",
                    enabled = ChatHub.normRoom(code).length >= 4,
                    modifier = Modifier.width(68.dp)
                ) { fireJoin() }
            }

            Text(
                "房间码只有拿到链接的人知道。消息不保存，关掉窗口就没了。",
                fontSize = 11.5.sp, lineHeight = 18.sp, color = pal.mute
            )
        }
    }
}

@Composable
private fun MemberChip(text: String, me: Boolean, dot: Boolean = true) {
    val pal = LocalXyPal.current
    Row(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(99.dp))
            .then(
                if (me) Modifier.background(pal.grad())
                else Modifier.background(pal.glassHi)
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dot) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(if (me) XY_INK.copy(alpha = .55f) else StatusOk)
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = if (me) FontWeight.SemiBold else FontWeight.Medium,
            color = if (me) XY_INK else pal.dim,
            maxLines = 1
        )
    }
}

/** 主按钮：渐变底 + 墨字（App 所有选中/确认态同一套规矩，白字压在浅青上只有 1.59:1 不能读） */
@Composable
private fun GradPill(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(99.dp))
            .then(
                if (enabled) Modifier.background(pal.grad())
                else Modifier.background(pal.glassHi)
            )
            .clickable(
                enabled = enabled,
                interactionSource = src,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) XY_INK else pal.mute,
            maxLines = 1
        )
    }
}

/** 次按钮：玻璃底、全圆角 */
@Composable
private fun SoftPill(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(42.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(if (enabled) pal.glassHi else pal.glass)
            .clickable(
                enabled = enabled,
                interactionSource = src,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) pal.dim else pal.mute.copy(alpha = .55f),
            maxLines = 1
        )
    }
}

/* ---------------- 消息列表 ---------------- */

@Composable
private fun ChatList(modifier: Modifier = Modifier) {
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
            EmptyState(
                "💬",
                "这里还没有人说话",
                "打个招呼吧。消息不在服务器留底，关掉就没了。"
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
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
    val mineBrush = remember(pal) { pal.grad() }

    Column(Modifier.fillMaxWidth().padding(top = if (showHead) 10.dp else 1.dp)) {
        if (showHead) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (m.mine) "我" else m.name,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.dim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stamp, fontSize = 10.5.sp, color = pal.mute, maxLines = 1)
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
        ) {
            Box(
                Modifier
                    .widthIn(max = 282.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 20.dp, topEnd = 20.dp,
                            bottomStart = if (m.mine) 20.dp else 6.dp,
                            bottomEnd = if (m.mine) 6.dp else 20.dp
                        )
                    )
                    .then(
                        if (m.mine) Modifier.background(mineBrush)
                        else Modifier.background(pal.glass)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    m.text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    fontWeight = if (m.mine) FontWeight.Medium else FontWeight.Normal,
                    color = if (m.mine) XY_INK else pal.text
                )
            }
        }
    }
}

/* ---------------- 收起来的小药丸（跟底部 dock 同款） ---------------- */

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
            .height(46.dp)
            .clip(RoundedCornerShape(99.dp))
            /* 跟 BottomDock 同一颗药丸：bgSoft 94% + 无描边无投影 */
            .background(pal.bgSoft.copy(alpha = .94f))
            .then(pressNoRipple(onClick))
            .padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(pal.grad()),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.ChatBubbleOutline, "聊天", tint = XY_INK, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(
            if (ChatHub.room.value == ChatHub.LOBBY) "公共大厅" else "聊天室",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = pal.text,
            maxLines = 1
        )
        Spacer(Modifier.width(7.dp))
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (ChatHub.state.value == "open") StatusOk else StatusWait)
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
    val canGo = draft.trim().isNotEmpty()
    val src = remember { MutableInteractionSource() }
    /* 不自动要焦点：一进来就顶起键盘，会把整页顶掉半截。用户点输入框再弹。 */

    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 26.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Eyebrow("CHAT · 聊天室")
            Spacer(Modifier.height(14.dp))
            Text(
                "取个名字",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em,
                color = pal.text,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "不用注册，取个名字就能进公共大厅。\n所有人都能看到里面的话。",
                fontSize = 13.5.sp,
                lineHeight = 22.sp,
                color = pal.dim,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(pal.glass)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) Text("比如 小宝", fontSize = 15.sp, color = pal.mute)
                BasicTextField(
                    value = draft,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = TextStyle(color = pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(pal.inkA1),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onGo() }),
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .then(
                        if (canGo) Modifier.background(pal.grad())
                        else Modifier.background(pal.glassHi)
                    )
                    .clickable(
                        enabled = canGo,
                        interactionSource = src,
                        indication = null,
                        onClick = onGo
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "进入公共大厅",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (canGo) XY_INK else pal.mute
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "想单独聊？进去之后点右上角「房间」，可以开新房间或输入房间码。",
                fontSize = 11.5.sp,
                lineHeight = 18.sp,
                color = pal.mute,
                textAlign = TextAlign.Center
            )
        }
    }
}

/* ---------------- 输入条 ---------------- */

@Composable
private fun ChatInput(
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
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(pal.glass)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (txt.isEmpty()) Text(hint, fontSize = 14.sp, color = pal.mute, maxLines = 1)
            BasicTextField(
                value = txt,
                onValueChange = { if (it.length <= 800) txt = it },
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 14.sp),
                cursorBrush = SolidColor(pal.inkA1),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { fire() }),
                /* 铺满整条：不然只有一条文字高能点，点在上下留白上会漏给外层的「点空白收键盘」 */
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.width(10.dp))
        val canSend = txt.trim().isNotEmpty() && enabled
        val src = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .then(
                    if (canSend) Modifier.background(pal.grad())
                    else Modifier.background(pal.glassHi)
                )
                .clickable(
                    enabled = canSend,
                    interactionSource = src,
                    indication = null,
                    onClick = { fire() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Send, "发送",
                tint = if (canSend) XY_INK else pal.mute,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
