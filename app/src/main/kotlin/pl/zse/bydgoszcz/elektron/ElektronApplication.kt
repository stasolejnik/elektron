package pl.zse.bydgoszcz.elektron

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.annotation.ExperimentalCoilApi
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.serviceLoaderEnabled
import dagger.hilt.android.HiltAndroidApp
import pl.zse.bydgoszcz.elektron.crash.CrashReporter
import pl.zse.bydgoszcz.elektron.work.PushTopics
import pl.zse.bydgoszcz.elektron.work.SyncScheduler
import javax.inject.Inject
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pl.zse.bydgoszcz.elektron.data.repository.TransitJourneyRepository
import pl.zse.bydgoszcz.elektron.data.repository.TransitPreferencesRepository
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.launcher.AppIcons
import pl.zse.bydgoszcz.elektron.launcher.AppShortcuts
import pl.zse.bydgoszcz.elektron.widget.WidgetUpdater
import pl.zse.bydgoszcz.elektron.widget.WidgetWallpaper
import pl.zse.bydgoszcz.elektron.work.LiveLessonScheduler
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath

@HiltAndroidApp
class ElektronApplication : Application(), Configuration.Provider, coil3.SingletonImageLoader.Factory {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var pushTopics: PushTopics
    @Inject lateinit var widgetUpdater: WidgetUpdater
    @Inject lateinit var liveLessons: LiveLessonScheduler
    @Inject lateinit var transitPreferences: TransitPreferencesRepository
    @Inject lateinit var transitJourneys: TransitJourneyRepository
    private var nightMode = -1

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    override fun onCreate() {
        // Jako pierwsze, jeszcze przed super.onCreate(): tam Hilt wstrzykuje zależności
        // (WorkManager, harmonogram, w wersji z GitHuba Firebase) - awaria przy ich tworzeniu
        // też ma dać raport. Kontekst aplikacji jest już dostępny.
        CrashReporter.install(this)
        // Symulowany czas z trybu dewelopera - zanim cokolwiek (np. widżet) zapyta o godzinę.
        val devClock = getSharedPreferences("dev_clock", MODE_PRIVATE)
        AppClock.restore(devClock.getLong("offset_ms", 0L))
        AppClock.persist = { devClock.edit().putLong("offset_ms", it).apply() }
        super.onCreate()
        // Tylko harmonogram cykliczny. Każdą synchronizację (WorkManager co 15 min, wybór klasy,
        // odświeżanie na ekranach) wykonuje SyncCoordinator. Flaga "trwa synchronizacja" żyje
        // w jego pamięci - nowy proces zaczyna od false, więc nie ma już czego zerować
        // (dawne zerowanie flag w bazie potrafiło zgasić pracę workera, który uruchomił proces).
        // Nowa wersja na GitHubie (najwyżej co 12 h; wynik trafia do banera na stronie głównej).
        // Sprawdzanie aktualizacji przy wejściu do aplikacji (ElektronActivity.onStart).
        syncScheduler.ensurePeriodic()
        // Funkcja #7: subskrypcja tematów FCM (push bez backendu appki).
        pushTopics.start()  // gms: tematy FCM; foss (F-Droid): nic
        nightMode = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        // Zmiana symulowanego czasu (tryb dewelopera) - widżety od razu w nowym czasie.
        MainScope().launch {
            AppClock.offsetMs.drop(1).collect {
                runCatching { widgetUpdater.requestUpdate() }
                // Powiadomienie na żywo też w symulowanym czasie.
                runCatching { liveLessons.requestReschedule() }
            }
        }
        // Przezroczyste widżety biorą kolory treści z jasności tapety - po zmianie tapety od razu
        // (gdy proces żyje; inaczej przy najbliższym odświeżeniu widżetów).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) runCatching {
            // Tylko gdy zmienia się wybór ciemny/jasny tekst - tapety animowane zgłaszają kolory często.
            // Kolory podaje system w słuchaczu (bez odczytu tapety w wątku głównym przy starcie).
            var darkText: Boolean? = null
            var known = false
            WallpaperManager.getInstance(this).addOnColorsChangedListener({ colors, which ->
                if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                    val now = WidgetWallpaper.supportsDarkText(colors)
                    if (!known || now != darkText) { known = true; darkText = now; widgetUpdater.requestUpdate() }
                }
            }, Handler(Looper.getMainLooper()))
        }
        // Nowy wynik Przejazdów (zakładka, karta, odświeżenie widżetu) - widżet Przejazdy od razu go pokazuje.
        MainScope().launch {
            transitJourneys.saved.collect {
                runCatching { widgetUpdater.updateTransit() }
            }
        }
        // Skróty po przytrzymaniu ikony: Odjazdy tylko z włączoną zakładką.
        MainScope().launch {
            withContext(Dispatchers.IO) {
                runCatching { AppIcons.migrate(this@ElektronApplication) }
            }
            // Błąd odczytu ustawień nie może zamknąć procesu (start także w tle: WorkManager, push).
            transitPreferences.preferences.map { it.visible }.distinctUntilChanged()
                .catch { Log.w("ElektronApp", "Skróty: nie udało się odczytać ustawień Odjazdów", it) }
                .collect { visible ->
                    withContext(Dispatchers.IO) {
                        runCatching { AppShortcuts.update(this@ElektronApplication, visible) }
                    }
                }
        }
    }

    /**
     * Zdjęcia ogłoszeń: pamięć podręczna na dysku najwyżej 50 MB (domyślnie Coil brał do 2% wolnego
     * miejsca, do 250 MB) - po przekroczeniu znikają najdawniej oglądane. Katalog cache aplikacji,
     * więc system może go też wyczyścić przy braku miejsca.
     *
     * Coil 3 domyślnie trzyma pobrane obrazki bez względu na nagłówki HTTP. Serwer zastępstw wysyła dla
     * obrazków w informacjach szkoły `Cache-Control: no-store`, a szkoła podmienia je pod tym samym adresem
     * (np. skrócony plan zajęć) - bez [CacheControlCacheStrategy] aplikacja pokazywałaby starą wersję.
     */
    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader = coil3.ImageLoader.Builder(context)
        .serviceLoaderEnabled(false)
        .components { add(OkHttpNetworkFetcherFactory(cacheStrategy = { CacheControlCacheStrategy() })) }
        .diskCache { coil3.disk.DiskCache.Builder().directory(cacheDir.resolve("image_cache").toOkioPath()).maxSizeBytes(IMAGE_CACHE_BYTES).build() }
        .build()

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Przełączenie trybu ciemnego: widżety od razu w nowych kolorach. Android 8-11 wybiera kolory
        // motywu systemowego przy rysowaniu, a od 12 robi to launcher - ale gotowych wierszy listy
        // Planu dnia nie przerysowywał. Dawniej zostawały w starych kolorach do następnego
        // odświeżenia, nawet do północy. Działa, gdy proces aplikacji żyje.
        val night = newConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        if (nightMode != -1 && night != nightMode) {
            widgetUpdater.requestUpdate()
        }
        nightMode = night
    }

    private companion object {
        const val IMAGE_CACHE_BYTES = 50L * 1024 * 1024
    }
}
