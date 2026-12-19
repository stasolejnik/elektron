package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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
        val unregister = try {
            register { trySend(Unit) }
        } catch (_: RuntimeException) {
            null
        }
        trySend(Unit)
        awaitClose { if (unregister != null) runCatching { unregister() } }
    }.conflate().map {
        try { current() } catch (_: RuntimeException) { true }
    }.distinctUntilChanged()
