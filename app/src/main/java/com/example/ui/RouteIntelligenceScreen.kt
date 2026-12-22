package com.example.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.data.local.PlaceTaskEntity
import com.example.system.LocationHelper
import com.example.system.RouteHistoryStore
import kotlinx.coroutines.launch

private enum class RouteTravelMode(val mapsValue: String, val label: String) {
    DRIVING("driving", "Driving"),
    WALKING("walking", "Walking"),
    BICYCLING("bicycling", "Cycling"),
    TRANSIT("transit", "Transit")
}

@Composable
fun RouteIntelligenceScreen(
    savedPlaces: List<PlaceTaskEntity> = emptyList(),
    showHeader: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isFetchingLocation by rememberSaveable { mutableStateOf(false) }
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(RouteTravelMode.DRIVING) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var recentRoutes by remember(context) { mutableStateOf(RouteHistoryStore.load(context)) }
    var openedRoute by remember { mutableStateOf<com.example.system.RecentRoute?>(null) }

    val directionsUrl = buildGoogleMapsDirectionsUrl(origin, destination, mode)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                isFetchingLocation = true
                val place = LocationHelper.fetchCurrentPlace(context)
                origin = place?.placeName.orEmpty()
                if (origin.isBlank()) error = "Could not determine your current location."
                isFetchingLocation = false
            }
        } else {
            error = "Location permission is needed to use your current position."
        }
    }
    fun useCurrentLocation() {
        if (!LocationHelper.hasForegroundLocation(context)) {
            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else {
            scope.launch {
                isFetchingLocation = true
                val place = LocationHelper.fetchCurrentPlace(context)
                origin = place?.placeName.orEmpty()
                if (origin.isBlank()) error = "Could not determine your current location."
                isFetchingLocation = false
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = if (showHeader) 18.dp else 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        if (showHeader) {
            StudioScreenHeader(
                eyebrow = "MEMORY STUDIO · JOURNEYS",
                title = "Route Intelligence",
                description = "Plan a journey, revisit a route, and continue with live navigation."
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = origin,
                    onValueChange = { origin = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Starting point") },
                    placeholder = { Text("Leave blank to use current location") },
                    singleLine = true
                )
                OutlinedButton(
                    onClick = { useCurrentLocation() },
                    enabled = !isFetchingLocation,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isFetchingLocation) "Finding current location…" else "Use current location") }
                if (savedPlaces.isNotEmpty()) {
                    Text("Saved places", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(savedPlaces, key = { it.id }) { place ->
                            FilterChip(
                                selected = destination == place.placeName,
                                onClick = { destination = place.placeName; error = null },
                                label = { Text(place.placeName) }
                            )
                        }
                    }
                }
                if (recentRoutes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Recent routes", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = {
                            RouteHistoryStore.clear(context)
                            recentRoutes = emptyList()
                        }) { Text("Clear") }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentRoutes, key = { it.id }) { route ->
                            FilterChip(
                                selected = false,
                                onClick = { openedRoute = route },
                                label = { Text(route.destination) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Destination") },
                    placeholder = { Text("e.g. Technopark, Thiruvananthapuram") },
                    singleLine = true
                )
                Text("Travel mode", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RouteTravelMode.entries.chunked(2).forEach { rowOptions ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowOptions.forEach { option ->
                                FilterChip(
                                    selected = mode == option,
                                    onClick = { mode = option },
                                    label = { Text(option.label) }
                                )
                            }
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (destination.isBlank()) {
                            error = "Enter a destination to find directions."
                        } else {
                            RouteHistoryStore.save(context, origin, destination, mode.mapsValue)
                            recentRoutes = RouteHistoryStore.load(context)
                            openDirections(context, directionsUrl)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.Directions, contentDescription = null)
                    Text("  Find routes in Google Maps")
                }
                TextButton(
                    onClick = {
                        if (destination.isBlank()) {
                            error = "Enter a destination before sharing directions."
                        } else {
                            shareDirections(context, directionsUrl)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.Share, contentDescription = null)
                    Text("  Share directions link")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What happens next", style = MaterialTheme.typography.titleMedium)
                Text("Google Maps calculates available routes and provides current navigation and traffic information. Recent routes are stored locally on this device. Rembrandt does not yet calculate independent ETAs or rank route alternatives.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
    }
    openedRoute?.let { route ->
        val routeMode = RouteTravelMode.entries.firstOrNull { it.mapsValue == route.travelMode } ?: RouteTravelMode.DRIVING
        StudioMemoryDetailSheet(
            title = route.destination,
            category = "Recent journey · ${routeMode.label}",
            source = "Route history · Stored on this device",
            timestamp = if (route.usedAt > 0L) java.text.SimpleDateFormat("d MMM yyyy · h:mm a", java.util.Locale.getDefault()).format(java.util.Date(route.usedAt)) else "Saved route",
            onDismiss = { openedRoute = null },
            content = {
                Text("FROM", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                Text(route.origin.ifBlank { "Current location" }, style = MaterialTheme.typography.bodyLarge)
                Text("TO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                Text(route.destination, style = MaterialTheme.typography.bodyLarge)
                Text("Rembrandt stores recent route details locally. Live traffic and route choices are provided by Google Maps when you continue.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            secondaryAction = { OutlinedButton(onClick = { origin = route.origin; destination = route.destination; mode = routeMode; openedRoute = null }) { Text("Edit route") } },
            primaryAction = { Button(onClick = { origin = route.origin; destination = route.destination; mode = routeMode; openedRoute = null; openDirections(context, buildGoogleMapsDirectionsUrl(route.origin, route.destination, routeMode)) }) { Text("Continue journey") } }
        )
    }
}

private fun buildGoogleMapsDirectionsUrl(
    origin: String,
    destination: String,
    mode: RouteTravelMode
): String {
    val params = buildList {
        if (origin.isNotBlank()) add("origin=${Uri.encode(origin.trim())}")
        add("destination=${Uri.encode(destination.trim())}")
        add("travelmode=${mode.mapsValue}")
        add("dir_action=navigate")
        add("api=1")
    }
    return "https://www.google.com/maps/dir/?${params.joinToString("&")}"
}

private fun openDirections(context: Context, url: String) {
    val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        setPackage("com.google.android.apps.maps")
    }
    try {
        context.startActivity(mapsIntent)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

private fun shareDirections(context: Context, url: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share directions"))
}
