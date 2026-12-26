package com.example.ui.call

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.MicTelemetry
import com.example.model.AvatarStyle
import com.example.model.CallPhase
import com.example.model.LanguageOption
import com.example.model.RoomStatus
import com.example.model.Utterance
import com.example.model.VisemeState
import com.example.ui.components.Avatar3DView
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.VoiceWaveIndicator
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.EndCallCoral
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.BolUiState

@Composable
fun CallScreen(
    uiState: BolUiState,
    visemeState: VisemeState,
    micTelemetry: MicTelemetry,
    onToggleMicCapture: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCaptions: () -> Unit,
    onSwitchAvatar: (AvatarStyle) -> Unit,
    onSelectSpokenLang: (LanguageOption) -> Unit,
    onSelectTargetLang: (LanguageOption) -> Unit,
    onSendTypedPhrase: (String) -> Unit,
    onReplayUtterance: (Utterance) -> Unit,
    onEndCall: () -> Unit,
) {
    BackHandler { onEndCall() }

    val context = LocalContext.current
    var draftText by remember { mutableStateOf("") }
    var pickingSpoken by remember { mutableStateOf(false) }
    var pickingTarget by remember { mutableStateOf(false) }
    var showPermissionHint by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPermissionHint = false
            onToggleMicCapture()
        } else {
            showPermissionHint = true
        }
    }

    LaunchedEffect(uiState.utterances.size) {
        if (uiState.utterances.isNotEmpty()) {
            listState.animateScrollToItem(uiState.utterances.lastIndex)
        }
    }

    val room = uiState.activeRoom
    val isRoomEnded = room?.status == RoomStatus.ENDED.name
    val activeSpectrum = if (micTelemetry.active) micTelemetry.spectrum else visemeState.spectrum
    val activeWaveColor = when (uiState.callPhase) {
        CallPhase.LISTENING -> LiveEmerald
        CallPhase.TRANSLATING -> ElectricVioletBright
        CallPhase.SPEAKING -> ElectricCyan
        CallPhase.WAITING_PARTNER -> WarmAmber
        else -> ElectricCyan
    }
    val waveActive = uiState.callPhase == CallPhase.LISTENING ||
        uiState.callPhase == CallPhase.SPEAKING ||
        uiState.callPhase == CallPhase.TRANSLATING

    val phaseLabel = if (isRoomEnded) {
        "Call ended"
    } else {
        when (uiState.callPhase) {
            CallPhase.LISTENING -> stringResource(R.string.status_listening)
            CallPhase.TRANSLATING -> stringResource(R.string.status_translating)
            CallPhase.SPEAKING -> stringResource(R.string.status_speaking)
            CallPhase.MUTED -> stringResource(R.string.status_muted)
            CallPhase.WAITING_PARTNER -> stringResource(R.string.status_waiting_guest)
            CallPhase.READY -> stringResource(R.string.status_ready)
        }
    }

    val backdropPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_call_backdrop_1798210337813)
    } else null

    val onShareRoom = {
        val code = room?.roomCode ?: ""
        val shareText = "Join my Bol3D live voice translation call!\nRoom code: $code\nLink: bol3d://room/$code"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_room_subject))
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share Bol3D Room"))
        } catch (_: ActivityNotFoundException) {
            // Device has no share handler available; ignore gracefully without crashing.
        }
    }

    val requestMicAndCapture = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showPermissionHint = false
            onToggleMicCapture()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        // Generated dark acoustic studio backdrop
        AsyncImage(
            model = R.drawable.img_call_backdrop_1798210337813,
            contentDescription = null,
            placeholder = backdropPreview,
            error = backdropPreview,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBg.copy(alpha = 0.55f),
                            ObsidianBg.copy(alpha = 0.25f),
                            ObsidianBg.copy(alpha = 0.85f),
                        )
                    )
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 600.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Call Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, activeWaveColor.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(activeWaveColor, CircleShape),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = phaseLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (room != null) {
                        Surface(
                            color = ObsidianSurface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, ObsidianBorder),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onShareRoom() }
                                .testTag("share_room_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = room.roomCode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricCyan,
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.cd_share_room),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = ObsidianSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = uiState.spokenLang.code.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { pickingSpoken = true }
                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("call_spoken_lang_chip"),
                            )
                            Text(
                                text = "→",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = uiState.targetLang.code.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricVioletBright,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { pickingTarget = true }
                                    .padding(start = 4.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
                                    .testTag("call_lang_switcher"),
                            )
                        }
                    }
                }
            }

            // Centerpiece Interactive 3D Avatar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Avatar3DView(
                    avatarStyle = uiState.avatarStyle,
                    visemeState = if (micTelemetry.active) {
                        visemeState.copy(audioLevel = micTelemetry.level, spectrum = micTelemetry.spectrum)
                    } else {
                        visemeState
                    },
                    callPhase = uiState.callPhase,
                    modifier = Modifier.fillMaxSize(),
                )

                // Subtle bottom-center avatar name + waveform
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${uiState.avatarStyle.displayName} • ${uiState.targetLang.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    VoiceWaveIndicator(
                        spectrum = activeSpectrum,
                        color = activeWaveColor,
                        active = waveActive,
                    )
                }
            }

            if (isRoomEnded) {
                Surface(
                    color = EndCallCoral.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, EndCallCoral.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "This call has ended.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = onEndCall,
                            modifier = Modifier.testTag("back_to_lobby_button"),
                        ) {
                            Text("Back to Lobby", color = ElectricCyan)
                        }
                    }
                }
            }

            if (showPermissionHint) {
                Surface(
                    color = WarmAmber.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.mic_permission_needed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            // Toggleable Live Subtitles & Quick Translate Box
            AnimatedVisibility(
                visible = uiState.showCaptions,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Streaming active caption or history
                        if (uiState.streamingOriginal.isNotBlank() || uiState.streamingTranslated.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ObsidianSurfaceHigh, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = uiState.streamingOriginal,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (uiState.streamingTranslated.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = uiState.streamingTranslated,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ElectricCyan,
                                    )
                                }
                            }
                        } else if (uiState.utterances.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Tap the mic or try a phrase:",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                SuggestionChip(
                                    onClick = { onSendTypedPhrase(uiState.spokenLang.sampleGreeting) },
                                    label = { Text("Try ${uiState.spokenLang.code.uppercase()}") },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = ElectricCyan.copy(alpha = 0.14f),
                                        labelColor = ElectricCyan,
                                    ),
                                    modifier = Modifier.testTag("sample_phrase_chip"),
                                )
                            }
                        }

                        if (uiState.utterances.isNotEmpty()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 108.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(uiState.utterances.takeLast(6), key = { it.id.ifBlank { "${it.originalText}-${it.senderId}" } }) { item ->
                                    UtteranceRow(
                                        utterance = item,
                                        onReplay = { onReplayUtterance(item) },
                                    )
                                }
                            }
                        }

                        // Compact phrase input for instant live translation testing
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = draftText,
                                onValueChange = { draftText = it },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.type_to_translate_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                    )
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        if (draftText.isNotBlank()) {
                                            onSendTypedPhrase(draftText)
                                            draftText = ""
                                        }
                                    }
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = ObsidianBorder,
                                    focusedContainerColor = ObsidianSurfaceHigh,
                                    unfocusedContainerColor = ObsidianSurfaceHigh,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("phrase_input"),
                            )
                            IconButton(
                                onClick = {
                                    if (draftText.isNotBlank()) {
                                        onSendTypedPhrase(draftText)
                                        draftText = ""
                                    }
                                },
                                enabled = draftText.isNotBlank() && uiState.callPhase != CallPhase.TRANSLATING && !isRoomEnded,
                                modifier = Modifier.testTag("send_phrase_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = stringResource(R.string.cd_send_message),
                                    tint = if (draftText.isNotBlank() && !isRoomEnded) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Floating Call Control Dock
            Surface(
                color = ObsidianSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, ObsidianBorder),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // Mute/Unmute toggle
                    DockIconButton(
                        icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.cd_toggle_mute),
                        tint = if (uiState.isMuted) EndCallCoral else MaterialTheme.colorScheme.onSurface,
                        container = if (uiState.isMuted) EndCallCoral.copy(alpha = 0.16f) else ObsidianSurfaceHigh,
                        onClick = onToggleMute,
                        tag = "mute_button",
                    )

                    // Switch Avatar (Zain / Aisha)
                    DockIconButton(
                        icon = Icons.Rounded.Face,
                        contentDescription = stringResource(R.string.cd_toggle_avatar),
                        tint = if (uiState.avatarStyle == AvatarStyle.MALE) ElectricCyan else ElectricVioletBright,
                        container = ObsidianSurfaceHigh,
                        onClick = {
                            val next = if (uiState.avatarStyle == AvatarStyle.MALE) AvatarStyle.FEMALE else AvatarStyle.MALE
                            onSwitchAvatar(next)
                        },
                        tag = "switch_avatar_button",
                    )

                    // Primary Speak / Stop Capture FAB inside dock
                    val isTranslating = uiState.callPhase == CallPhase.TRANSLATING
                    val speakEnabled = !uiState.isMuted && !isTranslating && !isRoomEnded
                    Surface(
                        color = when {
                            uiState.callPhase == CallPhase.LISTENING -> LiveEmerald
                            !speakEnabled -> ObsidianBorder
                            else -> ElectricCyan
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .size(62.dp)
                            .clickable(enabled = speakEnabled) { requestMicAndCapture() }
                            .testTag("speak_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isTranslating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = ElectricCyan,
                                    strokeWidth = 2.6.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = if (uiState.callPhase == CallPhase.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Translate,
                                    contentDescription = "Speak to translate",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }

                    // Toggle Subtitles
                    DockIconButton(
                        icon = if (uiState.showCaptions) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                        contentDescription = stringResource(R.string.cd_toggle_captions),
                        tint = if (uiState.showCaptions) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        container = if (uiState.showCaptions) ElectricCyan.copy(alpha = 0.16f) else ObsidianSurfaceHigh,
                        onClick = onToggleCaptions,
                        tag = "toggle_captions_button",
                    )

                    // End Call
                    DockIconButton(
                        icon = Icons.Rounded.CallEnd,
                        contentDescription = stringResource(R.string.cd_end_call),
                        tint = Color.White,
                        container = EndCallCoral,
                        onClick = onEndCall,
                        tag = "end_call_button",
                    )
                }
            }
        }
    }

    if (pickingSpoken) {
        LanguagePickerSheet(
            title = "Language you speak",
            selectedCode = uiState.spokenLang.code,
            onSelect = onSelectSpokenLang,
            onDismiss = { pickingSpoken = false },
        )
    }
    if (pickingTarget) {
        LanguagePickerSheet(
            title = "Language you hear",
            selectedCode = uiState.targetLang.code,
            onSelect = {
                onSelectTargetLang(it)
            },
            onDismiss = { pickingTarget = false },
        )
    }
}

@Composable
private fun DockIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        color = container,
        shape = CircleShape,
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun UtteranceRow(
    utterance: Utterance,
    onReplay: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ObsidianSurfaceHigh.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${utterance.senderName} • ${utterance.sourceLang.uppercase()} → ${utterance.targetLang.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = ElectricVioletBright,
            )
            Text(
                text = utterance.originalText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = utterance.translatedText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onReplay) {
            Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.cd_replay_voice),
                tint = ElectricCyan,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
