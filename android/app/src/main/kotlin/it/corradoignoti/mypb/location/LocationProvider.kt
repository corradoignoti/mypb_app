package it.corradoignoti.mypb.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * One-shot "where am I" on top of the framework LocationManager (no Google
 * Play services, so it also works on phones without them). Coarse accuracy
 * is enough for a fuel station search; the user may grant only that.
 */
class LocationProvider(context: Context) {
    sealed class Failure : Exception() {
        /** The user refused location access. */
        class Denied : Failure()

        /** Location is switched off in the phone's settings. */
        class Disabled : Failure()

        /** Authorized and on, but no fix could be obtained. */
        class Unavailable : Failure()
    }

    private val context = context.applicationContext
    private val manager = context.getSystemService(LocationManager::class.java)

    val hasPermission: Boolean
        get() = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** A fresh position, or a very recent one. Throws [Failure]. */
    @SuppressLint("MissingPermission") // checked by hasPermission
    suspend fun currentLocation(): Location {
        if (!hasPermission) throw Failure.Denied()
        if (!LocationManagerCompat.isLocationEnabled(manager)) throw Failure.Disabled()

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }.filter { manager.allProviders.contains(it) && manager.isProviderEnabled(it) }
        if (providers.isEmpty()) throw Failure.Disabled()

        // a fix from the last couple of minutes is as good as a new one
        providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < MAX_AGE_NANOS }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.let { return it }

        // ask every provider at once and take the first fix: fused may run on
        // Wi-Fi/cell only and never answer outdoors, GPS may be slow indoors,
        // and any of them may answer "no fix" right away
        return withTimeoutOrNull(TIMEOUT_MS) {
            channelFlow {
                providers.forEach { provider -> launch { fix(provider)?.let { send(it) } } }
            }.firstOrNull()
        } ?: throw Failure.Unavailable()
    }

    @SuppressLint("MissingPermission")
    private suspend fun fix(provider: String): Location? = suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(
            manager, provider, signal, ContextCompat.getMainExecutor(context),
        ) { location -> continuation.resume(location) }
    }

    private companion object {
        const val MAX_AGE_NANOS = 2 * 60 * 1_000_000_000L
        const val TIMEOUT_MS = 25_000L
    }
}
