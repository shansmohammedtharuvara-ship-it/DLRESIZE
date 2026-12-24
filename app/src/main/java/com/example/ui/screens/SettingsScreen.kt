package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatShapes
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.ViewCompact
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.IconShapeStyle
import com.example.data.NightModeOption
import com.example.data.StorageStats
import com.example.data.ThemePreferencesEntity
import com.example.processing.ImageIoUtil
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.ScallopPaletteSwatch
import com.example.ui.components.StudioIconBadge
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.resolveIconShape
import com.example.ui.theme.EmojiColorMap
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.PresetPalettes

@Composable
fun SettingsScreen(
    preferences: ThemePreferencesEntity,
    storageStats: StorageStats,
    onUpdatePreferences: ((ThemePreferencesEntity) -> ThemePreferencesEntity) -> Unit,
    onResetTheme: () -> Unit,
    onShareLogs: () -> Unit,
    onOpenDatabase: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val tokens = LocalStudioTokens.current

    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showColorSheet by remember { mutableStateOf(false) }

    var expandPrivacy by remember { mutableStateOf(true) }
    var expandCustomization by remember { mutableStateOf(true) }
    var expandSecondary by remember { mutableStateOf(false) }
    var expandNightMode by remember { mutableStateOf(false) }
    var expandLayout by remember { mutableStateOf(false) }

    val query = searchQuery.trim().lowercase()
    fun matches(text: String) = query.isEmpty() || text.lowercase().contains(query)

    val activePreset = PresetPalettes.find { it.id == preferences.paletteId } ?: PresetPalettes.first()
    val seedColor = when {
        preferences.emojiAsColorScheme -> EmojiColorMap[preferences.selectedEmoji] ?: activePreset.seed
        preferences.paletteId == "custom" -> Color(preferences.customSeedColorArgb)
        else -> activePreset.seed
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AmbientStudioHeader {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (searchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search settings…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                            .testTag("settings_search_input"),
                        shape = RoundedCornerShape(16.dp)
                    )
                    IconButton(onClick = {
                        searchQuery = ""
                        searchActive = false
                    }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close search",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                    IconButton(
                        onClick = { searchActive = true },
                        modifier = Modifier.testTag("settings_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section 1: Privacy & Diagnostics (colored cards inspired by Ref 3 — no copied identity!)
            if (matches("privacy support logs local database diagnostics storage")) {
                item {
                    ExpandableSettingsCard(
                        icon = Icons.Default.Shield,
                        title = "Privacy & Support",
                        expanded = expandPrivacy || query.isNotEmpty(),
                        onToggle = { expandPrivacy = !expandPrivacy }
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF3E5626)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                StudioIconBadge(
                                    icon = Icons.Default.Shield,
                                    contentDescription = null,
                                    containerColor = Color(0xFF567437),
                                    iconTint = Color(0xFFECFCE0),
                                    size = 42.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "On-Device Processing Only",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFFF3FCEB)
                                    )
                                    Text(
                                        text = "Personal photographs and signatures are processed locally and never sent to external servers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFD6E9C7)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onShareLogs)
                                .testTag("settings_send_logs"),
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF1A572E)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                StudioIconBadge(
                                    icon = Icons.Default.Description,
                                    contentDescription = null,
                                    containerColor = Color(0xFF287342),
                                    iconTint = Color(0xFFE3FCEC),
                                    size = 42.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Send Logs",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFFEDFFF3)
                                    )
                                    Text(
                                        text = "Share local diagnostic log file to troubleshoot processing. Zero image pixels are included.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFC5ECD3)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onOpenDatabase)
                                .testTag("settings_open_database"),
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF0E5353)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                StudioIconBadge(
                                    icon = Icons.Default.Storage,
                                    contentDescription = null,
                                    containerColor = Color(0xFF186E6E),
                                    iconTint = Color(0xFFD9FBFB),
                                    size = 42.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Local SQLite Database",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFFEAFDFD)
                                    )
                                    Text(
                                        text = "DB ${ImageIoUtil.formatBytesLong(storageStats.databaseSizeBytes)} • Temp Cache ${ImageIoUtil.formatBytesLong(storageStats.tempCacheSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFBFE9E9)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Customization (Ref 2!)
            if (matches("customization color scheme dynamic colors amoled mode icon shape")) {
                item {
                    ExpandableSettingsCard(
                        icon = Icons.Default.Build,
                        title = "Customization",
                        expanded = expandCustomization || query.isNotEmpty(),
                        onToggle = { expandCustomization = !expandCustomization }
                    ) {
                        // Color Scheme row with scalloped wheel
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showColorSheet = true }
                                .testTag("settings_color_scheme_row"),
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.cardSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioIconBadge(
                                    icon = Icons.Default.Palette,
                                    contentDescription = null,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Color scheme",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "App theme will be based on selected color",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ScallopPaletteSwatch(
                                    primaryColor = seedColor,
                                    secondaryColor = MaterialTheme.colorScheme.secondary,
                                    tertiaryColor = MaterialTheme.colorScheme.tertiary,
                                    selected = false,
                                    onClick = { showColorSheet = true },
                                    size = 54.dp,
                                    showEditIcon = true
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        StudioLabeledSwitchRow(
                            icon = Icons.Default.FormatColorFill,
                            title = "Dynamic colors",
                            description = "Adapt app colors to wallpaper palette on Android 12+",
                            checked = preferences.dynamicColors,
                            onCheckedChange = { v -> onUpdatePreferences { it.copy(dynamicColors = v) } },
                            testTag = "settings_dynamic_colors_switch"
                        )

                        Spacer(Modifier.height(8.dp))

                        StudioLabeledSwitchRow(
                            icon = Icons.Default.DarkMode,
                            title = "AMOLED mode",
                            description = "Set surfaces to absolute black in night mode",
                            checked = preferences.amoledMode,
                            onCheckedChange = { v -> onUpdatePreferences { it.copy(amoledMode = v) } },
                            testTag = "settings_amoled_switch"
                        )

                        Spacer(Modifier.height(8.dp))

                        // Icon Shape selector row
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = tokens.cardSurface
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StudioIconBadge(
                                        icon = Icons.Default.FormatShapes,
                                        contentDescription = null,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        size = 40.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Icon Shape",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Adds a container with the selected shape under icons",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconShapeStyle.entries.forEach { shapeStyle ->
                                        val selected = preferences.iconShape == shapeStyle.name
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    onUpdatePreferences { it.copy(iconShape = shapeStyle.name) }
                                                }
                                                .padding(vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(resolveIconShape(shapeStyle))
                                                    .background(
                                                        if (selected) MaterialTheme.colorScheme.primaryContainer
                                                        else tokens.cardSurfaceElevated
                                                    )
                                                    .border(
                                                        width = if (selected) 2.dp else 1.dp,
                                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = resolveIconShape(shapeStyle)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .border(
                                                            1.5.dp,
                                                            if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            RoundedCornerShape(4.dp)
                                                        )
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = shapeStyle.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Secondary customization
            if (matches("secondary customization grid royal blue passport background")) {
                item {
                    ExpandableSettingsCard(
                        icon = Icons.Default.GridOn,
                        title = "Secondary customization",
                        expanded = expandSecondary || query.isNotEmpty(),
                        onToggle = { expandSecondary = !expandSecondary }
                    ) {
                        StudioLabeledSwitchRow(
                            icon = Icons.Default.GridOn,
                            title = "Show Passport Grid by Default",
                            description = "Display alignment centerlines when opening editors",
                            checked = preferences.showGridByDefault,
                            onCheckedChange = { v -> onUpdatePreferences { it.copy(showGridByDefault = v) } }
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "#0047AB" to "Standard Royal",
                                "#1D56C9" to "Vivid Royal"
                            ).forEach { (hex, label) ->
                                FilterChip(
                                    selected = preferences.defaultBackgroundHex == hex,
                                    onClick = { onUpdatePreferences { it.copy(defaultBackgroundHex = hex) } },
                                    label = { Text(label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Night Mode
            if (matches("night mode dark light system")) {
                item {
                    ExpandableSettingsCard(
                        icon = Icons.Default.LightMode,
                        title = "Night Mode",
                        expanded = expandNightMode || query.isNotEmpty(),
                        onToggle = { expandNightMode = !expandNightMode }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            NightModeOption.entries.forEach { mode ->
                                FilterChip(
                                    selected = preferences.nightMode == mode.name,
                                    onClick = { onUpdatePreferences { it.copy(nightMode = mode.name) } },
                                    label = { Text(mode.label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Section 5: Layout
            if (matches("layout compact spacing density")) {
                item {
                    ExpandableSettingsCard(
                        icon = Icons.Default.ViewCompact,
                        title = "Layout",
                        expanded = expandLayout || query.isNotEmpty(),
                        onToggle = { expandLayout = !expandLayout }
                    ) {
                        StudioLabeledSwitchRow(
                            icon = Icons.Default.ViewCompact,
                            title = "Compact Tool Cards",
                            description = "Use tighter card spacing across Home and tool lists",
                            checked = preferences.compactLayout,
                            onCheckedChange = { v -> onUpdatePreferences { it.copy(compactLayout = v) } }
                        )
                    }
                }
            }
        }
    }

    if (showColorSheet) {
        ColorSchemeSheet(
            preferences = preferences,
            onUpdate = onUpdatePreferences,
            onReset = onResetTheme,
            onDismiss = { showColorSheet = false }
        )
    }
}

@Composable
private fun ExpandableSettingsCard(
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    val tokens = LocalStudioTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconBadge(
                    icon = icon,
                    contentDescription = null,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    size = 38.dp,
                    iconSize = 20.dp
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = 4.dp)
                ) {
                    content()
                }
            }
        }
    }
}
