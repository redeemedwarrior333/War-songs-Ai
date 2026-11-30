package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val WarriorDarkColorScheme =
  darkColorScheme(
    primary = BurnishedGold,
    onPrimary = ObsidianVoid,
    primaryContainer = Color(0xFF3E2B0C),
    onPrimaryContainer = RadiantAmber,
    secondary = EmberCrimson,
    onSecondary = IvoryText,
    secondaryContainer = DeepBlood,
    onSecondaryContainer = Color(0xFFFFDAD6),
    tertiary = AzureRune,
    onTertiary = ObsidianVoid,
    tertiaryContainer = Color(0xFF132D4A),
    onTertiaryContainer = Color(0xFFD2E4FF),
    background = ObsidianVoid,
    onBackground = IvoryText,
    surface = IronSlate,
    onSurface = IvoryText,
    surfaceVariant = ForgedSurface,
    onSurfaceVariant = MutedBronze,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = IronSlate,
    surfaceContainer = ForgedSurface,
    surfaceContainerHigh = ForgedSurfaceElevated,
    outline = SubtleOutline,
    error = EmberCrimson,
    onError = IvoryText,
  )

private val WarriorShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
  )

@Composable
fun RedeemedWarriorTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = WarriorDarkColorScheme,
    typography = WarriorTypography,
    shapes = WarriorShapes,
    content = content,
  )
}
