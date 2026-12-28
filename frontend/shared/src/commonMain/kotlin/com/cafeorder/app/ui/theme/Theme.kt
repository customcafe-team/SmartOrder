package com.cafeorder.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Reference palette: cream, sand, walnut, espresso.
val Cream = Color(0xFFF5F0E8)
val Sand = Color(0xFFD8C5AF)
// Shared action/selection color for filled buttons, outlines and custom icons.
val Walnut = Color(0xFF493A32)
// Legacy text/ink references now use exactly the same warm brown as controls.
val Espresso = Walnut
val Paper = Color(0xFFFFFCF8)
val Muted = Color(0xFF796E64)
val Hairline = Color(0xFFE3DAD0)

// Shared customer list gutters. Keep inner card padding and detail-page spacing independent.
val CompactListGutter = 12.dp
val CardListGutter = 16.dp

// Semantic colors: keep functional meaning, not independent decoration.
val FavoriteRose = Color(0xFFC77A89)
val Danger = Color(0xFF9C554A)
val DangerSurface = Color(0xFFF3DED8)
val Success = Color(0xFF4A7156)
val Warning = Color(0xFF9A692F)
val HotInk = Color(0xFFA64E48)
val HotSurface = Color(0xFFF2D8D3)
val IceInk = Color(0xFF3B6C92)
val IceSurface = Color(0xFFD7E6F0)
val SoldOutLine = Color(0xFFEF4444)
val PhotoShade = Color.Black
val PhotoOutline = Color.White
val PlaceholderLatte = Color(0xFFB79679)
val BarcodeInk = Color.Black
val SplashPaper = Color(0xFFFDF9F5)

private val Colors = lightColorScheme(
    primary = Walnut,
    onPrimary = Paper,
    primaryContainer = Sand,
    onPrimaryContainer = Walnut,
    secondary = Walnut,
    onSecondary = Paper,
    secondaryContainer = Cream,
    onSecondaryContainer = Walnut,
    tertiary = Walnut,
    onTertiary = Paper,
    error = Danger,
    onError = Paper,
    errorContainer = DangerSurface,
    onErrorContainer = Danger,
    background = Paper,
    onBackground = Espresso,
    surface = Paper,
    onSurface = Espresso,
    surfaceVariant = Cream,
    // Material3 dialogs/menus use surfaceContainerHigh and related roles.
    // Set every surface to the cafe palette rather than inheriting lavender defaults.
    surfaceDim = Color(0xFFE8E0D7),
    surfaceBright = Paper,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Color(0xFFFAF6F0),
    surfaceContainer = Cream,
    surfaceContainerHigh = Paper,
    surfaceContainerHighest = Color(0xFFEDE5DB),
    tertiaryContainer = Cream,
    onTertiaryContainer = Walnut,
    inverseSurface = Espresso,
    inverseOnSurface = Paper,
    inversePrimary = Sand,
    onSurfaceVariant = Muted,
    surfaceTint = Color.Transparent,
    outline = Muted,
    outlineVariant = Hairline,
)

private val BaseTypography = Typography()
private val CafeTypography = BaseTypography.copy(
    headlineSmall = BaseTypography.headlineSmall.copy(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    titleLarge = BaseTypography.titleLarge.copy(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    bodyMedium = BaseTypography.bodyMedium.copy(lineHeight = 21.sp, letterSpacing = 0.sp),
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = CafeTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(4.dp),
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(10.dp),
            large = RoundedCornerShape(12.dp),
            extraLarge = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
