package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChecklistItem
import com.example.data.local.DeliveryMode
import com.example.data.local.PlaceTaskEntity
import com.example.system.CapturedPlace
import com.example.system.LocationHelper
import com.example.system.SearchablePlaceResult
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun PlacesScreen(
    placeTasks: List<PlaceTaskEntity>,
    currentPlace: CapturedPlace?,
    isFetchingLocation: Boolean,
    onFetchLocation: () -> Unit,
    onAddPlaceTask: (
        placeName: String,
        title: String,
        checklist: List<String>,
        lat: Double,
        lng: Double,
        radius: Float,
        mode: DeliveryMode,
        triggerOnExit: Boolean
    ) -> Unit,
    onToggleChecklistItem: (taskId: String, itemId: String) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onTestArrival: (PlaceTaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var openedPlace by remember { mutableStateOf<PlaceTaskEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioScreenHeader(
                eyebrow = "MEMORY STUDIO · PLACES",
                title = "Places",
                description = "Remember what matters when you arrive somewhere.",
                trailing = {
                    Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_place_task_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            )
        }

        if (placeTasks.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text("No place-triggered tasks yet", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "Search any real-world location (e.g. \"Koramangala Sony Signal\", \"Trader Joe's\", \"Gym\") with tasks to complete. Rembrandt monitors your GPS in the background and rings an alert when you arrive.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { showAddDialog = true }) {
                            Text("Create Searchable Place Alert")
                        }
                    }
                }
            }
        } else {
            items(placeTasks, key = { it.id }) { task ->
                PlaceTaskCard(
                    task = task,
                    onToggleChecklist = { itemId -> onToggleChecklistItem(task.id, itemId) },
                    onToggleActive = { active -> onToggleActive(task.id, active) },
                    onDelete = { onDeleteTask(task.id) },
                    onTestArrival = { onTestArrival(task) },
                    onOpen = { openedPlace = task }
                )
            }
        }
    }

    openedPlace?.let { task ->
        val checklist = remember(task.checklistJson) { ChecklistItem.listFromJson(task.checklistJson) }
        val modeLabel = DeliveryMode.entries.firstOrNull { it.name == task.deliveryMode }?.label ?: task.deliveryMode
        StudioMemoryDetailSheet(
            title = task.title,
            category = if (task.isActive) "Arrival reminder active" else "Arrival reminder paused",
            source = "Places · $modeLabel · ${task.radiusMeters.toInt()}m radius",
            timestamp = task.placeName,
            onDismiss = { openedPlace = null },
            content = {
                Text("WHEN YOU ARRIVE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                Text(task.placeName, style = MaterialTheme.typography.titleMedium)
                if (checklist.isNotEmpty()) {
                    Text("YOUR CHECKLIST", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                    checklist.forEach { entry ->
                        Row(Modifier.fillMaxWidth().clickable { onToggleChecklistItem(task.id, entry.id) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (entry.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(9.dp))
                            Text(entry.text, textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Arrival monitoring")
                    Switch(checked = task.isActive, onCheckedChange = { onToggleActive(task.id, it) })
                }
            },
            tertiaryAction = { TextButton(onClick = { onDeleteTask(task.id); openedPlace = null }) { Text("Delete") } },
            secondaryAction = { OutlinedButton(onClick = { LocationHelper.openInMapApp(context, task.latitude, task.longitude, task.placeName) }) { Text("Open map") } },
            primaryAction = { Button(onClick = { onTestArrival(task); openedPlace = null }) { Text("Test arrival") } }
        )
    }

    if (showAddDialog) {
        AddPlaceTaskDialog(
            currentPlace = currentPlace,
            isFetchingLocation = isFetchingLocation,
            onFetchLocation = onFetchLocation,
            onDismiss = { showAddDialog = false },
            onSave = { place, title, items, lat, lng, radius, mode, triggerOnExit ->
                onAddPlaceTask(place, title, items, lat, lng, radius, mode, triggerOnExit)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun PlaceTaskCard(
    task: PlaceTaskEntity,
    onToggleChecklist: (String) -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTestArrival: () -> Unit,
    onOpen: () -> Unit
) {
    val context = LocalContext.current
    val checklist = remember(task.checklistJson) { ChecklistItem.listFromJson(task.checklistJson) }
    val modeLabel = DeliveryMode.entries.firstOrNull { it.name == task.deliveryMode }?.label ?: task.deliveryMode

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Column {
                        Text(task.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${task.placeName} · ${task.radiusMeters.toInt()}m · $modeLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = task.isActive,
                    onCheckedChange = onToggleActive
                )
            }

            if (checklist.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    checklist.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleChecklist(item.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (item.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (item.done) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                                color = if (item.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onTestArrival) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Test")
                    }
                    TextButton(onClick = {
                        LocationHelper.openInMapApp(context, task.latitude, task.longitude, task.placeName)
                    }) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("View Map")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete place reminder")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPlaceTaskDialog(
    currentPlace: CapturedPlace?,
    isFetchingLocation: Boolean,
    onFetchLocation: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>, Double, Double, Float, DeliveryMode, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<SearchablePlaceResult>>(emptyList()) }

    var placeName by remember { mutableStateOf(currentPlace?.placeName.orEmpty()) }
    var placeAddress by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var itemsText by remember { mutableStateOf("") }
    var latText by remember {
        mutableStateOf(currentPlace?.let { String.format(Locale.US, "%.5f", it.latitude) } ?: "12.97160")
    }
    var lngText by remember {
        mutableStateOf(currentPlace?.let { String.format(Locale.US, "%.5f", it.longitude) } ?: "77.59460")
    }
    var radius by remember { mutableFloatStateOf(200f) }
    var deliveryMode by remember { mutableStateOf(DeliveryMode.OVERLAY) }
    var triggerOnExit by remember { mutableStateOf(false) }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            onFetchLocation()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("New Place Reminder")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Search any actual shop, street, metro, or landmark on the map:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. Search Box with Live Results
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.trim().length >= 2) {
                            scope.launch {
                                isSearching = true
                                searchResults = LocationHelper.searchPlaces(context, it)
                                isSearching = false
                            }
                        } else {
                            searchResults = emptyList()
                        }
                    },
                    label = { Text("Search Map Location") },
                    placeholder = { Text("e.g. Indiranagar Metro, Starbucks, Ikea") },
                    leadingIcon = {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        }
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                searchResults = emptyList()
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("place_search_input")
                )

                AnimatedVisibility(visible = searchResults.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Text(
                                text = "Search Results (${searchResults.size}) — tap to select:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 4.dp)
                            )
                            searchResults.take(5).forEach { result ->
                                Surface(
                                    onClick = {
                                        placeName = result.title
                                        placeAddress = result.subtitle
                                        latText = String.format(Locale.US, "%.5f", result.latitude)
                                        lngText = String.format(Locale.US, "%.5f", result.longitude)
                                        searchResults = emptyList()
                                        searchQuery = ""
                                    },
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Place,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(result.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                result.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick buttons: Current GPS spot + View on Map App
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (LocationHelper.hasForegroundLocation(context)) {
                                onFetchLocation()
                                currentPlace?.let { p ->
                                    placeName = p.placeName
                                    latText = String.format(Locale.US, "%.5f", p.latitude)
                                    lngText = String.format(Locale.US, "%.5f", p.longitude)
                                }
                            } else {
                                locLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFetchingLocation) "Locating…" else "My GPS Spot")
                    }

                    val curLat = latText.toDoubleOrNull()
                    val curLng = lngText.toDoubleOrNull()
                    if (curLat != null && curLng != null) {
                        TextButton(onClick = {
                            LocationHelper.openInMapApp(context, curLat, curLng, placeName.ifBlank { "Selected Place" })
                        }) {
                            Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Check on Google Maps")
                        }
                    }
                }

                OutlinedTextField(
                    value = placeName,
                    onValueChange = { placeName = it },
                    label = { Text("Selected Place / Shop Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (placeAddress.isNotBlank()) {
                    Text(
                        text = "Address: $placeAddress",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder Title (e.g. Buy groceries)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = itemsText,
                    onValueChange = { itemsText = it },
                    label = { Text("Checklist items (comma or newline separated)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trigger Radius: ${radius.toInt()} meters", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Coords: $latText, $lngText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = radius,
                    onValueChange = { radius = it },
                    valueRange = 100f..500f,
                    steps = 7
                )

                Text(if (triggerOnExit) "Alert Style on Departure" else "Alert Style on Arrival", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryMode.entries.forEach { mode ->
                        FilterChip(
                            selected = deliveryMode == mode,
                            onClick = { deliveryMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Trigger when I leave this place", style = MaterialTheme.typography.bodyMedium)
                        Text("Useful for reminders after work or when leaving a shop.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = triggerOnExit, onCheckedChange = { triggerOnExit = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.toDoubleOrNull() ?: currentPlace?.latitude ?: 12.9716
                    val lng = lngText.toDoubleOrNull() ?: currentPlace?.longitude ?: 77.5946
                    val items = itemsText.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }
                    onSave(placeName, title, items, lat, lng, radius, deliveryMode, triggerOnExit)
                },
                enabled = placeName.isNotBlank() && title.isNotBlank()
            ) {
                Text("Save Place")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
