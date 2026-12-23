package xyz.yihaozhan.app.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.json.JSONObject
import xyz.yihaozhan.app.QuickWidget
import xyz.yihaozhan.app.YiApp
import xyz.yihaozhan.app.reader.data.db.SpaceDao
import xyz.yihaozhan.app.reader.data.db.SpaceRow
import java.io.File
import kotlin.random.Random

/**
 * App 3.0：私人数据统一模型。
 *
 * 字段跟 Web 端 `XYDB`（IndexedDB）同一套规范：
 * `id / type / title / content / tags / createdAt / updatedAt / deletedAt / version`，
 * 外加 `extra`（JSON 字符串，放各类型自己的小字段：置顶、待办完成态、图片路径等）。
 *
 * type 取值：`idea`（灵感随记）/ `inbox`（待整理）/ `extract`（摘录）/ `note`（随手记）/ `todo`（待办）。
 * 只在本机，绝不进公开内容，也不跟 app.json 混在一起。
 */
@Serializable
data class SpaceItem(
    val id: String = "",
    val type: String = "note",
    val title: String = "",
    val content: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long = 0L,
    val version: Int = 1,
    val extra: String = ""
) {
    val isActive: Boolean get() = deletedAt == 0L
}

/** 本地附件（分享进来的图片 / 文件）落盘：`filesDir/space_files/`，只存本机 */
object SpaceFiles {

    fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "space_files").apply {
        if (!exists()) mkdirs()
    }

    fun list(ctx: Context): List<File> = dir(ctx).listFiles()?.filter { it.isFile } ?: emptyList()

    fun count(ctx: Context): Int = list(ctx).size

    fun totalBytes(ctx: Context): Long = list(ctx).sumOf { it.length() }

    /**
     * 把外部分享进来的 content:// 流拷进私有目录，返回本地绝对路径；失败返回 null。
     * 不申请存储权限 —— 分享进来的 Uri 自带读授权，拷完就跟来源无关了。
     */
    fun saveUri(ctx: Context, uri: Uri, mime: String?): String? = runCatching {
        val type = mime?.takeIf { it.isNotBlank() }
            ?: ctx.contentResolver.getType(uri)
            ?: "application/octet-stream"
        val ext = when {
            type.startsWith("image/png") -> "png"
            type.startsWith("image/webp") -> "webp"
            type.startsWith("image/gif") -> "gif"
            type.startsWith("image/") -> "jpg"
            type.startsWith("audio/") -> "m4a"
            type.startsWith("video/") -> "mp4"
            type.contains("pdf") -> "pdf"
            type.startsWith("text/") -> "txt"
            else -> "bin"
        }
        val f = File(
            dir(ctx),
            "att-" + System.currentTimeMillis().toString(36) + "-" + Random.nextInt(1000, 10000) + "." + ext
        )
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            f.outputStream().use { out -> input.copyTo(out) }
        } ?: return@runCatching null
        if (f.length() <= 0L) {
            f.delete()
            null
        } else f.absolutePath
    }.getOrNull()

    /** 按本地路径删掉附件（不存在就忽略） */
    fun delete(path: String) {
        if (path.isBlank()) return
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }
}

/**
 * 私人数据的统一仓库（App 3.0）。
 *
 * 定位：SharedPreferences 里那几份老仓库（[Local] 随记/收集箱/摘录、[Notes]、[Todos]）仍是界面直接读写的唯一真源；
 * [SpaceStore] 把它们全量镜像进 Room 的 `space_items` 表（[SpaceDao]），做三件事：
 *  1. 统一索引 —— 设置页看总数、Widget 看汇总；
 *  2. 统一搜索 / 导出备份 / 以后接云同步时的标准数据源；
 *  3. 离线可用 —— 写老仓库是同步落盘，本类只是异步镜像，哪怕 Room 写失败也不影响界面数据。
 *
 * 为什么镜像而不是把老界面全部改读 Room：老数据在 SharedPreferences 里已经跟网页版导出格式对齐，
 * 界面继续读它，升级零风险；Room 负责「统一表 + 为 3.0 之后的同步/搜索/备份铺路」。
 */
@Stable
class SpaceStore private constructor(ctx: Context) {

    private val app: Context = ctx.applicationContext
    private val dao: SpaceDao? = runCatching {
        (app as YiApp).database.spaceDao()
    }.getOrNull()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loaded = false

    /** 内存镜像：每次镜像写入后更新，Compose 读它是响应式的 */
    var items: List<SpaceItem> by mutableStateOf(emptyList())
        private set

    /** 已从 Room 读过（哪怕是空表） */
    var dbReady: Boolean by mutableStateOf(false)
        private set

    val active: List<SpaceItem> get() = items.filter { it.isActive }

    fun count(type: String): Int = items.count { it.type == type && it.isActive }

    fun byId(id: String): SpaceItem? = items.firstOrNull { it.id == id }

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        scope.launch {
            val rows = runCatching { dao?.all() }.getOrNull() ?: emptyList()
            withContext(Dispatchers.Main) {
                if (rows.isNotEmpty() && items.isEmpty()) items = rows.map { it.toItem() }
                dbReady = dao != null
            }
        }
    }

    /** 统一搜索：普通包含 + 拼音首字母（复用 [Py.hit]，跟导航搜索一个口径） */
    fun search(q: String, limit: Int = 20): List<SpaceItem> {
        val n = q.trim()
        if (n.isEmpty()) return emptyList()
        return active
            .filter { Py.hit(n, it.title, it.content + " " + it.tags.joinToString(" ")) }
            .sortedByDescending { it.updatedAt }
            .take(limit)
    }

    /**
     * 把老仓库全量镜像进 Room。
     * 在快照数据变化时调用（MainActivity 里的 snapshotFlow），整表替换。
     */
    fun syncFrom(local: Local, notes: Notes, todos: Todos, clips: Clips? = null, timeline: TimelineStore? = null) {
        val rows = buildRows(local, notes, todos, clips, timeline)
        scope.launch {
            runCatching { dao?.replaceAll(rows) }
            withContext(Dispatchers.Main) {
                items = rows.map { it.toItem() }
                dbReady = dao != null
                runCatching { QuickWidget.refresh(app) }
            }
        }
    }

    companion object {
        @Volatile
        private var inst: SpaceStore? = null

        fun of(ctx: Context): SpaceStore =
            inst ?: synchronized(this) {
                inst ?: SpaceStore(ctx.applicationContext).also { inst = it }
            }

        private val TAG_RE = Regex("(?:^|\\s)#([\\p{L}\\p{N}_-]{1,20})")

        private fun firstLine(s: String): String =
            s.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(48).orEmpty()

        private fun tagsOf(text: String): List<String> =
            TAG_RE.findAll(text).map { it.groupValues[1] }.distinct().take(8).toList()

        private fun buildRows(
            local: Local, notes: Notes, todos: Todos, clips: Clips?, timeline: TimelineStore?
        ): List<SpaceRow> {
            val out = ArrayList<SpaceRow>()
            /* 灵感随记 */
            local.ideas.forEach { i ->
                out += SpaceRow(
                    id = "idea:" + i.id, type = "idea",
                    title = firstLine(i.text), content = i.text,
                    tags = tagsOf(i.text).joinToString(","),
                    createdAt = i.ts, updatedAt = i.ts, deletedAt = 0L, version = 1,
                    extra = JSONObject().put("pinned", i.pinned).toString()
                )
            }
            /* 待整理（外部分享进来的） */
            local.inbox.forEach { b ->
                out += SpaceRow(
                    id = "inbox:" + b.id, type = "inbox",
                    title = firstLine(b.text), content = b.text,
                    tags = "",
                    createdAt = b.ts, updatedAt = b.ts, deletedAt = 0L, version = 1,
                    extra = JSONObject().put("url", b.url).put("img", b.img).toString()
                )
            }
            /* 摘录 */
            local.extracts.forEach { e ->
                out += SpaceRow(
                    id = "extract:" + e.id, type = "extract",
                    title = e.postTitle.ifBlank { firstLine(e.text) }, content = e.text,
                    tags = "",
                    createdAt = e.ts, updatedAt = e.ts, deletedAt = 0L, version = 1,
                    extra = JSONObject().put("postId", e.postId).toString()
                )
            }
            /* 随手记（含回收站，deletedAt 非 0 就是软删） */
            notes.notes.forEach { n ->
                out += SpaceRow(
                    id = "note:" + n.id, type = "note",
                    title = n.title, content = n.content,
                    tags = n.tags.joinToString(","),
                    createdAt = n.createdAt, updatedAt = n.updatedAt,
                    deletedAt = n.deletedAt ?: 0L, version = 1,
                    extra = JSONObject().put("pinned", n.pinned).toString()
                )
            }
            /* 待办 */
            todos.items.forEach { t ->
                out += SpaceRow(
                    id = "todo:" + t.id, type = "todo",
                    title = t.text, content = "",
                    tags = "",
                    createdAt = t.at, updatedAt = maxOf(t.at, t.doneAt),
                    deletedAt = 0L, version = 1,
                    extra = JSONObject()
                        .put("done", t.done).put("due", t.due).put("pri", t.pri)
                        .put("doneAt", t.doneAt).toString()
                )
            }
            /* App 2.9.32：剪藏（align 网页端 readingList） */
            clips?.items?.forEach { c ->
                out += SpaceRow(
                    id = "clip:" + c.id, type = "clip",
                    title = c.title.ifBlank { c.url }, content = c.desc + (if (c.note.isNotBlank()) "\n" + c.note else ""),
                    tags = c.tags.joinToString(","),
                    createdAt = c.createdAt, updatedAt = c.updatedAt, deletedAt = 0L, version = 1,
                    extra = JSONObject().put("url", c.url).put("excerpt", c.excerpt)
                        .put("status", c.status).put("progress", c.progress)
                        .put("note", c.note).toString()
                )
            }
            /* App 2.9.32：时间线手动条目 */
            timeline?.items?.forEach { t ->
                out += SpaceRow(
                    id = "timeline:" + t.id, type = "timeline",
                    title = t.text.take(40), content = t.text, tags = "",
                    createdAt = t.at, updatedAt = t.at, deletedAt = 0L, version = 1,
                    extra = ""
                )
            }
            return out
        }
    }
}

private fun SpaceRow.toItem(): SpaceItem = SpaceItem(
    id = id, type = type, title = title, content = content,
    tags = if (tags.isBlank()) emptyList() else tags.split(",").filter { it.isNotBlank() },
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    version = version, extra = extra
)
