/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.ui.component.InfoLabel
import moe.rukamori.archivetune.ui.component.LocalSettingsHighlight
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.wear.WatchEntry
import moe.rukamori.archivetune.wear.WatchInstaller
import moe.rukamori.archivetune.wear.WatchUpdateState
import moe.rukamori.archivetune.wear.WearBridge

/**
 * Phone-side settings screen for managing paired Wear OS watches running
 * JusPlayer for Wear OS (remote Music Control primary mode + Watch Speaker
 * output + Companion APK install/launch).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WearOsSettings(
    navController: NavController,
    highlight: String? = null,
) {
    val context = LocalContext.current
    val watches by WatchInstaller.watches.collectAsState()
    val refreshing by WatchInstaller.isRefreshing.collectAsState()
    val updateState by WatchInstaller.update.collectAsState()
    val watchOutput by WearBridge.watchOutput.collectAsState()

    var pendingTargetNodeId by remember { mutableStateOf<String?>(null) }
    val apkPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            val targetId = pendingTargetNodeId
            if (uri != null && !targetId.isNullOrBlank()) {
                WatchInstaller.sendApkToWatch(context, targetId, uri)
            }
            pendingTargetNodeId = null
        }

    LaunchedEffect(Unit) {
        if (WearBridge.available) {
            WearBridge.refreshWatchOutput(context)
            WatchInstaller.refresh(context)
        }
    }

    Scaffold { innerPadding ->
        Column(
            modifier =
                Modifier
                    .padding(top = innerPadding.calculateTopPadding())
                    .windowInsetsPadding(
                        LocalPlayerAwareWindowInsets.current.only(
                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                        ),
                    ).verticalScroll(rememberScrollState())
                    .padding(bottom = SettingsDimensions.ScreenBottomPadding),
        ) {
            CompositionLocalProvider(LocalSettingsHighlight provides highlight) {
                SettingsEditorialHeader(
                    title = stringResource(R.string.wear_os_companion),
                    onBack = { navController.navigateUp() },
                )

                if (!WearBridge.available || BuildConfig.DEVICE != "mobile") {
                    Card(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors =
                            CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            ),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.wear_os_unavailable_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.wear_os_unavailable_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    return@CompositionLocalProvider
                }

                PreferenceGroup(title = stringResource(R.string.wear_playback_output)) {
                    item {
                        SwitchPreference(
                            title = { Text(stringResource(R.string.wear_play_on_watch)) },
                            highlightKey = "wear_play_on_watch",
                            description =
                                when {
                                    watchOutput.transferring -> stringResource(R.string.wear_streaming_to_watch)
                                    watchOutput.active ->
                                        watchOutput.watchName.ifBlank {
                                            stringResource(R.string.wear_this_watch)
                                        }
                                    watchOutput.connected -> stringResource(R.string.wear_play_on_watch_desc)
                                    else -> stringResource(R.string.wear_no_watch_connected)
                                },
                            icon = { Icon(Icons.Rounded.Watch, contentDescription = null) },
                            checked = watchOutput.active,
                            isEnabled = watchOutput.connected,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    WearBridge.selectWatchOutput()
                                } else {
                                    WearBridge.leaveWatchOutput(resumePhonePlayback = true)
                                }
                            },
                        )
                    }

                    if (watchOutput.active) {
                        item {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speaker,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text =
                                            stringResource(
                                                R.string.wear_watch_volume_value,
                                                (watchOutput.watchVolume * 100).toInt(),
                                            ),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                Slider(
                                    value = watchOutput.watchVolume,
                                    onValueChange = { WearBridge.setWatchVolume(it) },
                                )
                            }
                        }
                    }
                }

                PreferenceGroup(title = stringResource(R.string.wear_paired_watches)) {
                    item {
                        PreferenceEntry(
                            title = { Text(stringResource(R.string.wear_refresh_watches)) },
                            highlightKey = "wear_refresh_watches",
                            description =
                                if (refreshing) {
                                    stringResource(R.string.wear_searching_watches)
                                } else {
                                    stringResource(R.string.wear_refresh_watches_desc)
                                },
                            icon = {
                                if (refreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                                }
                            },
                            onClick = {
                                WearBridge.refreshWatchOutput(context)
                                WatchInstaller.refresh(context)
                            },
                        )
                    }
                }

                if (watches.isEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                        InfoLabel(text = stringResource(R.string.wear_no_watch_hint))
                    }
                } else {
                    watches.forEach { watch ->
                        WatchDeviceCard(
                            watch = watch,
                            onOpenWatch = { WatchInstaller.openOnWatch(context, watch.nodeId) },
                            onOpenPlayStore = {
                                WatchInstaller.openPlayStoreOnWatch(context, watch.nodeId)
                            },
                            onSendApk = {
                                pendingTargetNodeId = watch.nodeId
                                apkPickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.android.package-archive",
                                        "application/octet-stream",
                                    ),
                                )
                            },
                        )
                    }
                }

                when (val state = updateState) {
                    is WatchUpdateState.Transferring -> {
                        Card(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = stringResource(R.string.wear_sending_apk, state.progress),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { state.progress / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    WatchUpdateState.Sent -> {
                        Card(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.wear_apk_sent),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { WatchInstaller.resetUpdateState() }) {
                                    Text(stringResource(android.R.string.ok))
                                }
                            }
                        }
                    }

                    is WatchUpdateState.Error -> {
                        Card(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            colors =
                                CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                ),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { WatchInstaller.resetUpdateState() }) {
                                    Text(stringResource(android.R.string.ok))
                                }
                            }
                        }
                    }

                    WatchUpdateState.Idle -> Unit
                }

                PreferenceGroup(title = stringResource(R.string.wear_modes_overview_title)) {
                    item {
                        PreferenceEntry(
                            title = { Text(stringResource(R.string.wear_primary_mode_title)) },
                            description = stringResource(R.string.wear_primary_mode_desc),
                            icon = { Icon(Icons.Rounded.Watch, contentDescription = null) },
                            onClick = {},
                        )
                    }
                    item {
                        PreferenceEntry(
                            title = { Text(stringResource(R.string.wear_secondary_mode_title)) },
                            description = stringResource(R.string.wear_secondary_mode_desc),
                            icon = { Icon(Icons.Rounded.Headphones, contentDescription = null) },
                            onClick = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchDeviceCard(
    watch: WatchEntry,
    onOpenWatch: () -> Unit,
    onOpenPlayStore: () -> Unit,
    onSendApk: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Watch,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = watch.name.ifBlank { watch.nodeId },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text =
                            buildString {
                                append(
                                    if (watch.isNearby) {
                                        stringResource(R.string.wear_status_nearby)
                                    } else {
                                        stringResource(R.string.wear_status_cloud)
                                    },
                                )
                                if (watch.appInstalled) {
                                    append(" • ")
                                    append(
                                        if (watch.versionName.isNotBlank()) {
                                            "v${watch.versionName}"
                                        } else {
                                            stringResource(R.string.wear_companion_installed)
                                        },
                                    )
                                }
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (watch.appInstalled) {
                    Button(onClick = onOpenWatch, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.wear_open_app))
                    }
                } else {
                    Button(onClick = onOpenPlayStore, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.wear_play_store))
                    }
                }
                OutlinedButton(onClick = onSendApk, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.wear_send_apk))
                }
            }
        }
    }
}
