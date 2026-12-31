package com.glasstube.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glasstube.app.data.account.AccountSession
import com.glasstube.app.data.account.YouTubeChannelOption
import com.glasstube.app.data.extractor.TasteSummary
import com.glasstube.app.ui.AccountUiState
import com.glasstube.app.ui.theme.MonochromeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val AccountCardGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFF1C1C1E), Color(0xFF111113))
)
private val AccountSurfaceBg = Color(0xFF161618)
private val AccountInputBg = Color(0xFF111113)
private val AccountBorder = Color(0xFF2C2C2E)
private val AccountPrimaryPill = Color(0xFFF5F5F7)
private val AccountSecondaryPill = Color(0xFF262628)

/**
 * Redesigned, ultra-clean monochrome Accounts & Profiles hub matching the Home top bar and bottom dock.
 */
@Composable
fun AccountSheet(
    state: AccountUiState,
    tasteSummary: TasteSummary = TasteSummary(),
    onOpenYouTubeSignIn: () -> Unit,
    onOpenYouTubeChannelSwitcher: () -> Unit = {},
    onSyncYouTube: () -> Unit,
    onDisconnectYouTube: () -> Unit,
    onOpenYourChannel: () -> Unit,
    onSwitchYouTubeChannel: (YouTubeChannelOption) -> Unit = {},
    onUpdateProfile: (String, String, String) -> Unit,
    onCreateProfile: (String, String, String) -> Unit,
    onSwitchProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onResetTasteProfile: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp = 0.dp
) {
    var editDisplayName by remember(state.session.id, state.session.displayName) {
        mutableStateOf(state.session.displayName)
    }
    var editUsername by remember(state.session.id, state.session.username) {
        mutableStateOf(state.session.username)
    }
    var editAvatarUrl by remember(state.session.id, state.session.avatarUrl) {
        mutableStateOf(state.session.avatarUrl)
    }

    var showEditActiveForm by rememberSaveable { mutableStateOf(false) }
    var showNewForm by rememberSaveable { mutableStateOf(false) }
    var newDisplayName by rememberSaveable { mutableStateOf("") }
    var newUsername by rememberSaveable { mutableStateOf("") }
    var newAvatarPath by rememberSaveable { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            scope.launch {
                val savedUri = copyPickedImageToAppStorage(context, pickedUri)
                if (savedUri.isNotBlank()) {
                    editAvatarUrl = savedUri
                    onUpdateProfile(editDisplayName, editUsername, savedUri)
                }
            }
        }
    }

    val newProfilePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            scope.launch {
                val savedUri = copyPickedImageToAppStorage(context, pickedUri)
                if (savedUri.isNotBlank()) {
                    newAvatarPath = savedUri
                }
            }
        }
    }

    val yt = state.youtubeAccount
    val headerAvatar = if (yt.isConnected && yt.avatarUrl.isNotBlank()) yt.avatarUrl else state.session.avatarUrl
    val headerName = if (yt.isConnected && yt.displayName.isNotBlank()) yt.displayName else state.session.displayName
    val headerHandle = if (yt.isConnected && yt.handle.isNotBlank()) yt.handle else "@${state.session.username}"

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MonochromeColors.Obsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Minimal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "Accounts",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            )
            IconButton(
                onClick = {
                    onClose()
                    onOpenSettings()
                },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        HorizontalDivider(thickness = 0.6.dp, color = AccountBorder)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Animated Status Banner
            AnimatedVisibility(
                visible = !state.statusMessage.isNullOrBlank(),
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1C1C1E))
                        .border(0.8.dp, AccountBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AccountPrimaryPill)
                    )
                    Text(
                        text = state.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(color = Color.White)
                    )
                }
            }

            // Centered Hero Identity Card with 1-tap photo upload badge
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(AccountCardGradient)
                    .border(1.dp, AccountBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clickable { activePhotoPicker.launch("image/*") }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFF262628))
                            .border(1.5.dp, Color(0xFF3E3E42), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (headerAvatar.isNotBlank()) {
                            AsyncImage(
                                model = headerAvatar,
                                contentDescription = headerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = headerName.firstOrNull()?.uppercaseChar()?.toString() ?: "P",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }
                    // Clean camera badge
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(AccountPrimaryPill)
                            .border(2.dp, Color(0xFF161618), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Change photo",
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = headerName.ifBlank { "PixcleTube User" },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = headerHandle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MonochromeColors.Silver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Clean connection badge
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF242428))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (yt.isConnected) MonochromeColors.OnlineGreen else MonochromeColors.Silver)
                    )
                    Text(
                        text = if (yt.isConnected) "YouTube connected" else "Stored on this device",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (yt.isConnected) Color.White else MonochromeColors.Silver,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Spacious 2-button primary action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!yt.isConnected) {
                        AccountActionButton(
                            label = "Sign in",
                            icon = Icons.Rounded.Login,
                            primary = true,
                            onClick = onOpenYouTubeSignIn,
                            modifier = Modifier.weight(1f)
                        )
                        AccountActionButton(
                            label = if (showEditActiveForm) "Done" else "Edit profile",
                            icon = Icons.Rounded.Edit,
                            primary = false,
                            onClick = {
                                showNewForm = false
                                showEditActiveForm = !showEditActiveForm
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        AccountActionButton(
                            label = "View channel",
                            icon = Icons.Rounded.Tv,
                            primary = true,
                            onClick = onOpenYourChannel,
                            modifier = Modifier.weight(1f)
                        )
                        AccountActionButton(
                            label = if (state.isConnectingYouTube) "Syncing..." else "Sync now",
                            icon = Icons.Rounded.Refresh,
                            primary = false,
                            onClick = { if (!state.isConnectingYouTube) onSyncYouTube() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Collapsible Inline Edit Profile Card
            AnimatedVisibility(
                visible = showEditActiveForm,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(AccountSurfaceBg)
                        .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Edit profile",
                            style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
                        )
                        IconButton(onClick = { showEditActiveForm = false }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close editor", tint = MonochromeColors.Silver, modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatarBadge(
                            name = editDisplayName.ifBlank { editUsername },
                            avatarUrl = editAvatarUrl,
                            sizeDp = 46
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallAccountPill(
                                label = if (editAvatarUrl.isBlank()) "Choose photo" else "Change photo",
                                onClick = { activePhotoPicker.launch("image/*") }
                            )
                            if (editAvatarUrl.isNotBlank()) {
                                SmallAccountPill(
                                    label = "Remove",
                                    onClick = {
                                        editAvatarUrl = ""
                                        onUpdateProfile(editDisplayName, editUsername, "")
                                    }
                                )
                            }
                        }
                    }

                    CleanAccountField(
                        label = "Display name",
                        value = editDisplayName,
                        placeholder = "Your name",
                        onValueChange = { editDisplayName = it }
                    )
                    CleanAccountField(
                        label = "Handle",
                        value = editUsername,
                        placeholder = "username",
                        onValueChange = { editUsername = it }
                    )

                    AccountActionButton(
                        label = "Save changes",
                        icon = Icons.Rounded.Check,
                        primary = true,
                        onClick = {
                            onUpdateProfile(editDisplayName, editUsername, editAvatarUrl)
                            showEditActiveForm = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Connected YouTube Channels Group
            if (yt.isConnected) {
                SectionLabel(
                    text = if (yt.availableChannels.size > 1) "YouTube channels (${yt.availableChannels.size})" else "YouTube channel"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(AccountSurfaceBg)
                        .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
                ) {
                    yt.availableChannels.forEachIndexed { idx, channel ->
                        val isCurrent = channel.isSelected ||
                            (yt.selectedPageId.isNotBlank() && channel.pageId == yt.selectedPageId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isCurrent) Color(0xFF212125) else Color.Transparent)
                                .clickable { onSwitchYouTubeChannel(channel) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProfileAvatarBadge(
                                name = channel.displayName,
                                avatarUrl = channel.avatarUrl,
                                sizeDp = 40
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = channel.displayName,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = Color.White,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (channel.handle.isNotBlank()) {
                                    Text(
                                        text = channel.handle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MonochromeColors.Silver,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Active channel",
                                    tint = AccountPrimaryPill,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (idx < yt.availableChannels.lastIndex) {
                            HorizontalDivider(thickness = 0.6.dp, color = AccountBorder, modifier = Modifier.padding(horizontal = 14.dp))
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = AccountBorder)
                    AccountMenuRow(
                        icon = Icons.Rounded.SwitchAccount,
                        title = "Refresh all channels",
                        subtitle = "Find brand & secondary channels",
                        onClick = onOpenYouTubeChannelSwitcher
                    )
                    HorizontalDivider(thickness = 0.6.dp, color = AccountBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    AccountMenuRow(
                        icon = Icons.Rounded.Logout,
                        title = "Sign out of YouTube",
                        subtitle = "Keep local profiles & downloads",
                        onClick = onDisconnectYouTube
                    )
                }
            }

            // On-Device Profiles Group
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(text = "Device profiles (${state.profiles.size})")
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AccountSecondaryPill)
                        .clickable {
                            showEditActiveForm = false
                            showNewForm = !showNewForm
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (showNewForm) Icons.Rounded.Close else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (showNewForm) "Cancel" else "Add",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            // Collapsible New Profile Form
            AnimatedVisibility(
                visible = showNewForm,
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(AccountSurfaceBg)
                        .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Create device profile",
                        style = MaterialTheme.typography.titleSmall.copy(color = Color.White, fontWeight = FontWeight.Bold)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatarBadge(
                            name = newDisplayName.ifBlank { newUsername.ifBlank { "N" } },
                            avatarUrl = newAvatarPath,
                            sizeDp = 44
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmallAccountPill(
                                label = if (newAvatarPath.isBlank()) "Choose photo" else "Change photo",
                                onClick = { newProfilePhotoPicker.launch("image/*") }
                            )
                            if (newAvatarPath.isNotBlank()) {
                                SmallAccountPill(label = "Clear", onClick = { newAvatarPath = "" })
                            }
                        }
                    }
                    CleanAccountField(
                        label = "Profile name",
                        value = newDisplayName,
                        placeholder = "Personal",
                        onValueChange = { newDisplayName = it }
                    )
                    CleanAccountField(
                        label = "Handle",
                        value = newUsername,
                        placeholder = "personal",
                        onValueChange = { newUsername = it }
                    )
                    AccountActionButton(
                        label = "Create profile",
                        icon = Icons.Rounded.Add,
                        primary = true,
                        onClick = {
                            onCreateProfile(newDisplayName, newUsername, newAvatarPath)
                            newDisplayName = ""
                            newUsername = ""
                            newAvatarPath = ""
                            showNewForm = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AccountSurfaceBg)
                    .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
            ) {
                state.profiles.forEachIndexed { idx, profile ->
                    val active = profile.id == state.session.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (active) Color(0xFF212125) else Color.Transparent)
                            .clickable { onSwitchProfile(profile.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatarBadge(
                            name = profile.displayName.ifBlank { profile.username },
                            avatarUrl = profile.avatarUrl,
                            sizeDp = 40
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = Color.White,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${profile.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MonochromeColors.Silver
                            )
                        }
                        if (active) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Active",
                                tint = AccountPrimaryPill,
                                modifier = Modifier.size(18.dp)
                            )
                        } else if (profile.id != AccountSession.DEFAULT_PROFILE_ID) {
                            IconButton(
                                onClick = { onDeleteProfile(profile.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete profile",
                                    tint = MonochromeColors.Silver,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    if (idx < state.profiles.lastIndex) {
                        HorizontalDivider(thickness = 0.6.dp, color = AccountBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    }
                }
            }

            // Recommendation Taste Card
            SectionLabel(text = "Your recommendation taste")
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AccountSurfaceBg)
                    .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AccountSecondaryPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "${tasteSummary.totalSignals} signals tracked",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "${tasteSummary.interestedCount} interested • ${tasteSummary.dismissedCount} hidden • ${tasteSummary.mutedChannelsCount} muted",
                                style = MaterialTheme.typography.labelSmall,
                                color = MonochromeColors.Silver
                            )
                        }
                    }
                    if (tasteSummary.totalSignals > 0 || tasteSummary.mutedChannelsCount > 0 || tasteSummary.dismissedCount > 0) {
                        SmallAccountPill(label = "Reset", onClick = onResetTasteProfile)
                    }
                }

                val chips = (tasteSummary.topCategories + tasteSummary.topTopics).distinct().take(8)
                if (chips.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chips.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF242428))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color(0xFFE5E5EA),
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Tap Interested, Not interested, Like, Save, or watch videos to personalize Home.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                }
            }

            // Quick Actions Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AccountSurfaceBg)
                    .border(0.8.dp, AccountBorder, RoundedCornerShape(20.dp))
            ) {
                AccountMenuRow(
                    icon = Icons.Rounded.Tv,
                    title = "Your channel",
                    subtitle = if (yt.isConnected) "Videos, playlists & uploads" else "Connect YouTube to sync channel",
                    onClick = onOpenYourChannel
                )
                if (yt.isConnected) {
                    HorizontalDivider(thickness = 0.6.dp, color = AccountBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    AccountMenuRow(
                        icon = Icons.Rounded.Edit,
                        title = "Edit local profile",
                        subtitle = "${state.session.displayName} (@${state.session.username})",
                        onClick = {
                            showNewForm = false
                            showEditActiveForm = !showEditActiveForm
                        }
                    )
                }
                HorizontalDivider(thickness = 0.6.dp, color = AccountBorder, modifier = Modifier.padding(horizontal = 14.dp))
                AccountMenuRow(
                    icon = Icons.Outlined.Settings,
                    title = "App settings",
                    subtitle = "Quality, audio tracks, region, app icon",
                    onClick = {
                        onClose()
                        onOpenSettings()
                    }
                )
            }

            if (extraBottomPadding > 0.dp) {
                Spacer(modifier = Modifier.height(extraBottomPadding))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            color = MonochromeColors.Silver,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp
        ),
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun AccountActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(if (primary) AccountPrimaryPill else AccountSecondaryPill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (primary) Color.Black else Color.White,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = if (primary) Color.Black else Color.White,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun SmallAccountPill(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(AccountSecondaryPill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(AccountSecondaryPill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MonochromeColors.Silver,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MonochromeColors.Ash,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ProfileAvatarBadge(
    name: String,
    avatarUrl: String,
    sizeDp: Int
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(1.dp, Color(0xFF3A3A3E), CircleShape)
            .background(Color(0xFF262628)),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNotBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val ch = name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
            Text(
                text = ch,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

private suspend fun copyPickedImageToAppStorage(context: Context, uri: Uri): String =
    withContext(Dispatchers.IO) {
        runCatching {
            val avatarsDir = File(context.filesDir, "avatars").apply { mkdirs() }
            val dest = File(avatarsDir, "avatar_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (dest.exists() && dest.length() > 0L) Uri.fromFile(dest).toString() else ""
        }.getOrDefault("")
    }

@Composable
private fun CleanAccountField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MonochromeColors.Silver
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AccountInputBg)
                .border(1.dp, AccountBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(color = MonochromeColors.Ash)
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White
                ),
                cursorBrush = SolidColor(AccountPrimaryPill),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
