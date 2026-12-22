package xyz.yihaozhan.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.Todos

/**
 * App 3.0：快速记录弹窗。
 *
 * 三个入口都会到这儿：长按图标的「快速记录」、桌面「快捷记录」小组件的「＋ 记一条」、
 * 以及 intent extra `page=quick`。输入一句话后一键存进收集箱 / 灵感随记 / 待办，
 * 全部只写本机存储（随后由 SpaceStore 自动镜像进 Room）。
 */
@Composable
fun QuickCaptureDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pal = LocalXyPal.current
    val local = remember { Local.of(ctx) }
    val todos = remember { Todos.of(ctx) }
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { onClose() }

    fun finish(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        onClose()
    }

    Dialog(onDismissRequest = onClose) {
        /* Dialog 是独立窗口，背后没有极光背景；CardBox 的半透明玻璃底会透出下面的页面，
           所以外面再垫一层不透明的主题底色 + 圆角 */
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(pal.bg)
        ) {
        CardBox(
            modifier = Modifier.fillMaxWidth(),
            padding = PaddingValues(16.dp),
            glass = false
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "⚡ 快速记录",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.text,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "取消",
                        fontSize = 12.5.sp,
                        color = pal.dim,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onClose() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(pal.glassHi)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (text.isEmpty()) {
                        Text("现在想到什么？一句话就行", fontSize = 13.5.sp, color = pal.mute)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(2000) },
                        textStyle = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, color = pal.text),
                        cursorBrush = SolidColor(pal.inkA1),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 140.dp)
                            .focusRequester(focus)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text("存哪儿都只留在本机，不联网、不上传。", fontSize = 11.sp, color = pal.mute)
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickBtn("收集箱", true, enabled = text.isNotBlank()) {
                        if (local.addInbox(text)) finish("已收进「待整理」")
                    }
                    QuickBtn("随记", false, enabled = text.isNotBlank()) {
                        if (local.addIdea(text)) finish("已记成随记")
                    }
                    QuickBtn("待办", false, enabled = text.isNotBlank()) {
                        if (todos.add(text) != null) finish("已加到待办")
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun QuickBtn(text: String, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (primary) pal.inkA1.copy(alpha = if (enabled) 1f else 0.35f)
                else pal.glassHi.copy(alpha = if (enabled) 1f else 0.4f)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            fontSize = 12.5.sp,
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal,
            color = if (primary) pal.bg else if (enabled) pal.text else pal.mute
        )
    }
}
