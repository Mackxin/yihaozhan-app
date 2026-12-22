package xyz.yihaozhan.app.data

import kotlinx.serialization.builtins.ListSerializer
import org.json.JSONArray
import org.json.JSONObject

/**
 * 后台同步接口（App 3.0 预留）。
 *
 * PRD 定的是「先留接口，不接云端」：App 现在完全是本地模式，
 * [transport] 为 null 时所有同步调用都直接失败返回，不联网、不偷偷上传。
 * 以后接 Cloudflare Workers / D1 之类的后端时，只要塞一个 [SpaceSyncTransport] 实现进来，
 * 把 [payload] 发过去、把 pull 回来的 JSON 按 `id + updatedAt` 合并即可。
 *
 * 约定：
 *  - push：上行 `{ app:"yihaozhan-space", format:1, platform:"android", since:<ms>, items:[SpaceItem…] }`
 *  - pull：下行同样是一份带 `items` 的 JSON，按 `updatedAt` 新者胜、`deletedAt` 非 0 为软删
 *  - 私人数据默认只在本机，没有用户明确配置的传输实现就永远不会出手机。
 */
interface SpaceSyncTransport {
    suspend fun push(since: Long, payloadJson: String): String
    suspend fun pull(since: Long): String
}

object SpaceSync {

    private val LIST = ListSerializer(SpaceItem.serializer())

    @Volatile
    var transport: SpaceSyncTransport? = null

    /** 上次成功同步的时间（预留，本地演示模式恒为 0） */
    @Volatile
    var lastSyncAt: Long = 0L

    val enabled: Boolean get() = transport != null

    fun statusText(): String =
        if (enabled) "已接入远端通道" else "本地模式 · 同步接口已预留"

    /** 上行载荷：跟备份同一套字段规范，方便以后直接复用 */
    fun payload(items: List<SpaceItem>, since: Long = 0L): String =
        JSONObject().apply {
            put("app", "yihaozhan-space")
            put("format", 1)
            put("platform", "android")
            put("since", since)
            put("exportedAt", System.currentTimeMillis())
            put("items", JSONArray(XYJson.encodeToString(LIST, items)))
        }.toString()

    suspend fun push(items: List<SpaceItem>, since: Long = 0L): Result<String> {
        val t = transport ?: return Result.failure(IllegalStateException("未配置同步通道：当前是本地模式"))
        return runCatching {
            val r = t.push(since, payload(items, since))
            lastSyncAt = System.currentTimeMillis()
            r
        }
    }

    suspend fun pull(since: Long = 0L): Result<String> {
        val t = transport ?: return Result.failure(IllegalStateException("未配置同步通道：当前是本地模式"))
        return runCatching {
            val r = t.pull(since)
            lastSyncAt = System.currentTimeMillis()
            r
        }
    }
}
