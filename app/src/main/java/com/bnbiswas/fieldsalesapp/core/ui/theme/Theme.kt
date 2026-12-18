package com.bnbiswas.fieldsalesapp.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PrimaryGreen = Color(0xFF1B6B3A)
val OnPrimaryWhite = Color(0xFFFFFFFF)
val PrimaryContainerGreen = Color(0xFFC8F0D2)
val SecondaryBlue = Color(0xFF155E75)
val SecondaryContainerBlue = Color(0xFFCFEFF8)
val WarningAmber = Color(0xFFB45309)
val WarningContainerAmber = Color(0xFFFEF3C7)
val ErrorRed = Color(0xFFB91C1C)
val ErrorContainerRed = Color(0xFFFEE2E2)
val SurfaceLight = Color(0xFFF8FAFC)
val SurfaceCardLight = Color(0xFFFFFFFF)

private val LightColors = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = OnPrimaryWhite,
    primaryContainer = PrimaryContainerGreen,
    secondary = SecondaryBlue,
    secondaryContainer = SecondaryContainerBlue,
    error = ErrorRed,
    errorContainer = ErrorContainerRed,
    background = SurfaceLight,
    surface = SurfaceCardLight
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7AD996),
    onPrimary = Color(0xFF003919),
    secondary = Color(0xFF83D2EA),
    error = Color(0xFFFCA5A5)
)

@Composable
fun FieldSalesTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
