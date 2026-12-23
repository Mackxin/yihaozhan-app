package xyz.yihaozhan.app.data

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 时间线上手动记的一笔（例：读完某篇文章、和谁聊了一个想法…） */
@Serializable
data class TlNote(
    val id: String = "",
    val text: String = "",
    val at: Long = 0L
)

/**
 * 时间线手动条目的仓库（App 2.9.32，对齐网页端 `#/space/timeline` 的「手动记一笔」）。
 * 其它事件（收集 / 笔记 / 待办 / 剪藏）都从各自仓库实时聚合，不在这里重复存。
 */
@Stable
class TimelineStore private constructor(ctx: Context) {

    private val sp = ctx.applicationContext
        .getSharedPreferences("yihaozhan.timeline", Context.MODE_PRIVATE)

    var items: List<TlNote> by mutableStateOf(read())
        private set

    fun add(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        val one = TlNote(
            id = "tl-" + System.currentTimeMillis().toString(36) + "-" + (100..999).random(),
            text = t.take(200),
            at = System.currentTimeMillis()
        )
        items = listOf(one) + items
        persist()
        return true
    }

    fun remove(id: String) {
        items = items.filterNot { it.id == id }
        persist()
    }

    private fun read(): List<TlNote> = runCatching {
        sp.getString("items", null)?.let { JSON.decodeFromString(LIST, it) } ?: emptyList()
    }.getOrDefault(emptyList())

    private fun persist() {
        sp.edit().putString("items", JSON.encodeToString(LIST, items)).apply()
    }

    companion object {
        private val LIST = ListSerializer(TlNote.serializer())
        private val JSON = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        @Volatile
        private var inst: TimelineStore? = null

        fun of(ctx: Context): TimelineStore = inst ?: synchronized(this) {
            inst ?: TimelineStore(ctx.applicationContext).also { inst = it }
        }
    }
}
