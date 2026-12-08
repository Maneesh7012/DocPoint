package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.datastore.UserSettings
import com.example.domain.FileUtils
import com.example.ui.theme.DocPointTheme
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    documentCount: Int,
    totalLibraryBytes: Long,
    cacheBytes: Long,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onDefaultFormatChange: (String) -> Unit,
    onDefaultQualityChange: (Int) -> Unit,
    onAutoCaptureChange: (Boolean) -> Unit,
    onDefaultPageSizeChange: (String) -> Unit,
    onSaveLocationChange: (String) -> Unit,
    onOcrLanguageChange: (String) -> Unit,
    onAppLockChange: (Boolean) -> Unit,
    onHideThumbnailsChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                SettingsGroupCard(title = "Appearance", icon = Icons.Rounded.ColorLens) {
                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }
                    SettingsSwitchRow(
                        title = "Pure AMOLED black",
                        subtitle = "Use #000000 surface background in dark theme",
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledBlackChange
                    )
                    SettingsSwitchRow(
                        title = "Dynamic color (Material You)",
                        subtitle = "Match system wallpaper palette on Android 12+",
                        checked = settings.dynamicColor,
                        onCheckedChange = onDynamicColorChange
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Scanning & Export", icon = Icons.Rounded.DocumentScanner) {
                    Text("Default format", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PDF", "JPG", "PNG", "WEBP").forEach { fmt ->
                            FilterChip(
                                selected = settings.defaultScanFormat == fmt,
                                onClick = { onDefaultFormatChange(fmt) },
                                label = { Text(fmt) },
                                shape = CircleShape
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Default quality", style = MaterialTheme.typography.titleSmall)
                        Text("${settings.defaultQuality}%", style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(
                        value = settings.defaultQuality.toFloat(),
                        onValueChange = { onDefaultQualityChange(it.roundToInt()) },
                        valueRange = 40f..100f
                    )

                    SettingsSwitchRow(
                        title = "Auto-capture steady pages",
                        subtitle = "Automatically snap when edges are stable",
                        checked = settings.autoCapture,
                        onCheckedChange = onAutoCaptureChange
                    )

                    Text("Default page size", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("A4", "LETTER", "ORIGINAL").forEach { sz ->
                            FilterChip(
                                selected = settings.defaultPageSize == sz,
                                onClick = { onDefaultPageSizeChange(sz) },
                                label = { Text(sz.lowercase().replaceFirstChar { it.uppercase() }) },
                                shape = CircleShape
                            )
                        }
                    }

                    Text("Save location", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Pictures/DocPoint", "Documents/DocPoint").forEach { loc ->
                            FilterChip(
                                selected = settings.saveLocationLabel == loc,
                                onClick = { onSaveLocationChange(loc) },
                                label = { Text(loc) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "OCR Languages", icon = Icons.Rounded.Translate) {
                    Text("Default recognition pack", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("AUTO" to "Auto", "LATIN" to "Latin", "DEVANAGARI" to "Devanagari").forEach { (key, label) ->
                            FilterChip(
                                selected = settings.ocrLanguage == key,
                                onClick = { onOcrLanguageChange(key) },
                                label = { Text(label) },
                                shape = CircleShape
                            )
                        }
                    }
                    Text(
                        text = "Latin & Devanagari models are bundled on-device for offline recognition. Tesseract plugin slot ready for additional scripts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Security & Privacy", icon = Icons.Rounded.Fingerprint) {
                    SettingsSwitchRow(
                        title = "App lock",
                        subtitle = "Require fingerprint, face, or device PIN on launch",
                        checked = settings.appLockEnabled,
                        onCheckedChange = onAppLockChange,
                        modifier = Modifier.testTag("settings_app_lock_switch")
                    )
                    SettingsSwitchRow(
                        title = "Hide thumbnails in library",
                        subtitle = "Show file icons instead of document previews",
                        checked = settings.hideThumbnailsInRecents,
                        onCheckedChange = onHideThumbnailsChange
                    )
                }
            }

            item {
                SettingsGroupCard(title = "Storage", icon = Icons.Rounded.CleaningServices) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Library usage", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$documentCount files · ${FileUtils.formatFileSize(totalLibraryBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onClearCache) {
                            Text("Clear cache (${FileUtils.formatFileSize(cacheBytes)})")
                        }
                    }
                }
            }

            item {
                SettingsGroupCard(title = "About DocPoint", icon = Icons.Rounded.Info) {
                    Text("Version 1.0.0 · 100% Offline", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyDialog = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Offline privacy guarantee", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLicensesDialog = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Open-source licenses", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = "Support: offline-first build · No network permissions requested",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Offline Privacy Policy") },
            text = {
                Text(
                    "DocPoint does not declare INTERNET permission and never transmits, logs, or uploads your documents, scanned photos, OCR text, or exam images. All processing runs locally on your device."
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Got it") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Open-Source Licenses") },
            text = {
                Text(
                    "• PdfBox-Android (Apache 2.0)\n" +
                        "• AndroidX CameraX, Room, DataStore, Biometric, Navigation (Apache 2.0)\n" +
                        "• Google ML Kit Text Recognition & Barcode Scanning (Google APIs ToS)\n" +
                        "• Coil Image Loader (Apache 2.0)"
                )
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsLightPreview() {
    DocPointTheme(themeMode = ThemeMode.LIGHT) {
        SettingsScreen(
            settings = UserSettings(),
            documentCount = 12,
            totalLibraryBytes = 8_400_000L,
            cacheBytes = 1_200_000L,
            onThemeModeChange = {},
            onAmoledBlackChange = {},
            onDynamicColorChange = {},
            onDefaultFormatChange = {},
            onDefaultQualityChange = {},
            onAutoCaptureChange = {},
            onDefaultPageSizeChange = {},
            onSaveLocationChange = {},
            onOcrLanguageChange = {},
            onAppLockChange = {},
            onHideThumbnailsChange = {},
            onClearCache = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsDarkPreview() {
    DocPointTheme(themeMode = ThemeMode.DARK) {
        SettingsScreen(
            settings = UserSettings(amoledBlack = true),
            documentCount = 12,
            totalLibraryBytes = 8_400_000L,
            cacheBytes = 1_200_000L,
            onThemeModeChange = {},
            onAmoledBlackChange = {},
            onDynamicColorChange = {},
            onDefaultFormatChange = {},
            onDefaultQualityChange = {},
            onAutoCaptureChange = {},
            onDefaultPageSizeChange = {},
            onSaveLocationChange = {},
            onOcrLanguageChange = {},
            onAppLockChange = {},
            onHideThumbnailsChange = {},
            onClearCache = {}
        )
    }
}
