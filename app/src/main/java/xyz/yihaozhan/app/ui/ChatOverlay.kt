package xyz.yihaozhan.app.ui

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.yihaozhan.app.chat.ChatHub
import xyz.yihaozhan.app.chat.ChatMsg

/**
 * App 内置聊天窗（2.9.15）
 *
 * 跟网页端那个右下角浮窗是同一个东西，只是这里用原生 Compose 画：
 *  - 点顶栏那颗气泡 → 右下角浮出聊天窗，**不跳页**，翻页也不消失
 *  - 左上 ✚ 放大 / 还原；右上 — 收成小胶囊；✕ 关闭并断开
 *  - 收成胶囊时别人说话会冒红角标，并轻弹一下
 *
 * 消息不落任何存储：`ChatHub.msgs` 是唯一副本，关掉就没了。
 */

private val ChatShape = RoundedCornerShape(20.dp)
private val CapsuleShape = RoundedCornerShape(14.dp)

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
    if (!open) return
    val pal = LocalXyPal.current
    val ctx = LocalContext.current

    /* 名字没填过：先要个名字，别用「匿名」凑合 —— 大厅里全是匿名就分不清谁是谁 */
    var needName by remember { mutableStateOf(ChatHub.name.value.isBlank()) }
    var draft by remember { mutableStateOf(ChatHub.name.value) }

    LaunchedEffect(open, min) {
        ChatHub.minimized.value = min
        if (open && !min) ChatHub.unread.value = 0
    }

    /* 返回键：展开 → 收成胶囊；胶囊 → 关闭。优先于外层那个「退页面」 */
    BackHandler(enabled = !min) { onMinimize() }
    BackHandler(enabled = min) { onClose() }

    Box(
        Modifier
            .fillMaxSize()
            /* 从顶栏下面开始铺：放大态本来会顶到品牌那一行，压住聊天 / 刷新 / 时钟 / 主题
               那排图标。留 56dp，浮窗再大也不碰顶栏。 */
            .padding(top = 56.dp)
            /* 键盘弹出来时整块往上让，不然输入框被盖住 */
            .imePadding()
    ) {
        if (min) {
            MiniCapsule(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 16.dp),
                onClick = onRestore
            )
            return@Box
        }

        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 12.dp)
                .fillMaxWidth(if (zoom) 0.98f else 0.92f)
                .widthIn(max = if (zoom) 720.dp else 392.dp)
                .fillMaxHeight(if (zoom) 0.95f else 0.8f)
                .heightIn(max = 780.dp, min = 300.dp)
                .shadow(
                    elevation = 26.dp,
                    shape = ChatShape,
                    ambientColor = Color.Black.copy(alpha = .35f),
                    spotColor = Color.Black.copy(alpha = .45f)
                )
                .clip(ChatShape)
                .background(if (pal.dark) Color(0xFF0B0F1A) else Color(0xFFF7F9FF))
                .border(1.dp, pal.outline, ChatShape)
        ) {
            ChatHead(zoom = zoom, onZoomChange = onZoomChange, onMinimize = onMinimize, onClose = onClose,
                onRename = { draft = ChatHub.name.value; needName = true })

            if (needName) {
                NameGate(
                    draft = draft,
                    onChange = { draft = it.take(16) },
                    onGo = {
                        val n = draft.trim()
                        if (n.isNotEmpty()) {
                            ChatHub.saveName(ctx, n)
                            ChatHub.join(ChatHub.LOBBY, n)
                            needName = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                return@Column
            }

            ChatList(Modifier.weight(1f))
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

/* ---------------- 头部：放大 / 标题+状态 / 昵称 / 收起 / 关闭 ---------------- */

@Composable
private fun ChatHead(
    zoom: Boolean,
    onZoomChange: (Boolean) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onRename: () -> Unit
) {
    val pal = LocalXyPal.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(pal.glass2.copy(alpha = if (pal.dark) .55f else .75f))
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HeadIcon(
            icon = if (zoom) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
            label = if (zoom) "还原" else "放大",
            tint = pal.dim
        ) { onZoomChange(!zoom) }

        Column(Modifier.weight(1f).padding(horizontal = 2.dp)) {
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

        Text(
            ChatHub.name.value.ifBlank { "改名字" },
            fontSize = 11.sp,
            color = pal.inkA1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = 68.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(pal.glassHi.copy(alpha = .7f))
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

/* ---------------- 消息列表 ---------------- */

@Composable
private fun ChatList(modifier: Modifier = Modifier) {
    val pal = LocalXyPal.current
    val listState = rememberLazyListState()

    LaunchedEffect(ChatHub.msgs.size) {
        if (ChatHub.msgs.isNotEmpty()) listState.animateScrollToItem(ChatHub.msgs.size - 1)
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

    Column(Modifier.fillMaxWidth().padding(top = if (showHead) 8.dp else 1.dp)) {
        if (showHead) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start
            ) {
                Text(
                    (if (m.mine) "我" else m.name) + "  " + DateFormat.format("HH:mm", m.at),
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
                        if (m.mine) pal.grad()
                        else Brush.linearGradient(listOf(pal.glassHi, pal.glassHi))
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
    val pop = remember { Animatable(1f) }

    /* 有人在胶囊态说话：轻弹一下，眼睛能瞟到 */
    LaunchedEffect(n) {
        if (n > 0) {
            pop.snapTo(1.05f)
            pop.animateTo(1f, animationSpec = tween(260))
        }
    }

    Row(
        modifier
            .scale(pop.value)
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
                .clip(RoundedCornerShape(12.dp))
                .background(pal.glass)
                .border(1.dp, pal.outline, RoundedCornerShape(12.dp))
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
                .clip(RoundedCornerShape(12.dp))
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
    }
}

/* ---------------- 输入行 ---------------- */

@Composable
private fun ChatInput(enabled: Boolean, hint: String, onSend: (String) -> Boolean) {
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
            .background(pal.glass2.copy(alpha = if (pal.dark) .55f else .7f))
            .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (pal.dark) Color(0xFF141A2A) else Color.White.copy(alpha = .72f))
                .border(1.dp, pal.outline, RoundedCornerShape(12.dp))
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
                .clip(RoundedCornerShape(12.dp))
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
