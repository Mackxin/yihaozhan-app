package xyz.yihaozhan.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * App 3.0：私人数据自动备份。
 *
 * 每次冷启动后（以及设置页手动点「立即备份」）把 `space_items` 统一表 + 老仓库（收藏/稍后读/灵感/摘录/待整理/设置）
 * 打成一个 JSON，写进 App 私有目录 `filesDir/space_backups/`，**只保留最近 5 份**，自动清理旧的。
 *
 * 为什么放私有目录而不是相册/下载：不申请任何权限、不污染用户文件；
 * 要拿出去（换手机）走设置页原来的「导出备份」或系统备份（`allowBackup=true`）。
 * 自动备份按 12 小时间隔节流，同一天反复冷启动不会刷出一堆文件。
 */
object SpaceBackup {

    private const val PREF = "yihaozhan.space"
    private const val KEEP = 5
    private const val INTERVAL = 12 * 60 * 60 * 1000L

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun dir(ctx: Context): File =
        File(ctx.applicationContext.filesDir, "space_backups").apply { if (!exists()) mkdirs() }

    fun lastAt(ctx: Context): Long = prefs(ctx).getLong("backup.lastAt", 0L)

    fun list(ctx: Context): List<File> =
        dir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** 距上次备份超过 12 小时才动手；失败静默（不能因为备份拖垮启动） */
    fun maybeAuto(ctx: Context, prefs: Prefs, local: Local, notes: Notes, todos: Todos, space: SpaceStore) {
        if (System.currentTimeMillis() - lastAt(ctx) < INTERVAL) return
        backupNow(ctx, prefs, local, notes, todos, space, "auto")
    }

    fun backupNow(
        ctx: Context,
        prefs: Prefs,
        local: Local,
        notes: Notes,
        todos: Todos,
        space: SpaceStore,
        reason: String = "manual"
    ): File? = runCatching {
        val o = JSONObject()
        o.put("app", "yihaozhan-space")
        o.put("platform", "android")
        o.put("format", 1)
        o.put("version", 1)
        o.put("reason", reason)
        o.put("exportedAt", System.currentTimeMillis())
        o.put("exportedAtText", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date()))
        o.put("data", JSONObject().apply {
            put("items", JSONArray().also { arr ->
                space.items.forEach { item ->
                    arr.put(JSONObject().apply {
                        put("id", item.id)
                        put("type", item.type)
                        put("title", item.title)
                        put("content", item.content)
                        put("tags", JSONArray().also { t -> item.tags.forEach { t.put(it) } })
                        put("createdAt", item.createdAt)
                        put("updatedAt", item.updatedAt)
                        put("deletedAt", item.deletedAt)
                        put("version", item.version)
                        put("extra", item.extra)
                    })
                }
            })
            put("legacy", JSONObject().apply {
                put("local", JSONObject(local.exportAllJson(prefs)))
                put("notes", JSONArray(notes.exportJson()))
                put("todos", JSONArray(todos.exportJson()))
            })
        })
        val f = File(dir(ctx), "space-" + stamp() + "-" + reason + ".json")
        f.writeText(o.toString(2))
        prefs(ctx).edit()
            .putLong("backup.lastAt", System.currentTimeMillis())
            .putString("backup.lastFile", f.absolutePath)
            .apply()
        list(ctx).drop(KEEP).forEach { runCatching { it.delete() } }
        f
    }.getOrNull()

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
}
