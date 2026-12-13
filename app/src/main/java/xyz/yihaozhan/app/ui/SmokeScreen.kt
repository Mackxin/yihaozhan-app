package xyz.yihaozhan.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.RadialGradient
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmokingRooms
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/* ============================================================================
   赛博抽烟 · App 原生版（2.9.21）

   网页版在 assets/tools/smoke.html（canvas 2D）。这里是它的 Compose Canvas 移植：
   同一套几何参数、同一套粒子物理、同一批 24 款烟，视觉按 App 的玻璃语言收了一遍 ——
   去掉投影（站点和 App 都不投影），强调色走 pal.inkA1，圆角走 pal.rXs。

   三条实现上的坑，写在前面省得下次又想半天：
     1. 动画**不靠重组**。帧循环里只改普通字段，然后 `tick++`；tick 只在 Canvas 的
        绘制 lambda 里被读 → Compose 只重画，不重排整棵树。
     2. 烟雾不是几千个渐变圆，是**烘一张 128px 的贴图**再用 drawImage 铺（跟极光一个思路）。
     3. 文案 / 品牌条这些“偶尔变”的东西走 mutableState，别塞进帧循环。
   ========================================================================= */

private class SmokeBrand(
    val name: String,
    val sub: String,
    val spec: String,
    val paper: Long,
    val filter: Long,
    val ring: Long,
    val box: Long,
    val box2: Long,
    val pack: String
)

/** 24 款烟。颜色是风格化视觉设定，只为了模拟不同牌子的外观。 */
private val SMOKE_BRANDS = listOf(
    SmokeBrand("中华", "硬盒", "regular", 0xFFFDFAF3, 0xFFC4292F, 0xFFE9C46A, 0xFFC41427, 0xFFF2D27A, "hard"),
    SmokeBrand("玉溪", "硬盒", "regular", 0xFFFDFBF2, 0xFF2B7A4B, 0xFFD9C48A, 0xFF167A4B, 0xFFF0E2BD, "hard"),
    SmokeBrand("黄鹤楼", "软包", "regular", 0xFFFDFAF1, 0xFFB8912F, 0xFFF3DFA6, 0xFFC69A23, 0xFFF6E9C4, "soft"),
    SmokeBrand("利群", "硬盒", "regular", 0xFFFDFBF4, 0xFF2E6DA4, 0xFFD9E2EE, 0xFF1F5F96, 0xFFDBE9F4, "hard"),
    SmokeBrand("云烟", "硬盒", "regular", 0xFFFDFAF3, 0xFFB8262C, 0xFFE8CF8D, 0xFFA51B24, 0xFFEDDAAE, "hard"),
    SmokeBrand("芙蓉王", "硬盒", "regular", 0xFFFDFAF2, 0xFFC9A227, 0xFFF4E2AD, 0xFFBD8F18, 0xFFF7E9BD, "hard"),
    SmokeBrand("红塔山", "硬盒", "regular", 0xFFFDFAF2, 0xFFC62B2B, 0xFFE5D6B0, 0xFFB21F24, 0xFFE9DCC0, "hard"),
    SmokeBrand("南京", "细支", "slim", 0xFFFFFAF2, 0xFF1D4F91, 0xFFE8D9B5, 0xFF153D78, 0xFFE8DBC1, "slim"),
    SmokeBrand("贵烟", "硬盒", "regular", 0xFFFDFAF0, 0xFF7A4A2B, 0xFFE7D3A6, 0xFF6D4022, 0xFFE6D5B3, "hard"),
    SmokeBrand("钻石", "硬盒", "regular", 0xFFFDFAF1, 0xFF3C6FA8, 0xFFDFE8F2, 0xFF2B5A8C, 0xFFDFEAF5, "hard"),
    SmokeBrand("黄山", "软包", "regular", 0xFFFDFAF1, 0xFF3A7A53, 0xFFE6DFB6, 0xFF2C6B47, 0xFFE7E0BD, "soft"),
    SmokeBrand("双喜", "硬盒", "regular", 0xFFFDFAF2, 0xFFC42630, 0xFFF1D9A0, 0xFFB31D2A, 0xFFF2DFA9, "hard"),
    SmokeBrand("娇子", "细支", "slim", 0xFFFFFAF3, 0xFF9B2E6A, 0xFFF0D4E2, 0xFF842655, 0xFFF0D8E5, "slim"),
    SmokeBrand("延安", "硬盒", "regular", 0xFFFDFAF1, 0xFFB52B2B, 0xFFE8D3A5, 0xFF9D2020, 0xFFE8D7AE, "hard"),
    SmokeBrand("泰山", "细支", "slim", 0xFFFFFAF2, 0xFF2F6B8F, 0xFFDFE9EF, 0xFF255677, 0xFFE1EBF1, "slim"),
    SmokeBrand("宽窄", "中支", "mid", 0xFFFDFAF1, 0xFF6B4A2E, 0xFFE9DCC2, 0xFF5A3D26, 0xFFECE0CB, "hard"),
    SmokeBrand("和天下", "软包", "regular", 0xFFFDFAF2, 0xFF3A3F46, 0xFFD9DDE2, 0xFF262B31, 0xFFDCE1E7, "soft"),
    SmokeBrand("万宝路", "硬盒", "regular", 0xFFFDFAF2, 0xFFD42B2B, 0xFFF4E4C4, 0xFFC21E24, 0xFFF6E9CF, "hard"),
    SmokeBrand("骆驼", "软包", "regular", 0xFFFDFAF2, 0xFFC9A86A, 0xFFEEE1C7, 0xFFB99A63, 0xFFF0E6D0, "soft"),
    SmokeBrand("柔和七星", "硬盒", "regular", 0xFFFDFAF2, 0xFF2B8A8F, 0xFFD9ECEE, 0xFF1F767B, 0xFFDCEEF0, "hard"),
    SmokeBrand("555", "硬盒", "regular", 0xFFFDFAF2, 0xFF2B4C8F, 0xFFDBE3F2, 0xFF1E3C78, 0xFFDEE6F4, "hard"),
    SmokeBrand("肯特", "细支", "slim", 0xFFFFFAF3, 0xFF4A8A5C, 0xFFDFF0E4, 0xFF37754A, 0xFFE2F1E6, "slim"),
    SmokeBrand("登喜路", "硬盒", "regular", 0xFFFDFAF1, 0xFF8A6B3D, 0xFFE8DCC0, 0xFF6F5530, 0xFFEAE0C8, "hard"),
    SmokeBrand("大卫杜夫", "细支", "slim", 0xFFFFFCF4, 0xFF2F4A5E, 0xFFE0E7EC, 0xFF22384A, 0xFFE3EAF0, "slim")
)

private val PACK_TYPES = listOf("hard" to "硬盒", "soft" to "软包", "slim" to "细支盒")
private val LIGHTER_TYPES = listOf("flip" to "砂轮翻盖", "press" to "按压式", "electric" to "电子式")
private val PACK_COLORS = listOf(
    0xFFC41427, 0xFF167A4B, 0xFF1F5F96, 0xFF6D4022, 0xFF262B31, 0xFF842655, 0xFFB99A63, 0xFFF0E6D0
)
private val LIGHTER_COLORS = listOf(
    0xFFC9A24A, 0xFF2C2C2E, 0xFFB21F24, 0xFF1F5F96, 0xFF3C8C6A, 0xFFE8E2DA, 0xFF8A6B3D, 0xFF842655
)

/* 手：男的指节粗、肤色沉；女的指细、偏白，默认涂指甲。
   fw = 手指粗细（相对烟身直径），fl = 手指长度，palm = 掌背宽度 */
private class HandPal(
    val fw: Float, val fl: Float, val palm: Float,
    val skin: Color, val hi: Color, val lo: Color, val nail: Color?
)
private val HAND_M = HandPal(0.80f, 1.00f, 1.00f, Color(0xFFD29A76), Color(0xFFEEBC98), Color(0xFFA96F4C), null)
private val HAND_F = HandPal(0.70f, 0.97f, 0.90f, Color(0xFFE9BDA4), Color(0xFFFADCC8), Color(0xFFBD8670), Color(0xFFD8748C))
private val HAND_WHO = listOf("m" to "男 · 指节粗", "f" to "女 · 指头细")
private val NAIL_COLORS = listOf(0xFFD8748C, 0xFFA5283F, 0xFFC9A24A, 0xFFE8E2DA, 0xFF6B5AA8)

private fun hex(c: Long) = Color(c)
private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

/** hex 的明暗调整：amt < 0 变暗，> 0 往白走（跟网页版 shade() 一致） */
private fun shade(c: Color, amt: Float): Color = if (amt < 0) {
    val k = 1f + amt
    Color(c.red * k, c.green * k, c.blue * k, c.alpha)
} else {
    Color(
        c.red + (1f - c.red) * amt,
        c.green + (1f - c.green) * amt,
        c.blue + (1f - c.blue) * amt,
        c.alpha
    )
}

private class SmokeParticle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var r: Float, val gr: Float, var a: Float, var t: Float, var life: Float,
    var ph: Float, val sp: Float
)

private class SmokeEmber(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    val r: Float, var t: Float, val life: Float
)

private class SmokeDebris(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    val r: Float, val w: Float, val a: Float, var t: Float, val life: Float,
    var rot: Float, val vr: Float
)

private class SmokeBlock(
    var x: Float, var y: Float, val w: Float, val len: Float,
    var vx: Float, var vy: Float, var rot: Float, val vr: Float,
    var t: Float, val life: Float
)

/**
 * 一整套模拟状态 + 绘制。所有尺寸按「网页版的 CSS 像素」算，画的时候整块按 density 缩放，
 * 这样两端的比例是同一份，改一个数两边一起对。
 */
/* 烟盒 / 火机相对烟身的比例：原来 1:3.7 像玩具，按真包 85mm 往回调到 1.55 */
private const val GEAR = 1.55f
private const val GEAR_LIFT = 108f
/* 从竖直往右倒的角度：1.10 rad ≈ 比水平高 27°，就是手指夹着烟的样子 */
private const val HOLD_ANGLE = 1.10f

private class SmokeSim(private val ctx: Context) {

    /* ---------- 画布与布局 ---------- */
    var W = 0f
    var H = 0f
    var S = 1f
        private set
    private var bottomY = 0f
    private var cigW = 45f
    private var maxBody = 400f
    private var filterLen = 100f
    private var ashMax = 130f
    private var inited = false

    /* 拿法（2.9.22 按真人改）：滤嘴在指间、燃点朝右上 ≈ 比水平高 27°。
       holdK 是整根的屏显缩放 —— 斜过来以后横向占位变大，得按视口收一收。 */
    private var holdK = 1f
    private var tipX = 0f
    private var tipY = 0f
    private var gearIdle = 9f
    private var holdT = 0f          // 这一口按了多久（决定呼出多大一口）
    private var darkUI = true

    /* ---------- 香烟 ---------- */
    var body = 0f
    var ash = 0f
    private var heat = 0.25f
    var puff = 0f
        private set
    var held = false
        private set
    var spent = false
        private set
    private var autoJump = -1f
    var count = 1
        private set

    /* ---------- 装备 ---------- */
    var brandIndex = 0
        private set
    var packType: String? = null
        private set
    var packColor: Long? = null
        private set
    var packText = ""
        private set
    var lighterType = "flip"
        private set
    var lighterColor = 0xFFC9A24A
        private set
    private var flame = 0f
    private var lid = 0f
    private var bump = 0f

    /* ---------- 手 ---------- */
    var handWho = "m"
        private set
    var nailColor = 0xFFD8748C
        private set

    /* ---------- 提示 / 品牌条（偶尔变，走 state） ---------- */
    var hint by mutableStateOf("按住屏幕 · 抽一口")
    var hintFaded by mutableStateOf(false)
    var label by mutableStateOf("中华 · 硬盒")
    var soundOn by mutableStateOf(true)

    /** 用户操作一次 +1：面板 / 按钮据此重组（帧循环不碰它） */
    var version by mutableIntStateOf(0)
    fun touch() { version++ }

    /* ---------- 粒子 ---------- */
    private val particles = ArrayList<SmokeParticle>(560)
    private val embers = ArrayList<SmokeEmber>(32)
    private val debris = ArrayList<SmokeDebris>(48)
    private val blocks = ArrayList<SmokeBlock>(6)
    private var smokeAcc = 0f
    private var time = 0f

    private val brand: SmokeBrand get() = SMOKE_BRANDS[brandIndex.coerceIn(0, SMOKE_BRANDS.lastIndex)]
    private val packKind: String get() = packType ?: brand.pack
    private val packBody: Color get() = Color(packColor ?: brand.box)

    private val prefs = ctx.getSharedPreferences("yihaozhan.smoke", Context.MODE_PRIVATE)

    /* 烟灰的颗粒感：预生成一批「归一化坐标 + 半径 + 浓度」的小点。
       点不能大 —— 第一版 radius 给到 1~4 css px、alpha 0.1~0.54，
       整根烟灰看着像一块黑海绵，得收到「近看才有颗粒」。 */
    private val ashDots: List<FloatArray> = run {
        val rnd = Random(20261212)
        List(140) {
            floatArrayOf(
                rnd.nextFloat(), rnd.nextFloat(),
                0.0016f + rnd.nextFloat() * 0.0030f,
                0.06f + rnd.nextFloat() * 0.20f
            )
        }
    }

    private val smokeSprite: ImageBitmap = bakeSmoke()

    init { restore() }

    /* ================= 尺寸 / 布局 ================= */

    fun resize(w: Float, h: Float) {
        if (w <= 1f || h <= 1f) return
        W = w
        H = h
        val wide = if (W > 620f) min(1.10f, W / 1180f) else 1f
        S = (H / 860f).coerceIn(0.66f, 1.12f) * wide
        val spec = specOf(brand.spec)
        cigW = 45f * S * spec[0]
        filterLen = 100f * S * spec[1]
        bottomY = H - 156f
        val available = bottomY - 92f
        ashMax = min(238f * S * spec[0], available * 0.42f)
        maxBody = min(430f * S * spec[2], available * 0.58f)
        if (!inited) {
            body = min(268f * S * spec[2], maxBody)
            ash = 162f * S * spec[0]
            inited = true
        } else {
            body = body.coerceIn(filterLen + 14f * S, maxBody)
            ash = ash.coerceIn(0f, ashMax)
        }

        /* 斜着拿：整根按视口收敛，横着别顶到屏幕边。
           参考长度取「最长整根的 90%」—— 用满长算的话，刚点着时右下角会空一大块。 */
        val lMax = maxBody + ashMax
        val fitH = H * 0.46f
        holdK = min(
            1.7f,
            min(
                min(W * 0.78f, 640f * S) / (sin(HOLD_ANGLE) * lMax),
                fitH / (cos(HOLD_ANGLE) * lMax)
            )
        )
        val lh = lMax * 0.9f * holdK
        tipX = W * 0.5f - sin(HOLD_ANGLE) * lh * 0.5f
        tipY = H * 0.47f + cos(HOLD_ANGLE) * lh * 0.5f
    }

    private fun specOf(k: String): FloatArray = when (k) {
        "mid" -> floatArrayOf(0.90f, 0.96f, 0.97f)
        "slim" -> floatArrayOf(0.76f, 0.92f, 1.06f)
        else -> floatArrayOf(1f, 1f, 1f)
    }

    private fun minBody() = filterLen + 16f * S

    /* ================= 交互 ================= */

    fun startPuff() {
        if (spent) return
        held = true
        holdT = 0f
        hintFaded = true
    }

    fun stopPuff() {
        if (!held) return
        held = false
        val top = burnY() - ashNow()
        repeat(14) {
            val p = rigPt(rand(-cigW * 0.3f, cigW * 0.3f), top + rand(-4f * S, 14f * S))
            particles.add(particle(p.x, p.y, 1.7f))
        }
        // 再从「嘴」那头呼出一口 —— 按得越久这口越大
        exhale(holdT / 1.1f)
        holdT = 0f
    }

    /** 呼出一口：从滤嘴再往外（假想的嘴）喷出来，顺着烟身方向往前送、略上扬。 */
    private fun exhale(raw: Float) {
        val s2 = raw.coerceIn(0.4f, 1.55f)
        val a = holdA()
        val c = cos(a)
        val sA = sin(a)
        /* 嘴在滤嘴再往前（左下）一点、而且偏出烟身一个烟粗，
           不然一团烟从指头缝里冒出来，看不出是「呼」出来的。 */
        val mouth = rigPt(-cigW * 1.55f, bottomY + filterLen * 0.30f)
        val dx = sA
        val dy = -c
        val n = (12 + 19 * s2).toInt()
        repeat(n) {
            val sp = (120f + 165f * s2) * S * rand(0.62f, 1.35f)
            val j = rand(-0.26f, 0.26f)
            val p = particle(
                mouth.x + rand(-cigW * 0.34f, cigW * 0.34f),
                mouth.y + rand(-filterLen * 0.18f, filterLen * 0.14f),
                1.3f + 0.45f * s2
            )
            p.vx = (dx * cos(j) - dy * sin(j)) * sp
            p.vy = (dx * sin(j) + dy * cos(j)) * sp - 12f * S
            p.r *= 1.85f
            p.a *= 1.10f
            p.life = rand(2.1f, 3.9f)
            particles.add(p)
        }
    }

    fun dropAsh() {
        val len = ashNow()
        if (len < 14f * S) return
        /* 掉下来的那段灰一开始还带着烟身的角度，然后才翻滚 */
        val alen = len * 0.82f
        val mid = rigPt(0f, burnY() - len + len * 0.5f)
        blocks.add(
            SmokeBlock(
                x = mid.x, y = mid.y - alen * 0.5f, w = cigW * holdK, len = alen,
                vx = rand(-4f, 4f) * S, vy = rand(4f, 16f) * S,
                rot = holdA(), vr = rand(-0.5f, 0.5f) * S, t = 0f, life = 1.08f
            )
        )
        val pieces = (len / 11f).toInt()
        repeat(pieces) {
            val dp = rigPt(rand(-cigW * 0.5f, cigW * 0.5f), burnY() - len + rand(0f, len))
            debris.add(
                SmokeDebris(
                    x = dp.x,
                    y = dp.y,
                    vx = rand(-18f, 18f) * S, vy = rand(-12f, 18f) * S,
                    r = rand(0.9f, 2.4f) * S, w = rand(2.5f, 5f) * S,
                    a = rand(0.25f, 0.6f), t = 0f, life = rand(1.1f, 2.0f),
                    rot = rand(0f, 6.283f), vr = rand(-4f, 4f)
                )
            )
        }
        ash = len * 0.18f
        touch()
    }

    fun next() {
        count += 1
        body = maxBody
        ash = 0f
        spent = false
        heat = 0.22f
        autoJump = -1f
        held = false
        particles.clear(); debris.clear(); embers.clear(); blocks.clear()
        hintFaded = false
        hint = "按住屏幕 · 抽一口"
        refreshLabel()
        save()
        touch()
    }

    /** 点亮一次（点画面右下角的打火机） */
    fun lightUp() {
        flame = 1f
        lid = 1f
    }

    /** 点画面左下角的烟盒 = 从盒里抽一根新的 */
    fun takeFromPack() {
        bump = 1f
        next()
    }

    fun toggleSound() {
        soundOn = !soundOn
        save()
        touch()
    }

    fun pickBrand(i: Int) {
        brandIndex = i.coerceIn(0, SMOKE_BRANDS.lastIndex)
        packType = null
        packColor = null
        packText = ""
        resize(W, H)
        next()
        touch()
    }

    fun setPackType(t: String) { packType = t; save(); touch() }
    fun setPackColor(c: Long) { packColor = c; save(); touch() }
    fun setPackText(t: String) { packText = t.take(8); save(); touch() }
    fun setLighterType(t: String) { lighterType = t; save(); touch() }
    fun setLighterColor(c: Long) { lighterColor = c; save(); touch() }

    fun setHandWho(id: String) {
        handWho = if (id == "f") "f" else "m"
        if (handWho == "f") slimify()
        save()
        touch()
    }

    fun setNailColor(c: Long) { nailColor = c; save(); touch() }

    /** 选「女」时如果手上是常规粗细，顺手换成细支（不换也只是手细、烟还粗） */
    private fun slimify() {
        if (brand.spec != "regular") return
        val i = SMOKE_BRANDS.indexOfFirst { it.spec == "slim" }
        if (i < 0) return
        brandIndex = i
        packType = null
        packColor = null
        packText = ""
        resize(W, H)
        refreshLabel()
        save()
    }

    private fun refreshLabel() {
        val map = mapOf("hard" to "硬盒", "soft" to "软包", "slim" to "细支盒")
        label = brand.name + " · " + (map[packKind] ?: "硬盒")
    }

    /* ================= 记忆 ================= */

    fun save() {
        prefs.edit()
            .putInt("b", brandIndex)
            .putString("pt", packType)
            .putString("pc", packColor?.toString())
            .putString("px", packText)
            .putString("lt", lighterType)
            .putString("lc", lighterColor.toString())
            .putInt("n", count)
            .putBoolean("snd", soundOn)
            .putString("hw", handWho)
            .putString("nc", nailColor.toString())
            .apply()
    }

    private fun restore() {
        brandIndex = prefs.getInt("b", 0).coerceIn(0, SMOKE_BRANDS.lastIndex)
        packType = prefs.getString("pt", null)
        packColor = prefs.getString("pc", null)?.toLongOrNull()
        packText = prefs.getString("px", "") ?: ""
        lighterType = prefs.getString("lt", "flip") ?: "flip"
        lighterColor = prefs.getString("lc", null)?.toLongOrNull() ?: 0xFFC9A24A
        count = max(1, prefs.getInt("n", 1))
        soundOn = prefs.getBoolean("snd", true)
        handWho = if (prefs.getString("hw", "m") == "f") "f" else "m"
        nailColor = prefs.getString("nc", null)?.toLongOrNull() ?: 0xFFD8748C
        refreshLabel()
    }

    /* ================= 物理 ================= */

    private fun ashNow() = min(ash, ashMax)
    private fun burnY() = bottomY - body

    /** 当前角度：抽的时候往嘴边抬一点 */
    private fun holdA() = HOLD_ANGLE + puff * 0.14f

    /** 局部坐标（x 沿烟身横截面、y 以 bottomY 为底）→ 屏幕坐标。
        烟是斜的，烟雾 / 火星 / 掉灰的起点都得过这一层，不能直接拿 W/2 当 x。 */
    private fun rigPt(lx: Float, ly: Float): Offset {
        val a = holdA()
        val c = kotlin.math.cos(a)
        val s = sin(a)
        val dx = lx * holdK
        val dy = (ly - bottomY) * holdK
        return Offset(tipX + dx * c - dy * s, tipY + dx * s + dy * c)
    }

    private fun rand(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

    private fun particle(x: Float, y: Float, intensity: Float): SmokeParticle {
        val k = intensity
        return SmokeParticle(
            x = x, y = y,
            vx = rand(-16f, 16f) * S * k, vy = -rand(18f, 48f) * S * k,
            r = rand(3f, 8f) * S * k, gr = rand(9f, 22f) * S,
            a = rand(0.045f, 0.10f) * min(1.4f, k),
            t = 0f, life = rand(1.9f, 3.4f),
            ph = rand(0f, 6.283f), sp = rand(-0.6f, 0.6f)
        )
    }

    fun step(dt: Float) {
        time += dt
        if (held) holdT = min(2.4f, holdT + dt)
        /* 手上夹着烟的时候，烟盒和火机是收起来的（停手约一秒再回来） */
        gearIdle = if (held) 0f else gearIdle + dt
        flame = max(0f, flame - dt * 0.72f)
        lid = max(0f, lid - dt * 0.30f)
        bump = max(0f, bump - dt * 3.6f)

        val target = if (held && !spent) 1f else 0f
        puff += (target - puff) * min(1f, dt * 9f)

        if (held && !spent) {
            val burn = (12f + 22f * puff) * S * dt
            body -= burn
            ash += burn * 0.94f
            if (body <= minBody()) {
                body = minBody()
                spent = true
                held = false
                hintFaded = false
                hint = "这根抽完了 · 马上来一根"
                autoJump = 1.7f
            }
            if (ash >= ashMax) dropAsh()
        }
        if (autoJump > 0f) {
            autoJump -= dt
            if (autoJump <= 0f) {
                autoJump = -1f
                if (spent) next()
            }
        }

        val heatTarget = when {
            spent -> 0f
            held -> 1f
            else -> 0.45f
        }
        heat += (heatTarget - heat) * min(1f, dt * (if (spent) 3.2f else 5.5f))

        /* 冒烟 */
        if (!spent) {
            val rate = if (held) 120f + 90f * puff else 4f
            smokeAcc += rate * dt
            val n = smokeAcc.toInt()
            smokeAcc -= n
            val top = burnY() - ashNow()
            repeat(n) {
                val k = if (held) 1.45f else 0.5f
                val sp = rigPt(rand(-cigW * 0.44f, cigW * 0.44f), top + rand(-6f * S, 22f * S))
                particles.add(particle(sp.x, sp.y, k))
            }
            if (particles.size > 520) {
                while (particles.size > 520) particles.removeAt(0)
            }
        }
        /* 火星 */
        if (held && Random.nextFloat() < dt * (6f + 14f * puff)) {
            val ep = rigPt(rand(-cigW * 0.42f, cigW * 0.42f), burnY() + rand(-3f * S, 3f * S))
            embers.add(
                SmokeEmber(
                    x = ep.x,
                    y = ep.y,
                    vx = rand(-26f, 26f) * S, vy = -rand(30f, 80f) * S,
                    r = rand(0.9f, 2.2f) * S, t = 0f, life = rand(0.5f, 1.1f)
                )
            )
        }

        updateParticles(dt)
    }

    private fun updateParticles(dt: Float) {
        for (i in particles.indices.reversed()) {
            val p = particles[i]
            p.t += dt
            if (p.t >= p.life) { particles.removeAt(i); continue }
            p.vy -= 5f * dt * S
            p.vx += sin(p.t * 1.9f + p.ph) * 19f * dt * S + 6f * dt * S
            p.vx *= 1f - 0.55f * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.r += p.gr * dt
            p.ph += p.sp * dt
        }
        for (i in embers.indices.reversed()) {
            val e = embers[i]
            e.t += dt
            if (e.t >= e.life) { embers.removeAt(i); continue }
            e.vy += 40f * dt * S
            e.vx *= 1f - 1.2f * dt
            e.x += e.vx * dt
            e.y += e.vy * dt
        }
        for (i in debris.indices.reversed()) {
            val d = debris[i]
            d.t += dt
            if (d.t >= d.life) { debris.removeAt(i); continue }
            d.vy += 320f * dt * S
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.rot += d.vr * dt
        }
        for (i in blocks.indices.reversed()) {
            val b = blocks[i]
            b.t += dt
            if (b.t >= b.life || b.y > H + 120f) { blocks.removeAt(i); continue }
            b.vy += 720f * dt * S
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.rot += b.vr * dt
        }
    }

    /* ================= 命中区（跟网页版一致，按 S 缩放） ================= */

    /* 烟盒 / 火机是「放在桌上」的，贴底左右两角；按真包比例放大（原来 1:3.7 像玩具） */
    private fun packRect(): FloatArray {
        val slim = packKind == "slim"
        val pw = (if (slim) 58f else 74f) * S * GEAR
        val ph = (if (slim) 112f else 96f) * S * GEAR
        return floatArrayOf(max(16f * S, 14f), H - ph - GEAR_LIFT, pw, ph)
    }

    private fun lighterRect(): FloatArray =
        floatArrayOf(W - 16f * S - 34f * S * GEAR - 2f, H - 58f * S * GEAR - GEAR_LIFT, 34f * S * GEAR, 58f * S * GEAR)

    private fun gearAlpha() = ((gearIdle - 0.85f) / 0.55f).coerceIn(0f, 1f)

    private fun hit(r: FloatArray, x: Float, y: Float): Boolean =
        x >= r[0] - 8f * S && x <= r[0] + r[2] + 10f * S &&
            y >= r[1] - 18f * S && y <= r[1] + r[3] + 10f * S

    fun tapAt(x: Float, y: Float): Boolean {
        /* 收起来的时候不接点击 —— 不然看不见的烟盒还能被点到 */
        if (gearAlpha() > 0.55f) {
            if (hit(packRect(), x, y)) { takeFromPack(); return true }
            if (hit(lighterRect(), x, y)) { lightUp(); return true }
        }
        return false
    }

    /* ================= 绘制 ================= */

    fun render(scope: DrawScope, density: Float, dark: Boolean, tm: TextMeasurer) {
        val t = time
        darkUI = dark
        /* 底部一团很淡的聚焦光：深色走品牌蓝，浅色走白 */
        val spotC = if (dark) Color(0x1F7C9CFF) else Color(0xB8FFFFFF)
        scope.drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(0f to spotC, 0.55f to spotC.copy(alpha = spotC.alpha * 0.42f), 1f to Color.Transparent),
                center = Offset(W / 2f, H * 0.46f),
                radius = max(W, H) * 0.74f
            )
        )

        val g = Geo(ashNow(), body, burnY(), burnY() - ashNow())

        /* 烟盒 / 火机：抽的时候淡出（真人抽的时候它们收在口袋里） */
        val ga = gearAlpha()
        if (ga > 0.01f) {
            val layer = Paint().apply { alpha = ga }
            scope.drawIntoCanvas { it.saveLayer(Rect(0f, 0f, W, H), layer) }
            scope.drawPack(t, dark)
            scope.drawLighter(t)
            scope.drawPackText(tm)
            scope.drawIntoCanvas { it.restore() }
        }

        /* 整根烟（含烟灰、火点、焦面）塞进同一个旋转里画：
           这么写烟身是斜的，烟灰和火点自然跟着斜，不用每个绘制函数各改一套坐标。 */
        scope.withTransform({
            translate(tipX, tipY)
            rotate(degrees = holdA() * 57.2958f, pivot = Offset.Zero)
            scale(holdK, holdK, pivot = Offset.Zero)
            translate(0f, -bottomY)     // 让局部的 bottomY 落在「指间」那个点
        }) {
            drawHandBack()              // 掌背在烟后面
            drawCigarette(g, t, 0f)
            drawFlame(g, t, 0f)
            drawCharTop(g, 0f)
            drawHandFront()             // 手指压在滤嘴前面
        }

        scope.drawBlocks()
        scope.drawEmbers()
        scope.drawSmoke()
        scope.drawDebris()
    }

    private class Geo(val ashL: Float, val bodyL: Float, val burnY: Float, val topY: Float)

    /* ================= 手 ================= */
    /* 整段都画在 rig 的旋转 / 缩放里：本地坐标里烟身竖直、y 向下（朝滤嘴那头），
       手指只要贴着滤嘴摆，烟一斜手自动跟着斜。 */

    private fun handPal(): HandPal {
        val base = if (handWho == "f") HAND_F else HAND_M
        val nail = if (base.nail == null) null else Color(nailColor)
        if (darkUI) return if (base === HAND_F) HandPal(base.fw, base.fl, base.palm, base.skin, base.hi, base.lo, nail) else base
        /* 浅色下把皮肤压深一点，不然白底上一双苍白的手 */
        return HandPal(
            base.fw, base.fl, base.palm,
            shade(base.skin, -0.10f), shade(base.hi, -0.15f), shade(base.lo, -0.10f), nail
        )
    }

    private fun gripY() = bottomY - filterLen * 0.63f

    /** 指头 / 手掌统一用「中心线 + 半宽」建路径：中心线是二次贝塞尔（能带一点弯），
        半宽从指根到指尖收细，两头补半圆。 */
    private fun limbPath(
        x1: Float, y1: Float, x2: Float, y2: Float,
        bend: Float, w0: Float, w1: Float
    ): Path {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        val cbx = (x1 + x2) / 2f + (-dy / len) * bend
        val cby = (y1 + y2) / 2f + (dx / len) * bend
        val n = 14
        val lx = FloatArray(n + 1)
        val ly = FloatArray(n + 1)
        val rx = FloatArray(n + 1)
        val ry = FloatArray(n + 1)
        var t0x = dx / len
        var t0y = dy / len
        var t2x = t0x
        var t2y = t0y
        for (i in 0..n) {
            val t = i / n.toFloat()
            val it = 1f - t
            val px = it * it * x1 + 2f * it * t * cbx + t * t * x2
            val py = it * it * y1 + 2f * it * t * cby + t * t * y2
            var tx = 2f * it * (cbx - x1) + 2f * t * (x2 - cbx)
            var ty = 2f * it * (cby - y1) + 2f * t * (y2 - cby)
            val tl = hypot(tx, ty).coerceAtLeast(0.0001f)
            tx /= tl
            ty /= tl
            val wd = (w0 + (w1 - w0) * t) * 0.5f
            lx[i] = px - ty * wd
            ly[i] = py + tx * wd
            rx[i] = px + ty * wd
            ry[i] = py - tx * wd
            if (i == 0) { t0x = tx; t0y = ty }
            if (i == n) { t2x = tx; t2y = ty }
        }
        val aT = atan2(t2y, t2x)
        val a0 = atan2(t0y, t0x)
        val hpi = PI.toFloat() / 2f
        val path = Path()
        path.moveTo(lx[0], ly[0])
        for (i in 1..n) path.lineTo(lx[i], ly[i])
        for (i in 0..8) {
            val a = aT + hpi - PI.toFloat() * i / 8f
            path.lineTo(x2 + cos(a) * w1 * 0.5f, y2 + sin(a) * w1 * 0.5f)
        }
        for (i in n downTo 0) path.lineTo(rx[i], ry[i])
        for (i in 0..8) {
            val a = a0 - hpi - PI.toFloat() * i / 8f
            path.lineTo(x1 + cos(a) * w0 * 0.5f, y1 + sin(a) * w0 * 0.5f)
        }
        path.close()
        return path
    }

    /** 横截面渐变的两个端点：光固定从「屏幕上侧」打，所以先看截面法线朝哪边 */
    private fun limbDir(x1: Float, y1: Float, x2: Float, y2: Float, w0: Float): Pair<Offset, Offset> {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        var ux = -dy / len
        var uy = dx / len
        if (uy > 0f) { ux = -ux; uy = -uy }
        val h = w0 * 0.5f
        return Offset(x1 - ux * h, y1 - uy * h) to Offset(x1 + ux * h, y1 + uy * h)
    }

    private fun DrawScope.drawFinger(
        x1: Float, y1: Float, x2: Float, y2: Float,
        bend: Float, w: Float, pal: HandPal
    ) {
        // 落影
        drawPath(
            limbPath(x1 + 2f, y1 + 3.4f, x2 + 2f, y2 + 3.4f, bend, w, w * 0.82f),
            color = if (darkUI) Color(0x3D000000) else Color(0x1F7E5C4C)
        )
        // 指身
        val (g0, g1) = limbDir(x1, y1, x2, y2, w)
        drawPath(
            limbPath(x1, y1, x2, y2, bend, w, w * 0.82f),
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to pal.lo, 0.32f to pal.skin, 0.76f to pal.hi, 1f to shade(pal.hi, 0.12f)
                ),
                start = g0, end = g1
            )
        )
        // 高光：一条更细的同形叠上去
        val (h0, h1) = limbDir(x1, y1, x2, y2, w * 0.42f)
        drawPath(
            limbPath(x1, y1, x2, y2, bend, w * 0.42f, w * 0.28f),
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    0.7f to Color.White.copy(alpha = if (darkUI) 0.12f else 0.34f),
                    1f to Color.Transparent
                ),
                start = h0, end = h1
            )
        )
    }

    /** 指节：横着的一道暗线，别让手指像根塑料管 */
    private fun DrawScope.drawCrease(
        x1: Float, y1: Float, x2: Float, y2: Float,
        bend: Float, w: Float, t: Float, alpha: Float
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        val cbx = (x1 + x2) / 2f + (-dy / len) * bend
        val cby = (y1 + y2) / 2f + (dx / len) * bend
        val it = 1f - t
        val px = it * it * x1 + 2f * it * t * cbx + t * t * x2
        val py = it * it * y1 + 2f * it * t * cby + t * t * y2
        var tx = 2f * it * (cbx - x1) + 2f * t * (x2 - cbx)
        var ty = 2f * it * (cby - y1) + 2f * t * (y2 - cby)
        val tl = hypot(tx, ty).coerceAtLeast(0.0001f)
        tx /= tl
        ty /= tl
        val ux = -ty
        val uy = tx
        val hw2 = w * 0.34f
        val path = Path().apply {
            moveTo(px - ux * hw2, py - uy * hw2)
            quadraticTo(px + tx * w * 0.10f, py + ty * w * 0.10f, px + ux * hw2, py + uy * hw2)
        }
        drawPath(
            path,
            color = Color(0xFF5C301E).copy(alpha = alpha),
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
    }

    /** 指甲：女生涂色，男生没有 */
    private fun DrawScope.drawNail(
        x1: Float, y1: Float, x2: Float, y2: Float,
        bend: Float, w: Float, pal: HandPal
    ) {
        val col = if (handWho == "f") Color(nailColor) else pal.nail ?: return
        val dx = x2 - x1
        val dy = y2 - y1
        val len = hypot(dx, dy).coerceAtLeast(0.0001f)
        val cbx = (x1 + x2) / 2f + (-dy / len) * bend
        val cby = (y1 + y2) / 2f + (dx / len) * bend
        val t = 0.76f
        val it = 1f - t
        val px = it * it * x1 + 2f * it * t * cbx + t * t * x2
        val py = it * it * y1 + 2f * it * t * cby + t * t * y2
        var tx = 2f * it * (cbx - x1) + 2f * t * (x2 - cbx)
        var ty = 2f * it * (cby - y1) + 2f * t * (y2 - cby)
        val tl = hypot(tx, ty).coerceAtLeast(0.0001f)
        tx /= tl
        ty /= tl
        var ux = -ty
        var uy = tx
        if (uy > 0f) { ux = -ux; uy = -uy }
        val cx = px + ux * w * 0.20f
        val cy = py + uy * w * 0.20f
        drawLine(
            col,
            Offset(cx - tx * w * 0.16f, cy - ty * w * 0.16f),
            Offset(cx + tx * w * 0.13f, cy + ty * w * 0.13f),
            strokeWidth = w * 0.23f,
            cap = StrokeCap.Round
        )
        drawLine(
            Color.White.copy(alpha = 0.30f),
            Offset(cx - tx * w * 0.14f + ux * w * 0.06f, cy - ty * w * 0.14f + uy * w * 0.06f),
            Offset(cx + tx * w * 0.04f + ux * w * 0.06f, cy + ty * w * 0.04f + uy * w * 0.06f),
            strokeWidth = w * 0.07f,
            cap = StrokeCap.Round
        )
    }

    private fun DrawScope.drawHandBack() {
        val pal = handPal()
        val hw = cigW / 2f
        val fy = gripY()
        val fw = cigW * pal.fw
        val kx = hw + fw * 0.42f
        val sep = hw + fw * 0.52f
        val pw = (sep * 2f + fw * 0.74f) * pal.palm
        val sa = sin(holdA())
        val ca = cos(holdA())
        val len = cigW * 3.7f
        val ax = kx
        val ay = fy
        val bx = ax + sa * len
        val by = ay + ca * len

        /* 掌背 + 手腕：上沿压在中指底下，顺着「屏幕正下方」拖出去，越往下越淡 */
        drawPath(
            limbPath(ax, ay, bx, by, pw * 0.22f, pw, pw * 0.32f),
            brush = Brush.linearGradient(
                colorStops = arrayOf(
                    0f to pal.skin,
                    0.10f to pal.hi,
                    0.34f to pal.skin,
                    0.40f to pal.skin.copy(alpha = 0.88f),
                    0.66f to pal.skin.copy(alpha = 0.20f),
                    1f to pal.skin.copy(alpha = 0f)
                ),
                start = Offset(ax, ay),
                end = Offset(bx, by)
            )
        )

        /* 手指压出来的那圈暗部，让掌背和手指分开，不是一块平皮肤 */
        val aoC = Color(0xFF4A2212).copy(alpha = if (darkUI) 0.26f else 0.13f)
        val aoR = max(fw * 0.95f, sep * 1.15f)
        drawCircle(
            brush = Brush.radialGradient(
                colorStops = arrayOf(0f to aoC, 0.6f to aoC.copy(alpha = aoC.alpha * 0.55f), 1f to Color.Transparent),
                center = Offset(kx + fw * 0.30f, fy + sep * 0.15f),
                radius = aoR
            ),
            radius = aoR,
            center = Offset(kx + fw * 0.30f, fy + sep * 0.15f)
        )

        /* 拇指：从虎口绕到烟后面，只在滤嘴左下露出一点指节 */
        drawFinger(
            kx - fw * 0.10f, fy + sep * 1.50f,
            kx - fw * 2.55f, fy + sep * 0.80f,
            -cigW * 0.30f, fw * 0.94f, pal
        )
    }

    private fun DrawScope.drawHandFront() {
        val pal = handPal()
        val hw = cigW / 2f
        val fy = gripY()
        val fw = cigW * pal.fw
        val fl = cigW * 1.55f * pal.fl
        val kx = hw + fw * 0.42f
        val sep = hw + fw * 0.52f

        // 中指（烟身下侧）
        drawFinger(kx, fy + sep, kx - fl, fy + sep - hw * 0.20f, cigW * 0.10f, fw, pal)
        drawCrease(kx, fy + sep, kx - fl, fy + sep - hw * 0.20f, cigW * 0.10f, fw, 0.58f, if (darkUI) 0.20f else 0.10f)
        drawCrease(kx, fy + sep, kx - fl, fy + sep - hw * 0.20f, cigW * 0.10f, fw, 0.84f, if (darkUI) 0.16f else 0.08f)
        drawNail(kx, fy + sep, kx - fl, fy + sep - hw * 0.20f, cigW * 0.10f, fw, pal)

        // 食指（烟身上侧）
        drawFinger(kx, fy - sep, kx - fl * 0.9f, fy - sep + hw * 0.22f, -cigW * 0.10f, fw * 0.97f, pal)
        drawCrease(kx, fy - sep, kx - fl * 0.9f, fy - sep + hw * 0.22f, -cigW * 0.10f, fw * 0.97f, 0.58f, if (darkUI) 0.20f else 0.10f)
        drawCrease(kx, fy - sep, kx - fl * 0.9f, fy - sep + hw * 0.22f, -cigW * 0.10f, fw * 0.97f, 0.84f, if (darkUI) 0.16f else 0.08f)
        drawNail(kx, fy - sep, kx - fl * 0.9f, fy - sep + hw * 0.22f, -cigW * 0.10f, fw * 0.97f, pal)
    }

    private fun DrawScope.drawCigarette(g: Geo, t: Float, cx: Float) {
        val w = cigW
        val hw = w / 2f
        val paperTop = g.burnY
        val filterTop = bottomY - filterLen
        val paper = hex(brand.paper)

        /* 白纸卷 */
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to shade(paper, -0.24f), 0.06f to shade(paper, -0.15f),
                    0.20f to shade(paper, -0.05f), 0.42f to shade(paper, 0.04f),
                    0.60f to paper, 0.82f to shade(paper, -0.10f), 1f to shade(paper, -0.25f)
                ),
                startX = cx - hw, endX = cx + hw
            ),
            topLeft = Offset(cx - hw, paperTop),
            size = Size(w, filterTop - paperTop + 2f * S)
        )
        /* 纸纹 */
        val lines = floatArrayOf(0.09f, 0.22f, 0.36f, 0.51f, 0.66f, 0.81f, 0.93f)
        for (u in lines) {
            val x = cx - hw + w * u
            drawLine(Color(0x0B8A7F76), Offset(x, paperTop + 2f * S), Offset(x, filterTop), 0.8f)
        }
        /* 靠近燃点的焦黄 */
        val burnA = (0.62f + 0.24f * heat).coerceIn(0f, 1f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color(0xFF78441A).copy(alpha = burnA),
                    0.28f to Color(0xFFB27638).copy(alpha = 0.22f),
                    1f to Color(0xFFB27638).copy(alpha = 0f)
                ),
                startY = paperTop, endY = paperTop + 30f * S
            ),
            topLeft = Offset(cx - hw, paperTop), size = Size(w, 30f * S)
        )
        /* 灰很薄时的燃烧面 */
        if (g.ashL < 9f * S) {
            val a = (0.78f * max(0.25f, 1f - g.ashL / (9f * S))).coerceIn(0f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFF26160A).copy(alpha = a),
                        0.45f to Color(0xFF3A200E).copy(alpha = 0.34f),
                        1f to Color(0xFF3A200E).copy(alpha = 0f)
                    ),
                    startY = paperTop - 1f * S, endY = paperTop + 11f * S
                ),
                topLeft = Offset(cx - hw, paperTop - 1f * S), size = Size(w, 12f * S)
            )
        }
        /* 细焦边 */
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color(0xFF301A0A).copy(alpha = 0.30f),
                    1f to Color(0xFF301A0A).copy(alpha = 0f)
                ),
                startY = paperTop, endY = paperTop + 5f * S
            ),
            topLeft = Offset(cx - hw, paperTop), size = Size(w, 5f * S)
        )

        /* 滤嘴 */
        val filt = hex(brand.filter)
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to shade(filt, -0.44f), 0.12f to shade(filt, -0.22f),
                    0.36f to shade(filt, 0.05f), 0.54f to shade(filt, 0.12f),
                    0.78f to shade(filt, -0.14f), 1f to shade(filt, -0.46f)
                ),
                startX = cx - hw, endX = cx + hw
            ),
            topLeft = Offset(cx - hw, filterTop), size = Size(w, bottomY - filterTop)
        )
        /* 品牌色环 + 环纹 + 收边 */
        drawRect(hex(brand.ring), Offset(cx - hw, filterTop), Size(w, 3.6f * S))
        drawRect(Color(0x47FFF7E8), Offset(cx - hw, filterTop), Size(w, 3.2f * S))
        drawRect(Color(0x215C381A), Offset(cx - hw, filterTop + 7.5f * S), Size(w, 1.6f * S))
        drawRect(Color(0x38FFEED2), Offset(cx - hw, filterTop + 9.1f * S), Size(w, 1.2f * S))
        drawRect(Color(0x294A2C12), Offset(cx - hw, bottomY - 2.4f * S), Size(w, 2.4f * S))
        drawRect(Color(0x2EFFF2DC), Offset(cx - hw, bottomY - 5.4f * S), Size(w, 1.4f * S))

        if (g.ashL > 1f) drawAsh(cx, g.topY, g.burnY, w, g.ashL, 1f)
    }

    /** 烟灰柱：左边缘 → 顶边 → 右边缘围成一个不规则多边形，里面铺纹理与裂纹 */
    private fun DrawScope.drawAsh(cx: Float, top: Float, bottom: Float, w: Float, len: Float, alphaIn: Float) {
        val a = alphaIn
        val hw = w / 2f
        val n = max(3, (len / (9f * S)).toInt())
        val m = 11
        val path = Path()
        var first = true
        fun pt(x: Float, y: Float) {
            if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
        }
        for (i in 0..n) {
            val u = i.toFloat() / n
            val wob = (sin(i * 2.31f + 0.7f) * 0.75f + sin(i * 5.3f) * 0.5f) * S * 0.75f
            pt(cx - hw + 1.5f * S + wob, bottom - len * u)
        }
        for (i in 1 until m) {
            val u = i.toFloat() / m
            val dy = (sin(i * 1.73f + 2.4f) * 3.0f + sin(i * 4.1f) * 2.0f + sin(i * 8.7f) * 1.3f) * S
            pt(cx - hw + w * u, top + dy)
        }
        for (i in n downTo 0) {
            val u = i.toFloat() / n
            val wob = (sin(i * 1.93f + 2.2f) * 0.75f + sin(i * 4.7f + 1f) * 0.5f) * S * 0.75f
            pt(cx + hw - 1.5f * S + wob, bottom - len * u)
        }
        path.close()

        drawPath(
            path,
            Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to Color(0xFF565252), 0.16f to Color(0xFF726E6D), 0.40f to Color(0xFF8B8785),
                    0.60f to Color(0xFF837F7D), 0.84f to Color(0xFF66625F), 1f to Color(0xFF4F4C4C)
                ),
                startX = cx - hw, endX = cx + hw
            ),
            alpha = a
        )

        clipPath(path) {
            /* 噪点（预生成，固定不动；一根烟一辈子就这些点） */
            for (dot in ashDots) {
                drawCircle(
                    Color(0xFF24211F).copy(alpha = dot[3] * a),
                    radius = dot[2] * w * 3f,
                    center = Offset(cx - hw + w * dot[0], top + len * dot[1])
                )
            }
            /* 圆柱暗部 */
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to Color(0x201E1D).copy(alpha = 0f),
                        1f to Color(0x201E1D).copy(alpha = 0.38f * a)
                    ),
                    startX = cx, endX = cx + hw
                ),
                topLeft = Offset(cx, top - 8f * S), size = Size(hw, len + 16f * S)
            )
            /* 顶部焦黑 */
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0x262220).copy(alpha = 0.55f * a),
                        1f to Color(0x262220).copy(alpha = 0f)
                    ),
                    startY = top - 2f * S, endY = top + len * 0.22f
                ),
                topLeft = Offset(cx - hw, top - 4f * S), size = Size(w, len * 0.24f)
            )
            /* 横向裂纹 */
            for (i in 0..2) {
                val y = top + len * (0.22f + i * 0.24f)
                if (y > bottom - 4f * S) break
                val x1 = cx - hw + w * (0.08f + 0.14f * abs(sin(i * 2.3f)))
                val x2 = cx + hw - w * (0.06f + 0.13f * abs(cos(i * 1.7f)))
                val p = Path().apply {
                    moveTo(x1, y)
                    cubicTo(cx - hw * 0.3f, y + 2.2f * S, cx + hw * 0.3f, y - 2.2f * S, x2, y)
                }
                drawPath(p, Color(0x2C2927).copy(alpha = 0.16f * a), style = androidx.compose.ui.graphics.drawscope.Stroke(0.9f * S))
            }
            /* 底部烧穿 */
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0x34180A).copy(alpha = 0f),
                        0.65f to Color(0x401E0C).copy(alpha = 0.22f * a),
                        1f to Color(0x4E240C).copy(alpha = 0.48f * a)
                    ),
                    startY = bottom - 18f * S, endY = bottom + 2f * S
                ),
                topLeft = Offset(cx - hw, bottom - 18f * S), size = Size(w, 20f * S)
            )
        }

        /* 顶部的碎灰块 */
        for (i in 0..6) {
            val u = (i + 0.45f) / 7f
            val px = cx - hw + w * u
            val ww = (2.2f + abs(sin(i * 2.1f)) * 3.6f) * S
            val hh = (1.4f + abs(sin(i * 3.3f)) * 3.2f) * S
            val dy = abs(sin(i * 1.7f + 0.5f)) * 2.4f * S
            val p = Path().apply {
                moveTo(px - ww, top - dy)
                lineTo(px + ww * 0.35f, top - dy - hh)
                lineTo(px + ww, top - dy + hh * 0.45f)
                close()
            }
            drawPath(p, Color(0xFF66625F).copy(alpha = 0.9f * a))
        }
    }

    /** 燃点：外围氛围光 + 横向亮带 + 渗进纸里的暖光 + 核心亮点（都用叠加混合） */
    private fun DrawScope.drawFlame(g: Geo, t: Float, cx: Float) {
        val k = 0.02f + 0.90f * heat
        val flicker = 0.93f + sin(t * 9.1f) * 0.05f + sin(t * 3.3f) * 0.03f
        val hw = cigW / 2f
        val gy = g.burnY

        val R = cigW * (1.34f + 0.34f * heat)
        withTransform({ scale(1f, 0.72f, Offset(cx, gy)) }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFFFA848).copy(alpha = (0.10f * k * flicker).coerceIn(0f, 1f)),
                        0.38f to Color(0xFFFF7422).copy(alpha = (0.17f * k).coerceIn(0f, 1f)),
                        0.72f to Color(0xFFFF6010).copy(alpha = (0.06f * k).coerceIn(0f, 1f)),
                        1f to Color.Transparent
                    ),
                    center = Offset(cx, gy), radius = R
                ),
                radius = R, center = Offset(cx, gy), blendMode = BlendMode.Plus
            )
        }
        withTransform({ scale(1f, 0.36f, Offset(cx, gy)) }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFFFF6D8).copy(alpha = (0.86f * k * flicker).coerceIn(0f, 1f)),
                        0.40f to Color(0xFFFFB656).copy(alpha = (0.78f * k * flicker).coerceIn(0f, 1f)),
                        0.72f to Color(0xFFFF8426).copy(alpha = (0.52f * k * flicker).coerceIn(0f, 1f)),
                        1f to Color.Transparent
                    ),
                    center = Offset(cx, gy), radius = hw * 1.05f
                ),
                radius = hw * 1.05f, center = Offset(cx, gy), blendMode = BlendMode.Plus
            )
        }
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to Color(0xFFFF9E3A).copy(alpha = (0.16f * k * flicker).coerceIn(0f, 1f)),
                    0.4f to Color(0xFFFF8C2C).copy(alpha = (0.13f * k).coerceIn(0f, 1f)),
                    1f to Color.Transparent
                ),
                startY = gy, endY = gy + 30f * S
            ),
            topLeft = Offset(cx - hw, gy), size = Size(cigW, 30f * S),
            blendMode = BlendMode.Plus
        )
        withTransform({ scale(1f, 0.34f, Offset(cx, gy)) }) {
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFFFFCE8).copy(alpha = (0.60f * k * flicker).coerceIn(0f, 1f)),
                        0.6f to Color(0xFFFFD078).copy(alpha = (0.28f * k).coerceIn(0f, 1f)),
                        1f to Color.Transparent
                    ),
                    center = Offset(cx, gy), radius = hw * 0.5f
                ),
                radius = hw * 0.5f, center = Offset(cx, gy), blendMode = BlendMode.Plus
            )
        }
    }

    /** 灰没了以后纸顶那一圈焦黑 */
    private fun DrawScope.drawCharTop(g: Geo, cx: Float) {
        if (g.ashL > 10f * S) return
        val hw = cigW / 2f
        val top = g.burnY
        val a = (1f - g.ashL / (10f * S)).coerceIn(0f, 1f)
        val path = Path()
        path.moveTo(cx - hw, top - 2f * S)
        val n = 9
        for (i in 1 until n) {
            val u = i.toFloat() / n
            val dy = (sin(i * 2.7f) * 2.0f + sin(i * 5.1f) * 1.3f) * S
            path.lineTo(cx - hw + cigW * u, top + dy)
        }
        path.lineTo(cx + hw, top - 2f * S)
        path.lineTo(cx + hw, top + 10f * S)
        path.lineTo(cx - hw, top + 10f * S)
        path.close()
        clipPath(path) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0x24150A).copy(alpha = (0.58f * a).coerceIn(0f, 1f)),
                        0.55f to Color(0x3E220F).copy(alpha = (0.30f * a).coerceIn(0f, 1f)),
                        1f to Color.Transparent
                    ),
                    startY = top - 2f * S, endY = top + 10f * S
                ),
                topLeft = Offset(cx - hw, top - 2f * S), size = Size(cigW, 14f * S)
            )
        }
    }

    private fun DrawScope.drawPack(t: Float, dark: Boolean) {
        val r = packRect()
        val type = packKind
        val base = packBody
        val round = if (type == "soft") 13f * S else 5f * S
        val bx = r[0] + bump * sin(t * 26f) * 3f * S
        val by = r[1]
        val w = r[2]
        val h = r[3]

        /* 右侧厚度 */
        val side = Path().apply {
            moveTo(bx + w - 1f, by + round)
            lineTo(bx + w + 7f * S, by + round + 4f * S)
            lineTo(bx + w + 7f * S, by + h - round + 4f * S)
            lineTo(bx + w - 1f, by + h - round)
            close()
        }
        drawPath(side, shade(base, -0.44f))

        /* 正面 */
        drawRoundRect(
            brush = Brush.linearGradient(
                colorStops = arrayOf(0f to shade(base, 0.16f), 0.45f to base, 1f to shade(base, -0.30f)),
                start = Offset(bx, by), end = Offset(bx + w, by + h)
            ),
            topLeft = Offset(bx, by), size = Size(w, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(round, round)
        )
        /* 翻盖线 / 软包褶皱 + 顶部高光 */
        clipPath(Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = bx, top = by, right = bx + w, bottom = by + h,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(round, round)
                )
            )
        }) {
            if (type != "soft") {
                drawRect(Color(0x4DFFFFFF), Offset(bx + 1.5f * S, by + h * 0.26f), Size(w - 3f * S, 1.6f * S))
                drawRect(Color(0x26000000), Offset(bx + 1.5f * S, by + h * 0.26f + 2f * S), Size(w - 3f * S, 1.3f * S))
            } else {
                for (i in 0..2) {
                    drawLine(
                        Color(0x2EFFFFFF),
                        Offset(bx + w * (0.15f + i * 0.25f), by + 3f * S),
                        Offset(bx + w * (0.25f + i * 0.25f), by + 11f * S),
                        1f * S
                    )
                }
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(0f to Color(0x33FFFFFF), 1f to Color.Transparent),
                    startY = by, endY = by + h * 0.4f
                ),
                topLeft = Offset(bx, by), size = Size(w, h * 0.4f)
            )
        }
        /* 盒面金框 */
        val accent = hex(brand.box2)
        val frame = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = bx + w * 0.11f, top = by + h * 0.29f,
                    right = bx + w * 0.89f, bottom = by + h * 0.71f,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * S, 3f * S)
                )
            )
        }
        drawPath(frame, accent.copy(alpha = 0.85f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * S))
    }

    /** 盒面上的字要过 TextMeasurer（Compose 没有 canvas 的 fillText），所以单独画 */
    private fun DrawScope.drawPackText(tm: TextMeasurer) {
        val r = packRect()
        val bx = r[0]
        val by = r[1]
        val w = r[2]
        val h = r[3]
        val accent = hex(brand.box2)
        val mainSize = min(w * 0.22f, 22f * S)
        val name = packText.ifBlank { brand.name }
        /* 注意：这段是在 scale(density) 之后画的，本地单位就是「网页版的 css px」，
           所以坐标不乘 density；字号要除以 density 才能抵掉外面那层缩放。 */
        val maxW = (w * 0.74f).toInt().coerceAtLeast(8)
        val m = tm.measure(
            name,
            style = TextStyle(
                fontSize = (mainSize / density).sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxW)
        )
        drawText(
            m,
            topLeft = Offset(
                (bx + w / 2f) - m.size.width / 2f,
                (by + h * 0.50f) - m.size.height / 2f
            )
        )
        val sm = tm.measure(
            brand.sub,
            style = TextStyle(fontSize = (10.5f * S / density).sp, color = accent.copy(alpha = 0.72f)),
            maxLines = 1
        )
        drawText(
            sm,
            topLeft = Offset(
                (bx + w / 2f) - sm.size.width / 2f,
                (by + h * 0.63f) - sm.size.height / 2f
            )
        )
    }

    private fun DrawScope.drawLighter(t: Float) {
        val r = lighterRect()
        val base = Color(lighterColor)
        var x = r[0]
        var y = r[1]
        var w = r[2]
        var h = r[3]
        when (lighterType) {
            "press" -> { w = r[2] * 0.79f; h = r[3] * 1.10f; x = r[0] + (r[2] - w) / 2f }
            "electric" -> { w = r[2] * 0.85f; h = r[3] * 0.83f; x = r[0] + (r[2] - w) / 2f; y = r[1] + (r[3] - h) }
        }
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0f to shade(base, -0.46f), 0.18f to shade(base, 0.10f),
                    0.34f to shade(base, 0.30f), 0.62f to base, 1f to shade(base, -0.50f)
                ),
                startX = x, endX = x + w
            ),
            topLeft = Offset(x, y), size = Size(w, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f * S, 4f * S)
        )
        drawRect(Color(0x293C3430), Offset(x + 1.5f * S, y + h * 0.55f), Size(w - 3f * S, 1.2f * S))

        when (lighterType) {
            "flip" -> {
                withTransform({ rotate(-lid * 0.85f * 57.2958f, Offset(x + w / 2f, y)) }) {
                    drawRoundRect(
                        color = shade(base, -0.10f),
                        topLeft = Offset(x, y - 13f * S), size = Size(w, 13f * S),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * S, 3f * S)
                    )
                    drawRect(Color(0x29FFFFFF), Offset(x + 2f * S, y - 12f * S), Size(w - 4f * S, 1.4f * S))
                }
                drawRect(Color(0xDB3A3632), Offset(x + w * 0.31f, y - 3.5f * S), Size(w * 0.38f, 5.5f * S))
                drawRect(Color(0xFFD8C8A6), Offset(x + w * 0.40f, y + 2.5f * S), Size(w * 0.20f, 3.2f * S))
            }
            "press" -> {
                val py = y - 7f * S - lid * 3f * S
                drawRoundRect(
                    color = shade(base, 0.28f),
                    topLeft = Offset(x + w * 0.18f, py), size = Size(w * 0.64f, 9f * S),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * S, 2f * S)
                )
                drawRect(Color(0xD1423C38), Offset(x + w * 0.32f, y - 1.5f * S), Size(w * 0.36f, 3.4f * S))
            }
            else -> {
                drawRect(Color(0xFF57514E), Offset(x + w * 0.28f, y - 5f * S), Size(3.2f * S, 8f * S))
                drawRect(Color(0xFF57514E), Offset(x + w * 0.72f - 3.2f * S, y - 5f * S), Size(3.2f * S, 8f * S))
                if (flame > 0.12f) {
                    drawLine(
                        Color(0x96D7FF).copy(alpha = min(1f, 0.9f * flame + 0.2f)),
                        Offset(x + w * 0.28f + 1.6f * S, y - 4f * S),
                        Offset(x + w * 0.72f - 1.6f * S, y - 4f * S),
                        2.2f * S
                    )
                }
            }
        }

        /* 火苗 */
        if (flame > 0.02f && lighterType != "electric") {
            val fx = x + w / 2f
            val fy = y - 4f * S
            val hh = (15f + 15f * flame) * S
            val fw = (6f + 3f * flame) * S
            val wob = sin(t * 24f) * 2.2f * S
            val p = Path().apply {
                moveTo(fx - fw, fy)
                quadraticBezierTo(fx - fw + wob, fy - hh * 0.62f, fx + wob, fy - hh)
                quadraticBezierTo(fx + fw + wob, fy - hh * 0.55f, fx + fw, fy)
                close()
            }
            drawPath(
                p,
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color(0xFFFF9226).copy(alpha = (0.82f * flame).coerceIn(0f, 1f)),
                        0.45f to Color(0xFFFFCC5C).copy(alpha = (0.74f * flame).coerceIn(0f, 1f)),
                        1f to Color.Transparent
                    ),
                    startY = fy, endY = fy - hh
                ),
                blendMode = BlendMode.Plus
            )
        }
    }

    private fun DrawScope.drawBlocks() {
        for (b in blocks) {
            val over = max(0f, (b.y - (bottomY - 40f)) / 130f)
            val a = max(0f, (1f - Math.pow((b.t / b.life).toDouble(), 1.6).toFloat()) * (1f - over))
            if (a <= 0.02f) continue
            rotate(b.rot * 57.2958f, Offset(b.x, b.y)) {
                drawAsh(b.x, b.y, b.y + b.len, b.w, b.len, a)
            }
        }
    }

    private fun DrawScope.drawEmbers() {
        for (e in embers) {
            val a = 1f - e.t / e.life
            drawCircle(Color(0xFFEC601C).copy(alpha = a * 0.85f), e.r * (0.45f + a * 0.55f), Offset(e.x, e.y))
        }
    }

    private fun DrawScope.drawSmoke() {
        if (particles.isEmpty()) return
        val spr = smokeSprite
        for (p in particles) {
            val life = 1f - p.t / p.life
            val topFade = ((p.y - 26f) / 150f).coerceIn(0f, 1f)
            val a = p.a * Math.pow(life.toDouble(), 1.25).toFloat() * topFade
            if (a <= 0.004f) continue
            val r = p.r
            drawImage(
                image = spr,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(spr.width, spr.height),
                dstOffset = IntOffset((p.x - r).toInt(), (p.y - r).toInt()),
                dstSize = IntSize((r * 2f).toInt().coerceAtLeast(1), (r * 2f).toInt().coerceAtLeast(1)),
                alpha = a.coerceIn(0f, 1f)
            )
        }
    }

    private fun DrawScope.drawDebris() {
        for (x in debris) {
            val a = x.a * (1f - Math.pow((x.t / x.life).toDouble(), 2.0).toFloat())
            if (a <= 0.01f) continue
            rotate(x.rot * 57.2958f, Offset(x.x, x.y)) {
                if (x.r > 2.4f * S) {
                    drawRect(Color(0xFF8B8785).copy(alpha = a), Offset(x.x - x.w / 2f, x.y - x.r / 2f), Size(x.w, x.r))
                } else {
                    drawCircle(Color(0xFF8B8785).copy(alpha = a), x.r, Offset(x.x, x.y))
                }
            }
        }
    }

    /* 一团烟雾的贴图（径向渐变），只烘一次 */
    private fun bakeSmoke(): ImageBitmap {
        val s = 128
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(
            s / 2f, s / 2f, s / 2f,
            intArrayOf(
                Color(0xFFAAA4AE).copy(alpha = 0.40f).toArgb(),
                Color(0xFFB0AAB4).copy(alpha = 0.22f).toArgb(),
                Color(0xFFB8B2BC).copy(alpha = 0.08f).toArgb(),
                Color(0xFFC0BAC4).copy(alpha = 0.025f).toArgb(),
                0x00000000
            ),
            floatArrayOf(0f, 0.26f, 0.56f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(s / 2f, s / 2f, s / 2f, paint)
        return bmp.asImageBitmap()
    }
}

/* ============================================================================
   燃烧声：白噪声 → 带通 → 音量跟着抽吸强度走
   （网页版是 WebAudio 现场生成，这里用 AudioTrack 静态缓冲循环，mechanism 一样）
   ========================================================================= */
private class SmokeAudio {
    private var track: AudioTrack? = null
    private var ready = false

    fun ensure() {
        if (ready) return
        ready = true
        runCatching {
            val rate = 22050
            val len = rate * 2
            val buf = ShortArray(len)
            /* 简单一阶高通 + 一阶低通，把白噪声捏成「烧纸」那种沙沙声 */
            var lp = 0f
            var hpPrev = 0f
            val rnd = Random(7)
            val aLp = 0.55f
            val aHp = 0.92f
            for (i in 0 until len) {
                val white = (rnd.nextFloat() * 2f - 1f) * 0.6f
                lp += (white - lp) * aLp
                val hp = lp - hpPrev
                hpPrev = lp
                val v = (hp * aHp).coerceIn(-1f, 1f)
                buf[i] = (v * 26000).toInt().toShort()
            }
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(len * 2)
                .build()
            t.write(buf, 0, len)
            t.setLoopPoints(0, len, -1)
            t.setVolume(0f)
            t.play()
            track = t
        }
    }

    fun volume(v: Float) {
        runCatching { track?.setVolume(v.coerceIn(0f, 1f)) }
    }

    fun release() {
        runCatching {
            track?.setVolume(0f)
            track?.stop()
            track?.release()
        }
        track = null
        ready = false
    }
}

/* ============================================================================
   界面
   ========================================================================= */

private enum class SmokeSheet { None, Brand, Gear, Lighter, Hand }

@Composable
fun SmokeScreen(onBack: () -> Unit) {
    val pal = LocalXyPal.current
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val sim = remember { SmokeSim(ctx) }
    val audio = remember { SmokeAudio() }
    var sheet by remember { mutableStateOf(SmokeSheet.None) }
    var tick by remember { mutableLongStateOf(0L) }
    val tm = rememberTextMeasurer()

    DisposableEffect(Unit) {
        onDispose {
            sim.save()
            audio.release()
        }
    }

    /* 帧循环：只改普通字段 + tick，画面重画但不重排整棵树 */
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                sim.step(dt)
                if (sim.soundOn) audio.volume(sim.puff * 0.055f) else audio.volume(0f)
                tick++
            }
        }
    }

    Box(Modifier.fillMaxSize()) {

        /* ---------- 画面 ---------- */
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { sim.resize(it.width / density, it.height / density) }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = { off ->
                            val x = off.x / density
                            val y = off.y / density
                            /* 点在烟盒 / 打火机上：取烟或点火，不算抽 */
                            if (!sim.tapAt(x, y)) {
                                sim.startPuff()
                                if (sim.soundOn) audio.ensure()
                                tryAwaitRelease()
                                sim.stopPuff()
                            }
                        }
                    )
                }
        ) {
            @Suppress("UNUSED_EXPRESSION") tick
            withTransform({ scale(density, density, Offset.Zero) }) {
                sim.render(this, density, pal.dark, tm)
            }
        }

        /* ---------- 顶栏 ---------- */
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            @Suppress("UNUSED_EXPRESSION") sim.version
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(pal.rSm.dp))
                        .background(pal.glass)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack, "返回",
                        tint = pal.text, modifier = Modifier.size(19.dp)
                    )
                }
                Text(
                    "赛博抽烟",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.dim
                )
                Spacer(Modifier.width(38.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "${sim.label} · 第 ${sim.count} 根",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 11.5.sp,
                color = pal.mute
            )
        }

        /* ---------- 提示语 ---------- */
        Box(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 118.dp)
        ) {
            Text(
                sim.hint,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = pal.mute.copy(alpha = if (sim.hintFaded) 0f else 1f)
            )
        }

        /* ---------- 底部操作条 ---------- */
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(pal.glass)
                    .padding(horizontal = 7.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockBtn(Icons.Rounded.ArrowDownward, "弹烟灰") { sim.dropAsh() }
                DockBtn(Icons.Rounded.SmokingRooms, "选烟") { sheet = SmokeSheet.Brand }
                DockBtn(Icons.Rounded.Tune, "装备") { sheet = SmokeSheet.Gear }
                DockBtn(
                    if (sim.soundOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                    if (sim.soundOn) "关掉声音" else "打开声音",
                    on = sim.soundOn
                ) {
                    sim.toggleSound()
                    if (sim.soundOn) audio.ensure()
                }
                DockBtn(Icons.Rounded.Refresh, "换一根") { sim.next() }
            }
            Spacer(Modifier.height(9.dp))
            Text("模拟动画 · 吸烟有害健康", fontSize = 10.5.sp, color = pal.mute.copy(alpha = 0.7f))
        }

        /* ---------- 面板 ---------- */
        if (sheet != SmokeSheet.None) {
            SheetScrim(onDismiss = { sheet = SmokeSheet.None })
            SheetPanel(
                title = when (sheet) {
                    SmokeSheet.Brand -> "选一款烟"
                    SmokeSheet.Lighter -> "打火机"
                    SmokeSheet.Hand -> "手"
                    else -> "装备自由搭配"
                },
                onDismiss = { sheet = SmokeSheet.None }
            ) {
                when (sheet) {
                    SmokeSheet.Brand -> BrandSheet(sim) { sheet = SmokeSheet.None }
                    SmokeSheet.Gear -> GearSheet(
                        sim,
                        onLighter = { sheet = SmokeSheet.Lighter },
                        onHand = { sheet = SmokeSheet.Hand }
                    )
                    SmokeSheet.Lighter -> LighterSheet(
                        sim,
                        onPack = { sheet = SmokeSheet.Gear },
                        onHand = { sheet = SmokeSheet.Hand }
                    )
                    SmokeSheet.Hand -> HandSheet(
                        sim,
                        onPack = { sheet = SmokeSheet.Gear },
                        onLighter = { sheet = SmokeSheet.Lighter }
                    )
                    SmokeSheet.None -> Unit
                }
            }
        }
    }
}

@Composable
private fun DockBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    on: Boolean = false,
    onClick: () -> Unit
) {
    val pal = LocalXyPal.current
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(pal.rSm.dp))
            .background(if (on) pal.inkA1.copy(alpha = 0.13f) else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, label,
            tint = if (on) pal.inkA1 else pal.dim,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SheetScrim(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { onDismiss() }
    )
}

@Composable
private fun SheetPanel(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val pal = LocalXyPal.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = pal.rLg.dp, topEnd = pal.rLg.dp))
                .background(pal.bgSoft)
                /* 面板本身也得吃掉点击：Compose 里「有背景」不等于「能拦截」，
                   底下那层遮罩会照收不误 —— 结果点面板空白处就把面板关了。 */
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) {}
                .imePadding()
                .padding(bottom = 10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = pal.dim, modifier = Modifier.weight(1f))
                Text(
                    "完成",
                    fontSize = 12.sp,
                    color = pal.dim,
                    modifier = Modifier
                        .clip(RoundedCornerShape(pal.rSm.dp))
                        .background(pal.glass2)
                        .clickable { onDismiss() }
                        .padding(horizontal = 15.dp, vertical = 7.dp)
                )
            }
            content()
        }
    }
}

@Composable
private fun BrandSheet(sim: SmokeSim, onPicked: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") sim.version
    val pal = LocalXyPal.current
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 26.dp)
    ) {
        SMOKE_BRANDS.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                row.forEachIndexed { idx, b ->
                    val i = SMOKE_BRANDS.indexOf(b)
                    BrandCard(b, i == sim.brandIndex, Modifier.weight(1f)) {
                        sim.pickBrand(i)
                        onPicked()
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BrandCard(b: SmokeBrand, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Column(
        modifier
            .clip(RoundedCornerShape(pal.rSm.dp))
            .background(if (active) pal.inkA1.copy(alpha = 0.13f) else pal.glass)
            .border(
                1.dp,
                if (active) pal.inkA1.copy(alpha = 0.55f) else Color.Transparent,
                RoundedCornerShape(pal.rSm.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        /* 小烟卷：上段纸、下段滤嘴，一条渐变就够 */
        Canvas(Modifier.size(13.dp, 50.dp)) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to shade(hex(b.paper), -0.02f),
                        0.64f to hex(b.paper),
                        0.66f to hex(b.filter),
                        0.82f to hex(b.filter),
                        0.84f to shade(hex(b.filter), -0.32f)
                    ),
                    startY = 0f, endY = h
                ),
                size = Size(w, h)
            )
            drawRect(hex(b.ring).copy(alpha = 0.9f), Offset(0f, h * 0.64f), Size(w, h * 0.02f))
        }
        Spacer(Modifier.height(6.dp))
        Text(b.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.text)
        Text(b.sub, fontSize = 10.sp, color = pal.mute)
    }
}

@Composable
private fun GearSheet(sim: SmokeSim, onLighter: () -> Unit, onHand: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") sim.version
    val pal = LocalXyPal.current
    var text by remember(sim.brandIndex) { mutableStateOf(sim.packText) }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 20.dp)
    ) {
        /* 三个 tab：烟盒 / 打火机 / 手 */
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabPill("烟盒", true, Modifier.weight(1f)) {}
            TabPill("打火机", false, Modifier.weight(1f)) { onLighter() }
            TabPill("手", false, Modifier.weight(1f)) { onHand() }
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("包装盒型")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PACK_TYPES.forEach { (id, name) ->
                Chip(name, sim.packType == id || (sim.packType == null && SMOKE_BRANDS[sim.brandIndex].pack == id)) {
                    sim.setPackType(id)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("盒身配色")
        SwatchRow(PACK_COLORS, sim.packColor?.let { Color(it) } ?: hex(SMOKE_BRANDS[sim.brandIndex].box)) {
            sim.setPackColor(it)
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("盒面文字")
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(8); sim.setPackText(it) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = pal.text),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(pal.inkA1),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(pal.rSm.dp))
                .background(pal.glass)
                .padding(horizontal = 12.dp, vertical = 11.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text("留空则显示品牌名", fontSize = 11.sp, color = pal.mute)
        Spacer(Modifier.height(14.dp))
        Text("点画面左下角的烟盒即可取新烟", fontSize = 11.sp, color = pal.mute)
    }
}

@Composable
private fun LighterSheet(sim: SmokeSim, onPack: () -> Unit, onHand: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") sim.version
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 20.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabPill("烟盒", false, Modifier.weight(1f)) { onPack() }
            TabPill("打火机", true, Modifier.weight(1f)) {}
            TabPill("手", false, Modifier.weight(1f)) { onHand() }
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("打火机类型")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LIGHTER_TYPES.forEach { (id, name) ->
                Chip(name, sim.lighterType == id) { sim.setLighterType(id) }
            }
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("打火机颜色")
        SwatchRow(LIGHTER_COLORS, Color(sim.lighterColor)) { sim.setLighterColor(it) }
        Spacer(Modifier.height(14.dp))
        Text("点画面右下角的打火机即可点火", fontSize = 11.sp, color = LocalXyPal.current.mute)
    }
}

@Composable
private fun HandSheet(sim: SmokeSim, onPack: () -> Unit, onLighter: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") sim.version
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 20.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabPill("烟盒", false, Modifier.weight(1f)) { onPack() }
            TabPill("打火机", false, Modifier.weight(1f)) { onLighter() }
            TabPill("手", true, Modifier.weight(1f)) {}
        }
        Spacer(Modifier.height(16.dp))
        SmallLabel("手")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HAND_WHO.forEach { (id, name) ->
                Chip(name, sim.handWho == id) { sim.setHandWho(id) }
            }
        }
        if (sim.handWho == "f") {
            Spacer(Modifier.height(16.dp))
            SmallLabel("指甲")
            SwatchRow(NAIL_COLORS, Color(sim.nailColor)) { sim.setNailColor(it) }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (sim.handWho == "f") "女的默认换细支 —— 想抽粗支去「烟盒」页签换"
            else "按住画面抽一口，松手会带出一口烟",
            fontSize = 11.sp,
            color = LocalXyPal.current.mute
        )
    }
}

@Composable
private fun SmallLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        color = LocalXyPal.current.mute,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun TabPill(text: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Text(
        text,
        modifier = modifier
            .clip(RoundedCornerShape(pal.rSm.dp))
            .background(if (active) pal.inkA1.copy(alpha = 0.14f) else pal.glass)
            .border(
                1.dp,
                if (active) pal.inkA1.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(pal.rSm.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        textAlign = TextAlign.Center,
        fontSize = 12.5.sp,
        color = if (active) pal.text else pal.dim
    )
}

@Composable
private fun Chip(text: String, active: Boolean, onClick: () -> Unit) {
    val pal = LocalXyPal.current
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(pal.rSm.dp))
            .background(if (active) pal.inkA1.copy(alpha = 0.14f) else pal.glass)
            .border(
                1.dp,
                if (active) pal.inkA1.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(pal.rSm.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 8.dp),
        fontSize = 12.5.sp,
        color = if (active) pal.text else pal.dim
    )
}

@Composable
private fun SwatchRow(colors: List<Long>, active: Color, onPick: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEach { c ->
            val col = Color(c)
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(col)
                    .border(
                        width = if (col == active) 2.dp else 1.dp,
                        color = if (col == active) LocalXyPal.current.inkA1
                        else LocalXyPal.current.outline,
                        shape = RoundedCornerShape(9.dp)
                    )
                    .clickable { onPick(c) }
            )
        }
    }
}

private fun Color.toArgbOf(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()
)
