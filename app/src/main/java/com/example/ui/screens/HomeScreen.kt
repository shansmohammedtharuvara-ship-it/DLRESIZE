package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.AmbientStudioHeader
import com.example.ui.components.StudioToolCard
import com.example.ui.theme.LocalStudioTokens
import com.example.ui.theme.SparkleGold

data class HomeQuickChip(
    val route: String,
    val label: String,
    val icon: ImageVector
)

enum class HomeFilterMode {
    ALL,
    PHOTO,
    SIGNATURE
}

@Composable
fun HomeScreen(
    filterMode: HomeFilterMode,
    totalJobCount: Int,
    verifiedCount: Int,
    onNavigate: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStudioTokens.current
    val quickChips = listOf(
        HomeQuickChip("photo_resizer", "Photo Resizer", Icons.Default.PhotoSizeSelectLarge),
        HomeQuickChip("passport_editor", "Passport Editor", Icons.Default.Badge),
        HomeQuickChip("signature_crop", "Sig Crop", Icons.Default.Crop),
        HomeQuickChip("signature_resizer", "Sig Resizer", Icons.Default.Draw),
        HomeQuickChip("photo_editing", "BG & Crop", Icons.Default.AutoFixHigh),
        HomeQuickChip("pdf_to_jpg", "PDF → JPG", Icons.Default.PictureAsPdf),
        HomeQuickChip("export", "Exports", Icons.Default.Storage)
    )

    val titleText = when (filterMode) {
        HomeFilterMode.ALL -> "DL Resize"
        HomeFilterMode.PHOTO -> "Photo Tools"
        HomeFilterMode.SIGNATURE -> "Signature Tools"
    }
    val countBadge = when (filterMode) {
        HomeFilterMode.ALL -> "6"
        HomeFilterMode.PHOTO -> "3"
        HomeFilterMode.SIGNATURE -> "2"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header matching Reference 5 & Reference 6
        AmbientStudioHeader {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onNavigate("database") },
                        modifier = Modifier.testTag("home_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Processing history & database",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = countBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SparkleGold,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(if (tokens.compactLayout) 8.dp else 12.dp)
        ) {
            if (filterMode == HomeFilterMode.ALL) {
                item {
                    // Horizontal quick-access pill strip (Reference 6)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = tokens.cardSurface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .clickable { onNavigate("passport_editor") },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = "Quick Passport Editor",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            quickChips.forEach { chip ->
                                Surface(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onNavigate(chip.route) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = tokens.cardSurfaceElevated
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = chip.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = chip.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (filterMode == HomeFilterMode.ALL || filterMode == HomeFilterMode.PHOTO) {
                item {
                    StudioToolCard(
                        title = "Photo Resizer",
                        subtitle = "Resize any photo to exactly 420 × 525 px and compress strictly below 19 KB.",
                        icon = Icons.Default.PhotoSizeSelectLarge,
                        badgeText = "420×525",
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onNavigate("photo_resizer") },
                        testTag = "card_photo_resizer"
                    )
                }
                item {
                    StudioToolCard(
                        title = "Photo Editing",
                        subtitle = "Remove background to royal blue, passport-style face & shoulder crop, and enhance.",
                        icon = Icons.Default.AutoFixHigh,
                        badgeText = "BG + Crop",
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        onClick = { onNavigate("photo_editing") },
                        testTag = "card_photo_editing"
                    )
                }
                item {
                    StudioToolCard(
                        title = "PDF to JPG",
                        subtitle = "Sub-option of Photo Editing • Multi-page readable PDF to genuine JPEG conversion.",
                        icon = Icons.Default.PictureAsPdf,
                        badgeText = "Sub-option",
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onNavigate("pdf_to_jpg") },
                        testTag = "card_pdf_to_jpg",
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
            }

            if (filterMode == HomeFilterMode.ALL || filterMode == HomeFilterMode.SIGNATURE) {
                item {
                    StudioToolCard(
                        title = "Signature Crop",
                        subtitle = "Detect handwritten signature automatically, remove blank margins, or adjust manually.",
                        icon = Icons.Default.Crop,
                        badgeText = "Crop",
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onNavigate("signature_crop") },
                        testTag = "card_signature_crop"
                    )
                }
                item {
                    StudioToolCard(
                        title = "Signature Resizer",
                        subtitle = "Upload a signature or use your crop output. Exact 512 × 128 px strictly below 19 KB.",
                        icon = Icons.Default.Draw,
                        badgeText = "512×128",
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        onClick = { onNavigate("signature_resizer") },
                        testTag = "card_signature_resizer"
                    )
                }
            }

            if (filterMode == HomeFilterMode.ALL || filterMode == HomeFilterMode.PHOTO) {
                item {
                    StudioToolCard(
                        title = "Passport Photo Editor",
                        subtitle = "Complete workflow: royal blue BG, centered head, headroom, shoulders, 420×525 < 19 KB.",
                        icon = Icons.Default.Badge,
                        badgeText = "< 19 KB",
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onNavigate("passport_editor") },
                        testTag = "card_passport_editor"
                    )
                }
            }

            if (filterMode == HomeFilterMode.ALL) {
                item {
                    StudioToolCard(
                        title = "Database & Exports",
                        subtitle = "$totalJobCount saved jobs ($verifiedCount verified < 19 KB). Local SQLite storage & logs.",
                        icon = Icons.Default.Storage,
                        badgeText = "SQLite",
                        iconContainerColor = Color(0xFF1F3834),
                        iconTint = Color(0xFF7DE8D4),
                        onClick = { onNavigate("database") },
                        testTag = "card_database"
                    )
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "100% on-device processing • Photos & signatures never leave your phone",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }
        }
    }
}
