package xyz.yihaozhan.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import xyz.yihaozhan.app.data.AppPayload
import xyz.yihaozhan.app.data.Prefs
import xyz.yihaozhan.app.data.Repo
import xyz.yihaozhan.app.data.UpdateRepo
import xyz.yihaozhan.app.data.VersionInfo

class MainVm(app: Application) : AndroidViewModel(app) {

    data class Ui(
        val data: AppPayload? = null,
        val booting: Boolean = true,
        val refreshing: Boolean = false,
        val offline: Boolean = false,
        val error: String? = null,
        val lastSync: Long = 0L,
        /* 这一次是从哪个域名拿到的（设置页显示，排查「内容怎么还是旧的」用） */
        val source: String = "",
        /* 手动刷新完给一句提示：「已是最新」/「已更新」。显示一次就清掉 */
        val note: String? = null
    )

    /**
     * 自更新的状态机。
     *
     * idle → (查到了) latest != null → downloading → apk != null（等系统安装器接手）
     * `latest` 只在**确实比本机新**时才非空，界面不用自己再比一遍。
     */
    data class Upd(
        val checking: Boolean = false,
        val latest: VersionInfo? = null,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val apk: java.io.File? = null,
        val error: String? = null
    )

    var ui by mutableStateOf(Ui())
        private set

    var upd by mutableStateOf(Upd())
        private set

    /** 本机版本号/版本名，比较和解显示都用它 */
    val myCode: Int by lazy { UpdateRepo.installedCode(getApplication()) }
    val myVersion: String by lazy { UpdateRepo.installedName(getApplication()) }

    private val prefs = Prefs.of(app)

    init {
        boot()
        /* 启动顺手问一句有没有新版：就几十字节的 JSON，失败也不吭声。
           设置里关掉「启动时检查新版」就不问，从关于那一行手动点也一样能查。 */
        if (prefs.autoCheckUpdate) checkUpdate(silent = true)
    }

    /**
     * 冷启动：先端出缓存（有就立刻能看），再去拉云端。
     * 顺序反过来会有「白屏转圈等网络」的体验，那就不是「打开即最新」，而是「打开即等待」。
     */
    private fun boot() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val cache = Repo.loadCache(ctx)
            ui = ui.copy(
                data = cache,
                booting = cache == null,
                lastSync = Repo.lastSyncAt(ctx)
            )
            /* 设置里关掉「打开时自动拉最新」就只在手动点同步时联网；
               但手机里一份都没有时还是得联网一次，否则就是空壳 */
            if (cache == null || prefs.autoSync) pull()
        }
    }

    fun refresh() = pull(manual = true)

    /**
     * 回到前台时顺手对一次内容。
     *
     * 为什么要这一条：ViewModel 活着的时候 `boot()` 不会再跑 —— 早上打开过、晚上再切回来，
     * 拿到的还是早上那份，用户就会觉得「App 不更新」。
     * 节流 60 秒：锁屏解锁、切出去看一眼消息再回来，不该每次都发请求。
     */
    fun onForeground() {
        if (!prefs.autoSync) return
        if (System.currentTimeMillis() - lastPullAt < 60_000L) return
        if (ui.data == null) return
        pull()
    }

    /** 上次发起拉取的时刻，给 [onForeground] 做节流 */
    private var lastPullAt = 0L

    /* ------------------------------ 自更新 ------------------------------ */

    /**
     * 问一下有没有新版。
     * silent = true 时不把「连不上」当错误报出来（启动时那次就是这么用的）。
     */
    fun checkUpdate(silent: Boolean = false) {
        if (upd.checking || upd.downloading) return
        viewModelScope.launch {
            upd = upd.copy(checking = true, error = null)
            try {
                val ctx = getApplication<Application>()
                val info = UpdateRepo.check(ctx, prefs.dataMirror, prefs.preferMirror)
                val newer = info?.takeIf { it.versionCode > myCode }
                /* 硬盘上还留着上次没下完的那半个包时，把进度摆上去 ——
                   这样一进来就能看到「已下 42% · 继续」，而不是从 0 开始的样子 */
                val part = if (newer != null && newer.size > 0) {
                    (UpdateRepo.partialSize(ctx).toFloat() / newer.size).coerceIn(0f, 1f)
                } else 0f
                upd = upd.copy(
                    checking = false,
                    /* 拉不到（离线/超时）时保留上次查到的，但同样得比本机新才算 */
                    latest = newer ?: upd.latest?.takeIf { it.versionCode > myCode },
                    progress = if (part > 0.01f) part else 0f,
                    error = if (!silent && info == null) "连不上，过会儿再试" else null
                )
            } catch (e: Throwable) {
                /* 兜底：别让 checking 卡住，否则按钮永远转圈、再也点不动 */
                upd = upd.copy(checking = false, error = if (silent) null else "连不上，过会儿再试")
            }
        }
    }

    /** 下安装包，进度写进 upd.progress。断了再点时从残包的地方接着下 */
    fun downloadUpdate() {
        val info = upd.latest ?: return
        if (upd.downloading) return
        val ctx = getApplication<Application>()
        /* 一个包 1.2 MB，流量党不该被悄悄扣：设置里没关这条，就等 Wi-Fi */
        if (prefs.updateWifiOnly && !UpdateRepo.onWifi(ctx)) {
            upd = upd.copy(error = "等连上 Wi-Fi 再下（设置里可以关掉这条）")
            return
        }
        viewModelScope.launch {
            /* 有残包就从它的进度开局，界面不会先归零再跳上去 */
            val have = UpdateRepo.partialSize(ctx)
            val start = if (info.size > 0) (have.toFloat() / info.size).coerceIn(0f, 1f) else 0f
            upd = upd.copy(downloading = true, progress = start, error = null, apk = null)
            val f = UpdateRepo.download(
                getApplication(), info, prefs.dataMirror, prefs.preferMirror
            ) { p ->
                upd = upd.copy(progress = p)
            }
            upd = if (f != null) {
                upd.copy(downloading = false, progress = 1f, apk = f, error = null)
            } else {
                /* 进度留在断点位置：按钮旁边能看出「已经下了多少」，下次接着下 */
                upd.copy(
                    downloading = false,
                    progress = start,
                    error = "下载中断了，再点一次会接着下"
                )
            }
            /* 2.9.31：下完不再停在弹窗等用户点「去安装」—— 直接拉起系统安装界面。
               没有「安装未知应用」权限的，跳到系统授权页并说清楚回来点哪儿；
               安装器没拉起来的（极少数 ROM）留着弹窗上的「去安装」兜底。 */
            if (f != null) {
                if (UpdateRepo.canInstall(ctx)) {
                    if (!UpdateRepo.install(ctx, f)) {
                        upd = upd.copy(error = "下载好了，但系统安装界面没打开，点「去安装」再试一次")
                    }
                } else {
                    UpdateRepo.openInstallSetting(ctx)
                    upd = upd.copy(error = "第一次安装要先打开「允许安装未知应用」，打开后回来点「去安装」")
                }
            }
        }
    }

    /** 用户点了「稍后」：把这一版收起来，别一直杵着 */
    fun dismissUpdate() {
        if (upd.downloading) return
        /* 只有下完的整包才删；下到一半的残包留着，下次还能接着下 */
        if (upd.apk != null) UpdateRepo.clearApk(getApplication())
        upd = upd.copy(apk = null, progress = 0f, latest = null, error = null)
    }

    /**
     * 拉一次内容。
     *
     * manual = 用户主动点（下拉 / 设置里的按钮）：给一句「已是最新 / 已更新」的反馈，
     * 否则转了两秒什么都没变，看着像没反应。自动拉（冷启动、回前台）就不打扰。
     */
    private fun pull(manual: Boolean = false) {
        if (ui.refreshing) return
        lastPullAt = System.currentTimeMillis()
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            ui = ui.copy(refreshing = true, error = null, note = null)
            val before = ui.data?.build.orEmpty()
            val fresh = Repo.fetchRemote(ctx, prefs.dataMirror, prefs.preferMirror)
            /* 拉到新内容就顺手让桌面小组件重画一遍：不然它只能等系统那 30 分钟一次的更新，
               用户会觉得「小组件是死的」 */
            if (fresh != null) runCatching { Widget.refresh(ctx) }
            val changed = fresh != null && fresh.build != before
            ui = if (fresh != null) {
                ui.copy(
                    data = fresh,
                    refreshing = false,
                    booting = false,
                    offline = false,
                    error = null,
                    lastSync = System.currentTimeMillis(),
                    source = Repo.lastSource,
                    note = if (manual) {
                        if (changed) "已更新到最新" else "已经是最新的了"
                    } else null
                )
            } else {
                val has = ui.data != null
                ui.copy(
                    refreshing = false,
                    booting = false,
                    offline = !has || !Repo.online(ctx),
                    error = if (has) null
                    else "第一次打开需要联网一次\n联上之后整站就存进手机了，以后没网也能看",
                    note = if (manual) "连不上，检查下网络再试" else null
                )
            }
        }
    }

    /** 界面把提示显示掉了就清空，免得下次进设置又冒出来 */
    fun clearNote() {
        if (ui.note != null) ui = ui.copy(note = null)
    }
}
