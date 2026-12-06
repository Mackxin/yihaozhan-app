package xyz.yihaozhan.app.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 壹号栈聊天室 · App 原生实现（2.9.15）
 *
 * 为什么不再用 WebView 打开站点 `#/chat`：
 *  1. 那样是「跳走一页」，聊完还得返回，来回切很不像聊天窗；
 *  2. App 首页是原生的，浮窗盖在原生页面上才是「内置」；
 *  3. WebView 里 Pages 的 index.html 带 `max-age=600`，新版本十分钟才到。
 *
 * 协议跟网页端 `assets/js/chat.js` 一模一样，两端能互相看到消息：
 *  - broker 顺序：EMQX 国内 → EMQX 国际 → Mosquitto 测试，失败轮换 + 指数退避
 *  - topic：`yihaozhan/chat/v1/<房间码>`
 *  - 载荷 JSON：{t:"hi"|"bye"|"msg", ...}
 *  - 只发 QoS 0、**不带 retain** —— 带 retain 的话 broker 会存最后一条，
 *    新进来的人立刻看到「历史」，跟「刷新就没」打架。
 *
 * MQTT 是手写的（Kotlin 里也就一百多行），不引第三方 mqtt 库：
 * Android 上那些库要么绑死 Android Service，要么带一堆 Paho 的旧 API。
 * OkHttp 已经有现成的 WebSocket，够用了。
 */
object ChatHub {

    /* ---------------- 常量（跟网页端逐字对齐） ---------------- */

    private data class Broker(val url: String, val label: String)

    private val BROKERS = listOf(
        Broker("wss://broker-cn.emqx.io:8084/mqtt", "EMQX 国内"),
        Broker("wss://broker.emqx.io:8084/mqtt", "EMQX 国际"),
        Broker("wss://test.mosquitto.org:8081/mqtt", "Mosquitto 测试")
    )

    private const val TOPIC_HEAD = "yihaozhan/chat/v1/"
    const val LOBBY = "LOBBY"
    private const val KEEPALIVE = 60
    private const val PING_EVERY = 20000L
    private const val HI_EVERY = 8000L
    private const val PEER_TTL = 24000L
    private const val RECONNECT_MAX = 15000L
    private const val CONNECT_TIMEOUT = 7000L
    private const val MAX_MSG = 800
    private const val KEEP_MSGS = 300

    private const val SP = "yihaozhan.prefs"
    private const val SP_NAME = "chatName"

    /* ---------------- 对外状态（Compose 直接读） ---------------- */

    /** idle / connecting / open / closed */
    val state = mutableStateOf("idle")

    /** 当前房间码，空串 = 没进任何房间 */
    val room = mutableStateOf("")

    /** 连上的 broker 名，显示在状态行 */
    val broker = mutableStateOf("")

    /** 房间里在线人数（含自己） */
    val online = mutableStateOf(1)

    /** 房间里其他人的名字，按最后一次心跳从新到旧（不含自己）。
        2.9.17：房间面板里的「在线成员」直接读这个 —— 不再自己数 peers，
        那边是 HashMap，没顺序，拿出来排不出「谁刚说话」。 */
    val members = mutableStateOf<List<String>>(emptyList())

    /** 昵称，空串 = 还没取名字 */
    val name = mutableStateOf("")

    /** 消息列表。**内存里这一份就是全部**，关掉就没了 —— 这就是「不存记录」 */
    val msgs = mutableStateListOf<ChatMsg>()

    /** 收起成胶囊时攒的未读数 */
    val unread = mutableStateOf(0)

    /** 界面现在是收成胶囊的状态？由 [ui.ChatOverlay] 同步进来 ——
        只有收着的时候别人说话才算「未读」，面板开着就一直看得到 */
    val minimized = mutableStateOf(false)

    val isOpen: Boolean get() = state.value == "open"

    /* ---------------- 内部状态 ---------------- */

    private val main = Handler(Looper.getMainLooper())
    private var ws: WebSocket? = null
    private var buf = ByteArray(0)
    private var myId = ""
    private val sent = HashSet<String>()
    private val peers = HashMap<String, Long>()
    private val peerNames = HashMap<String, String>()
    private var brokerIdx = -1
    private var retry = 0
    private var connecting = false

    private var pingJob: Runnable? = null
    private var hiJob: Runnable? = null
    private var pruneJob: Runnable? = null
    private var retryJob: Runnable? = null
    private var timeoutJob: Runnable? = null

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)   // WebSocket 不要读超时
            .pingInterval(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /* ---------------- 名字 ---------------- */

    fun loadName(ctx: Context) {
        if (name.value.isNotBlank()) return
        name.value = ctx.getSharedPreferences(SP, Context.MODE_PRIVATE)
            .getString(SP_NAME, "").orEmpty()
    }

    fun saveName(ctx: Context, v: String) {
        val n = v.trim().take(16)
        name.value = n
        ctx.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putString(SP_NAME, n).apply()
        /* 已经在房间里：把新名字报一遍，别人的在线列表立刻跟着变 */
        if (state.value == "open") sayHi()
    }

    /* ---------------- 进 / 出房间 ---------------- */

    fun join(roomCode: String, nick: String) {
        val r = normRoom(roomCode).ifBlank { LOBBY }
        if (nick.isNotBlank()) name.value = nick.trim().take(16)

        /* 已经在同一个房间里还连着：不动连接，只清未读 */
        if (r == room.value && state.value == "open") {
            unread.value = 0
            return
        }
        /* 换房间前先喊一声 bye：不喊的话，旧房间里的人要干等 24 秒心跳超时
           才看见你消失 —— 跟网页端 disconnect() 一个道理 */
        if (state.value == "open") publish(JSONObject().put("t", "bye").put("i", myId))
        closeSocket()
        msgs.clear()
        sent.clear()
        peers.clear()
        peerNames.clear()
        members.value = emptyList()
        unread.value = 0
        myId = "a" + rid(10)
        room.value = r
        retry = 0
        brokerIdx = -1
        connect()
    }

    /** 主动离开：先喊一声 bye（别人的在线列表立刻少一个），再断 */
    fun leave() {
        if (state.value == "open") publish(JSONObject().put("t", "bye").put("i", myId))
        closeSocket()
        room.value = ""
        state.value = "idle"
        msgs.clear()
        peers.clear()
        peerNames.clear()
        members.value = emptyList()
        online.value = 1
        unread.value = 0
    }

    /** 只断网、不清空（切到后台时用；回来再 [reconnectIfNeeded]） */
    fun pause() {
        if (state.value != "idle") {
            if (state.value == "open") publish(JSONObject().put("t", "bye").put("i", myId))
            closeSocket()
            state.value = "closed"
        }
    }

    fun reconnectIfNeeded() {
        if (room.value.isNotBlank() && ws == null) {
            retry = 0
            connect()
        }
    }

    /* ---------------- 发送 ---------------- */

    fun send(text: String): Boolean {
        val body = text.trim().take(MAX_MSG)
        if (body.isEmpty() || state.value != "open") return false
        val id = rid(12)
        sent.add(id)
        val obj = JSONObject()
            .put("t", "msg").put("i", id).put("u", myId)
            .put("n", name.value.ifBlank { "匿名" })
            .put("m", body).put("at", System.currentTimeMillis())
        if (!publish(obj)) return false
        addMsg(
            ChatMsg(
                id = id,
                userId = myId,
                name = name.value.ifBlank { "匿名" },
                text = body,
                at = System.currentTimeMillis(),
                mine = true
            )
        )
        return true
    }

    /* ---------------- 连接 ---------------- */

    private fun connect() {
        val r = room.value
        if (r.isBlank()) return
        closeSocket()

        var idx = (brokerIdx + 1) % BROKERS.size
        if (retry > 0 && idx == 0 && brokerIdx == BROKERS.size - 1) {
            brokerIdx = -1
            idx = 0
        }
        brokerIdx = idx
        val b = BROKERS[idx]
        broker.value = b.label
        state.value = "connecting"
        connecting = true
        buf = ByteArray(0)

        val req = Request.Builder()
            .url(b.url)
            /* MQTT over WebSocket 必须声明子协议 mqtt，否则 EMQX 会直接 400 */
            .addHeader("Sec-WebSocket-Protocol", "mqtt")
            .build()

        timeoutJob = Runnable {
            if (connecting) {
                connecting = false
                ws?.cancel()
                ws = null
                failAndRetry()
            }
        }.also { main.postDelayed(it, CONNECT_TIMEOUT) }

        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                /* 已经换成别的连接了就别再发 CONNECT，不然两台 broker 都收到 */
                main.post { if (ws === webSocket) webSocket.send(frameConnect("xy" + rid(10))) }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                feed(bytes.toByteArray())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                feed(text.toByteArray(Charsets.UTF_8))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                main.post { onSocketGone(webSocket) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                main.post { onSocketGone(webSocket) }
            }
        })
    }

    private fun onSocketGone(socket: WebSocket) {
        if (ws !== socket && ws != null) return
        ws = null
        connecting = false
        cancelJobs()
        if (room.value.isBlank()) return
        state.value = "closed"
        failAndRetry()
    }

    private fun failAndRetry() {
        if (room.value.isBlank()) return
        retry++
        val wait = minOf(1200L * Math.pow(1.6, minOf(retry, 6).toDouble()).toLong(), RECONNECT_MAX)
        retryJob?.let { main.removeCallbacks(it) }
        retryJob = Runnable {
            if (room.value.isNotBlank()) connect()
        }.also { main.postDelayed(it, wait) }
    }

    private fun closeSocket() {
        cancelJobs()
        connecting = false
        ws?.let {
            it.close(1000, null)
            it.cancel()
        }
        ws = null
    }

    private fun cancelJobs() {
        listOf(pingJob, hiJob, pruneJob).forEach { j -> j?.let { main.removeCallbacks(it) } }
        pingJob = null; hiJob = null; pruneJob = null
        retryJob?.let { main.removeCallbacks(it) }
        timeoutJob?.let { main.removeCallbacks(it) }
    }

    /* ---------------- 收包 ---------------- */

    private fun feed(chunk: ByteArray) {
        buf += chunk
        var off = 0
        while (buf.size - off >= 2) {
            val type = (buf[off].toInt() and 0xff) shr 4
            var rl = 0
            var mul = 1
            var i = off + 1
            var complete = false
            while (i < buf.size && i <= off + 4) {
                val b = buf[i].toInt() and 0xff
                i++
                rl += (b and 0x7f) * mul
                mul *= 128
                if (b and 0x80 == 0) { complete = true; break }
            }
            if (!complete) return
            val total = i + rl
            if (buf.size < total) return
            val pkt = buf.copyOfRange(off, total)
            val body = buf.copyOfRange(i, total)
            off = total
            handlePacket(type, pkt, body)
        }
        if (off > 0) buf = buf.copyOfRange(off, buf.size)
    }

    private fun handlePacket(type: Int, pkt: ByteArray, body: ByteArray) {
        when (type) {
            2 -> {
                val rc = if (body.size > 1) body[1].toInt() else 1
                if (rc == 0) {
                    connecting = false
                    retry = 0
                    timeoutJob?.let { main.removeCallbacks(it) }
                    state.value = "open"
                    ws?.send(frameSubscribe(TOPIC_HEAD + room.value, 1))
                    pingJob = object : Runnable {
                        override fun run() {
                            ws?.send(byteArrayOf(0xC0.toByte(), 0x00).toByteString())
                            main.postDelayed(this, PING_EVERY)
                        }
                    }.also { main.postDelayed(it, PING_EVERY) }
                    hiJob = object : Runnable {
                        override fun run() {
                            sayHi()
                            main.postDelayed(this, HI_EVERY)
                        }
                    }.also { main.postDelayed(it, HI_EVERY) }
                    pruneJob = object : Runnable {
                        override fun run() {
                            prunePeers()
                            main.postDelayed(this, 4000)
                        }
                    }.also { main.postDelayed(it, 4000) }
                    main.postDelayed({ sayHi() }, 120L)
                } else {
                    failAndRetry()
                }
            }
            3 -> {
                if (body.size < 2) return
                val tl = ((body[0].toInt() and 0xff) shl 8) or (body[1].toInt() and 0xff)
                if (body.size < 2 + tl) return
                val topic = String(body, 2, tl, Charsets.UTF_8)
                val flags = pkt[0].toInt() and 0x0f
                val qos = (flags shr 1) and 3
                val start = 2 + tl + if (qos > 0) 2 else 0
                if (start > body.size) return
                if (topic == TOPIC_HEAD + room.value) {
                    onPayload(String(body, start, body.size - start, Charsets.UTF_8))
                }
            }
            /* 13 = PINGRESP，活着就行；9 = SUBACK，不用管 */
        }
    }

    private fun onPayload(txt: String) {
        val d = try { JSONObject(txt) } catch (e: Exception) { return }
        when (d.optString("t")) {
            "hi" -> {
                val id = d.optString("i")
                if (id.isBlank() || id == myId) return
                val known = peers.containsKey(id)
                peers[id] = System.currentTimeMillis()
                peerNames[id] = d.optString("n").take(16).ifBlank { "匿名" }
                /* 听见陌生人先自报一次 —— 两边都这么干，最多两轮就停 */
                if (!known) sayHi()
                paintPeople()
            }
            "bye" -> {
                val id = d.optString("i")
                if (id.isNotBlank() && peers.remove(id) != null) {
                    peerNames.remove(id)
                    paintPeople()
                }
            }
            "msg" -> {
                val id = d.optString("i")
                if (id.isBlank() || sent.contains(id)) return
                val body = d.optString("m").take(MAX_MSG)
                if (body.isBlank()) return
                val uid = d.optString("u")
                if (uid.isNotBlank() && uid != myId) {
                    peers[uid] = System.currentTimeMillis()
                    peerNames[uid] = d.optString("n").take(16).ifBlank { "匿名" }
                    paintPeople()
                }
                addMsg(
                    ChatMsg(
                        id = id,
                        userId = uid,
                        name = d.optString("n").take(16).ifBlank { "匿名" },
                        text = body,
                        at = d.optLong("at").takeIf { it > 0 } ?: System.currentTimeMillis(),
                        mine = uid == myId
                    )
                )
            }
        }
    }

    private fun sayHi() {
        if (state.value != "open") return
        publish(
            JSONObject().put("t", "hi").put("i", myId)
                .put("n", name.value.ifBlank { "匿名" })
                .put("at", System.currentTimeMillis())
        )
    }

    private fun publish(obj: JSONObject): Boolean {
        val w = ws ?: return false
        if (state.value != "open") return false
        return try {
            w.send(framePublish(TOPIC_HEAD + room.value, obj.toString().toByteArray(Charsets.UTF_8)))
        } catch (e: Exception) {
            false
        }
    }

    private fun prunePeers() {
        val now = System.currentTimeMillis()
        val dead = peers.filterValues { now - it > PEER_TTL }.keys.toList()
        if (dead.isNotEmpty()) {
            dead.forEach { peers.remove(it); peerNames.remove(it) }
            paintPeople()
        }
    }

    private fun paintPeople() {
        online.value = peers.size + 1
        /* 按最后心跳时间排 —— 刚说话的人排前面，跟网页端同一个规则。
           名字可能重复（两个「访客813」），所以不 distinct，重复就并排显示两个。 */
        val now = System.currentTimeMillis()
        members.value = peers.entries
            .filter { now - it.value <= PEER_TTL }
            .sortedByDescending { it.value }
            .mapNotNull { peerNames[it.key] }
    }

    private fun addMsg(m: ChatMsg) {
        msgs.add(m)
        if (!m.mine && minimized.value) unread.value++
        if (msgs.size > KEEP_MSGS) {
            repeat(msgs.size - KEEP_MSGS) { msgs.removeAt(0) }
        }
    }

    /* ---------------- MQTT 帧 ---------------- */

    private fun frameConnect(clientId: String): ByteString {
        val body = str16("MQTT") +
            byteArrayOf(0x04, 0x02) +
            u16(KEEPALIVE) +
            str16(clientId)
        return frame(0x10, body).toByteString()
    }

    private fun frameSubscribe(topic: String, pid: Int): ByteString =
        frame(0x82, u16(pid) + str16(topic) + byteArrayOf(0x00)).toByteString()

    private fun framePublish(topic: String, payload: ByteArray): ByteString =
        /* 0x30 = PUBLISH + QoS0 + **retain 0** */
        frame(0x30, str16(topic) + payload).toByteString()

    private fun frame(type: Int, body: ByteArray): ByteArray =
        byteArrayOf(type.toByte()) + vbi(body.size) + body

    private fun str16(s: String): ByteArray {
        val b = s.toByteArray(Charsets.UTF_8)
        return u16(b.size) + b
    }

    private fun u16(n: Int): ByteArray =
        byteArrayOf(((n shr 8) and 0xff).toByte(), (n and 0xff).toByte())

    private fun vbi(n0: Int): ByteArray {
        var n = n0
        val out = ArrayList<Byte>()
        do {
            var d = n % 128
            n /= 128
            if (n > 0) d = d or 0x80
            out.add(d.toByte())
        } while (n > 0)
        return out.toByteArray()
    }

    /* ---------------- 小工具 ---------------- */

    private const val ALPHA = "0123456789abcdefghijklmnopqrstuvwxyz"

    private fun rid(n: Int): String {
        val sb = StringBuilder(n)
        repeat(n) { sb.append(ALPHA[(Math.random() * ALPHA.length).toInt()]) }
        return sb.toString()
    }

    fun normRoom(r: String): String =
        r.replace(Regex("[^A-Za-z0-9]"), "").uppercase().take(24)

    /* 房间码：去掉 0/o/1/i/l 这类念出来会搞混的字符，跟网页端同一套字母表。
       以前直接用 rid(8).uppercase()，会生成「01LI0O」这种东西，
       口头报码时对方十次有三次听错。 */
    private const val ROOM_ALPHA = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun newRoom(): String {
        val sb = StringBuilder(8)
        repeat(8) { sb.append(ROOM_ALPHA[(Math.random() * ROOM_ALPHA.length).toInt()]) }
        return sb.toString()
    }
}

/** 一条消息。不做持久化 —— 只活在 ChatHub.msgs 这个数组里 */
data class ChatMsg(
    val id: String,
    val userId: String,
    val name: String,
    val text: String,
    val at: Long,
    val mine: Boolean
)
