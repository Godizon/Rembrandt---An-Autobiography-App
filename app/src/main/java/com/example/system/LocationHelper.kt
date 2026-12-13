package com.example.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

data class CapturedPlace(
    val placeName: String,
    val latitude: Double,
    val longitude: Double
)

data class SearchablePlaceResult(
    val title: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double
)

object LocationHelper {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun hasForegroundLocation(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasBackgroundLocation(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            hasForegroundLocation(context)
        }
    }

    @Suppress("MissingPermission")
    suspend fun fetchCurrentPlace(context: Context): CapturedPlace? {
        if (!hasForegroundLocation(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        val location = suspendCancellableCoroutine<Location?> { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        cont.resume(loc)
                    } else {
                        client.lastLocation
                            .addOnSuccessListener { last -> cont.resume(last) }
                            .addOnFailureListener { cont.resume(null) }
                    }
                }
                .addOnFailureListener {
                    client.lastLocation
                        .addOnSuccessListener { last -> cont.resume(last) }
                        .addOnFailureListener { cont.resume(null) }
                }
        } ?: return null

        val label = reverseGeocode(context, location.latitude, location.longitude)
        return CapturedPlace(
            placeName = label,
            latitude = location.latitude,
            longitude = location.longitude
        )
    }

    suspend fun reverseGeocode(context: Context, lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            val fallback = String.format(Locale.US, "%.4f, %.4f", lat, lng)
            try {
                if (!Geocoder.isPresent()) return@withContext fallback
                val geocoder = Geocoder(context, Locale.getDefault())
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lng, 1)
                val first = addresses?.firstOrNull() ?: return@withContext fallback
                listOfNotNull(
                    first.featureName?.takeIf { it.length > 2 && !it.all { ch -> ch.isDigit() } },
                    first.subLocality,
                    first.locality
                ).distinct().take(2).joinToString(", ").ifBlank { fallback }
            } catch (_: Exception) {
                fallback
            }
        }

    /**
     * Searches for actual real-world places, addresses, landmarks, shops, or cities.
     * Uses Android Geocoder first, and falls back to Nominatim OSM geocoding so search
     * works reliably anywhere in the world.
     */
    suspend fun searchPlaces(context: Context, rawQuery: String): List<SearchablePlaceResult> =
        withContext(Dispatchers.IO) {
            val query = rawQuery.trim()
            if (query.length < 2) return@withContext emptyList()

            val results = mutableListOf<SearchablePlaceResult>()

            // 1. Android Native Geocoder
            try {
                if (Geocoder.isPresent()) {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocationName(query, 6)
                    addresses?.forEach { addr ->
                        val title = addr.featureName
                            ?: addr.thoroughfare
                            ?: addr.subLocality
                            ?: addr.locality
                            ?: query
                        val subtitle = buildList {
                            if (!addr.thoroughfare.isNullOrBlank() && addr.thoroughfare != title) add(addr.thoroughfare)
                            if (!addr.subLocality.isNullOrBlank() && addr.subLocality != title) add(addr.subLocality)
                            if (!addr.locality.isNullOrBlank()) add(addr.locality)
                            if (!addr.adminArea.isNullOrBlank()) add(addr.adminArea)
                            if (!addr.countryName.isNullOrBlank()) add(addr.countryName)
                        }.distinct().joinToString(", ")
                        results.add(
                            SearchablePlaceResult(
                                title = title,
                                subtitle = subtitle.ifBlank { String.format(Locale.US, "%.4f, %.4f", addr.latitude, addr.longitude) },
                                latitude = addr.latitude,
                                longitude = addr.longitude
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // Ignore and fall back to public OSM search
            }

            if (results.isNotEmpty()) {
                return@withContext results.distinctBy { "${it.latitude},${it.longitude}" }
            }

            // 2. OpenStreetMap Nominatim Geocoding fallback
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&addressdetails=1&limit=6"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "RembrandtApp/1.0 (Android Personal Journal)")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val lat = obj.optDouble("lat", 0.0)
                            val lon = obj.optDouble("lon", 0.0)
                            val displayName = obj.optString("display_name", "")
                            val name = obj.optString("name").takeIf { it.isNotBlank() }
                                ?: displayName.substringBefore(',').trim()
                            val sub = displayName.substringAfter(',', "").trim()
                            if (lat != 0.0 && lon != 0.0) {
                                results.add(
                                    SearchablePlaceResult(
                                        title = name,
                                        subtitle = sub.ifBlank { displayName },
                                        latitude = lat,
                                        longitude = lon
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore network errors
            }

            results.distinctBy { "${it.latitude},${it.longitude}" }
        }

    fun openInMapApp(context: Context, latitude: Double, longitude: Double, label: String = "") {
        val encodedLabel = Uri.encode(label.ifBlank { "Location" })
        val uri = Uri.parse("geo:0,0?q=$latitude,$longitude($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val chooser = Intent.createChooser(intent, "Open in Maps").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(chooser) }
    }
}
