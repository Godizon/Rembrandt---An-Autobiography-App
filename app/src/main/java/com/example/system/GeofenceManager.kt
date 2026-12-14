package com.example.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.DeliveryMode
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.MemoryType
import com.example.data.local.RembrandtRepository
import com.example.data.local.currentDayKey
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object GeofenceManager {

    private fun geofencePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            9090,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun syncGeofences(context: Context) {
        if (!LocationHelper.hasForegroundLocation(context)) return
        val client = LocationServices.getGeofencingClient(context)
        val pendingIntent = geofencePendingIntent(context)
        val activeTasks = RembrandtRepository(context).getActivePlaceTasks()

        try {
            client.removeGeofences(pendingIntent)
            if (activeTasks.isEmpty()) return

            val geofences = activeTasks.take(90).map { task ->
                Geofence.Builder()
                    .setRequestId(task.id)
                    .setCircularRegion(
                        task.latitude,
                        task.longitude,
                        task.radiusMeters.coerceIn(100f, 1000f)
                    )
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    .build()
            }

            val request = GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofences(geofences)
                .build()

            client.addGeofences(request, pendingIntent)
        } catch (_: Exception) {
        }
    }
}

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER && event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_EXIT) return
        val isExit = event.geofenceTransition == Geofence.GEOFENCE_TRANSITION_EXIT

        val triggeredIds = event.triggeringGeofences?.map { it.requestId }.orEmpty()
        if (triggeredIds.isEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = RembrandtRepository(context)
                val now = System.currentTimeMillis()
                triggeredIds.forEach { taskId ->
                    val task = repo.getPlaceTaskById(taskId) ?: return@forEach
                    if (!task.isActive) return@forEach
                    // Each place task can trigger on arrival or departure. Ignore the other edge.
                    if (task.triggerOnExit != isExit) return@forEach
                    val last = task.lastTriggeredAt ?: 0L
                    // 30-minute cooldown prevents rapid duplicate triggers
                    if (now - last < 30 * 60_000L) return@forEach

                    repo.markPlaceTaskTriggered(task.id, now)
                    repo.saveMemory(
                        MemoryEntryEntity(
                            type = MemoryType.PLACE_EVENT.name,
                            title = if (isExit) "Leaving ${task.placeName}" else "Arrived at ${task.placeName}",
                            body = task.title,
                            placeName = task.placeName,
                            latitude = task.latitude,
                            longitude = task.longitude,
                            dayKey = currentDayKey(now),
                            createdAt = now
                        )
                    )
                    val mode = DeliveryMode.entries.firstOrNull { it.name == task.deliveryMode }
                        ?: DeliveryMode.OVERLAY
                    AlertDispatcher.triggerPlaceAlert(
                        context = context,
                        taskId = task.id,
                        placeName = task.placeName,
                        title = task.title,
                        checklistJson = task.checklistJson,
                        mode = mode
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
