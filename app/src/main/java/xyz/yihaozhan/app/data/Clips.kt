package xyz.yihaozhan.app.data

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 一条剪藏（读到一半的好文章）。
 *
 * App 2.9.32：对齐网页端 `#/space/clips`（IndexedDB 的 `readingList`）——
 * 字段一一对应：标题 / 网址 / 描述 / 摘录 / 状态（未读·在读·已读）/ 进度 / 个人备注 / 标签。
 */
@Serializable
data class Clip(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val desc: String = "",
    val excerpt: String = "",
    /** 封面（预留，App 端暂不抓封面） */
    val cover: String = "",
    /** unread 未读 / reading 在读 / done 已读 */
    val status: String = "unread",
    /** 0..100 */
    val progress: Int = 0,
    val note: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

/**
 * 剪藏仓库。存 SharedPreferences（`yihaozhan.clips`，键 `items`），
 * 跟 [Notes] / [Todos] 一个套路：mutableStateOf 兜着，改一条列表立刻跟着变。
 */
@Stable
class Clips private constructor(ctx: Context) {

    private val sp = ctx.applicationContext
        .getSharedPreferences("yihaozhan.clips", Context.MODE_PRIVATE)

    var items: List<Clip> by mutableStateOf(read())
        private set

    val active: List<Clip>
        get() = items.sortedByDescending { it.updatedAt.takeIf { t -> t > 0 } ?: it.createdAt }

    val allTags: List<String>
        get() = items.flatMap { it.tags }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { it.key }

    fun add(
        url: String,
        title: String = "",
        desc: String = "",
        excerpt: String = "",
        tags: List<String> = emptyList(),
        status: String = "unread"
    ): Clip? {
        val u = url.trim()
        val t = title.trim()
        val d = desc.trim()
        if (u.isEmpty() && t.isEmpty() && d.isEmpty()) return null
        val now = System.currentTimeMillis()
        val one = Clip(
            id = uid(), title = t, url = u, desc = d, excerpt = excerpt.trim(),
            status = status.takeIf { it in setOf("unread", "reading", "done") } ?: "unread",
            tags = normTags(tags), createdAt = now, updatedAt = now
        )
        items = listOf(one) + items
        persist()
        return one
    }

    fun byId(id: String): Clip? = items.firstOrNull { it.id == id }

    fun update(
        id: String,
        title: String? = null,
        url: String? = null,
        desc: String? = null,
        excerpt: String? = null,
        tags: List<String>? = null
    ) {
        val old = byId(id) ?: return
        val one = old.copy(
            title = title?.trim() ?: old.title,
            url = url?.trim() ?: old.url,
            desc = desc?.trim() ?: old.desc,
            excerpt = excerpt?.trim() ?: old.excerpt,
            tags = tags?.let { normTags(it) } ?: old.tags,
            updatedAt = System.currentTimeMillis()
        )
        items = items.map { if (it.id == id) one else it }
        persist()
    }

    fun setStatus(id: String, status: String) {
        if (status !in setOf("unread", "reading", "done")) return
        items = items.map {
            if (it.id != id) it else it.copy(
                status = status,
                progress = if (status == "done") 100 else it.progress,
                updatedAt = System.currentTimeMillis()
            )
        }
        persist()
    }

    fun setProgress(id: String, progress: Int) {
        val p = progress.coerceIn(0, 100)
        items = items.map {
            if (it.id != id) it else it.copy(
                progress = p,
                status = when {
                    p >= 100 -> "done"
                    p > 0 && it.status == "unread" -> "reading"
                    else -> it.status
                },
                updatedAt = System.currentTimeMillis()
            )
        }
        persist()
    }

    fun setNote(id: String, note: String) {
        items = items.map {
            if (it.id != id) it else it.copy(note = note.take(600), updatedAt = System.currentTimeMillis())
        }
        persist()
    }

    fun remove(id: String) {
        items = items.filterNot { it.id == id }
        persist()
    }

    private fun read(): List<Clip> = runCatching {
        sp.getString("items", null)?.let { JSON.decodeFromString(LIST, it) } ?: emptyList()
    }.getOrDefault(emptyList())

    private fun persist() {
        sp.edit().putString("items", JSON.encodeToString(LIST, items)).apply()
    }

    companion object {
        private val LIST = ListSerializer(Clip.serializer())
        private val JSON = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        @Volatile
        private var inst: Clips? = null

        fun of(ctx: Context): Clips = inst ?: synchronized(this) {
            inst ?: Clips(ctx.applicationContext).also { inst = it }
        }

        fun uid(): String =
            System.currentTimeMillis().toString(36) + (100000..999999).random().toString(36)

        private fun normTags(v: List<String>): List<String> =
            v.map { it.trim().removePrefix("#").trim().take(20) }
                .filter { it.isNotEmpty() }.distinct().take(8)
    }
}
