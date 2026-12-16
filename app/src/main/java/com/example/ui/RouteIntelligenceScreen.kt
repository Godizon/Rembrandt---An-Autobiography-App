package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private enum class RouteTravelMode(val mapsValue: String, val label: String) {
    DRIVING("driving", "Driving"),
    WALKING("walking", "Walking"),
    BICYCLING("bicycling", "Cycling"),
    TRANSIT("transit", "Transit")
}

@Composable
fun RouteIntelligenceScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(RouteTravelMode.DRIVING) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val directionsUrl = buildGoogleMapsDirectionsUrl(origin, destination, mode)

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Route Intelligence", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Describe where you are going. Rembrandt will hand the journey to Google Maps, where available route alternatives and navigation are shown.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                Text("Google Maps calculates the available routes and provides its current navigation and traffic experience. Rembrandt does not yet calculate independent ETAs or rank route alternatives in this first integration.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
