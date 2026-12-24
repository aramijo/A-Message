package app.amessage.android.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Brand tokens for A Message.
 * Strict Charcoal + Dark Cherry palette. No navy, no dark blue, no blue primary accent.
 */
object AMessageColors {
    // Charcoal Neutrals
    val Charcoal950 = Color(0xFF171719)
    val Charcoal900 = Color(0xFF202023)
    val Charcoal800 = Color(0xFF2B2B30)
    val Charcoal700 = Color(0xFF3A3A40)
    val Charcoal600 = Color(0xFF55555D)
    val Charcoal500 = Color(0xFF717178)
    val Charcoal400 = Color(0xFF94949B)
    val Charcoal300 = Color(0xFFB9B9BE)
    val Charcoal200 = Color(0xFFD8D7D4)
    val Charcoal100 = Color(0xFFE7E6E3)

    // Light Surfaces
    val WarmWhite = Color(0xFFFAF9F7)
    val SurfaceCardLight = Color(0xFFFFFFFF)
    val SoftGray = Color(0xFFF0EFED)

    // Dark Cherry Signature Accent
    val Cherry900 = Color(0xFF651329)
    val Cherry800 = Color(0xFF7A1833)
    val Cherry700 = Color(0xFF8F1D3D)
    val Cherry600 = Color(0xFFA62649)
    val Cherry500 = Color(0xFFB53356)
    val Cherry100 = Color(0xFFF1DCE3)
    val Cherry50 = Color(0xFFF8EDF1)
    val CherryContainerDark = Color(0xFF3B1520)

    // Semantic Status Colors (accessible & distinct from Cherry)
    val SuccessLight = Color(0xFF2E6B4F)
    val SuccessContainerLight = Color(0xFFE3EFE9)
    val SuccessDark = Color(0xFF6CB58F)
    val SuccessContainerDark = Color(0xFF1C2E25)

    val WarningLight = Color(0xFF8C5A14)
    val WarningContainerLight = Color(0xFFF6ECDB)
    val WarningDark = Color(0xFFDFA956)
    val WarningContainerDark = Color(0xFF322616)

    // Danger red intentionally warmer/brighter coral-brick so it reads clearly distinct from Dark Cherry
    val DangerLight = Color(0xFFB42318)
    val DangerContainerLight = Color(0xFFFCE8E6)
    val DangerDark = Color(0xFFF2766B)
    val DangerContainerDark = Color(0xFF3A1D1B)

    // Source badge muted tints (no blue!)
    val BadgeSmsLight = Color(0xFF47474E)
    val BadgeMmsLight = Color(0xFF6E532B)
    val BadgeEmailLight = Color(0xFF5D404B)
}

@Immutable
data class AMessageSemanticColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val subtleBorder: Color,
    val incomingBubble: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val onIncomingBubble: Color,
    val elevatedSurface: Color,
    val mutedText: Color,
    val cherryAccent: Color,
    val unreadBadge: Color
)

private val LightSemanticColors = AMessageSemanticColors(
    success = AMessageColors.SuccessLight,
    successContainer = AMessageColors.SuccessContainerLight,
    warning = AMessageColors.WarningLight,
    warningContainer = AMessageColors.WarningContainerLight,
    danger = AMessageColors.DangerLight,
    dangerContainer = AMessageColors.DangerContainerLight,
    subtleBorder = Color(0xFFEAEAEF),
    incomingBubble = Color(0xFFECECEF),
    outgoingBubble = AMessageColors.Cherry700,
    onOutgoingBubble = Color(0xFFFFFFFF),
    onIncomingBubble = AMessageColors.Charcoal950,
    elevatedSurface = Color(0xFFFFFFFF),
    mutedText = Color(0xFF6B6B73),
    cherryAccent = AMessageColors.Cherry700,
    unreadBadge = AMessageColors.Cherry700
)

private val DarkSemanticColors = AMessageSemanticColors(
    success = AMessageColors.SuccessDark,
    successContainer = AMessageColors.SuccessContainerDark,
    warning = AMessageColors.WarningDark,
    warningContainer = AMessageColors.WarningContainerDark,
    danger = AMessageColors.DangerDark,
    dangerContainer = AMessageColors.DangerContainerDark,
    subtleBorder = Color(0xFF2C2C30),
    incomingBubble = Color(0xFF26262A),
    outgoingBubble = AMessageColors.Cherry700,
    onOutgoingBubble = AMessageColors.WarmWhite,
    onIncomingBubble = AMessageColors.WarmWhite,
    elevatedSurface = Color(0xFF1B1B1E),
    mutedText = AMessageColors.Charcoal400,
    cherryAccent = AMessageColors.Cherry600,
    unreadBadge = AMessageColors.Cherry600
)

private val LightColorScheme = lightColorScheme(
    primary = AMessageColors.Cherry700,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = AMessageColors.Cherry50,
    onPrimaryContainer = AMessageColors.Cherry800,
    secondary = AMessageColors.Charcoal700,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFEFF2),
    onSecondaryContainer = AMessageColors.Charcoal900,
    tertiary = AMessageColors.Cherry800,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = AMessageColors.Cherry50,
    onTertiaryContainer = AMessageColors.Cherry900,
    background = Color(0xFFF2F2F4),
    onBackground = AMessageColors.Charcoal950,
    surface = Color(0xFFF2F2F4),
    onSurface = AMessageColors.Charcoal950,
    surfaceVariant = Color(0xFFE9E9EC),
    onSurfaceVariant = Color(0xFF5D5D65),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F2F4),
    surfaceContainer = Color(0xFFEAEAEF),
    surfaceContainerHigh = Color(0xFFE3E3E8),
    surfaceContainerHighest = Color(0xFFD9D9E0),
    outline = AMessageColors.Charcoal300,
    outlineVariant = Color(0xFFE6E6EB),
    error = AMessageColors.DangerLight,
    onError = Color.White,
    errorContainer = AMessageColors.DangerContainerLight,
    onErrorContainer = Color(0xFF69120B)
)

private val DarkColorScheme = darkColorScheme(
    primary = AMessageColors.Cherry600,
    onPrimary = AMessageColors.WarmWhite,
    primaryContainer = AMessageColors.CherryContainerDark,
    onPrimaryContainer = Color(0xFFF4D6DF),
    secondary = AMessageColors.Charcoal300,
    onSecondary = AMessageColors.Charcoal950,
    secondaryContainer = AMessageColors.Charcoal800,
    onSecondaryContainer = AMessageColors.WarmWhite,
    tertiary = AMessageColors.Cherry500,
    onTertiary = AMessageColors.WarmWhite,
    tertiaryContainer = Color(0xFF2E141C),
    onTertiaryContainer = Color(0xFFF1DCE3),
    background = AMessageColors.Charcoal950,
    onBackground = AMessageColors.WarmWhite,
    surface = AMessageColors.Charcoal950,
    onSurface = AMessageColors.WarmWhite,
    surfaceVariant = AMessageColors.Charcoal800,
    onSurfaceVariant = AMessageColors.Charcoal300,
    surfaceContainerLowest = Color(0xFF121214),
    surfaceContainerLow = AMessageColors.Charcoal950,
    surfaceContainer = AMessageColors.Charcoal900,
    surfaceContainerHigh = AMessageColors.Charcoal800,
    surfaceContainerHighest = AMessageColors.Charcoal700,
    outline = AMessageColors.Charcoal600,
    outlineVariant = AMessageColors.Charcoal700,
    error = AMessageColors.DangerDark,
    onError = AMessageColors.Charcoal950,
    errorContainer = AMessageColors.DangerContainerDark,
    onErrorContainer = Color(0xFFFAD3CF)
)

val AMessageTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val AMessageShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

object AMessageSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val section = 32.dp
    val minTouch = 48.dp
}

val LocalAMessageSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object AMessageTheme {
    val semantic: AMessageSemanticColors
        @Composable get() = LocalAMessageSemanticColors.current
}

@Composable
fun AMessageTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAMessageSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AMessageTypography,
            shapes = AMessageShapes,
            content = content
        )
    }
}
