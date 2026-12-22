package pl.zse.bydgoszcz.elektron.widget

import android.app.Application
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ListView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implements
import pl.zse.bydgoszcz.elektron.R
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor

/**
 * Wysyłanie widżetu Plan dnia bez Glance przez prawdziwy AppWidgetManager (pusty cień zamiast atrapy Robolectric).
 * System wysyła widok z listą dopiero po pobraniu wierszy z usługi, a odświeżenie samej listy odsyła widok, który
 * widzi w chwili wywołania. Zgłoszenie z Androida 17: po zmianie przezroczystości zostawało stare tło, a kolory
 * wierszy były nowe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], shadows = [DayPlanClassicSendTest.RealAppWidgetManager::class])
class DayPlanClassicSendTest {
    @Implements(AppWidgetManager::class) class RealAppWidgetManager

    private val app = ApplicationProvider.getApplicationContext<Application>()
    /** Widoki, które doszły do systemu - ostatni jest na ekranie. */
    private val posted = CopyOnWriteArrayList<RemoteViews>()

    private fun manager(): AppWidgetManager {
        val service = Class.forName("com.android.internal.appwidget.IAppWidgetService")
        val fake = Proxy.newProxyInstance(service.classLoader, arrayOf(service)) { _, method, args ->
            when (method.name) {
                "updateAppWidgetIds" -> { posted += copy(args!![2] as RemoteViews); null }
                "getAppWidgetViews" -> posted.lastOrNull()?.let(::copy)
                "getAppWidgetOptions" -> Bundle()
                "getMaxBitmapMemory" -> 10_000_000
                "isFirstConfigActivityPending" -> false
                "toString" -> "IAppWidgetService"
                else -> null
            }
        }
        val list = Robolectric.setupService(DayPlanListService::class.java)
        val context = object : ContextWrapper(app) {
            override fun bindService(intent: Intent, flags: BindServiceFlags, executor: Executor, conn: ServiceConnection): Boolean {
                val binder: IBinder = list.onBind(intent)!!
                executor.execute { conn.onServiceConnected(ComponentName(app, DayPlanListService::class.java), binder) }
                return true
            }
            override fun unbindService(conn: ServiceConnection) = Unit
        }
        return AppWidgetManager::class.java.getDeclaredConstructor(Context::class.java, service)
            .apply { isAccessible = true }.newInstance(context, fake)
    }

    private fun copy(views: RemoteViews): RemoteViews {
        val parcel = Parcel.obtain()
        try { views.writeToParcel(parcel, 0); parcel.setDataPosition(0); return RemoteViews(parcel) } finally { parcel.recycle() }
    }

    private fun views(title: String, alpha: Int) = RemoteViews(app.packageName, R.layout.widget_day_plan_classic).apply {
        setTextViewText(R.id.day_plan_label, title)
        setInt(R.id.day_plan_bg, "setImageAlpha", alpha)
        @Suppress("DEPRECATION")
        setRemoteAdapter(R.id.day_plan_list, Intent(app, DayPlanListService::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7).setData(Uri.parse("elektron-widget://day-plan/7")))
    }

    private fun row(title: String) = DayNight(0, 0).let { none ->
        DayPlanRow(1L, "1", title, "8:00-8:45", null, null, 0, none, none, none, none, none, none, title, null, null)
    }

    /** Czeka, aż system dostanie [count] widoków i nic więcej już nie przychodzi. */
    private fun await(count: Int) {
        val end = System.currentTimeMillis() + 10_000
        while (posted.size < count && System.currentTimeMillis() < end) Thread.sleep(20)
        var size = -1
        while (size != posted.size) { size = posted.size; Thread.sleep(300) }
        assertTrue("Wysłane widoki: ${posted.size}", posted.size >= count)
    }

    @Test fun lastViewOnScreenIsTheNewOne() {
        val manager = manager()
        // Jak w aplikacji: poza wątkiem głównym (WidgetUpdater), wiersze zapisane przed wysłaniem widoku.
        fun draw(title: String, alpha: Int, posts: Int) {
            DayPlanRowStore.save(app, 7, listOf(row(title)))
            Thread { DayPlanClassic.send(manager, 7, views(title, alpha)) }.apply { start(); join() }
            await(posts)
        }
        draw("Pierwszy", 255, posts = 1)
        draw("Drugi", 102, posts = 2)
        val screen = posted.last().apply(app, AppWidgetHostView(app))
        assertEquals("Drugi", screen.findViewById<TextView>(R.id.day_plan_label).text.toString())
        assertEquals(102, screen.findViewById<ImageView>(R.id.day_plan_bg).imageAlpha)
        val list = screen.findViewById<ListView>(R.id.day_plan_list).adapter
        assertEquals("Drugi", list.getView(0, null, FrameLayout(app)).findViewById<TextView>(R.id.day_plan_title).text.toString())
    }
}
