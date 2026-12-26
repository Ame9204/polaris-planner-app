package dev.ame.polaris

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import polaris.shared.generated.resources.Res
import polaris.shared.generated.resources.montserrat

/**
 * An empty night sky: no cards, lines or accent colours. Brightness does all the work,
 * like stars: what matters now is white, and things further away are dimmer.
 */
object Palette {
    val Background = Color(0xFF080B14) // the sky
    val Text = Color(0xFFF3F6FC)       // brightest: now, selected, titles
    val Soft = Color(0xFFB9C2D4)       // coming up
    val Muted = Color(0xFF8590A8)      // later, captions
    val Done = Color(0xFF6F7A92)       // finished
    val FaintStar = Color(0xFF4A556E)  // decoration only, too dim for text
    val Glass = Color(0xFF141B2E)      // the navigation bar's tint
    val Raised = Color(0xFF111728)     // dialogs and the Undo bar
}

private val NightScheme = darkColorScheme(
    background = Palette.Background,
    onBackground = Palette.Text,

    surface = Palette.Raised,
    onSurface = Palette.Text,
    onSurfaceVariant = Palette.Muted,
    surfaceVariant = Palette.Raised,
    surfaceContainer = Palette.Raised,
    surfaceContainerLow = Palette.Raised,
    surfaceContainerHigh = Palette.Raised,
    surfaceContainerHighest = Palette.Raised,

    primary = Palette.Text,
    onPrimary = Palette.Background,
    secondary = Palette.Text,
    onSecondary = Palette.Background,
    secondaryContainer = Color(0xFF2A344D), // selected chips
    onSecondaryContainer = Palette.Text,

    error = Palette.Text, // problems are said in words, in the brightest text
    onError = Palette.Background,
    outline = Color(0x33F3F6FC),
    outlineVariant = Color(0x1FF3F6FC),
)

/** One quiet font: Montserrat (SIL Open Font License, see licenses/). */
@Composable
private fun polarisTypography(): Typography {
    val family = FontFamily(
        Font(Res.font.montserrat, FontWeight.Normal),
        Font(Res.font.montserrat, FontWeight.Medium),
        Font(Res.font.montserrat, FontWeight.SemiBold),
        Font(Res.font.montserrat, FontWeight.Bold), // **bold** in notes
    )
    val base = Typography()
    fun TextStyle.sized(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        copy(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    return Typography(
        // The display sizes are the headings in notes (# and ##)
        displayLarge = base.displayLarge.sized(28, 36),
        displayMedium = base.displayMedium.sized(24, 32),
        displaySmall = base.displaySmall.sized(21, 28),
        headlineLarge = base.headlineLarge.sized(28, 36),
        headlineMedium = base.headlineMedium.sized(25, 32),
        headlineSmall = base.headlineSmall.sized(21, 28),
        titleLarge = base.titleLarge.sized(19, 26),
        titleMedium = base.titleMedium.sized(16, 23),
        titleSmall = base.titleSmall.sized(14, 20),
        bodyLarge = base.bodyLarge.sized(15, 23),
        bodyMedium = base.bodyMedium.sized(14, 21),
        bodySmall = base.bodySmall.sized(12, 17),
        labelLarge = base.labelLarge.sized(14, 20, FontWeight.Medium),
        labelMedium = base.labelMedium.sized(12, 16),
        labelSmall = base.labelSmall.sized(11, 15),
    )
}

@Composable
fun PolarisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NightScheme, typography = polarisTypography(), content = content)
}
