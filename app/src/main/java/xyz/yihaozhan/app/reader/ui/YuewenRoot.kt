package xyz.yihaozhan.app.reader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import xyz.yihaozhan.app.YiApp
import xyz.yihaozhan.app.reader.ui.theme.YuewenTheme
import xyz.yihaozhan.app.ui.XyPal

/**
 * 阅闻在壹号栈 App 里的「外壳」。
 *
 * 只干两件事：
 *  1. **把配色换成壹号栈那一套** —— 阅闻原本自带 8 套配色 + 自定义色相，
 *     搬进来之后统一由壹号栈的 XyPal（站点 CSS 那套变量）驱动，
 *     这样两个模块的底、卡片、字号、强调色是同一个调子，不会「点进去像换了个 App」。
 *  2. 把阅闻自己的字号设置（小 / 标准 / 大）继续生效 —— 那是阅读器的核心功能，不该被统一掉。
 *
 * 为什么用 Material3 的 ColorScheme 而不是把阅闻的界面逐行改掉：
 * 阅闻的 94 个文件全部走 `MaterialTheme.colorScheme.*`，只在这一层换色板，
 * 下面所有页面（首页 / 闻件 / 阅源 / 设置 / 详情）就一起跟着变了。
 */
@Composable
fun YuewenRoot(
    pal: XyPal,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as? YiApp

    /* 阅读器自己的字号档位（小 0.9 / 标准 1 / 大 1.15），沿用阅闻的设置 */
    val font by (app?.settingsRepository?.fontFlow
        ?: kotlinx.coroutines.flow.flowOf(""))
        .collectAsState(initial = "")
    val scale = when (font) {
        "small" -> 0.9f
        "large" -> 1.15f
        else -> 1f
    }

    YuewenTheme(
        darkTheme = dark,
        fontScale = scale,
        scheme = xyMaterialScheme(pal)
    ) {
        Box(modifier.fillMaxSize()) {
            MainScreen()
        }
    }
}

/**
 * 把壹号栈的 [XyPal] 翻译成 Material3 的 [ColorScheme]。
 *
 * 对应关系（都照着站点 CSS 变量的本意来）：
 *  - 底的层次：background = --bg，surface = --bg，卡片 = --glass 系列（surfaceContainer*）；
 *  - 字：onSurface = --text，次要 = --text-dim，再次 = --text-mute；
 *  - 强调：primary = --ink-a1（压深过、能当文字用的那档），secondary/tertiary = a2/a3；
 *  - 分隔线：outlineVariant = XyPal.outline（站点那套是「不用描边」，这里只留极淡一条）。
 *
 * ⚠️ 别把 primary 设成 XyPal.a1（那档是「光」，给渐变用）。站点那条铁律：
 * a1 当文字只有 2.2:1，等于隐形，文字一律用 inkA1。
 */
private fun xyMaterialScheme(p: XyPal): ColorScheme {
    val base = if (p.dark) darkColorScheme() else lightColorScheme()
    val onAccent = if (p.dark) Color(0xFF07101F) else Color.White
    return base.copy(
        primary = p.inkA1,
        onPrimary = onAccent,
        primaryContainer = p.glassHi,
        onPrimaryContainer = p.text,

        secondary = p.inkA2,
        onSecondary = onAccent,
        secondaryContainer = p.glass2,
        onSecondaryContainer = p.text,

        tertiary = p.inkA3,
        onTertiary = onAccent,
        tertiaryContainer = p.glass2,
        onTertiaryContainer = p.text,

        background = p.bg,
        onBackground = p.text,
        surface = p.bg,
        onSurface = p.text,
        surfaceVariant = p.glass,
        onSurfaceVariant = p.dim,
        surfaceTint = p.inkA1,

        /* M3 1.3 起的层级底色：卡片 / 弹层都用玻璃那几档，不用纯白 */
        surfaceDim = p.bgSoft,
        surfaceBright = p.glassHi,
        surfaceContainerLowest = p.bg,
        surfaceContainerLow = p.glass,
        surfaceContainer = p.glass,
        surfaceContainerHigh = p.glass2,
        surfaceContainerHighest = p.glassHi,

        outline = p.mute,
        outlineVariant = p.outline,

        inverseSurface = p.text,
        inverseOnSurface = p.bg,
        inversePrimary = p.a1,

        scrim = Color(0x99000000)
    )
}
