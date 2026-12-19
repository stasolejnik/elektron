package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import pl.zse.bydgoszcz.elektron.domain.repository.NetworkStatus
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stan sieci z ConnectivityManager. Wystarcza zdolność INTERNET (bez VALIDATED): GrapheneOS
 * pozwala wyłączyć sprawdzanie łączności, a wtedy sieć nigdy nie jest oznaczana jako zweryfikowana.
 */
@Singleton
class AndroidNetworkStatus @Inject constructor(@ApplicationContext private val context: Context) : NetworkStatus {
    override val online: Flow<Boolean> = networkSnapshots(
        register = { changed ->
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = changed()
                override fun onLost(network: Network) = changed()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = changed()
            }
            cm?.registerDefaultNetworkCallback(callback)
            val unregister: () -> Unit = { cm?.unregisterNetworkCallback(callback) }
            unregister
        },
        current = {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm == null || cm.getNetworkCapabilities(cm.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
    ).flowOn(Dispatchers.IO)
}

// Najpierw nasłuch, potem pierwszy odczyt. Zdarzenie starej sieci nie przesądza
// o stanie nowej. Odczyt poza callbackiem Androida, także po serii zmian.
internal fun networkSnapshots(register: (() -> Unit) -> (() -> Unit), current: () -> Boolean): Flow<Boolean> =
    callbackFlow<Unit> {
        val unregister = register { trySend(Unit) }
        trySend(Unit)
        awaitClose { runCatching { unregister() } }
    }.conflate().map {
        try { current() } catch (e: CancellationException) { throw e } catch (_: RuntimeException) { true }
    }.retryWhen { cause, attempt ->
        // Np. chwilowy limit nasłuchów Androida. Nie blokuj „Pokaż więcej”
        // na podstawie jednego odczytu, którego nie będzie jak odświeżyć.
        if (attempt != 0L || cause !is RuntimeException || cause is SecurityException || cause is CancellationException) return@retryWhen false
        emit(true)
        delay(10_000)
        true
    }.catch { cause ->
        if (cause !is RuntimeException || cause is CancellationException) throw cause
        emit(true)
    }.distinctUntilChanged()
