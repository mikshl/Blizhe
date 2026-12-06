package ru.blizhe.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val locationExecutor = Executors.newSingleThreadExecutor()

fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
    return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
}

/** Точка устройства. Для поиска берётся уже известная, чтобы не ждать новый захват спутников. */
suspend fun deviceLocation(context: Context, fast: Boolean = false): Pair<Double, Double>? = withContext(Dispatchers.IO) {
    if (!hasLocationPermission(context)) return@withContext null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val provider = when {
        fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> null
    }
    val known = lastKnown(manager)
    // Поиск не ждёт спутник, если телефон уже знает точку не старше 10 минут.
    // Первый захват без такой точки может занять дольше: его не обрываем через 2,5 с.
    if (fast && known != null && System.currentTimeMillis() - known.time < 10 * 60_000L) {
        return@withContext known.latitude to known.longitude
    }
    if (!fast && known != null && System.currentTimeMillis() - known.time < 60_000L) {
        return@withContext known.latitude to known.longitude
    }
    val waitMs = if (fast && known != null) 2_500L else 12_000L
    val fresh = if (provider != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        withTimeoutOrNull(waitMs) { awaitCurrent(manager, provider) }
    } else {
        null
    }
    val point = fresh ?: known
    point?.let { it.latitude to it.longitude }
}

private fun lastKnown(manager: LocationManager): Location? {
    return manager.getProviders(true).mapNotNull { provider ->
        try {
            manager.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        }
    }.maxByOrNull { it.time }
}

private suspend fun awaitCurrent(manager: LocationManager, provider: String): Location? {
    return suspendCancellableCoroutine { continuation ->
        val cancel = CancellationSignal()
        continuation.invokeOnCancellation { cancel.cancel() }
        try {
            manager.getCurrentLocation(provider, cancel, locationExecutor) { location ->
                if (continuation.isActive) continuation.resume(location)
            }
        } catch (_: SecurityException) {
            if (continuation.isActive) continuation.resume(null)
        }
    }
}
