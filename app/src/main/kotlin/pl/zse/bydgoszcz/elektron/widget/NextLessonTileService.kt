package pl.zse.bydgoszcz.elektron.widget

import java.time.LocalTime
import pl.zse.bydgoszcz.elektron.domain.model.Rooms
import pl.zse.bydgoszcz.elektron.domain.util.AppClock

import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import pl.zse.bydgoszcz.elektron.ElektronActivity
import pl.zse.bydgoszcz.elektron.work.LocalNotificationSink

/**
 * Kafelek w szybkich ustawieniach Androida: najbliższa lekcja widoczna po rozwinięciu
 * paska powiadomień. Dane jak w widżetach (WidgetDataLoader: grupy, zastępstwa).
 * W trakcie lekcji kafelek jest aktywny (podświetlony). Dotknięcie otwiera Plan lekcji.
 */
class NextLessonTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        loadJob?.cancel()
        loadJob = scope.launch {
            // Kafelek pasywny jest odświeżany tylko wtedy, gdy panel jest widoczny.
            WidgetDataVersion.value.collectLatest {
                val state = runCatchingCancellable { WidgetDataLoader.load(applicationContext) }
                    .onFailure { Log.w(TAG, "Nie udało się wczytać danych kafelka", it) }
                    .getOrNull()
                runCatching { render(state) }
                    .onFailure { Log.w(TAG, "Kafelek jest już niedostępny", it) }
            }
        }
    }

    override fun onStopListening() {
        loadJob?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun render(state: WidgetState?) {
        val tile = qsTile ?: return
        when (state) {
            is WidgetState.Ready -> {
                val (title, sub) = tileTexts(state, AppClock.time())
                tile.label = title
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = sub
                else tile.label = "$title · $sub"
                tile.contentDescription = "Najbliższa lekcja: $title, $sub"
                tile.state = if (state.focusIsNow) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            }
            WidgetState.Failed -> {
                tile.label = "eLektron"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "Błąd odczytu danych"
                tile.contentDescription = "eLektron: Błąd odczytu danych"
                tile.state = Tile.STATE_INACTIVE
            }
            WidgetState.NoClass -> {
                tile.label = "eLektron"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "Wybierz klasę"
                tile.contentDescription = "eLektron: Wybierz klasę"
                tile.state = Tile.STATE_INACTIVE
            }
            else -> {
                tile.label = "eLektron"
                val text = if (state is WidgetState.NoLessons && state.noPlan) "Brak planu" else "Brak lekcji"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = text
                tile.contentDescription = "eLektron: $text"
                tile.state = Tile.STATE_INACTIVE
            }
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, ElektronActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(LocalNotificationSink.EXTRA_DEEP_LINK, "timetable")
        }
        // Android 14+: tylko przez PendingIntent (wersja z Intent rzuca wyjątek).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private const val TAG = "NextLessonTile"
    }
}

/**
 * Napisy kafelka: "3. fizyka" i "Za 12 min · s. 105", a przy zmianie także zastępca i uwaga ("Grupa 1 nie ma zajęć",
 * "Grupa 2: J. Nowak · s. 211"). Dawniej kafelek pomijał uwagę, więc lekcja, której jedna grupa nie ma, wyglądała na zwykłą.
 */
internal fun tileTexts(state: WidgetState.Ready, now: LocalTime): Pair<String, String> {
    val lesson = state.focus
    val room = lesson.room?.let { " · " + Rooms.label(it) }.orEmpty()
    val timing = when {
        state.focusIsNow -> "Teraz · zostało ${LessonClock.minutesCeil(now, lesson.timeTo)} min"
        state.breakFrom != null -> "Przerwa · lekcja za ${LessonClock.minutesCeil(now, lesson.timeFrom)} min"
        state.isToday && now <= lesson.timeFrom && LessonClock.minutesCeil(now, lesson.timeFrom) <= LessonClock.COUNTDOWN_MINUTES ->
            "Za ${LessonClock.minutesCeil(now, lesson.timeFrom)} min$room"
        state.isToday -> "Dziś ${lesson.timeFrom}$room"
        else -> "${state.dayLabel} ${lesson.timeFrom}$room"
    }
    return "${lesson.number}. ${lesson.originalSubject ?: lesson.title}" to
        listOfNotNull(timing, lesson.title.takeIf { lesson.originalSubject != null }, lesson.note).joinToString(" · ")
}
