package com.lnreader.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnreader.R
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.AppThemePreset
import com.lnreader.data.preferences.ReaderFont
import com.lnreader.data.preferences.ThemeMode

val LoraFamily = FontFamily(Font(R.font.lora, FontWeight.Normal))
val PlusJakartaFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val DomineFamily = FontFamily(Font(R.font.domine, FontWeight.Normal))
val PtSerifFamily = FontFamily(Font(R.font.pt_serif, FontWeight.Normal))
val LatoFamily = FontFamily(Font(R.font.lato, FontWeight.Normal))
val NunitoFamily = FontFamily(Font(R.font.nunito, FontWeight.Normal))
val OpenDyslexicFamily = FontFamily(Font(R.font.opendyslexic, FontWeight.Normal))

fun ReaderFont.toFontFamily(): FontFamily = when (this) {
    ReaderFont.LORA -> LoraFamily
    ReaderFont.DOMINE -> DomineFamily
    ReaderFont.PT_SERIF -> PtSerifFamily
    ReaderFont.PLUS_JAKARTA -> PlusJakartaFamily
    ReaderFont.LATO -> LatoFamily
    ReaderFont.NUNITO -> NunitoFamily
    ReaderFont.OPEN_DYSLEXIC -> OpenDyslexicFamily
}

val AppTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = LoraFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = LoraFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = LoraFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PlusJakartaFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// LNReader Signature Teal Palette (#132C33 brand anchor)
private val TealDark = darkColorScheme(
    primary = Color(0xFF6DD5DF),
    onPrimary = Color(0xFF00363C),
    primaryContainer = Color(0xFF1A4F59),
    onPrimaryContainer = Color(0xFFB3F0F7),
    secondary = Color(0xFFF2C17D),
    onSecondary = Color(0xFF3E2900),
    secondaryContainer = Color(0xFF4B381B),
    onSecondaryContainer = Color(0xFFFFE0B2),
    tertiary = Color(0xFF9ACFA8),
    onTertiary = Color(0xFF0D3820),
    background = Color(0xFF0C181C),
    onBackground = Color(0xFFE2ECEF),
    surface = Color(0xFF0F1E23),
    onSurface = Color(0xFFE2ECEF),
    surfaceVariant = Color(0xFF1B2E34),
    onSurfaceVariant = Color(0xFFB4C9CE),
    surfaceContainerLowest = Color(0xFF091215),
    surfaceContainerLow = Color(0xFF122328),
    surfaceContainer = Color(0xFF16292F),
    surfaceContainerHigh = Color(0xFF1D333A),
    surfaceContainerHighest = Color(0xFF243D45),
    outline = Color(0xFF415B63),
    outlineVariant = Color(0xFF283F46),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val TealLight = lightColorScheme(
    primary = Color(0xFF13606B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC5ECF2),
    onPrimaryContainer = Color(0xFF042B30),
    secondary = Color(0xFF8A5D1B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE4BC),
    onSecondaryContainer = Color(0xFF2E1C00),
    tertiary = Color(0xFF386948),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F8F8),
    onBackground = Color(0xFF132226),
    surface = Color(0xFFF4F8F8),
    onSurface = Color(0xFF132226),
    surfaceVariant = Color(0xFFDCE8EA),
    onSurfaceVariant = Color(0xFF42585D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF4F5),
    surfaceContainer = Color(0xFFE7EFF0),
    surfaceContainerHigh = Color(0xFFDFEAEC),
    surfaceContainerHighest = Color(0xFFD6E3E6),
    outline = Color(0xFF6E858A),
    outlineVariant = Color(0xFFC3D5D8)
)

private val MidnightDark = darkColorScheme(
    primary = Color(0xFFF02475),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF6B0F34),
    onPrimaryContainer = Color(0xFFFFD9E3),
    secondary = Color(0xFF9BB4FF),
    onSecondary = Color(0xFF102255),
    background = Color(0xFF16151D),
    onBackground = Color(0xFFE8E6EE),
    surface = Color(0xFF1B1A24),
    onSurface = Color(0xFFE8E6EE),
    surfaceVariant = Color(0xFF282636),
    onSurfaceVariant = Color(0xFFC3BED4),
    surfaceContainerLow = Color(0xFF1F1D2A),
    surfaceContainer = Color(0xFF242231),
    surfaceContainerHigh = Color(0xFF2E2C3E),
    outline = Color(0xFF56516E),
    outlineVariant = Color(0xFF343145)
)

private val LavenderDark = darkColorScheme(
    primary = Color(0xFFBBA8FF),
    onPrimary = Color(0xFF27155A),
    primaryContainer = Color(0xFF442F82),
    onPrimaryContainer = Color(0xFFE8DEFF),
    secondary = Color(0xFFE4B7F3),
    onSecondary = Color(0xFF3C1B47),
    background = Color(0xFF14121A),
    onBackground = Color(0xFFE7E2F0),
    surface = Color(0xFF181520),
    onSurface = Color(0xFFE7E2F0),
    surfaceVariant = Color(0xFF272233),
    onSurfaceVariant = Color(0xFFC2BACE),
    surfaceContainerLow = Color(0xFF1D1A27),
    surfaceContainer = Color(0xFF231F2E),
    surfaceContainerHigh = Color(0xFF2D283B),
    outline = Color(0xFF544B68),
    outlineVariant = Color(0xFF332D42)
)

private val StrawberryDark = darkColorScheme(
    primary = Color(0xFFFFB2B9),
    onPrimary = Color(0xFF67001F),
    primaryContainer = Color(0xFF8C1D38),
    onPrimaryContainer = Color(0xFFFFDADE),
    secondary = Color(0xFFF3B79B),
    onSecondary = Color(0xFF4A2514),
    background = Color(0xFF1B1113),
    onBackground = Color(0xFFF1DFE1),
    surface = Color(0xFF201517),
    onSurface = Color(0xFFF1DFE1),
    surfaceVariant = Color(0xFF342426),
    onSurfaceVariant = Color(0xFFD5BEC1),
    surfaceContainerLow = Color(0xFF261A1C),
    surfaceContainer = Color(0xFF2D1F21),
    surfaceContainerHigh = Color(0xFF38282B),
    outline = Color(0xFF694F53),
    outlineVariant = Color(0xFF423033)
)

private val TakoDark = darkColorScheme(
    primary = Color(0xFFF3B375),
    onPrimary = Color(0xFF38294E),
    primaryContainer = Color(0xFF4B3866),
    onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFF66577E),
    onSecondary = Color(0xFFF3B375),
    background = Color(0xFF1B1B2B),
    onBackground = Color(0xFFEBE8F2),
    surface = Color(0xFF212135),
    onSurface = Color(0xFFEBE8F2),
    surfaceVariant = Color(0xFF302E48),
    onSurfaceVariant = Color(0xFFC4BFC9),
    surfaceContainerLow = Color(0xFF242338),
    surfaceContainer = Color(0xFF2A2940),
    surfaceContainerHigh = Color(0xFF33324D),
    outline = Color(0xFF5D597D),
    outlineVariant = Color(0xFF3D3B56)
)

private fun ColorScheme.withAmoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF181818)
)

@Composable
fun LNReaderTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val baseScheme = when (settings.themePreset) {
        AppThemePreset.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (useDark) TealDark else TealLight
            }
        }
        AppThemePreset.TEAL -> if (useDark) TealDark else TealLight
        AppThemePreset.MIDNIGHT -> if (useDark) MidnightDark else TealLight.copy(primary = Color(0xFFC2185B))
        AppThemePreset.LAVENDER -> if (useDark) LavenderDark else TealLight.copy(primary = Color(0xFF6750A4))
        AppThemePreset.STRAWBERRY -> if (useDark) StrawberryDark else TealLight.copy(primary = Color(0xFFB6244F))
        AppThemePreset.TAKO -> if (useDark) TakoDark else TealLight.copy(primary = Color(0xFF66577E))
    }

    val finalScheme = if (useDark && settings.amoledBlack) baseScheme.withAmoled() else baseScheme

    MaterialTheme(
        colorScheme = finalScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
