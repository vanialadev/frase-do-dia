package app.phrases.daily

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import org.json.JSONArray
import org.json.JSONObject

/** O que o widget lê: um resumo guardado no aparelho, sem chamar a internet. */
object WidgetData {
    private const val FILE = "widget"

    class Item(val date: String, val time: String, val text: String, val category: String)
    class Snapshot(val items: List<Item>, val streak: Int, val premium: Boolean)

    /** Chamado pelo app toda vez que carrega o plano. */
    fun save(context: Context, home: Home) {
        val items = JSONArray()
        home.plan.forEach {
            items.put(JSONObject().put("d", it.date).put("t", it.time).put("x", it.quote.text).put("c", home.preferences.categoryName(it.quote.category)))
        }
        val json = JSONObject().put("items", items).put("streak", home.streak?.current ?: 0).put("premium", home.preferences.premium)
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("data", json.toString()).apply()
        PhraseWidget.refreshAll(context)
    }

    /** Ao sair da conta o widget esquece tudo. */
    fun clear(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply()
        PhraseWidget.refreshAll(context)
    }

    fun read(context: Context): Snapshot? {
        val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("data", null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val array = json.getJSONArray("items")
            val items = List(array.length()) { array.getJSONObject(it).let { o -> Item(o.getString("d"), o.getString("t"), o.getString("x"), o.getString("c")) } }
            Snapshot(items, json.optInt("streak"), json.optBoolean("premium"))
        }.getOrNull()
    }

    /** A frase do momento: a última cujo horário já passou hoje. Mesma regra da tela "Hoje". */
    fun current(items: List<Item>, moment: Moment): Item? {
        val day = items.filter { it.date == moment.date }
        return day.lastOrNull { it.time <= moment.time } ?: day.firstOrNull()
    }

    /** Minutos até a próxima troca (próxima frase de hoje ou meia-noite). */
    fun minutesUntilChange(items: List<Item>, moment: Moment): Int {
        fun minutes(t: String) = t.take(2).toInt() * 60 + t.takeLast(2).toInt()
        val now = minutes(moment.time)
        val next = items.filter { it.date == moment.date && minutes(it.time) > now }.minOfOrNull { minutes(it.time) } ?: (24 * 60)
        return (next - now).coerceAtLeast(1)
    }
}

class PhraseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, manager, it) }
        scheduleNext(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        update(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == TICK) refreshAll(context)
    }

    companion object {
        const val TICK = "app.phrases.daily.WIDGET_TICK"

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PhraseWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { update(context, manager, it) }
            scheduleNext(context)
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val medium = width >= 250
            val views = RemoteViews(context.packageName, if (medium) R.layout.widget_medium else R.layout.widget_small)
            val snapshot = WidgetData.read(context)
            val item = snapshot?.let { WidgetData.current(it.items, Moment.now()) }

            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val dark = when (ThemeStore(context).read()) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> night
            }
            val premiumLook = snapshot?.premium == true
            views.setInt(R.id.widget_root, "setBackgroundResource", when {
                premiumLook -> R.drawable.widget_bg_premium
                dark -> R.drawable.widget_bg_dark
                else -> R.drawable.widget_bg_light
            })
            val ink = if (dark || premiumLook) 0xFFFFFFFF.toInt() else 0xFF222222.toInt()
            views.setTextColor(R.id.widget_text, ink)
            views.setTextColor(R.id.widget_category, ink)
            views.setTextViewText(R.id.widget_category, item?.category ?: "Frase do Dia")
            views.setTextViewText(R.id.widget_text, item?.text ?: "Abra o app para carregar a frase de hoje.")
            if (medium) {
                views.setTextColor(R.id.widget_streak, ink)
                val days = snapshot?.streak ?: 0
                views.setTextViewText(R.id.widget_streak, if (days > 0) "Sequência: ${if (days == 1) "1 dia" else "$days dias"}" else "")
            }
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            manager.updateAppWidget(id, views)
        }

        /** Agenda a troca para a hora da próxima frase. Alarme inexato: não precisa de permissão especial. */
        private fun scheduleNext(context: Context) {
            val snapshot = WidgetData.read(context)
            val minutes = snapshot?.let { WidgetData.minutesUntilChange(it.items, Moment.now()) } ?: 60
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val tick = PendingIntent.getBroadcast(
                context, 1, Intent(context, PhraseWidget::class.java).setAction(TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarms.set(AlarmManager.RTC, System.currentTimeMillis() + minutes * 60_000L, tick)
        }
    }
}
