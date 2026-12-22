package xyz.yihaozhan.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import xyz.yihaozhan.app.data.Local
import xyz.yihaozhan.app.data.Notes
import xyz.yihaozhan.app.data.Todos

/**
 * App 3.0：桌面小组件「快捷记录」。
 *
 * 跟 [Widget]（今日三站）同一个套路：RemoteViews 原生布局、零新依赖、读本机 SharedPreferences。
 * 点「＋ 记一条」直接拉起 App 的快速记录弹窗（`page=quick`），点空白处进随记页「待整理」。
 * 数据只在本地，小组件不联网。
 */
class QuickWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> render(context, appWidgetManager, id) }
    }

    companion object {

        private fun open(ctx: Context, page: String): Intent =
            Intent(ctx, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("page", page)
            }

        private fun pending(ctx: Context, intent: Intent, code: Int): PendingIntent =
            PendingIntent.getActivity(
                ctx, code, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        fun render(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_quick)
            val local = runCatching { Local.of(ctx) }.getOrNull()
            val notes = runCatching { Notes.of(ctx) }.getOrNull()
            val todos = runCatching { Todos.of(ctx) }.getOrNull()

            val inbox = local?.inbox?.size ?: 0
            val idea = local?.ideas?.size ?: 0
            val later = local?.later?.size ?: 0
            val note = notes?.active?.size ?: 0
            val openTodo = todos?.open?.size ?: 0
            val today = todos?.todayOpen?.size ?: 0

            rv.setTextViewText(
                R.id.qw_inbox,
                if (inbox > 0) "📥 待整理 $inbox 条等你归类" else "📥 收集箱是空的"
            )
            rv.setTextViewText(
                R.id.qw_rows,
                "💡 随记 $idea  ·  📝 笔记 $note  ·  🕐 稍后读 $later\n" +
                    "✅ 待办 $openTodo 条（今天 $today 条）"
            )
            rv.setOnClickPendingIntent(
                R.id.qw_add,
                pending(ctx, open(ctx, "quick"), widgetId * 10 + 1)
            )
            rv.setOnClickPendingIntent(
                R.id.qw_root,
                pending(ctx, open(ctx, "idea"), widgetId * 10)
            )
            mgr.updateAppWidget(widgetId, rv)
        }

        /** 数据变了让桌面上所有「快捷记录」重画（App 里镜像写入后调） */
        fun refresh(ctx: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, QuickWidget::class.java))
                if (ids.isEmpty()) return
                val i = Intent(ctx, QuickWidget::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                ctx.sendBroadcast(i)
            }
        }
    }
}
