package xyz.yihaozhan.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/* ============================================================================
   摇骰子 · KTV 骰盅（App 原生版，2.9.24）

   网页版在 assets/tools/dice.html，这里是它的 Compose Canvas 移植：
   同一套等距骰子几何、同一套盅的比例、同一套规则（1 点万能 / 叫 1 转斋 /
   豹子 > 顺子 > 四条 > 葫芦 > 三条 > 两对 > 一对 > 散牌）。

   三条跟赛博抽烟一样的实现规矩：
     1. 动画不靠重组：帧循环里只改普通字段，然后 tick++；tick 只在 Canvas
        的绘制 lambda 里被读 → 只重画，不重排整棵树。
     2. 会变的文字（叫法、结果、按钮）走 version++，由 UI 层读。
     3. 绘制函数写成 DrawScope.扩展函数，坐标是「scale(density) 之后的
        网页 css px」—— 位置不乘 density，字号要除以 density。
   ========================================================================= */

private const val N_LIAR = 5
private const val NAME_MAX = 8

/* ------------------------------------------------------------------ 点数布局 */

private val PIPS: List<List<Pair<Int, Int>>> = listOf(
    listOf(0 to 0),
    listOf(-1 to -1, 1 to 1),
    listOf(-1 to -1, 0 to 0, 1 to 1),
    listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1),
    listOf(-1 to -1, 1 to -1, 0 to 0, -1 to 1, 1 to 1),
    listOf(-1 to -1, -1 to 0, -1 to 1, 1 to -1, 1 to 0, 1 to 1)
)

/** 24 种朝向里取「所有合法三面」：两面之和不能是 7（对面），三面互不相同 */
private val ORIENTS: List<IntArray> = run {
    val out = ArrayList<IntArray>()
    for (top in 1..6) for (l in 1..6) for (r in 1..6) {
        if (l == top || r == top || r == l) continue
        if (top + l == 7 || top + r == 7 || l + r == 7) continue
        out.add(intArrayOf(top, l, r))
    }
    out
}

private fun orientOf(v: Int, rnd: Random): IntArray =
    ORIENTS.filter { it[0] == v }.let { it[rnd.nextInt(it.size)] }

/* ------------------------------------------------------------------ 配色 */

private class DCol(dark: Boolean) {
    /* 骰子三面跟网页版 THEME 一一对齐 —— 两端点开同一款骰子要一模一样 */
    val faceTop = if (dark) Color(0xFFF6F8FD) else Color(0xFFFFFFFF)
    val faceL = if (dark) Color(0xFFD8E0F0) else Color(0xFFE2E9F8)
    val faceR = if (dark) Color(0xFFBCC7DE) else Color(0xFFB7C4DD)
    val edge = if (dark) Color(0x8CFFFFFF) else Color(0x8C6C82B2)
    val edgeSoft = if (dark) Color(0x26FFFFFF) else Color(0x426C82B2)
    val faceShade = if (dark) Color(0x1C080C18) else Color(0x24283C6E)
    /* 点数：真骰子只有 1、4 是红漆；三段色做「钻进去的坑」，亮头在下内壁 */
    val pipLo = if (dark) Color(0xFF46516A) else Color(0xFF4D586F)
    val pipMid = if (dark) Color(0xFF1A2130) else Color(0xFF1C2230)
    val pipDeep = Color(0xFF04060C)
    val pipRedLo = Color(0xFFE23A34)
    val pipRedMid = Color(0xFFB8151F)
    val pipRedDeep = Color(0xFF5D060C)
    val pipBevelHi = if (dark) Color(0xD9FFFFFF) else Color(0xEBFFFFFF)
    val pipAo = if (dark) Color(0x6B060A14) else Color(0x662E3C60)
    val accent = if (dark) Color(0x947C9CFF) else Color(0x754868DC)
    val accentSoft = if (dark) Color(0x297C9CFF) else Color(0x244868DC)
    val shadow = if (dark) Color(0x8C000000) else Color(0x3D1E2C50)
    val label = if (dark) Color(0xF5CBD3E4) else Color(0xEB4E5878)
    /* 盅外面的名字牌：再加上一块半透明底，压到什么地方都读得清 */
    val labelBg = if (dark) Color(0xB30A0D14) else Color(0xD1FAFCFF)
    val labelLine = if (dark) Color(0x21FFFFFF) else Color(0x42788CBE)
    val labelOn = if (dark) Color(0xFF9FB4FF) else Color(0xFF3F63D8)

    val cup0 = if (dark) Color(0xFF070A12) else Color(0xFF39445F)
    val cup1 = if (dark) Color(0xFF1C2334) else Color(0xFF4A577A)
    val cup2 = if (dark) Color(0xFF2C3652) else Color(0xFF63739B)
    val cup3 = if (dark) Color(0xFF141A28) else Color(0xFF414D6B)
    val cupTop = if (dark) Color(0xFF101725) else Color(0xFF53638A)
    val cupLine = if (dark) Color(0x387C9CFF) else Color(0x8CFFFFFF)

    val table0 = if (dark) Color(0x80202840) else Color(0xCCFFFFFF)
    val table1 = if (dark) Color(0x57101523) else Color(0x6BE2E9F7)
}


/* ------------------------------------------------------------------ 音效 */

/**
 * 骰子的声音全是合成的，不带资源文件：
 *   shake  摇盅 1.05s —— 底噪摩擦 + 十几下撞击
 *   open   开盅 —— 一声闷响 + 三下骰子落桌
 *   clack  单下 —— AI 叫点时的轻碰
 *
 * 为什么要预生成：AudioTrack 在 MODE_STATIC 下可以 reloadStaticData() 重放，
 * 这样每次播不用重新建轨（建一次十几毫秒，摇盅那一下就会慢半拍）。
 */
private class DiceAudio {
    private val sr = 44100
    private val cache = HashMap<Int, AudioTrack>()
    private val rng = java.util.Random(20261213L)

    val shakeBuf: ShortArray by lazy { buildShake() }
    val openBuf: ShortArray by lazy { buildOpen() }
    val clackBuf: ShortArray by lazy { buildClack(0.16f, 2100f, 0.9f) }

    private fun biquadBand(buf: FloatArray, f0: Float, q: Float) {
        val w0 = 2.0 * Math.PI * f0 / sr
        val alpha = Math.sin(w0) / (2 * q)
        val a0 = 1 + alpha
        val b0 = (alpha / a0).toFloat()
        val b2 = (-alpha / a0).toFloat()
        val a1 = (-2 * Math.cos(w0) / a0).toFloat()
        val a2 = ((1 - alpha) / a0).toFloat()
        var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f
        for (i in buf.indices) {
            val x = buf[i]
            val y = b0 * x + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x
            y2 = y1; y1 = y
            buf[i] = y
        }
    }

    /** 软限幅：比直接 coerceIn 少一层数字味，撞得越狠越像真东西 */
    private fun toShort(mix: FloatArray, gain: Float): ShortArray {
        val out = ShortArray(mix.size)
        for (i in mix.indices) {
            val x = mix[i] * gain
            val y = x / (1f + abs(x)) * 1.45f
            out[i] = (y.coerceIn(-1f, 1f) * 32000f).toInt().toShort()
        }
        return out
    }

    private fun buildClack(dur: Float, freq: Float, amp: Float): ShortArray {
        val n = (sr * dur).toInt()
        val f = FloatArray(n)
        for (i in 0 until n) f[i] = (rng.nextFloat() * 2f - 1f)
        biquadBand(f, freq, 2.0f)
        val mix = FloatArray(n)
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = Math.exp((-t * 46.0)).toFloat()
            /* 低频那一下「笃」：没有它，声音是纸片 */
            val bf = 195f * Math.exp((-t * 14.0)).toFloat() + 68f
            ph += 2.0 * PI * bf / sr
            val body = Math.sin(ph).toFloat() * Math.exp((-t * 28.0)).toFloat() * 0.62f
            mix[i] = f[i] * env * amp + body * amp
        }
        return toShort(mix, 12000f)
    }

    private fun buildShake(): ShortArray {
        val dur = 1.05f
        val n = (sr * dur).toInt()
        val mix = FloatArray(n)

        fun envAt(t: Float): Float = when {
            t < 0.05f -> t / 0.05f
            t > 0.85f -> ((1.05f - t) / 0.20f).coerceIn(0f, 1f)
            else -> 1f
        }

        /* 闷滚：低通白噪 */
        var lp = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            lp += (rng.nextFloat() * 2f - 1f - lp) * 0.06f
            mix[i] += lp * 1.05f * envAt(t)
        }

        /* 哗啦：带通噪声再乘一个 13.5Hz 的搓音，像骰子在盅里翻 */
        val rattle = FloatArray(n) { rng.nextFloat() * 2f - 1f }
        biquadBand(rattle, 2300f, 0.9f)
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val lfo = 0.55f + 0.45f * sin(2.0 * PI * 13.5 * t).toFloat()
            mix[i] += rattle[i] * envAt(t) * lfo * 1.55f
        }

        /* 十几下撞击，越往后越稀 */
        var t = 0.02f
        while (t < 0.92f) {
            val startIdx = (t * sr).toInt()
            val freq = 1100f + rng.nextFloat() * 2100f
            val amp = (0.3f + rng.nextFloat() * 0.8f * (1f - t / 1.2f)) * 1.35f
            val len = (sr * 0.09f).toInt()
            val burst = FloatArray(len) { rng.nextFloat() * 2f - 1f }
            biquadBand(burst, freq, 2.4f)
            for (i in 0 until len) {
                val idx = startIdx + i
                if (idx >= n) break
                val et = i.toFloat() / sr
                mix[idx] += burst[i] * Math.exp((-et * 46.0)).toFloat() * amp
            }
            t += 0.032f + rng.nextFloat() * 0.070f + (t / 1.0f) * 0.028f
        }

        return toShort(mix, 13500f)
    }

    private fun buildOpen(): ShortArray {
        val n = (sr * 0.48f).toInt()
        val mix = FloatArray(n)

        /* 提盅的一口气 */
        val swoosh = FloatArray(n) { rng.nextFloat() * 2f - 1f }
        biquadBand(swoosh, 1500f, 1.0f)
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val env = if (t < 0.13f) (t / 0.13f) else Math.exp((-(t - 0.13f) * 16.0)).toFloat()
            mix[i] += swoosh[i] * env * 0.85f
        }

        /* 闷响：低频正弦快速下滑 */
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / sr
            val f = 165f * Math.exp((-t * 5.5)).toFloat() + 56f
            phase += 2.0 * PI * f / sr
            val env = Math.exp((-t * 9.0)).toFloat()
            mix[i] += Math.sin(phase).toFloat() * env * 0.9f
        }

        /* 五下骰子落桌 */
        val offs = floatArrayOf(0.065f, 0.108f, 0.152f, 0.196f, 0.242f)
        for (o in offs) {
            val startIdx = (o * sr).toInt()
            val freq = 1250f + rng.nextFloat() * 1600f
            val len = (sr * 0.09f).toInt()
            val burst = FloatArray(len) { rng.nextFloat() * 2f - 1f }
            biquadBand(burst, freq, 2.2f)
            for (i in 0 until len) {
                val idx = startIdx + i
                if (idx >= n) break
                val et = i.toFloat() / sr
                mix[idx] += burst[i] * Math.exp((-et * 46.0)).toFloat() * 0.78f
            }
        }
        return toShort(mix, 15000f)
    }

    private fun trackFor(buf: ShortArray): AudioTrack? {
        cache[buf.size]?.let { return it }
        return try {
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buf.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            t.write(buf, 0, buf.size)
            t.setVolume(1f)
            cache[buf.size] = t
            t
        } catch (e: Exception) {
            null
        }
    }

    fun play(buf: ShortArray) {
        val t = trackFor(buf) ?: return
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (e: Exception) {
        }
    }

    fun release() {
        for (t in cache.values) {
            try { t.stop() } catch (e: Exception) {}
            try { t.release() } catch (e: Exception) {}
        }
        cache.clear()
    }
}

/* ------------------------------------------------------------------ 玩家 */

private class DPlayer(var name: String) {
    val dice = IntArray(N_LIAR)
    var n = 0
    val orient = Array(N_LIAR) { intArrayOf(1, 2, 3) }
    var score = 0
    var ready = false
}

/* ------------------------------------------------------------------ 状态机 */

private class DiceGame {

    var mode = "liar"          /* liar | poker | free */
    var vs = "ai"              /* ai | duo */
    var phase = "idle"         /* idle | shake | bid | reveal */
    var turn = 0

    val players = arrayOf(DPlayer("玩家 A"), DPlayer("玩家 B"))

    var bidN = 0
    var bidV = 0
    var bidBy = -1
    /** 这一口叫点算不算斋 —— 记在叫点上，别事后读全局 zhai */
    var bidZhai = false
    var zhai = false

    val lift = FloatArray(2)
    var shakeT = 0f
    var shakeWhich = -1
    var clackAt = 0f
    val bounce = FloatArray(2)

    var resultText = ""
    var resultWin = -1
    var resultTotal = 0
    var resultBidN = 0
    var resultBidV = 0
    var resultBrk = ""
    var resultHandA = ""
    var resultHandB = ""

    var freeN = 5
    val freeDice = IntArray(6)
    var freeCount = 0
    val freeX = FloatArray(6)
    val freeY = FloatArray(6)
    val freeOrient = Array(6) { intArrayOf(1, 2, 3) }

    var shakeFirst = 0

    /* UI 侧：version 是 Compose 状态 —— touch() 才会真的把界面刷一遍 */
    var version by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    var sheet = ""             /* "" | "bid" | "rules" */
    var bidSelN = 1
    var bidSelV = 2
    var veilText = ""
    var veilDesc = ""
    var veilNext: (() -> Unit)? = null

    /* 尺寸（css px） */
    var W = 360f
    var H = 620f
    var S = 40f
    var rowA = 140f
    var rowB = 400f
    var tableRX = 200f
    var tableRY = 220f

    /** AI 出价前的思考计时（帧循环里累加） */
    var aiWait = 0f

    /** 声音回调："shake" / "open" / "clack" */
    var onSound: ((String) -> Unit)? = null

    private val rnd = Random(System.currentTimeMillis())

    init {
        /* 人机模式下第二个玩家直接叫 AI，别在盅下面写「玩家 B」 */
        players[1].name = if (vs == "ai") "AI" else "玩家 B"
    }

    fun touch() { version++ }

    /** 打开叫点面板：默认就给一个「比上家大」的组合，别让人一进来就看见红字 */
    fun openBid() {
        if (bidN > 0) {
            bidSelN = bidN
            if (bidV < 6) bidSelV = bidV + 1
            else { bidSelN = min(10, bidN + 1); bidSelV = 2 }
        } else {
            bidSelN = 1; bidSelV = 2
        }
        sheet = "bid"
        touch()
    }

    /** 改名字：三位都写进去，当前对手按 vs 取 */
    fun applyNames(a: String, other: String) {
        nameA = a
        if (vs == "ai") nameAI = other else nameB = other
        syncNames()
        touch()
    }

    fun otherName(): String = if (vs == "ai") nameAI else nameB

    fun resize(w: Float, h: Float) {
        W = w
        H = h
        layout()
        touch()
    }

    private fun layout() {
        val top = 64f
        val foot = 154f
        val avail = max(120f, H - top - foot)
        val rows = if (mode == "free") 1 else 2
        val byW = W * 0.86f / 8.2f
        val byH = (avail - 20f) / (if (rows == 2) 11.6f else 6.2f)
        S = min(byW, byH).coerceIn(18f, 54f)
        tableRX = W * 0.56f
        tableRY = avail * 0.46f
        if (rows == 2) {
            rowA = top + avail * 0.240f
            rowB = top + avail * 0.720f
        } else {
            rowA = top + avail * 0.32f
            rowB = top + avail * 0.66f
        }
    }

    /* ------------------------------------------------ 通用 */

    fun bidText(): String =
        if (bidN <= 0) "还没人叫" else "$bidN 个 $bidV"

    fun higherBid(n: Int, v: Int): Boolean =
        bidN <= 0 || n > bidN || (n == bidN && v > bidV)

    fun countFace(dice: IntArray, count: Int, v: Int, zhaiNow: Boolean): Int {
        var c = 0
        for (i in 0 until count) {
            if (dice[i] == v) c++
            else if (!zhaiNow && v != 1 && dice[i] == 1) c++
        }
        return c
    }

    /** 单颗算不算这口叫点 —— 口径必须和 countFace 一模一样，画面高亮才不会骗人 */
    fun countsAs(d: Int, v: Int, zhaiNow: Boolean): Boolean =
        d == v || (d == 1 && v != 1 && !zhaiNow)

    /** 开盅后：这一排里哪些计入了这口叫点（没开盅返回 null） */
    fun litMask(dice: IntArray, count: Int): BooleanArray? {
        if (phase != "reveal" || bidN <= 0) return null
        return BooleanArray(count) { countsAs(dice[it], bidV, bidZhai) }
    }

    private fun liftTarget(i: Int): Float {
        if (mode == "free") return 0f
        if (phase == "reveal") return 1f
        if (phase == "shake") return if (i == turn && players[i].ready) 1f else 0f
        if (phase == "bid") {
            if (vs == "ai") return if (i == 0) 1f else 0f
            return if (i == turn) 1f else 0f
        }
        return 0f
    }

    fun snapLift() {
        lift[0] = liftTarget(0)
        lift[1] = liftTarget(1)
        touch()
    }

    /** 下方这一排是谁（人机模式固定玩家，双人模式跟着手走） */
    fun bottomIdx(): Int = if (vs == "ai") 0 else turn

    /* ------------------------------------------------ 开局 */

    /* 自定义名字：存在 SharedPreferences 里（键 xingyu.dice.names.*），这里只做清洗 */
    var nameA = "玩家 A"
    var nameB = "玩家 B"
    var nameAI = "AI"

    fun cleanName(raw: String, fallback: String): String {
        val t = raw.replace(Regex("[\\r\\n\\t]"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return fallback
        return if (t.length > NAME_MAX) t.substring(0, NAME_MAX) else t
    }

    private fun syncNames() {
        players[0].name = cleanName(nameA, "玩家 A")
        players[1].name = if (vs == "ai") cleanName(nameAI, "AI") else cleanName(nameB, "玩家 B")
    }

    fun resetAll(keepScore: Boolean) {
        syncNames()
        phase = "idle"
        bidN = 0; bidV = 0; bidBy = -1; bidZhai = false
        zhai = false
        shakeT = 0f; shakeWhich = -1
        bounce[0] = 0f; bounce[1] = 0f
        resultText = ""; resultWin = -1; resultHandA = ""; resultHandB = ""
        for (p in players) {
            p.n = 0
            p.ready = false
            if (!keepScore) p.score = 0
        }
        if (mode == "free") {
            freeCount = 0
        } else if (vs == "duo") {
            turn = shakeFirst
            shakeFirst = 1 - shakeFirst
        } else {
            turn = 0
        }
        snapLift()
    }

    /* ------------------------------------------------ 摇 */

    fun shake(): Boolean {
        if (shakeT > 0f) return false
        val n = if (mode == "free") freeN else N_LIAR
        val dice = IntArray(n) { rnd.nextInt(1, 7) }
        if (mode == "free") {
            freeCount = n
            /* 撒成一小堆：按「排」铺 + 每排歪一点 + 单颗抖一下，别摆成一朵花瓣 */
            val cols = if (n <= 2) n else if (n <= 4) 2 else 3
            val rows = (n + cols - 1) / cols
            val gx = S * 2.05f
            val gy = S * 1.95f
            var k = 0
            for (r in 0 until rows) {
                val inRow = min(cols, n - r * cols)
                val skew = (rnd.nextFloat() - 0.5f) * 0.32f * gx
                for (c in 0 until inRow) {
                    freeDice[k] = dice[k]
                    freeOrient[k] = orientOf(dice[k], rnd)
                    freeX[k] = (c - (inRow - 1) / 2f) * gx + skew +
                        (rnd.nextFloat() - 0.5f) * 0.20f * S
                    freeY[k] = (r - (rows - 1) / 2f) * gy +
                        (rnd.nextFloat() - 0.5f) * 0.18f * S
                    k++
                }
            }
        } else {
            val p = players[turn]
            p.n = n
            for (i in 0 until n) {
                p.dice[i] = dice[i]
                p.orient[i] = orientOf(dice[i], rnd)
            }
        }
        shakeT = 1.02f
        shakeWhich = if (mode == "free") 0 else turn
        clackAt = 0f
        onSound?.invoke("shake")
        touch()
        return true
    }

    private fun onShakeEnd() {
        shakeWhich = -1
        if (mode != "free" || freeCount > 0) onSound?.invoke("open")
        if (mode == "free") {
            phase = "reveal"
            bounce[0] = 1f
            snapLift()
            return
        }
        players[turn].ready = true
        bounce[turn] = 1f
        if (mode == "liar") {
            if (vs == "ai") {
                val ai = players[1]
                ai.n = N_LIAR
                for (i in 0 until N_LIAR) {
                    ai.dice[i] = rnd.nextInt(1, 7)
                    ai.orient[i] = orientOf(ai.dice[i], rnd)
                }
                ai.ready = true
                phase = "bid"
                turn = 0
            } else if (players[0].ready && players[1].ready) {
                /* 谁最后摇完谁先叫 —— 手机就在他手上 */
                phase = "bid"
            }
        } else {
            if (vs == "ai") {
                val ai = players[1]
                ai.n = N_LIAR
                for (i in 0 until N_LIAR) {
                    ai.dice[i] = rnd.nextInt(1, 7)
                    ai.orient[i] = orientOf(ai.dice[i], rnd)
                }
                ai.ready = true
            }
        }
        snapLift()
    }

    /* ------------------------------------------------ 叫 / 开 */

    fun submitBid(n: Int, v: Int) {
        if (phase != "bid") return
        bidN = n; bidV = v; bidBy = turn
        bidZhai = zhai || v == 1
        if (v == 1) zhai = true
        sheet = ""
        nextTurn()
    }

    fun nextTurn() {
        if (vs == "ai") {
            turn = 1
            snapLift()
            return
        }
        val nxt = 1 - turn
        snapLift()
        veilText = "把手机交给 ${players[nxt].name}"
        veilDesc = "骰子已经扣好了。交到对方手上，由他自己点开。"
        veilNext = {
            veilText = ""
            turn = nxt
            snapLift()
        }
        touch()
    }

    fun open(): Boolean {
        if (phase != "bid" || bidN <= 0) return false
        val all = IntArray(N_LIAR * 2)
        for (i in 0 until N_LIAR) { all[i] = players[0].dice[i]; all[N_LIAR + i] = players[1].dice[i] }
        val total = countFace(all, all.size, bidV, bidZhai)
        val direct = all.count { it == bidV }
        val wild = if (bidV == 1 || bidZhai) 0 else all.count { it == 1 }
        val brk = when {
            bidV == 1 -> "$total 个 1"
            wild > 0 -> "$direct 个 $bidV + $wild 个万能 = $total"
            else -> "$direct 个 $bidV"
        }
        val ok = total >= bidN
        val winner = if (ok) bidBy else 1 - bidBy
        players[winner].score += 1
        phase = "reveal"
        resultWin = winner
        resultTotal = total
        resultBidN = bidN
        resultBidV = bidV
        resultBrk = brk + if (bidZhai) " · 斋" else ""
        resultText = if (ok) "实际 $total 个，够数 · ${players[winner].name} 赢"
        else "实际只有 $total 个 · ${players[winner].name} 赢"
        snapLift()
        return true
    }

    /* ------------------------------------------------ AI */

    private fun binomAtLeast(n: Int, p: Double, need: Int): Double {
        if (need <= 0) return 1.0
        if (need > n) return 0.0
        var sum = 0.0
        for (k in need..n) {
            var c = 1.0
            for (i in 0 until k) c = c * (n - i) / (i + 1)
            sum += c * p.pow(k) * (1 - p).pow(n - k)
        }
        return sum
    }

    private fun aiProb(n: Int, v: Int): Double {
        val zhaiNow = zhai || v == 1
        val p = if (v == 1 || zhaiNow) 1.0 / 6.0 else 2.0 / 6.0
        val mine = countFace(players[1].dice, players[1].n, v, zhaiNow)
        return binomAtLeast(N_LIAR, p, max(0, n - mine))
    }

    fun aiAct() {
        if (mode != "liar" || phase != "bid" || vs != "ai" || turn != 1) return
        val openAt = 0.28

        if (bidN <= 0) {
            /* 开局没人叫（正常走不到，留个兜底） */
            var bv = 2
            var bc = -1
            for (v in 2..6) {
                val c = countFace(players[1].dice, players[1].n, v, false)
                if (c > bc) { bc = c; bv = v }
            }
            var n = max(2, bc + 1)
            while (n > 2 && aiProb(n, bv) < 0.52) n--
            bidN = n; bidV = bv; bidBy = 1; bidZhai = zhai
            turn = 0
            snapLift()
            return
        }

        if (bidBy == 0 && aiProb(bidN, bidV) < openAt) {
            open()
            return
        }

        var bestN = -1
        var bestV = -1
        var n = 1
        loop@ while (n <= N_LIAR * 2) {
            for (v in 1..6) {
                if (!higherBid(n, v)) continue
                if (aiProb(n, v) >= 0.55) {
                    bestN = n; bestV = v
                    break@loop
                }
            }
            n++
        }

        if (bestN < 0) { open(); return }

        if (rnd.nextFloat() < 0.10f) {
            val altN = bestN + 1
            val altV = rnd.nextInt(2, 7)
            if (altN <= N_LIAR * 2 && higherBid(altN, altV)) { bestN = altN; bestV = altV }
        }

        bidN = bestN; bidV = bestV; bidBy = 1
        bidZhai = zhai || bestV == 1
        if (bestV == 1) zhai = true
        turn = 0
        onSound?.invoke("clack")
        snapLift()
    }

    /* ------------------------------------------------ 比大小 */

    fun handScore(dice: IntArray, count: Int): IntArray {
        val cnt = IntArray(7)
        for (i in 0 until count) cnt[dice[i]]++
        val group = ArrayList<Pair<Int, Int>>()   /* 点数 -> 张数，点数从大到小 */
        for (v in 6 downTo 1) if (cnt[v] > 0) group.add(v to cnt[v])

        fun byCount(c: Int): IntArray = group.filter { it.second == c }.map { it.first }.toIntArray()
        val counts = group.map { it.second }.sortedDescending()

        if (counts.isNotEmpty() && counts[0] == 5) return intArrayOf(8, byCount(5)[0])

        if (group.size == 5) {
            val u = group.map { it.first }.sorted().joinToString("")
            if (u == "23456") return intArrayOf(7, 2)
            if (u == "12345") return intArrayOf(7, 1)
        }
        if (counts.isNotEmpty() && counts[0] == 4) return intArrayOf(6, byCount(4)[0])
        if (counts.size >= 2 && counts[0] == 3 && counts[1] == 2) return intArrayOf(5, byCount(3)[0])
        if (counts.isNotEmpty() && counts[0] == 3) return intArrayOf(4, byCount(3)[0]) + byCount(1)
        if (counts.size >= 2 && counts[0] == 2 && counts[1] == 2) {
            val p = byCount(2)
            return intArrayOf(3, p[0], p[1]) + byCount(1)
        }
        if (counts.isNotEmpty() && counts[0] == 2) return intArrayOf(2, byCount(2)[0]) + byCount(1)
        return intArrayOf(1) + byCount(1)
    }

    private fun cmpScore(a: IntArray, b: IntArray): Int {
        val n = max(a.size, b.size)
        for (i in 0 until n) {
            val x = if (i < a.size) a[i] else 0
            val y = if (i < b.size) b[i] else 0
            if (x != y) return x - y
        }
        return 0
    }

    fun pokerReveal() {
        val s0 = handScore(players[0].dice, players[0].n)
        val s1 = handScore(players[1].dice, players[1].n)
        val c = cmpScore(s0, s1)
        val winner = if (c > 0) 0 else if (c < 0) 1 else -1
        if (winner >= 0) players[winner].score += 1
        phase = "reveal"
        resultWin = winner
        resultHandA = handName(s0[0])
        resultHandB = handName(s1[0])
        resultText = if (winner < 0) "同牌型 · 平局（${handName(s0[0])}）"
        else "${players[winner].name} 赢 · ${handName(if (winner == 0) s0[0] else s1[0])}"
        snapLift()
    }

    fun handName(level: Int): String = when (level) {
        8 -> "豹子"; 7 -> "顺子"; 6 -> "四条"; 5 -> "葫芦"
        4 -> "三条"; 3 -> "两对"; 2 -> "一对"; else -> "散牌"
    }

    /* ------------------------------------------------ 帧循环 */

    fun step(dt: Float) {
        if (shakeT > 0f) {
            shakeT -= dt
            clackAt -= dt
            if (clackAt <= 0f) {
                val p = (shakeT / 1.02f).coerceIn(0f, 1f)
                clackAt = 0.048f + (1f - p) * 0.075f
            }
            if (shakeT <= 0f) {
                shakeT = 0f
                onShakeEnd()
            }
        }
        for (i in 0..1) {
            val tg = liftTarget(i)
            if (abs(lift[i] - tg) > 0.0005f) {
                lift[i] += (tg - lift[i]) * min(1f, dt * 9.5f)
                if (abs(lift[i] - tg) <= 0.0005f) lift[i] = tg
            }
            if (bounce[i] > 0f) {
                bounce[i] -= dt * 4.4f
                if (bounce[i] < 0f) bounce[i] = 0f
            }
        }
        /* AI 想一会儿再动 —— 必须挂在帧循环里。
           用 LaunchedEffect(game.version) 会漏事：phase / turn 是普通字段，
           人类叫完点那一刻 version 没变，effect 不会重启，AI 就一直停在「在算…」。 */
        if (mode == "liar" && vs == "ai" && phase == "bid" && turn == 1) {
            aiWait += dt
            if (aiWait >= 0.86f) {
                aiWait = 0f
                aiAct()
                touch()
            }
        } else if (aiWait != 0f) {
            aiWait = 0f
        }
    }

    fun busyAnim(): Boolean {
        if (shakeT > 0f) return true
        for (i in 0..1) {
            if (abs(lift[i] - liftTarget(i)) > 0.001f) return true
            if (bounce[i] > 0f) return true
        }
        return false
    }
}

/* ------------------------------------------------------------------ 绘制：骰子 */

private fun dieGeom(cx: Float, cy: Float, s: Float): FloatArray {
    /* 返回 [Wd, Hd, D] */
    return floatArrayOf(s * 0.866f, s * 0.5f, s * 1.0f)
}

private fun facePoint(cx: Float, cy: Float, s: Float, which: Int, u: Float, v: Float): Offset {
    val g = dieGeom(cx, cy, s)
    val wd = g[0]; val hd = g[1]; val d = g[2]
    return when (which) {
        0 -> Offset(                                                /* 顶面：u/v 要耦合 */
            cx + (u - v) * wd * 0.5f,
            cy + (u + v) * hd * 0.5f
        )
        1 -> {                                                      /* 左壁：L→F 是 v，L→Lb 是 u */
            val lx = cx - wd; val ly = cy
            val fx = cx; val fy = cy + hd
            Offset(lx + (v + 1) / 2f * (fx - lx), ly + (v + 1) / 2f * (fy - ly) + (u + 1) / 2f * d)
        }
        else -> {                                                   /* 右壁：F→R 是 v */
            val fx = cx; val fy = cy + hd
            val rx = cx + wd; val ry = cy
            Offset(fx + (v + 1) / 2f * (rx - fx), fy + (v + 1) / 2f * (ry - fy) + (u + 1) / 2f * d)
        }
    }
}

private fun facePath(cx: Float, cy: Float, s: Float, which: Int): Path {
    val g = dieGeom(cx, cy, s)
    val wd = g[0]; val hd = g[1]; val d = g[2]
    val ux = cx; val uy = cy - hd
    val rx = cx + wd; val ry = cy
    val fx = cx; val fy = cy + hd
    val lx = cx - wd; val ly = cy
    val p = Path()
    when (which) {
        0 -> {
            p.moveTo(ux, uy); p.lineTo(rx, ry); p.lineTo(fx, fy); p.lineTo(lx, ly)
        }
        1 -> {
            p.moveTo(lx, ly); p.lineTo(fx, fy); p.lineTo(fx, fy + d); p.lineTo(lx, ly + d)
        }
        else -> {
            p.moveTo(fx, fy); p.lineTo(rx, ry); p.lineTo(rx, ry + d); p.lineTo(fx, fy + d)
        }
    }
    p.close()
    return p
}

private fun DrawScope.drawDie(
    cx: Float, cy: Float, s: Float, orient: IntArray, alpha: Float, col: DCol,
    glow: Boolean = false
) {
    if (alpha <= 0.004f) return
    val g = dieGeom(cx, cy, s)
    val wd = g[0]; val hd = g[1]; val d = g[2]

    /* 开盅后「算进这口叫点」的骰子，底下垫一圈强调光 */
    if (glow) {
        val gy = cy + hd * 0.55f
        drawOval(
            brush = Brush.radialGradient(
                listOf(col.accent, col.accentSoft, Color.Transparent),
                center = Offset(cx, gy),
                radius = s * 1.78f
            ),
            topLeft = Offset(cx - s * 1.70f, gy - s * 1.48f),
            size = Size(s * 3.40f, s * 2.96f),
            alpha = alpha
        )
    }

    /* 接触阴影 */
    val sy = cy + hd + d * 0.90f
    drawOval(
        brush = Brush.radialGradient(
            listOf(col.shadow, Color.Transparent),
            center = Offset(cx, sy),
            radius = s * 1.06f
        ),
        topLeft = Offset(cx - s * 0.95f, sy - s * 0.30f),
        size = Size(s * 1.90f, s * 0.60f),
        alpha = alpha
    )

    /* 左壁 */
    drawPath(
        facePath(cx, cy, s, 1),
        brush = Brush.linearGradient(
            listOf(col.faceL, col.faceR),
            start = Offset(cx - wd, cy), end = Offset(cx - wd, cy + d)
        ),
        alpha = alpha
    )
    /* 右壁 + 压暗 */
    drawPath(
        facePath(cx, cy, s, 2),
        brush = Brush.linearGradient(
            listOf(col.faceR, col.faceR),
            start = Offset(cx, cy + hd), end = Offset(cx + wd, cy)
        ),
        alpha = alpha
    )
    drawPath(facePath(cx, cy, s, 2), color = col.faceShade, alpha = alpha)

    /* 顶面 */
    drawPath(
        facePath(cx, cy, s, 0),
        brush = Brush.linearGradient(
            listOf(col.faceTop, col.faceTop, col.faceL),
            start = Offset(cx - wd, cy), end = Offset(cx + wd, cy)
        ),
        alpha = alpha
    )

    /* 棱 */
    val edgeW = max(0.6f, s * 0.015f)
    drawLine(col.edge, Offset(cx - wd, cy), Offset(cx, cy - hd), edgeW, StrokeCap.Round, alpha = alpha)
    drawLine(col.edge, Offset(cx, cy - hd), Offset(cx + wd, cy), edgeW, StrokeCap.Round, alpha = alpha)
    drawLine(col.edgeSoft, Offset(cx - wd, cy), Offset(cx, cy + hd), edgeW * 0.8f, StrokeCap.Round, alpha = alpha)
    drawLine(col.edgeSoft, Offset(cx, cy + hd), Offset(cx + wd, cy), edgeW * 0.8f, StrokeCap.Round, alpha = alpha)

    /* 点数 */
    val faces = intArrayOf(0, 1, 2)
    val vals = intArrayOf(orient[0], orient[1], orient[2])
    val pipR = max(1.2f, s * 0.086f)
    for (fi in 0..2) {
        val list = PIPS[(vals[fi] - 1).coerceIn(0, 5)]
        /* 真骰子只有 1 点和 4 点是红漆 */
        val red = vals[fi] == 1 || vals[fi] == 4
        /* 顶面在等距投影下是压扁的菱形，圆点得跟着扁 */
        val ky = if (faces[fi] == 0) 0.62f else 1f
        for (pip in list) {
            val pt = facePoint(cx, cy, s, faces[fi], pip.first * 0.52f, pip.second * 0.52f)
            drawPip(pt.x, pt.y, pipR, ky, red, alpha, col)
        }
    }
}

/**
 * 一个点：真骰子的点是「钻」进去的圆坑 ——
 * 坑底整体压深、下内壁一条柔亮带（光从上打）、下坑沿一道白瓷似的细亮边，
 * 上内壁压暗。千万别做成中心发亮的球，那样看着是凸出来的。
 * ky 负责等距压扁。
 */
private fun DrawScope.drawPip(
    px: Float, py: Float, r: Float, ky: Float, red: Boolean, alpha: Float, col: DCol
) {
    val lo = if (red) col.pipRedLo else col.pipLo
    val mid = if (red) col.pipRedMid else col.pipMid
    val deep = if (red) col.pipRedDeep else col.pipDeep

    scale(1f, ky, Offset(px, py)) {
        /* 坑底：几乎匀漆 —— 中心一亮就成「凸起的珠子」了；
           只让最上面四成压深，表示坑沿下方的内壁照不到光 */
        drawCircle(
            brush = Brush.verticalGradient(
                0f to deep, 0.44f to mid, 1f to mid,
                startY = py - r, endY = py + r
            ),
            radius = r,
            center = Offset(px, py),
            alpha = alpha
        )
        /* 收边：整圈一道很细的深色，坑口才锐利 */
        drawCircle(
            color = deep, radius = r, center = Offset(px, py),
            style = Stroke(width = max(0.55f, r * 0.12f)), alpha = alpha
        )
        /* 下内壁受光：靠下一条细亮带 */
        drawArc(
            color = lo,
            startAngle = 54f, sweepAngle = 72f, useCenter = false,
            topLeft = Offset(px - r * 0.76f, py - r * 0.76f),
            size = Size(r * 1.52f, r * 1.52f),
            style = Stroke(width = max(0.5f, r * 0.30f), cap = StrokeCap.Round),
            alpha = alpha * 0.68f
        )
        /* 上内壁：被坑沿挡住的暗 */
        drawArc(
            color = deep,
            startAngle = 201.6f, sweepAngle = 136.8f, useCenter = false,
            topLeft = Offset(px - r * 0.86f, py - r * 0.86f),
            size = Size(r * 1.72f, r * 1.72f),
            style = Stroke(width = max(0.6f, r * 0.26f), cap = StrokeCap.Round),
            alpha = alpha * 0.40f
        )
        /* 坑口上沿：外面一点接触阴影 —— 小尺寸下这一笔最能让点看着是凹的 */
        drawArc(
            color = col.pipAo,
            startAngle = 219.6f, sweepAngle = 100.8f, useCenter = false,
            topLeft = Offset(px - r * 1.10f, py - r * 1.10f),
            size = Size(r * 2.20f, r * 2.20f),
            style = Stroke(width = max(0.5f, r * 0.26f), cap = StrokeCap.Round),
            alpha = alpha * 0.30f
        )
    }
}

/* ------------------------------------------------------------------ 绘制：骰盅 */

private fun DrawScope.drawCup(cx: Float, cyBase: Float, r: Float, h: Float, lift: Float, col: DCol) {
    if (lift >= 0.995f) return
    val ry = r * 0.32f
    val rise = -h * 1.5f * (1f - (1f - lift).pow(3))
    val a = 1f - lift.pow(0.7f)
    val y = cyBase + rise
    val top = y - h
    val sc = 1f + lift * 0.14f

    withTransform({
        scale(sc, sc, Offset(cx, y))
    }) {
        /* 落地阴影 */
        drawOval(
            brush = Brush.radialGradient(
                listOf(col.shadow, Color.Transparent),
                center = Offset(cx, y + ry * 0.4f),
                radius = r * 1.16f
            ),
            topLeft = Offset(cx - r * 1.12f, y - ry * 0.55f),
            size = Size(r * 2.24f, ry * 1.9f),
            alpha = a
        )

        /* 筒身 */
        val body = Path().apply {
            moveTo(cx - r, top)
            lineTo(cx - r, y)
            arcTo(Rect(cx - r, y - ry, cx + r, y + ry), 180f, -180f, false)
            lineTo(cx + r, top)
            arcTo(Rect(cx - r, top - ry, cx + r, top + ry), 0f, -180f, false)
            close()
        }
        drawPath(
            body,
            brush = Brush.horizontalGradient(
                0f to col.cup0, 0.16f to col.cup1, 0.34f to col.cup2,
                0.52f to col.cup1, 0.78f to col.cup3, 1f to col.cup0,
                startX = cx - r, endX = cx + r
            ),
            alpha = a
        )

        /* 竖向高光 */
        clipPath(body) {
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.55f to Color(0x29A0BEFF),
                    1f to Color.Transparent,
                    startX = cx - r * 0.72f, endX = cx - r * 0.20f
                ),
                topLeft = Offset(cx - r, top - ry),
                size = Size(r * 2f, h + ry * 2f),
                alpha = a
            )
        }
        /* 底部压暗，让筒收进去 —— 必须裁在筒身里，否则就是一个方盒子 */
        clipPath(body) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0x94000000)),
                    startY = y - h * 0.34f, endY = y + ry
                ),
                topLeft = Offset(cx - r, y - h * 0.34f),
                size = Size(r * 2f, h * 0.34f + ry),
                alpha = a
            )
        }

        /* 盅口 */
        drawOval(
            brush = Brush.linearGradient(
                listOf(col.cupTop, col.cup0),
                start = Offset(cx - r, top - ry), end = Offset(cx + r, top + ry)
            ),
            topLeft = Offset(cx - r, top - ry),
            size = Size(r * 2f, ry * 2f),
            alpha = a
        )
        drawOval(
            color = col.cupLine,
            topLeft = Offset(cx - r, top - ry),
            size = Size(r * 2f, ry * 2f),
            style = Stroke(width = 1.1f),
            alpha = a
        )
        drawOval(
            color = Color(0x21FFFFFF),
            topLeft = Offset(cx - r * 0.955f, top - ry * 0.955f),
            size = Size(r * 1.91f, ry * 1.91f),
            style = Stroke(width = 0.8f),
            alpha = a
        )
    }
}

/* ------------------------------------------------------------------ 绘制：一排 */

private fun DrawScope.drawRow(
    dice: IntArray, orient: Array<IntArray>, count: Int,
    cy: Float, cx: Float, step: Float, size: Float, alpha: Float, col: DCol,
    hl: BooleanArray? = null
) {
    if (count <= 0) return
    val total = (count - 1) * step
    val x0 = cx - total / 2f
    val mid = (count - 1) / 2f
    val tilt = step * 0.19f
    for (i in 0 until count) {
        val lit = hl?.getOrNull(i)
        drawDie(
            x0 + i * step, cy + (i - mid) * tilt, size, orient[i],
            if (lit == false) alpha * 0.78f else alpha,
            col, glow = lit == true
        )
    }
}

/* ------------------------------------------------------------------ 绘制：场景 */

private fun DrawScope.drawScene(game: DiceGame, density: Float, dark: Boolean, tm: TextMeasurer) {
    val col = DCol(dark)
    val W = game.W
    val H = game.H

    /* 台面：很淡的一团中心光 */
    drawOval(
        brush = Brush.radialGradient(
            listOf(col.table0, col.table1, Color.Transparent),
            center = Offset(W / 2f, H * 0.48f),
            radius = game.tableRX
        ),
        topLeft = Offset(W / 2f - game.tableRX, H * 0.48f - game.tableRY),
        size = Size(game.tableRX * 2f, game.tableRY * 2f)
    )

    val S = game.S
    val now = System.nanoTime() / 1_000_000L

    fun shakeOf(i: Int): Offset {
        if (game.shakeT <= 0f) return Offset.Zero
        val p = (game.shakeT / 1.02f).coerceIn(0f, 1f)
        val ph = i * 1.7f
        return Offset(
            (sin(now * 0.045f + ph) * p * 3.2f),
            (cos(now * 0.052f + ph * 1.3f) * p * 2.4f)
        )
    }

    val labelStyle = TextStyle(
        color = col.label,
        fontSize = (11f / density).sp,
        fontWeight = FontWeight.SemiBold
    )

    /* 名字牌先攒着，两个盅都画完再统一画 —— 跟网页版同一个坑：
       先画上排的名字，下面那只大盅一铺上来就把字压掉一半。 */
    val labels = ArrayList<Pair<String, Pair<Offset, Boolean>>>()
    fun pushLabel(text: String, x: Float, y: Float, on: Boolean) {
        labels.add(text to (Offset(x, y) to on))
    }

    when (game.mode) {
        "free" -> {
            if (game.freeCount == 0) {
                drawCup(W / 2f, (game.rowA + game.rowB) / 2f + S * 1.1f, S * 3.0f, S * 3.6f, 0f, col)
            } else {
                val cy = (game.rowA + game.rowB) / 2f
                val bs = bounceScale(game.bounce[0])
                val order = (0 until game.freeCount).sortedBy { game.freeX[it] + game.freeY[it] }
                for (i in order) {
                    val j = shakeOf(i)
                    drawDie(
                        W / 2f + game.freeX[i] + j.x,
                        cy + game.freeY[i] + j.y,
                        S * 1.02f * bs, game.freeOrient[i], 1f, col
                    )
                }
            }
        }
        else -> {
            val bottom = game.bottomIdx()
            val topIdx = 1 - bottom
            val sizeT = S * 0.72f
            val sizeB = S
            val gT = rowGeom(sizeT)
            val gB = rowGeom(sizeB)

            /* 上排 */
            val liftT = game.lift[topIdx]
            if (liftT > 0.02f && game.players[topIdx].n > 0) {
                val j = if (game.shakeWhich == topIdx) shakeOf(0) else Offset.Zero
                val sc = 0.90f + 0.10f * liftT
                drawRow(
                    game.players[topIdx].dice, game.players[topIdx].orient, game.players[topIdx].n,
                    game.rowA + j.y, W / 2f + j.x, gT[0] * sc, sizeT * sc,
                    min(1f, liftT * 1.4f), col,
                    hl = game.litMask(game.players[topIdx].dice, game.players[topIdx].n)
                )
            }
            drawCup(W / 2f, game.rowA + sizeT * 1.52f, gT[1], gT[2], liftT, col)

            val sub = when {
                game.phase == "reveal" && game.resultHandB.isNotEmpty() -> " · " + game.resultHandB
                liftT < 0.4f -> " · 扣着"
                else -> ""
            }
            /* 比大小里上排固定是玩家 B；大话骰里也是 B（人机模式 AI 在 B 位） */
            val cupTopBase = game.rowA + sizeT * 1.52f
            pushLabel(
                game.players[topIdx].name + sub, W / 2f,
                max(15f, cupTopBase - gT[2] - gT[1] * 0.32f - 13f),
                game.phase == "bid" && game.turn == topIdx
            )

            /* 下排 */
            val liftB = game.lift[bottom]
            if (liftB > 0.02f && game.players[bottom].n > 0) {
                val j = if (game.shakeWhich == bottom) shakeOf(0) else Offset.Zero
                val bs = bounceScale(game.bounce[bottom])
                val sc = (0.90f + 0.10f * liftB) * bs
                drawRow(
                    game.players[bottom].dice, game.players[bottom].orient, game.players[bottom].n,
                    game.rowB + j.y - (bs - 1f) * 12f, W / 2f + j.x,
                    gB[0] * sc, sizeB * sc, min(1f, liftB * 1.4f), col,
                    hl = game.litMask(game.players[bottom].dice, game.players[bottom].n)
                )
            }
            drawCup(W / 2f, game.rowB + sizeB * 1.52f, gB[1], gB[2], liftB, col)
            pushLabel(
                game.players[bottom].name + (if (game.vs == "ai" && bottom == 0) " · 你" else ""),
                W / 2f, game.rowB + sizeB * 1.52f + gB[1] * 0.32f + 17f,
                game.phase == "bid" && game.turn == bottom
            )
        }
    }

    /* 名牌统一画在最上层，谁也别想盖它 */
    for (item in labels) {
        val text = item.first
        val center = item.second.first
        val on = item.second.second
        val m = tm.measure(text, labelStyle)
        val padX = 9f
        val h = 21f
        val dotW = if (on) 11f else 0f
        val w = m.size.width + padX * 2f + dotW
        val left = center.x - w / 2f
        val top = center.y - h / 2f
        drawRoundRect(
            color = col.labelBg,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f)
        )
        drawRoundRect(
            color = col.labelLine,
            topLeft = Offset(left, top),
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f),
            style = Stroke(1f)
        )
        if (on) drawCircle(col.labelOn, 3f, Offset(left + padX + 1f, center.y))
        drawText(m, topLeft = Offset(left + padX + dotW, center.y - m.size.height / 2f))
    }
}

private fun rowGeom(size: Float): FloatArray =
    floatArrayOf(size * 1.62f, size * 4.10f, size * 2.75f)

private fun bounceScale(b: Float): Float {
    if (b <= 0f) return 1f
    return 1f + sin((1f - b) * PI.toFloat()) * 0.055f * b
}

/* ------------------------------------------------------------------ 界面 */

@Composable
fun DiceScreen(onBack: () -> Unit) {
    val pal = LocalXyPal.current
    val density = LocalDensity.current.density
    val ctx = LocalContext.current
    /* 名字存本机：键跟网页版一个前缀（xingyu.dice.names.*） */
    val prefs = remember { ctx.getSharedPreferences("yihaozhan.dice", Context.MODE_PRIVATE) }
    val game = remember {
        DiceGame().apply {
            nameA = prefs.getString("nameA", "玩家 A") ?: "玩家 A"
            nameB = prefs.getString("nameB", "玩家 B") ?: "玩家 B"
            nameAI = prefs.getString("nameAI", "AI") ?: "AI"
            applyNames(nameA, otherName())
        }
    }
    val audio = remember { DiceAudio() }
    val tm = rememberTextMeasurer()
    var tick by remember { mutableLongStateOf(0L) }

    DisposableEffect(Unit) {
        game.onSound = { kind ->
            when (kind) {
                "shake" -> audio.play(audio.shakeBuf)
                "open" -> audio.play(audio.openBuf)
                "clack" -> audio.play(audio.clackBuf)
            }
        }
        onDispose {
            game.onSound = null
            audio.release()
        }
    }

    /* 帧循环：只改普通字段 + tick */
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60f
                else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                game.step(dt)
                tick++
            }
        }
    }

    /* AI 的出价时机交给 DiceGame.step —— 见 step() 里的注释，别在这里用 LaunchedEffect */

    Box(Modifier.fillMaxSize()) {

        /* 读一下 version —— 这里是 composition 阶段，读了才算挂上依赖。
           tick 只在 Canvas 的 draw 阶段被读（改了它只重画画面），
           所以文案、比分、弹层全靠这个 version 触发重组：touch() 一旦没人读，
           点了「叫点」面板根本不会出来（2026-12-13 删掉 AI 的 LaunchedEffect 后踩到）。 */
        @Suppress("UNUSED_EXPRESSION") game.version

        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { game.resize(it.width / density, it.height / density) }
                .pointerInput(Unit) {
                    detectTapGestures { off ->
                        val x = off.x / density
                        val y = off.y / density
                        if (x.isNaN() || y.isNaN()) return@detectTapGestures
                        /* 点画面 = 摇（只在该摇的时候） */
                        if (game.mode == "free") {
                            if (game.shakeT <= 0f && game.phase != "shake") { game.shake() }
                            else if (game.shakeT <= 0f) game.shake()
                        } else if (game.phase == "idle") {
                            game.phase = "shake"
                            game.touch()
                            game.shake()
                        } else if (game.phase == "shake" && !game.players[game.turn].ready) {
                            game.shake()
                        }
                    }
                }
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            withTransform({ scale(density, density, Offset.Zero) }) {
                drawScene(game, density, pal.dark, tm)
            }
        }

        Column(Modifier.fillMaxSize()) {
            TopBar(game, pal, onBack)
            ModeRow(game, pal)
            Spacer(Modifier.weight(1f))
            Foot(game, pal)
        }

        if (game.sheet == "bid") BidSheet(game, pal)
        if (game.sheet == "rules") RulesSheet(game, pal)
        if (game.sheet == "names") NamesSheet(game, pal) { a, b ->
            game.applyNames(a, b)
            prefs.edit()
                .putString("nameA", game.nameA)
                .putString("nameB", game.nameB)
                .putString("nameAI", game.nameAI)
                .apply()
            game.sheet = ""
            game.touch()
        }
        if (game.veilText.isNotEmpty()) Veil(game, pal)
    }
}

/** 比分条只有几十像素：名字超过 3 个字就硬切，不用省略号（省得整条抖） */
private fun tagName(name: String): String {
    val t = name.trim()
    return if (t.length > 3) t.substring(0, 3) else t
}

@Composable
private fun TopBar(game: DiceGame, pal: XyPal, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(pal.rSm.dp))
                    .background(pal.glass)
                    .clickable {
                        if (game.sheet.isNotEmpty()) { game.sheet = ""; game.touch() } else onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = pal.text, modifier = Modifier.size(19.dp))
            }
            Text(
                "摇骰子",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = pal.dim
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                /* 改名字 */
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(pal.rSm.dp))
                        .background(pal.glass)
                        .clickable { game.sheet = "names"; game.touch() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Person, "改名字",
                        tint = pal.dim, modifier = Modifier.size(18.dp)
                    )
                }
                if (game.mode != "free") {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(pal.glass)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            if (game.vs == "ai") "你" else tagName(game.players[0].name),
                            fontSize = 10.sp, color = pal.mute, maxLines = 1
                        )
                        Text("${game.players[0].score}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = pal.text)
                        Text(":", fontSize = 11.5.sp, color = pal.mute)
                        Text("${game.players[1].score}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = pal.text)
                        Text(
                            if (game.vs == "ai") "AI" else tagName(game.players[1].name),
                            fontSize = 10.sp, color = pal.mute, maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeRow(game: DiceGame, pal: XyPal) {
    @Suppress("UNUSED_EXPRESSION") game.version
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModePill("大话骰", game.mode == "liar", pal, Modifier.weight(1f)) {
            game.mode = "liar"; game.resetAll(true)
        }
        ModePill("比大小", game.mode == "poker", pal, Modifier.weight(1f)) {
            game.mode = "poker"; game.resetAll(true)
        }
        ModePill("随手摇", game.mode == "free", pal, Modifier.weight(1f)) {
            game.mode = "free"; game.resetAll(true)
        }
        if (game.mode != "free") {
            Box(Modifier.width(1.dp).height(16.dp).background(pal.outline))
            ModePill(
                if (game.vs == "ai") "对手 AI" else "双人",
                false, pal, Modifier.width(74.dp)
            ) {
                game.vs = if (game.vs == "ai") "duo" else "ai"
                game.players[0].score = 0
                game.players[1].score = 0
                game.resetAll(false)
            }
        }
    }
}

@Composable
private fun ModePill(
    text: String, on: Boolean, pal: XyPal,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(32.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(999.dp))
            .background(if (on) pal.grad() else Brush.linearGradient(listOf(pal.glass, pal.glass)))
            .clickable(interactionSource = src, indication = LocalIndication.current) { onClick() }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (on) XY_INK else pal.dim,
            maxLines = 1
        )
    }
}

/* ------------------------------------------------------------------ 底栏 */

@Composable
private fun Foot(game: DiceGame, pal: XyPal) {
    @Suppress("UNUSED_EXPRESSION") game.version
    val info = footInfo(game)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        /* 随手摇的颗数 */
        if (game.mode == "free") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StepBtn("−", pal) {
                    game.freeN = (game.freeN - 1).coerceAtLeast(1)
                    game.freeCount = 0
                    game.touch()
                }
                Text("${game.freeN} 颗", fontSize = 12.5.sp, color = pal.dim)
                StepBtn("+", pal) {
                    game.freeN = (game.freeN + 1).coerceAtMost(6)
                    game.freeCount = 0
                    game.touch()
                }
            }
            Spacer(Modifier.height(4.dp))
        } else {
            Text(
                info.head,
                fontSize = 11.sp,
                color = pal.mute,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }

        Text(
            info.big,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = when (info.tone) {
                "grad" -> pal.inkA1
                "win" -> pal.a3
                "lose" -> pal.mute
                else -> pal.text
            },
            textAlign = TextAlign.Center,
            maxLines = 2
        )

        Spacer(Modifier.height(12.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            info.btns.forEach { b ->
                BigBtn(
                    text = b.label,
                    main = b.main,
                    enabled = b.enabled,
                    pal = pal,
                    modifier = Modifier.weight(if (b.main) 1.4f else 1f)
                ) { b.act() }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                when (game.mode) {
                    "liar" -> "大话骰 · 1 点是万能"
                    "poker" -> "比大小 · 豹子最大"
                    else -> "自己玩 · 1 到 6 颗随便摇"
                },
                fontSize = 10.5.sp, color = pal.mute
            )
            Text(
                "规则",
                fontSize = 10.5.sp,
                color = pal.dim,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { game.sheet = "rules"; game.touch() }
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

/** 底栏上的一颗按钮 */
private class DBtn(
    val label: String,
    val enabled: Boolean,
    val main: Boolean,
    val act: () -> Unit
)

/** 底栏要显示的东西：小标题 / 大字 / 配色 / 按钮 */
private class FootInfo(
    val head: String,
    val big: String,
    val tone: String,
    val btns: List<DBtn>
)

private fun footInfo(game: DiceGame): FootInfo {
    val ai = game.vs == "ai"

    if (game.mode == "free") {
        val has = game.freeCount > 0
        val sum = (0 until game.freeCount).sumOf { game.freeDice[it] }
        return FootInfo(
            if (game.shakeT > 0f) "摇…" else "自己玩",
            if (has) "$sum 点" else "随便摇一把",
            if (has) "grad" else "",
            listOf(
                DBtn(if (has) "再摇一把" else "摇一把", game.shakeT <= 0f, true) { game.shake() },
                DBtn("清空", has, false) {
                    game.freeCount = 0
                    game.touch()
                }
            )
        )
    }

    if (game.phase == "idle") {
        return FootInfo(
            if (ai) "人机对战 · 5 颗骰子" else "同屏双人 · 5 颗骰子",
            "摇骰盅开局", "",
            listOf(DBtn("摇骰盅", true, true) {
                game.phase = "shake"
                game.touch()
                game.shake()
            })
        )
    }

    if (game.phase == "shake") {
        if (game.shakeT > 0f) {
            return FootInfo("摇匀中…", "听声音", "", listOf(DBtn("摇骰盅", false, true) {}))
        }
        val me = game.players[game.turn]
        if (!me.ready) {
            return FootInfo(
                "${me.name} 的盅扣着", "按一下摇", "",
                listOf(DBtn("摇骰盅", true, true) { game.shake() })
            )
        }
        val bothReady = game.players[0].ready && game.players[1].ready
        if (game.vs == "duo" && !bothReady) {
            val other = game.players[1 - game.turn]
            return FootInfo(
                "${me.name} 摇好了", "看一眼，再交手机", "",
                listOf(DBtn("交给 ${other.name}", true, true) { game.nextTurn() })
            )
        }
        if (!bothReady) {
            /* 人机模式下不该出现（摇完直接进叫点），留个兜底 */
            return FootInfo("${me.name} 摇好了", "继续", "",
                listOf(DBtn("继续", true, true) { game.touch() }))
        }
        return FootInfo(
            if (game.mode == "poker") "两边都摇好了" else "都摇好了",
            if (game.mode == "poker") "揭晓" else "开始叫点", "",
            listOf(DBtn(if (game.mode == "poker") "揭晓" else "开始叫点", true, true) {
                if (game.mode == "poker") {
                    game.pokerReveal()
                } else {
                    game.phase = "bid"
                    if (game.vs == "ai") game.turn = 0
                    game.snapLift()
                }
                game.touch()
            })
        )
    }

    if (game.phase == "bid") {
        val thinking = ai && game.turn == 1
        val head = when {
            thinking -> "AI 在算…"
            game.bidN > 0 -> "${game.players[game.bidBy].name} 叫了"
            else -> "轮到你叫"
        }
        val big = if (game.bidN > 0) "${game.bidN} 个 ${game.bidV}" else "开口叫一个"
        val canOpen = game.bidN > 0 && game.bidBy != game.turn && !thinking
        return FootInfo(
            head, big, if (game.bidN > 0) "grad" else "",
            listOf(
                DBtn("叫点", !thinking, true) { game.openBid() },
                DBtn("开", canOpen, false) {
                    game.open()
                    game.touch()
                }
            )
        )
    }

    /* reveal */
    return FootInfo(
        if (game.mode == "poker") (if (game.resultWin < 0) "平局" else "这一把")
        else "开！${game.resultBidN} 个 ${game.resultBidV}" +
            (if (game.resultBrk.isEmpty()) "" else " · ${game.resultBrk}"),
        game.resultText, if (game.resultWin == 0 || game.vs == "duo") "win" else "lose",
        listOf(DBtn(if (game.mode == "poker") "再来一把" else "下一局", true, true) {
            game.resetAll(true)
        })
    )
}

@Composable
private fun StepBtn(text: String, pal: XyPal, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(28.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(9.dp))
            .background(pal.glass)
            .clickable(interactionSource = src, indication = LocalIndication.current) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
    }
}

/** 按下时整体缩一点、松手弹回来 —— 自带的涟漪之外再加一层手感 */
@Composable
private fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val sc by animateFloatAsState(
        targetValue = if (pressed) 0.964f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 1400f),
        label = "press"
    )
    return this.graphicsLayer { scaleX = sc; scaleY = sc }
}

@Composable
private fun BigBtn(
    text: String, main: Boolean, enabled: Boolean, pal: XyPal,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(50.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(pal.rMd.dp))
            .background(if (main) pal.grad() else Brush.linearGradient(listOf(pal.glass2, pal.glass2)))
            .clickable(
                interactionSource = src,
                indication = LocalIndication.current,
                enabled = enabled
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                !enabled -> pal.mute
                main -> XY_INK
                else -> pal.text
            },
            maxLines = 1
        )
    }
}

/* ------------------------------------------------------------------ 叫点面板 */

@Composable
private fun BidSheet(game: DiceGame, pal: XyPal) {
    @Suppress("UNUSED_EXPRESSION") game.version
    val legal = game.higherBid(game.bidSelN, game.bidSelV)
    var canCall = false
    for (n in 1..10) for (v in 1..6) if (game.higherBid(n, v)) canCall = true

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { game.sheet = ""; game.touch() }
        )
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = pal.rLg.dp, topEnd = pal.rLg.dp))
                    .background(pal.bgSoft)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .heightIn(max = 600.dp)
            ) {
                /* 顶上那道小握把 */
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(width = 34.dp, height = 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(pal.outline)
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 18.dp)
                ) {
                    /* 标题：谁在叫 */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("叫点", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
                        Text(
                            " · ${game.players[game.turn].name}",
                            fontSize = 13.sp, color = pal.dim, maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "关闭",
                            fontSize = 12.sp,
                            color = pal.dim,
                            modifier = Modifier
                                .clip(RoundedCornerShape(pal.rSm.dp))
                                .background(pal.glass2)
                                .clickable { game.sheet = ""; game.touch() }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    /* 上一口 */
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(pal.glass)
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (game.zhai) "斋" else "上一口",
                            fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            color = if (game.zhai) Color(0xFFE23A34) else pal.dim,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(pal.glass2)
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            if (game.bidN > 0)
                                "${game.players[game.bidBy].name} 叫了 ${game.bidN} 个 ${game.bidV}" +
                                    (if (game.bidZhai) "（斋）" else "")
                            else "还没人叫 · 你先开口",
                            fontSize = 12.sp, color = pal.mute, maxLines = 1
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    /* 几个 */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("几个", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = pal.mute)
                        Spacer(Modifier.width(6.dp))
                        Text("两人一共 10 颗", fontSize = 10.sp, color = pal.mute)
                    }
                    Spacer(Modifier.height(8.dp))
                    for (row in 0..1) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (k in 0..4) {
                                val n = row * 5 + k + 1
                                NumChip(
                                    n.toString(), game.bidSelN == n,
                                    enabled = !(game.bidN > 0 && n < game.bidN),
                                    pal = pal, modifier = Modifier.weight(1f)
                                ) {
                                    game.bidSelN = n
                                    /* 换到和上家一样的个数，点数自动提到能叫的最小值 */
                                    if (game.bidN > 0 && n == game.bidN && game.bidSelV <= game.bidV) {
                                        game.bidSelV = min(6, game.bidV + 1)
                                    }
                                    game.touch()
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Spacer(Modifier.height(6.dp))

                    /* 什么点 */
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("什么点", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = pal.mute)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (game.zhai) "斋局，1 只算 1" else "1 点是万能",
                            fontSize = 10.sp, color = pal.mute
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (v in 1..6) {
                            DieChip(
                                v, game.bidSelV == v,
                                enabled = !(game.bidN > 0 && game.bidSelN == game.bidN && v <= game.bidV),
                                pal = pal, modifier = Modifier.weight(1f)
                            ) {
                                game.bidSelV = v
                                game.touch()
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    /* 实时预览 */
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(pal.glass)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${game.bidSelN}",
                            style = TextStyle(
                                fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                                brush = pal.gradText(90f)
                            )
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("个", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.dim)
                        Spacer(Modifier.width(7.dp))
                        MiniDieTile(game.bidSelV)
                        Spacer(Modifier.weight(1f))
                        Text(
                            when {
                                !canCall -> "已经叫到顶了，只能开"
                                !legal -> "得比「${game.bidText()}」大"
                                game.bidSelV == 1 && !game.zhai -> "叫 1 点 → 这局转斋"
                                game.zhai -> "斋局：1 只算 1"
                                else -> "1 点也算进 ${game.bidSelV} 里"
                            },
                            fontSize = 10.5.sp,
                            color = when {
                                !canCall || !legal || (game.bidSelV == 1 && !game.zhai) -> Color(0xFFE0912F)
                                game.zhai -> pal.mute
                                else -> pal.inkA3
                            },
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    BigBtn(
                        "就叫 ${game.bidSelN} 个 ${game.bidSelV}",
                        main = true, enabled = legal, pal = pal,
                        modifier = Modifier.fillMaxWidth()
                    ) { game.submitBid(game.bidSelN, game.bidSelV) }
                }
            }
        }
    }
}

@Composable
private fun NumChip(
    text: String, on: Boolean, enabled: Boolean, pal: XyPal,
    modifier: Modifier, onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .height(44.dp)
            .pressScale(src)
            .clip(RoundedCornerShape(13.dp))
            .background(
                when {
                    on -> pal.grad()
                    else -> Brush.linearGradient(listOf(pal.glass, pal.glass))
                }
            )
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = src, indication = LocalIndication.current
                ) { onClick() } else Modifier
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.34f },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            color = if (on) XY_INK else pal.text
        )
    }
}

@Composable
private fun DieChip(
    v: Int, on: Boolean, enabled: Boolean, pal: XyPal,
    modifier: Modifier, onClick: () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(15.dp)
    Box(
        modifier
            .height(56.dp)
            .pressScale(src)
            .clip(shape)
            .background(
                when {
                    /* 选中的骰面卡不铺满渐变 —— 让它一直是颗白骰子，外面套一圈光 */
                    on -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF3FF)))
                    else -> Brush.linearGradient(listOf(pal.glass, pal.glass))
                }
            )
            .then(
                if (on) Modifier.border(
                    2.dp, Brush.linearGradient(listOf(pal.a1, pal.a2)), shape
                ) else Modifier
            )
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = src, indication = LocalIndication.current
                ) { onClick() } else Modifier
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.36f },
        contentAlignment = Alignment.Center
    ) {
        MiniDie(v, if (on) Color(0xFF151A26) else pal.text)
    }
}

/** 预览里那颗小骰子：做成一颗真的白骰子，跟桌上的呼应 */
@Composable
private fun MiniDieTile(v: Int) {
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFF8FAFF), Color(0xFFDFE6F4)))),
        contentAlignment = Alignment.Center
    ) {
        MiniDie(v, if (v == 1 || v == 4) Color(0xFFC81824) else Color(0xFF151A26))
    }
}

@Composable
private fun MiniDie(v: Int, color: Color, on: Boolean = false) {
    /* 真骰子只有 1 点和 4 点是红的；选中态换成白骰子，红点保持在白底上的真红 */
    val red = v == 1 || v == 4
    val pipColor = when {
        !red -> color
        on -> Color(0xFFC81824)
        else -> Color(0xFFD21F2B)
    }
    Canvas(Modifier.size(if (on) 25.dp else 23.dp)) {
        val cell = size.minDimension * 0.30f
        /* 单点比别的点大一圈 */
        val r = size.minDimension * (if (v == 1) 0.155f else 0.12f)
        val cx = size.width / 2f
        val cy = size.height / 2f
        for (p in PIPS[(v - 1).coerceIn(0, 5)]) {
            drawCircle(pipColor, r, Offset(cx + p.second * cell, cy + p.first * cell))
        }
    }
}

/* ------------------------------------------------------------------ 改名字 */

@Composable
private fun NamesSheet(game: DiceGame, pal: XyPal, onSave: (String, String) -> Unit) {
    @Suppress("UNUSED_EXPRESSION") game.version
    var a by remember { mutableStateOf(game.players[0].name) }
    var b by remember { mutableStateOf(if (game.vs == "ai") game.nameAI else game.nameB) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { game.sheet = ""; game.touch() }
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = pal.rLg.dp, topEnd = pal.rLg.dp))
                .background(pal.bgSoft)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("改名字", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
                Spacer(Modifier.weight(1f))
                Text(
                    "关闭", fontSize = 12.sp, color = pal.dim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(pal.rSm.dp))
                        .background(pal.glass2)
                        .clickable { game.sheet = ""; game.touch() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(16.dp))
            NameRow("你", a, { a = it }, "玩家 A", pal)
            Spacer(Modifier.height(10.dp))
            NameRow(
                if (game.vs == "ai") "电脑" else "对手",
                b, { b = it },
                if (game.vs == "ai") "AI" else "玩家 B", pal
            )

            Spacer(Modifier.height(12.dp))
            Text(
                "最多 $NAME_MAX 个字，记在这台设备上。名字会出现在骰盅下面、比分条和「把手机交给…」的提示里。",
                fontSize = 10.5.sp, color = pal.mute
            )

            Spacer(Modifier.height(16.dp))
            BigBtn("好了", main = true, enabled = true, pal = pal, modifier = Modifier.fillMaxWidth()) {
                onSave(a, b)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "恢复默认名字",
                fontSize = 11.sp, color = pal.dim,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        a = "玩家 A"
                        b = if (game.vs == "ai") "AI" else "玩家 B"
                    }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun NameRow(
    key: String, value: String, onChange: (String) -> Unit,
    placeholder: String, pal: XyPal
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            key, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            color = pal.dim, modifier = Modifier.width(48.dp)
        )
        Box(
            Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(pal.glass2)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(placeholder, fontSize = 15.sp, color = pal.mute)
            }
            BasicTextField(
                value = value,
                onValueChange = { if (it.length <= NAME_MAX) onChange(it) },
                singleLine = true,
                /* 撑满整行：不然只有文字那几个像素能点，点旁边没反应 */
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = pal.text
                ),
                cursorBrush = SolidColor(pal.a1)
            )
        }
    }
}

/* ------------------------------------------------------------------ 规则 */

@Composable
private fun RulesSheet(game: DiceGame, pal: XyPal) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { game.sheet = ""; game.touch() }
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = pal.rLg.dp, topEnd = pal.rLg.dp))
                .background(pal.bgSoft)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .heightIn(max = 520.dp)
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("怎么玩", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
                Spacer(Modifier.weight(1f))
                Text(
                    "关闭", fontSize = 12.sp, color = pal.dim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(pal.rSm.dp))
                        .background(pal.glass2)
                        .clickable { game.sheet = ""; game.touch() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RuleText("大话骰（吹牛）", pal, true)
                RuleText("1. 每人 5 颗骰子，扣在盅里，各自摇完只看自己的。", pal)
                RuleText("2. 轮流往上叫「N 个 X」：意思是两个人加起来至少有 N 个 X。", pal)
                RuleText("3. 比大小先比个数，个数一样再比点数 —— 4 个 2 比 3 个 6 大。", pal)
                RuleText("4. 1 点是万能：只要叫的不是 1，场上的 1 都能当那个点数用。", pal)
                RuleText("5. 一旦有人叫了 1，这一局转「斋」：1 只算 1，不能再翻回去。", pal)
                RuleText("6. 任何一方都能「开」。数出来够数，叫的人赢；不够，开的人赢。", pal)
                Spacer(Modifier.height(12.dp))
                RuleText("比大小（一把见分晓）", pal, true)
                RuleText("每人摇 5 颗，按牌型定输赢：豹子（五个一样）> 顺子（12345 或 23456，大顺大）> 四条 > 葫芦 > 三条 > 两对 > 一对 > 散牌。同牌型就比关键点数。", pal)
                Spacer(Modifier.height(12.dp))
                RuleText("随手摇", pal, true)
                RuleText("自己玩，1 到 6 颗随便摇，看总和。", pal)
                Spacer(Modifier.height(14.dp))
                RuleText("骰子是随机的，别拿去赌。", pal)
            }
        }
    }
}

@Composable
private fun RuleText(text: String, pal: XyPal, bold: Boolean = false) {
    Text(
        text,
        fontSize = if (bold) 12.5.sp else 12.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        color = if (bold) pal.text else pal.dim,
        lineHeight = 19.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

/* ------------------------------------------------------------------ 交手机 */

@Composable
private fun Veil(game: DiceGame, pal: XyPal) {
    Box(
        Modifier
            .fillMaxSize()
            .background(pal.bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {},
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(pal.glass),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Phone, "交手机", tint = pal.dim, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text(game.veilText, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = pal.text)
            Spacer(Modifier.height(8.dp))
            Text(
                game.veilDesc,
                fontSize = 12.5.sp,
                color = pal.mute,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 40.dp)
            )
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier
                    .height(50.dp)
                    .clip(RoundedCornerShape(pal.rMd.dp))
                    .background(pal.grad())
                    .clickable {
                        val next = game.veilNext
                        game.veilText = ""
                        next?.invoke()
                        game.touch()
                    }
                    .padding(horizontal = 34.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("我准备好了", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = XY_INK)
            }
        }
    }
}
