package app.simpleexpense.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.simpleexpense.ExpenseApp
import app.simpleexpense.MainActivity
import app.simpleexpense.R
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.Billing
import app.simpleexpense.ui.theme.AppearancePrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Spent today / this week / this month" (weeks start Sunday, as in History). Kept fresh by [Widgets.refreshSummary],
 * which the app calls whenever the database changes, plus an alarm just after midnight and on
 * clock or time-zone changes.
 */
class SummaryWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshAsync(context)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Widgets.ACTION_REFRESH, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED ->
                refreshAsync(context)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDisabled(context: Context) {
        Widgets.cancelMidnightAlarm(context)
    }

    /** Database work off the main thread; goAsync keeps the receiver alive until it is done. */
    private fun refreshAsync(context: Context) {
        val appContext = context.applicationContext
        val pending = goAsync()
        Widgets.scope.launch {
            try {
                Widgets.refreshSummary(appContext)
            } finally {
                pending.finish()
            }
        }
    }
}

/** One tap opens the app on the Add screen with the amount field focused. */
class AddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refreshAdd(context)
}

object Widgets {
    const val ACTION_REFRESH = "app.simpleexpense.widget.REFRESH"

    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun openApp(context: Context, tab: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun materialTheme(context: Context) = AppearancePrefs.load(context).materialTheme

    /** Redraws every Add widget on the home screen. */
    fun refreshAdd(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, AddWidget::class.java))
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, if (materialTheme(context)) R.layout.widget_add_material else R.layout.widget_add)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, MainActivity.TAB_ADD, requestCode = 1))
        manager.updateAppWidget(ids, views)
    }

    /** Recomputes the three totals and pushes them to every summary widget on the home screen. */
    suspend fun refreshSummary(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, SummaryWidget::class.java))
        if (ids.isEmpty()) return

        val repository = (context.applicationContext as ExpenseApp).repository
        val today = LocalDate.now()
        val (day, week) = Period.widgetPeriods(today).take(2).map { repository.countedTotal(it) }
        // "This month" is the pay period: from the salary day, or the last salary received.
        val pay = repository.payPeriod(today)
        val month = repository.countedTotal(pay.start, today)
        val cards = Billing.shown(repository.cardStatuses(today))

        val views = RemoteViews(context.packageName, if (materialTheme(context)) R.layout.widget_summary_material else R.layout.widget_summary).apply {
            setTextViewText(R.id.amount_today, Money.format(day))
            setTextViewText(R.id.amount_week, Money.format(week))
            setTextViewText(R.id.label_month, Input.payPeriodShortLabel(pay, today))
            setTextViewText(R.id.amount_month, Money.format(month))
            setTextViewText(R.id.amount_card, Money.format(Billing.totalDue(cards)))
            setTextViewText(R.id.amount_outstanding, Money.format(Billing.totalOutstanding(cards)))
            setOnClickPendingIntent(R.id.widget_root, openApp(context, MainActivity.TAB_HISTORY, requestCode = 2))
        }
        manager.updateAppWidget(ids, views)
        scheduleMidnightAlarm(context, today)
    }

    /** Redraws both widgets after the Material theme is switched on or off. */
    fun onThemeChanged(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { refreshAdd(appContext) }
            runCatching { refreshSummary(appContext) }
        }
    }

    private fun refreshIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, SummaryWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Inexact, non-waking alarm a minute after midnight so "Today" rolls over. No exact-alarm
     * permission needed; if the phone is asleep it fires when it wakes, which is when it matters.
     */
    private fun scheduleMidnightAlarm(context: Context, today: LocalDate) {
        val at = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.set(AlarmManager.RTC, at, refreshIntent(context))
    }

    fun cancelMidnightAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(refreshIntent(context))
    }
}
