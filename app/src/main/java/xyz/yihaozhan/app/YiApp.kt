package xyz.yihaozhan.app

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import coil.ImageLoader
import coil.ImageLoaderFactory
import xyz.yihaozhan.app.reader.data.SettingsRepository
import xyz.yihaozhan.app.reader.data.db.AppDatabase
import xyz.yihaozhan.app.reader.data.net.Http
import xyz.yihaozhan.app.reader.data.preload.PreloadManager
import xyz.yihaozhan.app.reader.data.repository.NewsRepository
import xyz.yihaozhan.app.reader.data.rss.DailyDigestScheduler
import xyz.yihaozhan.app.reader.data.rss.RefreshScheduler
import xyz.yihaozhan.app.reader.service.TtsPlaybackService
import xyz.yihaozhan.app.reader.ui.util.ReaderTts
import xyz.yihaozhan.app.reader.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

private val Context.readerStore: DataStore<Preferences> by preferencesDataStore(name = "yuewen_settings")

/**
 * 桌面小组件的刷新防抖窗口 —— 800ms 能把「一次下拉刷新写几百条」压成一次重画，
 * 又不至于让用户点完「已读」还等半天才看到数字动。
 */
private const val WIDGET_DEBOUNCE_MS = 800L

/**
 * 壹号栈 App 的 Application。
 *
 * 2.9.9 起它同时承担「阅闻（RSS 阅读器）内核」的初始化：Room 库、DataStore 偏好、
 * 抓取调度、朗读控制台、离线预加载、桌面小组件刷新。
 *
 * 为什么阅读器要挂在 Application 上而不是某个页面里：
 *  - 朗读要能「读到一半切走继续念」，引擎的生死不能跟着详情页；
 *  - 后台刷新（WorkManager）与小组件更新都发生在没有界面的时候；
 *  - 这三处要看到**同一份**状态，散进 ViewModel 就对不上了。
 *
 * 原有站点侧的启动逻辑不在这里，仍在 MainActivity 里 —— 互不干扰。
 */
class YiApp : Application(), ImageLoaderFactory {
    lateinit var database: AppDatabase
        private set
    lateinit var newsRepository: NewsRepository
        private set
    lateinit var settingsRepository: SettingsRepository
        private set

    /** 全 App 唯一的朗读控制台。惰性创建，没用过语音的用户不付这份开销。 */
    val tts: ReaderTts by lazy { ReaderTts(this) }

    /** 离线预加载调度器。手动触发 / 刷新后自动跑 / 设置页进度条，三处共用一个实例。 */
    val preloader: PreloadManager by lazy {
        PreloadManager(newsRepository, settingsRepository, this)
    }

    /**
     * 「回到朗读中的文章」：通知栏的按钮和 App 内的悬浮条都往这里塞 link，
     * 阅读器界面订阅到就打开它，用完置回 null，避免反复弹同一篇。
     */
    private val _pendingOpenLink = MutableStateFlow<String?>(null)
    val pendingOpenLink: StateFlow<String?> = _pendingOpenLink.asStateFlow()

    fun requestOpenArticle(link: String?) {
        if (!link.isNullOrBlank()) _pendingOpenLink.value = link
    }

    fun consumeOpenArticle() {
        _pendingOpenLink.value = null
    }

    private val eh = CoroutineExceptionHandler { _, e -> logDebug(e) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + eh)

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()

        try {
            database = Room.databaseBuilder(this, AppDatabase::class.java, "yuewen.db")
                .addMigrations(
                    AppDatabase.MIGRATION_1_2,
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    // ⚠️ 新增迁移一定要加进这个列表：只写不注册的表现是「升级后一打开就崩」，
                    // 本地重装时库是新建的，根本复现不出来。
                    AppDatabase.MIGRATION_5_6,
                    // App 3.0：space_items 统一私人数据表
                    AppDatabase.MIGRATION_6_7
                )
                // 只在「装旧版覆盖新版」这种无解场景下降级重建；
                // 升级方向迁移失败要正常抛异常 —— 宁可报错，也不能把收藏和笔记悄悄清空。
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
        } catch (e: Exception) {
            logDebug(e)
        }

        settingsRepository = SettingsRepository(readerStore)

        try {
            if (::database.isInitialized) {
                newsRepository = NewsRepository(
                    database.articleDao(),
                    database.noteDao(),
                    settingsRepository,
                    this
                )
            }
        } catch (e: Exception) {
            logDebug(e)
        }

        // 抓取调度失败不能拖垮整个 App 启动（这里还兼着站点侧的功能）
        try {
            RefreshScheduler.schedule(this, 30)
        } catch (e: Exception) {
            logDebug(e)
        }

        // 每日摘要排期。用 ensure（KEEP）而不是 replace：
        // 每次冷启动都会跑一遍这个 collect，用 replace 会把「今天这一班」顶到明天。
        scope.launch {
            try {
                combine(
                    settingsRepository.digestEnabledFlow,
                    settingsRepository.digestHourFlow,
                    settingsRepository.digestMinuteFlow
                ) { enabled, hour, minute -> Triple(enabled, hour, minute) }
                    .distinctUntilChanged()
                    .collect { (enabled, hour, minute) ->
                        DailyDigestScheduler.ensure(this@YiApp, enabled, hour, minute)
                    }
            } catch (e: Exception) {
                logDebug(e)
            }
        }

        // 首次填充默认源 + 按用户设的频率排期
        scope.launch {
            try {
                settingsRepository.ensureSeeded()
                RefreshScheduler.schedule(this@YiApp, settingsRepository.refreshMinutesFlow.first())
            } catch (e: Exception) {
                logDebug(e)
            }
        }

        // 桌面小组件跟着「数据」走：订阅 Room 变更流，落库就重画（不走 WorkManager 定时）
        if (::newsRepository.isInitialized) {
            scope.launch {
                try {
                    combine(
                        newsRepository.observeUnreadCount(),
                        newsRepository.observeQueueCount()
                    ) { _, _ -> Unit }
                        .collectLatest {
                            delay(WIDGET_DEBOUNCE_MS)
                            WidgetUpdater.refreshAll(this@YiApp)
                        }
                } catch (e: Exception) {
                    logDebug(e)
                }
            }
        }

        // 小组件也跟着「配色」走，换配色要立刻跟上
        scope.launch {
            try {
                combine(
                    settingsRepository.themeFlow,
                    settingsRepository.themePaletteFlow,
                    settingsRepository.customHueFlow,
                    settingsRepository.customSatFlow
                ) { _, _, _, _ -> Unit }
                    .collectLatest {
                        delay(WIDGET_DEBOUNCE_MS)
                        WidgetUpdater.refreshAll(this@YiApp)
                    }
            } catch (e: Exception) {
                logDebug(e)
            }
        }

        // 朗读 → 前台服务开关联动（通知栏 / 锁屏控制条）
        scope.launch {
            try {
                combine(tts.speaking, settingsRepository.ttsNotifyFlow) { speaking, notify ->
                    speaking && notify
                }.distinctUntilChanged().collect { want ->
                    if (want) TtsPlaybackService.start(this@YiApp)
                    else TtsPlaybackService.stop(this@YiApp)
                }
            } catch (e: Exception) {
                logDebug(e)
            }
        }
    }

    /**
     * 图片加载器。默认 UA 是 "Coil/2.x"，不少图床当成爬虫直接 403（表现是图片一片空白），
     * 统一换成移动浏览器 UA，顺带复用全局 OkHttp 的连接池。
     */
    override fun newImageLoader(): ImageLoader {
        val imageClient = Http.client.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request()
                val fixed = if (req.header("User-Agent").isNullOrBlank()) {
                    req.newBuilder().header("User-Agent", Http.UA_IMAGE).build()
                } else {
                    req
                }
                chain.proceed(fixed)
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(imageClient)
            .crossfade(250)
            .build()
    }

    private fun installCrashHandler() {
        val def = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            logCrash(throwable)
            def?.uncaughtException(thread, throwable)
        }
    }

    private fun writeLog(name: String, t: Throwable) {
        try {
            val sw = StringWriter()
            t.printStackTrace(PrintWriter(sw))
            val device = "机型=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} 安卓API=${android.os.Build.VERSION.SDK_INT}"
            val f = File(filesDir, name)
            // 防止日志无限增长：超过 200KB 就裁掉前一半
            if (f.exists() && f.length() > 200_000) {
                val keep = f.readText().takeLast(100_000)
                f.writeText(keep)
            }
            f.appendText("==== ${System.currentTimeMillis()} | $device ====\n$sw\n\n")
        } catch (_: Exception) {
        }
    }

    private fun logDebug(t: Throwable) = writeLog("yuewen_debug.log", t)
    private fun logCrash(t: Throwable) = writeLog("yuewen_crash.log", t)

    override fun onTerminate() {
        scope.cancel()
        super.onTerminate()
    }
}
