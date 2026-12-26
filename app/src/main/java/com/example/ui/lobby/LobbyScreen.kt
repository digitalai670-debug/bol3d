package com.example.ui.lobby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AvatarStyle
import com.example.model.CallRoom
import com.example.model.LanguageOption
import com.example.model.RoomMode
import com.example.model.RoomStatus
import com.example.model.SupportedLanguages
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.viewmodel.BolUiState

@Composable
fun LobbyScreen(
    uiState: BolUiState,
    onNameChange: (String) -> Unit,
    onSpokenLangSelected: (LanguageOption) -> Unit,
    onTargetLangSelected: (LanguageOption) -> Unit,
    onSwapLanguages: () -> Unit,
    onAvatarSelected: (AvatarStyle) -> Unit,
    onStartSoloTest: () -> Unit,
    onCreateLiveRoom: () -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    var pickingSpoken by remember { mutableStateOf(false) }
    var pickingTarget by remember { mutableStateOf(false) }

    val logoPreview = if (LocalInspectionMode.current) {
        painterResource(R.drawable.ic_bol3d_logo_1798210336469)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianSurface, ObsidianBg, ObsidianBg)
                )
            ),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Top Brand Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = R.drawable.ic_bol3d_logo_1798210336469,
                        contentDescription = stringResource(R.string.cd_brand_logo),
                        placeholder = logoPreview,
                        error = logoPreview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = uiState.userEmail.ifBlank { "Real-time 3D voice calls" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(R.string.sign_out),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            // Display Name Input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.label_your_name),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = uiState.displayName,
                        onValueChange = onNameChange,
                        placeholder = { Text(stringResource(R.string.placeholder_name)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = ElectricCyan,
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = ObsidianBorder,
                            focusedContainerColor = ObsidianSurfaceHigh,
                            unfocusedContainerColor = ObsidianSurfaceHigh,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("username_input"),
                    )
                }
            }

            // Spoken & Target Language Selector Card
            item {
                Surface(
                    color = ObsidianSurfaceHigh,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LanguageSelectorBox(
                            label = stringResource(R.string.label_spoken_language),
                            lang = uiState.spokenLang,
                            accent = ElectricCyan,
                            onClick = { pickingSpoken = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("spoken_lang_button"),
                        )
                        IconButton(
                            onClick = onSwapLanguages,
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("swap_lang_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = stringResource(R.string.cd_swap_languages),
                                tint = ElectricCyan,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        LanguageSelectorBox(
                            label = stringResource(R.string.label_target_language),
                            lang = uiState.targetLang,
                            accent = ElectricVioletBright,
                            onClick = { pickingTarget = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("target_lang_button"),
                        )
                    }
                }
            }

            // 3D Avatar Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.label_choose_avatar),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AvatarChoiceCard(
                            style = AvatarStyle.MALE,
                            imageRes = R.drawable.img_avatar_male_preview_1798210337605,
                            selected = uiState.avatarStyle == AvatarStyle.MALE,
                            accent = ElectricCyan,
                            onClick = { onAvatarSelected(AvatarStyle.MALE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("avatar_male_card"),
                        )
                        AvatarChoiceCard(
                            style = AvatarStyle.FEMALE,
                            imageRes = R.drawable.img_avatar_female_preview_1798210340449,
                            selected = uiState.avatarStyle == AvatarStyle.FEMALE,
                            accent = ElectricVioletBright,
                            onClick = { onAvatarSelected(AvatarStyle.FEMALE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("avatar_female_card"),
                        )
                    }
                }
            }

            // Primary Call Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onStartSoloTest,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_live_call_button"),
                    ) {
                        if (uiState.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.btn_start_solo),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onCreateLiveRoom,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.2.dp, ElectricViolet),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("create_room_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = null,
                            tint = ElectricVioletBright,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.btn_create_room),
                            style = MaterialTheme.typography.titleMedium,
                            color = ElectricVioletBright,
                        )
                    }
                }
            }

            // Join Room by Code
            item {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = uiState.pendingJoinCode,
                            onValueChange = onJoinCodeChange,
                            placeholder = { Text(stringResource(R.string.room_code_hint)) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (uiState.pendingJoinCode.length == 6) {
                                        onJoinRoom(uiState.pendingJoinCode)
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
                                .testTag("room_code_input"),
                        )
                        FilledTonalButton(
                            onClick = { onJoinRoom(uiState.pendingJoinCode) },
                            enabled = uiState.pendingJoinCode.length == 6 && !uiState.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("join_room_button"),
                        ) {
                            Text(stringResource(R.string.btn_join_room))
                        }
                    }
                }
            }

            // Recent Rooms
            if (uiState.recentRooms.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.recent_rooms),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(uiState.recentRooms, key = { it.roomCode.ifBlank { it.id } }) { room ->
                    RecentRoomCard(
                        room = room,
                        onOpen = {
                            if (room.status != RoomStatus.ENDED.name) {
                                onJoinRoom(room.roomCode)
                            }
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (pickingSpoken) {
        LanguagePickerSheet(
            title = "Language you speak",
            selectedCode = uiState.spokenLang.code,
            onSelect = onSpokenLangSelected,
            onDismiss = { pickingSpoken = false },
        )
    }
    if (pickingTarget) {
        LanguagePickerSheet(
            title = "Language you hear",
            selectedCode = uiState.targetLang.code,
            onSelect = onTargetLangSelected,
            onDismiss = { pickingTarget = false },
        )
    }
}

@Composable
private fun LanguageSelectorBox(
    label: String,
    lang: LanguageOption,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = lang.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = lang.nativeName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AvatarChoiceCard(
    style: AvatarStyle,
    imageRes: Int,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(imageRes) else null
    Surface(
        color = if (selected) accent.copy(alpha = 0.12f) else ObsidianSurfaceHigh,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) accent else ObsidianBorder),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AsyncImage(
                    model = imageRes,
                    contentDescription = style.displayName,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp)),
                )
                if (selected) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.8f),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = accent,
                            modifier = Modifier
                                .padding(2.dp)
                                .size(22.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = style.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = style.roleLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentRoomCard(
    room: CallRoom,
    onOpen: () -> Unit,
) {
    val src = SupportedLanguages.byCode(room.hostSpokenLang).code.uppercase()
    val dst = SupportedLanguages.byCode(room.hostTargetLang).code.uppercase()
    val isEnded = room.status == RoomStatus.ENDED.name
    Surface(
        color = ObsidianSurfaceHigh,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isEnded, onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = if (isEnded) ObsidianBorder else LiveEmerald.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MeetingRoom,
                    contentDescription = null,
                    tint = if (isEnded) MaterialTheme.colorScheme.onSurfaceVariant else LiveEmerald,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${room.roomCode}  •  $src → $dst",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (room.mode == RoomMode.LIVE_ROOM.name) "Shareable Live Room" else "Solo Test Session",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!isEnded) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Rejoin",
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Text(
                    text = "ENDED",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
