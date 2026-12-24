package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class WorkflowType(val displayName: String, val code: String) {
    PHOTO_RESIZER("Photo Resizer", "PHOTO_RESIZER"),
    PHOTO_EDITING("Photo Editing", "PHOTO_EDITING"),
    SIGNATURE_CROP("Signature Crop", "SIGNATURE_CROP"),
    SIGNATURE_RESIZER("Signature Resizer", "SIGNATURE_RESIZER"),
    PASSPORT_EDITOR("Passport Photo Editor", "PASSPORT_EDITOR")
}

enum class JobStatus {
    VERIFIED,
    CROPPED,
    FAILED
}

enum class PaletteStyle(val label: String) {
    TONAL_SPOT("Tonal Spot"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    NEUTRAL("Neutral")
}

enum class IconShapeStyle(val label: String) {
    SQUIRCLE("Squircle"),
    COOKIE("Scallop"),
    CIRCLE("Circle"),
    ROUNDED_RECT("Rounded")
}

enum class NightModeOption(val label: String) {
    DARK("Dark"),
    SYSTEM("Follow System"),
    LIGHT("Light")
}

@Entity(tableName = "processing_jobs")
data class ProcessingJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workflowType: String,
    val outputFileName: String,
    val widthPx: Int,
    val heightPx: Int,
    val fileSizeBytes: Int,
    val jpegQuality: Int,
    val isUnderLimit: Boolean,
    val savedUri: String? = null,
    val previewPath: String? = null,
    val notes: String = "",
    val status: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_logs")
data class AppLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String, // INFO, WARN, ERROR
    val tag: String,
    val message: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "theme_preferences")
data class ThemePreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val paletteId: String = "lime",
    val paletteStyle: String = PaletteStyle.TONAL_SPOT.name,
    val customSeedColorArgb: Long = 0xFF8FD42A,
    val invertColors: Boolean = false,
    val emojiAsColorScheme: Boolean = false,
    val selectedEmoji: String = "🌿",
    val contrastLevel: Float = 0.22f,
    val dynamicColors: Boolean = false,
    val amoledMode: Boolean = false,
    val iconShape: String = IconShapeStyle.SQUIRCLE.name,
    val nightMode: String = NightModeOption.DARK.name,
    val compactLayout: Boolean = false,
    val showGridByDefault: Boolean = true,
    val defaultBackgroundHex: String = "#0047AB",
    val updatedAtMs: Long = System.currentTimeMillis()
)
