package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.example.data.PaletteStyle
import com.example.data.ThemePreferencesEntity
import com.example.ui.components.GearSwatchShape
import com.example.ui.components.ScallopPaletteSwatch
import com.example.ui.components.StudioIconBadge
import com.example.ui.components.StudioLabeledSwitchRow
import com.example.ui.components.StudioSliderCard
import com.example.ui.theme.EmojiColorMap
import com.example.ui.theme.ErrorTerracotta
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.PresetPalettes
import java.util.Locale

/**
 * Modal Color Scheme editor closely reproducing Reference 1:
 *  - Centered palette header
 *  - Palette style selector (Tonal Spot, Vibrant, Expressive, Neutral)
 *  - Invert Colors toggle
 *  - Emoji as Color Scheme toggle
 *  - Contrast slider with live numeric pill
 *  - Simple Variants scalloped multi-tone swatches + custom color builder
 *  - Bottom Delete/Reset, Edit, and Close action pills
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSchemeSheet(
    preferences: ThemePreferencesEntity,
    onUpdate: ((ThemePreferencesEntity) -> ThemePreferencesEntity) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = LocalStudioTokens.current
    var showStyleMenu by remember { mutableStateOf(false) }
    var showCustomHue by remember { mutableStateOf(false) }

    val initialHue = remember(preferences.customSeedColorArgb) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(preferences.customSeedColorArgb.toInt(), hsl)
        hsl[0]
    }
    var customHue by remember { mutableFloatStateOf(initialHue) }

    val currentStyle = runCatching { PaletteStyle.valueOf(preferences.paletteStyle) }
        .getOrDefault(PaletteStyle.TONAL_SPOT)

    val activePreset = PresetPalettes.find { it.id == preferences.paletteId } ?: PresetPalettes.first()
    val selectedColor = when {
        preferences.emojiAsColorScheme -> EmojiColorMap[preferences.selectedEmoji] ?: activePreset.seed
        preferences.paletteId == "custom" -> Color(preferences.customSeedColorArgb)
        else -> activePreset.seed
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Centered header matching Ref 1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioIconBadge(
                    icon = Icons.Default.Palette,
                    contentDescription = null,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    size = 38.dp,
                    iconSize = 20.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Color scheme",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Palette Style row with dropdown
            Box {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showStyleMenu = true }
                        .testTag("color_scheme_style_row"),
                    shape = RoundedCornerShape(20.dp),
                    color = tokens.cardSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioIconBadge(
                            icon = Icons.Default.Style,
                            contentDescription = null,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Palette style",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = currentStyle.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Change palette style",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showStyleMenu,
                    onDismissRequest = { showStyleMenu = false }
                ) {
                    PaletteStyle.entries.forEach { style ->
                        DropdownMenuItem(
                            text = { Text(style.label) },
                            onClick = {
                                onUpdate { it.copy(paletteStyle = style.name) }
                                showStyleMenu = false
                            }
                        )
                    }
                }
            }

            // Invert Colors switch
            StudioLabeledSwitchRow(
                icon = Icons.Default.InvertColors,
                title = "Invert Colors",
                description = "Replaces theme colors with inverted light/dark polarity",
                checked = preferences.invertColors,
                onCheckedChange = { checked -> onUpdate { it.copy(invertColors = checked) } },
                testTag = "color_scheme_invert_switch"
            )

            // Emoji as Color Scheme switch + picker strip
            StudioLabeledSwitchRow(
                icon = Icons.Default.Mood,
                title = "Emoji as Color Scheme",
                description = "Uses selected emoji primary color as app color scheme",
                checked = preferences.emojiAsColorScheme,
                onCheckedChange = { checked -> onUpdate { it.copy(emojiAsColorScheme = checked) } },
                testTag = "color_scheme_emoji_switch"
            )

            AnimatedVisibility(visible = preferences.emojiAsColorScheme) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.cardSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EmojiColorMap.keys.forEach { emoji ->
                            val selected = preferences.selectedEmoji == emoji
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer
                                        else tokens.cardSurfaceElevated
                                    )
                                    .clickable {
                                        onUpdate {
                                            it.copy(
                                                emojiAsColorScheme = true,
                                                selectedEmoji = emoji
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }

            // Contrast slider with numeric badge pill (e.g. 0.22)
            StudioSliderCard(
                label = "Contrast",
                icon = Icons.Default.Contrast,
                value = preferences.contrastLevel,
                valueRange = 0f..1f,
                formattedValue = String.format(Locale.US, "%.2f", preferences.contrastLevel),
                onValueChange = { value -> onUpdate { it.copy(contrastLevel = value) } }
            )

            // Simple Variants card with scalloped palette swatches
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = tokens.cardSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Simple Variants",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PresetPalettes.forEach { palette ->
                            val isSelected = !preferences.emojiAsColorScheme && preferences.paletteId == palette.id
                            ScallopPaletteSwatch(
                                primaryColor = palette.seed,
                                secondaryColor = palette.secondary,
                                tertiaryColor = palette.tertiary,
                                selected = isSelected,
                                onClick = {
                                    onUpdate {
                                        it.copy(
                                            paletteId = palette.id,
                                            emojiAsColorScheme = false
                                        )
                                    }
                                },
                                size = 56.dp
                            )
                        }
                    }
                }
            }

            // Active swatch + Custom palette "+" button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScallopPaletteSwatch(
                    primaryColor = selectedColor,
                    secondaryColor = MaterialTheme.colorScheme.secondary,
                    tertiaryColor = MaterialTheme.colorScheme.tertiary,
                    selected = true,
                    onClick = {},
                    size = 58.dp
                )
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(GearSwatchShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable { showCustomHue = !showCustomHue }
                        .testTag("color_scheme_add_custom"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Create custom accent color",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showCustomHue) {
                StudioSliderCard(
                    label = "Custom Hue",
                    icon = Icons.Default.Palette,
                    value = customHue,
                    valueRange = 0f..360f,
                    formattedValue = "${customHue.toInt()}°",
                    onValueChange = { hue ->
                        customHue = hue
                        val colorInt = ColorUtils.HSLToColor(floatArrayOf(hue, 0.78f, 0.56f))
                        onUpdate {
                            it.copy(
                                paletteId = "custom",
                                customSeedColorArgb = colorInt.toLong() and 0xFFFFFFFFL,
                                emojiAsColorScheme = false
                            )
                        }
                    }
                )
            }

            Spacer(Modifier.height(4.dp))

            // Bottom Action Bar (Delete/Reset, Edit Custom, Close — matching Ref 1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            onReset()
                            showCustomHue = false
                        }
                        .testTag("color_scheme_reset"),
                    shape = RoundedCornerShape(999.dp),
                    color = ErrorTerracotta
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Reset theme",
                            tint = Color(0xFFFFE5DB),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showCustomHue = !showCustomHue }
                        .testTag("color_scheme_edit_custom"),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit custom hue",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("color_scheme_close"),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }
}
