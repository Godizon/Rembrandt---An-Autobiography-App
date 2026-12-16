package com.example.system

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RecentRoute(
    val id: String,
    val origin: String,
    val destination: String,
    val travelMode: String,
    val usedAt: Long
)

object RouteHistoryStore {
    private const val PREFS = "rembrandt_route_history"
    private const val KEY_ROUTES = "routes"
    private const val MAX_ROUTES = 12

    fun load(context: Context): List<RecentRoute> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ROUTES, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id")
                val destination = item.optString("destination")
                if (id.isBlank() || destination.isBlank()) null else RecentRoute(
                    id = id,
                    origin = item.optString("origin"),
                    destination = destination,
                    travelMode = item.optString("travelMode", "driving"),
                    usedAt = item.optLong("usedAt")
                )
            }.sortedByDescending { it.usedAt }.take(MAX_ROUTES)
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_ROUTES).apply()
    }

    fun save(context: Context, origin: String, destination: String, travelMode: String) {
        val cleanDestination = destination.trim()
        if (cleanDestination.isBlank()) return
        val next = RecentRoute(
            id = UUID.randomUUID().toString(),
            origin = origin.trim(),
            destination = cleanDestination,
            travelMode = travelMode,
            usedAt = System.currentTimeMillis()
        )
        val deduped = (listOf(next) + load(context).filterNot {
            it.origin.equals(next.origin, true) &&
                it.destination.equals(next.destination, true) &&
                it.travelMode == next.travelMode
        }).take(MAX_ROUTES)
        val array = JSONArray()
        deduped.forEach { route ->
            array.put(JSONObject().apply {
                put("id", route.id)
                put("origin", route.origin)
                put("destination", route.destination)
                put("travelMode", route.travelMode)
                put("usedAt", route.usedAt)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ROUTES, array.toString()).apply()
    }
}
