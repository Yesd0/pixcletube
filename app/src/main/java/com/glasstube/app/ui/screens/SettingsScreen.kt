package com.glasstube.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.glasstube.app.BuildConfig
import com.glasstube.app.data.extractor.AudioTrackPreferences
import com.glasstube.app.data.extractor.ContentRegions
import com.glasstube.app.data.local.AppIconOption
import com.glasstube.app.data.local.AppSettingsState
import com.glasstube.app.ui.theme.AmbientMonochromeBackdrop
import com.glasstube.app.ui.theme.FrostedGlassCard
import com.glasstube.app.ui.theme.MonochromeColors
import com.glasstube.app.ui.theme.MonochromeGlassPill
import com.glasstube.app.util.Formatters

/**
 * Clean, categorized mobile Settings screen containing only active controls:
 * playback defaults, audio language preferences, region, app icon, and local data.
 */
@Composable
fun SettingsScreen(
    state: AppSettingsState,
    cacheSizeBytes: Long = 0L,
    onSelectAppIcon: (AppIconOption) -> Unit,
    onUploadCustomIcon: (Uri) -> Unit = {},
    onClearCustomIcon: () -> Unit = {},
    onPinCustomIconShortcut: () -> Unit = {},
    onSelectDefaultQuality: (String) -> Unit,
    onSelectPreferredVideoAudio: (String) -> Unit = {},
    onSelectPreferredShortsAudio: (String) -> Unit = {},
    onSelectContentRegion: (String) -> Unit = {},
    onSelectSkipSeconds: (Int) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onToggleStartAudioOnly: (Boolean) -> Unit,
    onToggleAmbientMode: (Boolean) -> Unit = {},
    onClearCache: () -> Unit = {},
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp = 0.dp
) {
    val qualityChoices = listOf("Auto", "2160p", "1080p", "720p", "480p")
    val skipChoices = listOf(5, 10, 15, 30)
    val customIconPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onUploadCustomIcon(uri)
    }

    var confirmClearWatch by remember { mutableStateOf(false) }
    var confirmClearSearch by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        AmbientMonochromeBackdrop()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Sticky clean top header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MonochromeColors.PureLight
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Playback, region, app icon & privacy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. Video & Playback
                SettingsSection(
                    icon = Icons.Rounded.PlayCircle,
                    title = "Video & Playback",
                    subtitle = "Quality, audio language defaults & gestures"
                ) {
                    SettingsLabeledValue("Default Video Quality", state.defaultQualityLabel)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        qualityChoices.forEach { q ->
                            MonochromeGlassPill(
                                label = q,
                                selected = state.defaultQualityLabel == q,
                                onClick = { onSelectDefaultQuality(q) }
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

                    SettingsLabeledValue(
                        "Preferred Audio • Videos",
                        AudioTrackPreferences.labelForCode(state.preferredVideoAudioCode)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioTrackPreferences.LANGUAGES.forEach { lang ->
                            MonochromeGlassPill(
                                label = lang.label,
                                selected = state.preferredVideoAudioCode == lang.code,
                                onClick = { onSelectPreferredVideoAudio(lang.code) }
                            )
                        }
                    }

                    SettingsLabeledValue(
                        "Preferred Audio • Shorts",
                        AudioTrackPreferences.labelForCode(state.preferredShortsAudioCode)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioTrackPreferences.LANGUAGES.forEach { lang ->
                            MonochromeGlassPill(
                                label = lang.label,
                                selected = state.preferredShortsAudioCode == lang.code,
                                onClick = { onSelectPreferredShortsAudio(lang.code) }
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

                    SettingsLabeledValue("Double-Tap Seek Step", "${state.skipSeconds}s")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        skipChoices.forEach { sec ->
                            MonochromeGlassPill(
                                label = "${sec}s",
                                selected = state.skipSeconds == sec,
                                onClick = { onSelectSkipSeconds(sec) }
                            )
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

                    SettingsToggleRow(
                        title = "Auto Picture-in-Picture",
                        subtitle = "Float video automatically when leaving the app",
                        checked = state.autoPip,
                        onCheckedChange = onToggleAutoPip
                    )

                    SettingsToggleRow(
                        title = "Start in Audio-Only Mode",
                        subtitle = "Save data by launching streams without video frames",
                        checked = state.startAudioOnly,
                        onCheckedChange = onToggleStartAudioOnly
                    )

                    SettingsToggleRow(
                        title = "Landscape Ambient Glow",
                        subtitle = "Soft color glow behind fullscreen video",
                        checked = state.ambientModeEnabled,
                        onCheckedChange = onToggleAmbientMode
                    )
                }

                // 3. Region & Discovery
                SettingsSection(
                    icon = Icons.Rounded.Public,
                    title = "Region & Discovery",
                    subtitle = "Tailors Trending, Home discovery & Search results"
                ) {
                    SettingsLabeledValue(
                        "Content Region",
                        "${ContentRegions.labelForCode(state.contentRegionCode)} (${state.contentRegionCode})"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ContentRegions.OPTIONS.forEach { region ->
                            MonochromeGlassPill(
                                label = "${region.label} (${region.code})",
                                selected = state.contentRegionCode == region.code,
                                onClick = { onSelectContentRegion(region.code) }
                            )
                        }
                    }
                }

                // 4. App Icon (2-column compact grid + custom upload)
                SettingsSection(
                    icon = Icons.Rounded.Apps,
                    title = "App Icon",
                    subtitle = "Monochrome pixel emblems or your own image"
                ) {
                    AppIconOption.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { option ->
                                val selected = option.id == state.selectedIconId
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) Color(0xFF202028) else Color(0xFF101014))
                                        .border(
                                            width = if (selected) 1.1.dp else 0.7.dp,
                                            color = if (selected) MonochromeColors.PureLight else MonochromeColors.SpecularDim,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onSelectAppIcon(option) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    PixelIconPreview(option = option, modifier = Modifier.size(36.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (selected) {
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MonochromeColors.PureLight.copy(alpha = 0.75f)
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Active",
                                            tint = MonochromeColors.PureLight,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)

                    if (state.customIconPath.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = state.customIconPath,
                                contentDescription = "Custom icon",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MonochromeColors.SpecularBright, RoundedCornerShape(12.dp))
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MonochromeGlassPill(
                                    label = "Pin Shortcut to Home",
                                    icon = Icons.Rounded.AddToHomeScreen,
                                    selected = true,
                                    onClick = onPinCustomIconShortcut
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MonochromeGlassPill(
                                        label = "Change",
                                        icon = Icons.Rounded.PhotoLibrary,
                                        onClick = { customIconPicker.launch("image/*") }
                                    )
                                    MonochromeGlassPill(
                                        label = "Reset",
                                        icon = Icons.Rounded.DeleteOutline,
                                        onClick = onClearCustomIcon
                                    )
                                }
                            }
                        }
                    } else {
                        MonochromeGlassPill(
                            label = "Upload Custom Icon Image",
                            icon = Icons.Rounded.PhotoLibrary,
                            onClick = { customIconPicker.launch("image/*") }
                        )
                    }
                }

                // 5. Data & Privacy
                SettingsSection(
                    icon = Icons.Rounded.Storage,
                    title = "Cache, Data & History",
                    subtitle = "Safe cache cleanup keeps your account, login, history & playlists intact"
                ) {
                    SettingsLabeledValue(
                        label = "Temporary App Cache",
                        valueText = Formatters.formatBytes(cacheSizeBytes)
                    )
                    MonochromeGlassPill(
                        label = "Clear Cache Only (${Formatters.formatBytes(cacheSizeBytes)})",
                        icon = Icons.Rounded.DeleteOutline,
                        selected = cacheSizeBytes > 0L,
                        onClick = onClearCache
                    )
                    Text(
                        text = "Tip: Use this button instead of Android's Clear Storage/Data button so your account, YouTube login, history, playlists, and downloads stay safe.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MonochromeColors.Silver
                    )
                    HorizontalDivider(thickness = 0.6.dp, color = MonochromeColors.SpecularDim)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonochromeGlassPill(
                            label = if (confirmClearWatch) "Tap again to clear" else "Clear Watch History",
                            icon = Icons.Rounded.DeleteOutline,
                            selected = confirmClearWatch,
                            onClick = {
                                if (confirmClearWatch) {
                                    confirmClearWatch = false
                                    onClearHistory()
                                } else {
                                    confirmClearWatch = true
                                }
                            }
                        )
                        MonochromeGlassPill(
                            label = if (confirmClearSearch) "Tap again to clear" else "Clear Search History",
                            icon = Icons.Rounded.DeleteOutline,
                            selected = confirmClearSearch,
                            onClick = {
                                if (confirmClearSearch) {
                                    confirmClearSearch = false
                                    onClearSearchHistory()
                                } else {
                                    confirmClearSearch = true
                                }
                            }
                        )
                    }
                }

                // 6. About
                SettingsSection(
                    icon = Icons.Rounded.Info,
                    title = "PixcleTube",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} • Crafted by Aditya / Om"
                ) {
                    Text(
                        text = "Built with Media3, RecSys v2 on-device personalization, and PlaybackGuardian self-healing stream recovery.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MonochromeColors.Silver
                    )
                }

                if (extraBottomPadding > 0.dp) {
                    Spacer(modifier = Modifier.height(extraBottomPadding))
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MonochromeColors.PureLight,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MonochromeColors.Silver
                )
            }
        }

        FrostedGlassCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingsLabeledValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MonochromeColors.Silver)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MonochromeColors.PureLight
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MonochromeColors.Silver)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MonochromeColors.Obsidian,
                checkedTrackColor = MonochromeColors.PureLight,
                uncheckedThumbColor = MonochromeColors.Silver,
                uncheckedTrackColor = MonochromeColors.Smoke
            )
        )
    }
}

@Composable
private fun PixelIconPreview(option: AppIconOption, modifier: Modifier = Modifier) {
    val bgColor = if (option == AppIconOption.INVERTED_LIGHT) Color(0xFFF5F5F7) else Color(0xFF060608)
    val fgColor = if (option == AppIconOption.INVERTED_LIGHT) Color(0xFF08080A) else Color(0xFFF5F5F7)
    val cutColor = if (option == AppIconOption.INVERTED_LIGHT) Color(0xFFF5F5F7) else Color(0xFF000000)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(0.8.dp, MonochromeColors.SpecularMid, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val u = size.width / 12f
            when (option) {
                AppIconOption.PIXEL_MONO, AppIconOption.INVERTED_LIGHT -> {
                    drawRect(fgColor, Offset(2f * u, 3f * u), Size(8f * u, 6f * u))
                    drawRect(cutColor, Offset(4.8f * u, 4.3f * u), Size(1f * u, 3.4f * u))
                    drawRect(cutColor, Offset(5.8f * u, 4.8f * u), Size(1f * u, 2.4f * u))
                    drawRect(cutColor, Offset(6.8f * u, 5.4f * u), Size(1f * u, 1.2f * u))
                }
                AppIconOption.OBSIDIAN_OUTLINE -> {
                    drawRect(fgColor, Offset(2f * u, 3f * u), Size(8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(2f * u, 8.2f * u), Size(8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(2f * u, 3f * u), Size(0.8f * u, 6f * u))
                    drawRect(fgColor, Offset(9.2f * u, 3f * u), Size(0.8f * u, 6f * u))
                    drawRect(fgColor, Offset(4.8f * u, 4.5f * u), Size(0.9f * u, 3f * u))
                    drawRect(fgColor, Offset(5.7f * u, 5.0f * u), Size(0.9f * u, 2f * u))
                    drawRect(fgColor, Offset(6.6f * u, 5.5f * u), Size(0.9f * u, 1f * u))
                }
                AppIconOption.DOT_MATRIX -> {
                    val dot = Color(0xFF8C8C96)
                    for (x in listOf(2f, 4f, 6f, 8f, 9.2f)) {
                        drawRect(dot, Offset(x * u, 3f * u), Size(0.8f * u, 0.8f * u))
                        drawRect(dot, Offset(x * u, 8.2f * u), Size(0.8f * u, 0.8f * u))
                    }
                    drawRect(fgColor, Offset(4.8f * u, 4.4f * u), Size(0.8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(4.8f * u, 5.6f * u), Size(0.8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(4.8f * u, 6.8f * u), Size(0.8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(6.0f * u, 5.0f * u), Size(0.8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(6.0f * u, 6.2f * u), Size(0.8f * u, 0.8f * u))
                    drawRect(fgColor, Offset(7.2f * u, 5.6f * u), Size(0.8f * u, 0.8f * u))
                }
            }
        }
    }
}
