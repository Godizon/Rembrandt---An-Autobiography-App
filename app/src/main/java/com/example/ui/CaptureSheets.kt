package com.example.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.KnownPersonEntity
import com.example.data.local.SplitMode
import com.example.domain.DeviceContact
import com.example.domain.LocalJournalSummarizer
import com.example.domain.PeopleResolver
import com.example.system.CapturedPlace
import com.example.system.LocationHelper
import com.example.system.MediaStorageHelper
import kotlinx.coroutines.launch
import java.io.File

private enum class CaptureTab(val label: String) {
    NOTE("Note"),
    VOICE("Voice"),
    PHOTO("Photo")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCaptureSheet(
    initialNoteText: String?,
    isRecording: Boolean,
    recordingAmplitude: Float,
    recordingSeconds: Int,
    currentPlace: CapturedPlace?,
    isFetchingLocation: Boolean,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onContactsPermissionChanged: () -> Unit,
    onConfirmContact: (String, DeviceContact) -> Unit,
    onLinkNicknameToKnown: (String, KnownPersonEntity) -> Unit,
    onSaveUnknownPerson: (String, String, String) -> Unit,
    onFetchLocation: () -> Unit,
    onImportPhotoUri: suspend (Uri) -> String?,
    onStartRecording: () -> Unit,
    onStopAndSaveVoice: (title: String, noteText: String, attachLocation: Boolean) -> Unit,
    onCancelRecording: () -> Unit,
    onSaveNoteOrPhoto: (title: String, body: String, photoPath: String?, attachLocation: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler {
        if (isRecording) onCancelRecording()
        onDismiss()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableStateOf(CaptureTab.NOTE) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf(initialNoteText.orEmpty()) }
    var photoPath by remember { mutableStateOf<String?>(null) }
    var attachLocation by remember { mutableStateOf(LocationHelper.hasForegroundLocation(context)) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        attachLocation = granted
        if (granted) onFetchLocation()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartRecording()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                photoPath = onImportPhotoUri(uri)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            photoPath = pendingCameraFile?.absolutePath
        } else {
            pendingCameraFile?.delete()
        }
        pendingCameraFile = null
    }

    LaunchedEffect(attachLocation) {
        if (attachLocation && currentPlace == null) {
            onFetchLocation()
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (isRecording) onCancelRecording()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Capture a Memory",
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = {
                    if (isRecording) onCancelRecording()
                    onDismiss()
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close capture sheet")
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                CaptureTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(index, CaptureTab.entries.size),
                        icon = {
                            Icon(
                                imageVector = when (tab) {
                                    CaptureTab.NOTE -> Icons.Rounded.NoteAlt
                                    CaptureTab.VOICE -> Icons.Rounded.Mic
                                    CaptureTab.PHOTO -> Icons.Rounded.PhotoLibrary
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    ) {
                        Text(tab.label)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title or context (optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capture_title_input")
            )

            when (selectedTab) {
                CaptureTab.NOTE -> {
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("What happened or what do you want to remember?") },
                        minLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("capture_body_input")
                    )
                }

                CaptureTab.VOICE -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val pulse by animateFloatAsState(
                                targetValue = if (isRecording) 1f + (recordingAmplitude * 0.35f) else 1f,
                                label = "micPulse"
                            )
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .scale(pulse)
                                    .clip(CircleShape)
                                    .background(
                                        if (isRecording) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.primaryContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isRecording) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                    contentDescription = "Voice recorder",
                                    tint = if (isRecording) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = if (isRecording) {
                                    "Recording · %02d:%02d".format(recordingSeconds / 60, recordingSeconds % 60)
                                } else {
                                    "Tap below to record an offline voice memo"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!isRecording) {
                                    Button(
                                        onClick = {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        },
                                        modifier = Modifier.testTag("start_voice_button")
                                    ) {
                                        Icon(Icons.Rounded.Mic, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Start Recording")
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            onStopAndSaveVoice(title, body, attachLocation)
                                            onDismiss()
                                        },
                                        modifier = Modifier.testTag("stop_save_voice_button")
                                    ) {
                                        Icon(Icons.Rounded.Stop, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Stop & Save")
                                    }
                                    OutlinedButton(onClick = onCancelRecording) {
                                        Text("Discard")
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Quick transcript or note (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                CaptureTab.PHOTO -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pick_photo_button")
                        ) {
                            Icon(
                                Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.cd_attach_photo),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Gallery")
                        }
                        OutlinedButton(
                            onClick = {
                                val (uri, file) = MediaStorageHelper.createTempCameraUri(context)
                                pendingCameraFile = file
                                cameraLauncher.launch(uri)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_photo_button")
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.cd_take_photo),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Camera")
                        }
                    }

                    photoPath?.let { path ->
                        AsyncImage(
                            model = File(path),
                            contentDescription = "Selected memory photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Caption or memory details") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            val mentionedNames = remember(title, body, knownPeople, deviceContacts) {
                PeopleResolver.extractMentionedNames(
                    text = "$title $body",
                    knownPeople = knownPeople,
                    contacts = deviceContacts
                )
            }
            if (mentionedNames.isNotEmpty()) {
                PeopleResolutionSection(
                    detectedNames = mentionedNames,
                    deviceContacts = deviceContacts,
                    knownPeople = knownPeople,
                    hasContactsPermission = hasContactsPermission,
                    onContactsPermissionChanged = onContactsPermissionChanged,
                    onConfirmContact = onConfirmContact,
                    onLinkNicknameToKnown = onLinkNicknameToKnown,
                    onSaveUnknownPerson = onSaveUnknownPerson
                )
            }

            // Location Stamp Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.LocationOn,
                            contentDescription = "Place tag",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Tag with current place", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = when {
                                    !attachLocation -> "Location tagging off"
                                    isFetchingLocation -> "Fetching coordinates..."
                                    currentPlace != null -> currentPlace.placeName
                                    else -> "Tap switch to capture GPS place"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = attachLocation,
                        onCheckedChange = { want ->
                            if (want && !LocationHelper.hasForegroundLocation(context)) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                attachLocation = want
                                if (want) onFetchLocation()
                            }
                        }
                    )
                }
            }

            if (selectedTab != CaptureTab.VOICE) {
                Button(
                    onClick = {
                        onSaveNoteOrPhoto(title, body, photoPath, attachLocation)
                        onDismiss()
                    },
                    enabled = body.isNotBlank() || !photoPath.isNullOrBlank() || title.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_memory_button")
                ) {
                    Text("Save to Timeline")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UpiSplitSheet(
    draft: PendingUpiDraft?,
    deviceContacts: List<DeviceContact>,
    knownPeople: List<KnownPersonEntity>,
    hasContactsPermission: Boolean,
    onContactsPermissionChanged: () -> Unit,
    onConfirmContact: (String, DeviceContact) -> Unit,
    onLinkNicknameToKnown: (String, KnownPersonEntity) -> Unit,
    onSaveUnknownPerson: (String, String, String) -> Unit,
    onImportPhotoUri: suspend (Uri) -> String?,
    onSaveExpense: (
        merchant: String,
        upiApp: String,
        amount: Double,
        splitMode: SplitMode,
        peopleCount: Int,
        participants: String,
        billPhotoPath: String?,
        attachLocation: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var merchant by remember(draft) { mutableStateOf(draft?.merchant.orEmpty()) }
    var upiApp by remember(draft) { mutableStateOf(draft?.upiApp ?: "Google Pay") }
    var amountText by remember(draft) {
        mutableStateOf(
            draft?.amount?.takeIf { it > 0.0 }?.let { LocalJournalSummarizer.formatMoney(it) }.orEmpty()
        )
    }
    var splitMode by remember(draft) {
        mutableStateOf(if ((draft?.peopleCount ?: 1) > 1) SplitMode.EQUAL else SplitMode.NONE)
    }
    var peopleCount by remember(draft) { mutableIntStateOf(draft?.peopleCount ?: 2) }
    var participants by remember(draft) { mutableStateOf(draft?.participants.orEmpty()) }
    var billPhotoPath by remember { mutableStateOf<String?>(null) }
    var attachLocation by remember { mutableStateOf(LocationHelper.hasForegroundLocation(context)) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { billPhotoPath = onImportPhotoUri(uri) }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok) billPhotoPath = pendingCameraFile?.absolutePath else pendingCameraFile?.delete()
        pendingCameraFile = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Log & Split UPI Payment",
                style = MaterialTheme.typography.headlineSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = upiApp,
                    onValueChange = { upiApp = it },
                    label = { Text("App") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Paid to (merchant or person)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("How would you like to split it?", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = splitMode == SplitMode.NONE,
                    onClick = { splitMode = SplitMode.NONE; peopleCount = 1 },
                    label = { Text("Just Me") }
                )
                listOf(2, 3, 4, 5).forEach { count ->
                    FilterChip(
                        selected = splitMode == SplitMode.EQUAL && peopleCount == count,
                        onClick = { splitMode = SplitMode.EQUAL; peopleCount = count },
                        label = { Text("$count-way") }
                    )
                }
            }

            if (splitMode != SplitMode.NONE) {
                OutlinedTextField(
                    value = participants,
                    onValueChange = { participants = it },
                    label = { Text("Split with (e.g. Rohan, Bunty)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_participants_input")
                )

                val splitNames = remember(participants) {
                    PeopleResolver.extractParticipantNames(participants)
                }
                if (splitNames.isNotEmpty()) {
                    PeopleResolutionSection(
                        detectedNames = splitNames,
                        deviceContacts = deviceContacts,
                        knownPeople = knownPeople,
                        hasContactsPermission = hasContactsPermission,
                        onContactsPermissionChanged = onContactsPermissionChanged,
                        onConfirmContact = onConfirmContact,
                        onLinkNicknameToKnown = onLinkNicknameToKnown,
                        onSaveUnknownPerson = onSaveUnknownPerson,
                        onNameNormalized = { oldName, resolvedDisplayName ->
                            val updated = PeopleResolver.extractParticipantNames(participants)
                                .map { if (it.equals(oldName, ignoreCase = true)) resolvedDisplayName else it }
                                .distinct()
                            participants = updated.joinToString(", ")
                        }
                    )
                }
            }

            val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
            if (parsedAmount > 0.0) {
                val perPerson = if (splitMode == SplitMode.NONE) parsedAmount else parsedAmount / peopleCount.coerceAtLeast(1)
                Text(
                    text = if (splitMode == SplitMode.NONE) {
                        "Personal spend: ₹${LocalJournalSummarizer.formatMoney(parsedAmount)}"
                    } else {
                        "Each person owes ₹${LocalJournalSummarizer.formatMoney(perPerson)} ($peopleCount ways)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Text("Any bill or receipt to photograph?", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        val (uri, file) = MediaStorageHelper.createTempCameraUri(context)
                        pendingCameraFile = file
                        cameraLauncher.launch(uri)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Snap Bill")
                }
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Photo")
                }
            }

            billPhotoPath?.let { path ->
                AsyncImage(
                    model = File(path),
                    contentDescription = "Attached bill receipt",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }

            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        onSaveExpense(
                            merchant,
                            upiApp,
                            amt,
                            splitMode,
                            peopleCount,
                            participants,
                            billPhotoPath,
                            attachLocation
                        )
                    }
                },
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_expense_split_button")
            ) {
                Text("Save Payment & Split")
            }
        }
    }
}
