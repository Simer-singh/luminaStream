package com.luminastream.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.luminastream.app.data.model.AccentPalette
import com.luminastream.app.data.model.AppSettings
import com.luminastream.app.data.model.ThemeMode
import com.luminastream.app.data.model.UiDensity

private fun paletteColors(palette: AccentPalette, dark: Boolean): ColorScheme {
    return when (palette) {
        AccentPalette.GOOGLE_BLUE -> if (dark) darkColorScheme(
            primary = Color(0xFFA8C7FA),
            onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF0842A0),
            onPrimaryContainer = Color(0xFFD3E3FD),
            secondary = Color(0xFFC2E7FF),
            surface = Color(0xFF111318),
            background = Color(0xFF111318),
            surfaceVariant = Color(0xFF1E222B)
        ) else lightColorScheme(
            primary = Color(0xFF0B57D0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD),
            onPrimaryContainer = Color(0xFF041E49),
            surface = Color(0xFFF8F9FA),
            background = Color(0xFFF8F9FA)
        )

        AccentPalette.EMERALD -> if (dark) darkColorScheme(
            primary = Color(0xFF6DD58C),
            onPrimary = Color(0xFF0A3818),
            primaryContainer = Color(0xFF0F5223),
            onPrimaryContainer = Color(0xFFC4EED0),
            surface = Color(0xFF101412),
            background = Color(0xFF101412),
            surfaceVariant = Color(0xFF1C2420)
        ) else lightColorScheme(
            primary = Color(0xFF146C2E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFC4EED0),
            onPrimaryContainer = Color(0xFF072711)
        )

        AccentPalette.CRIMSON -> if (dark) darkColorScheme(
            primary = Color(0xFFF2B8B5),
            onPrimary = Color(0xFF601410),
            primaryContainer = Color(0xFF8C1D18),
            onPrimaryContainer = Color(0xFFF9DEDC),
            surface = Color(0xFF141112),
            background = Color(0xFF141112),
            surfaceVariant = Color(0xFF251D1E)
        ) else lightColorScheme(
            primary = Color(0xFFB3261E),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFF9DEDC),
            onPrimaryContainer = Color(0xFF410E0B)
        )

        AccentPalette.VIOLET -> if (dark) darkColorScheme(
            primary = Color(0xFFD0BCFF),
            onPrimary = Color(0xFF381E72),
            primaryContainer = Color(0xFF4F378B),
            onPrimaryContainer = Color(0xFFEADDFF),
            surface = Color(0xFF131118),
            background = Color(0xFF131118),
            surfaceVariant = Color(0xFF211E2A)
        ) else lightColorScheme(
            primary = Color(0xFF6750A4),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEADDFF),
            onPrimaryContainer = Color(0xFF21005D)
        )

        AccentPalette.AMBER -> if (dark) darkColorScheme(
            primary = Color(0xFFFCC934),
            onPrimary = Color(0xFF3F2E00),
            primaryContainer = Color(0xFF5A4300),
            onPrimaryContainer = Color(0xFFFFE082),
            surface = Color(0xFF141310),
            background = Color(0xFF141310),
            surfaceVariant = Color(0xFF25221B)
        ) else lightColorScheme(
            primary = Color(0xFF8C5D00),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE082),
            onPrimaryContainer = Color(0xFF2D1C00)
        )

        AccentPalette.CYBER_TEAL -> if (dark) darkColorScheme(
            primary = Color(0xFF4FD8EB),
            onPrimary = Color(0xFF00363D),
            primaryContainer = Color(0xFF004F58),
            onPrimaryContainer = Color(0xFF97F0FF),
            secondary = Color(0xFFB1CBD0),
            surface = Color(0xFF0E1416),
            background = Color(0xFF0E1416),
            surfaceVariant = Color(0xFF1A2528)
        ) else lightColorScheme(
            primary = Color(0xFF006874),
            onPrimary = Color.White,
            primaryContainer = Color(0xFF97F0FF),
            onPrimaryContainer = Color(0xFF001F24)
        )

        AccentPalette.ROSE_GOLD -> if (dark) darkColorScheme(
            primary = Color(0xFFFFB2BE),
            onPrimary = Color(0xFF5F1126),
            primaryContainer = Color(0xFF7D293C),
            onPrimaryContainer = Color(0xFFFFD9DF),
            secondary = Color(0xFFE5BDC2),
            surface = Color(0xFF161113),
            background = Color(0xFF161113),
            surfaceVariant = Color(0xFF271D20)
        ) else lightColorScheme(
            primary = Color(0xFF9B4053),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFD9DF),
            onPrimaryContainer = Color(0xFF3F0014)
        )

        AccentPalette.MIDNIGHT_INDIGO -> if (dark) darkColorScheme(
            primary = Color(0xFFBBC3FF),
            onPrimary = Color(0xFF1D2778),
            primaryContainer = Color(0xFF354090),
            onPrimaryContainer = Color(0xFFDFE0FF),
            secondary = Color(0xFFC4C5DD),
            surface = Color(0xFF10111A),
            background = Color(0xFF10111A),
            surfaceVariant = Color(0xFF1D1F2E)
        ) else lightColorScheme(
            primary = Color(0xFF4E59AA),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDFE0FF),
            onPrimaryContainer = Color(0xFF050F5E)
        )
    }
}

private fun luminaTypography(density: UiDensity): Typography {
    val scale = when (density) {
        UiDensity.COMPACT -> 0.92f
        UiDensity.STANDARD -> 1.0f
        UiDensity.COMFORTABLE -> 1.08f
    }
    return Typography(
        headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = (28f * scale).sp, lineHeight = (34f * scale).sp),
        headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = (20f * scale).sp, lineHeight = (26f * scale).sp),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = (16f * scale).sp, lineHeight = (22f * scale).sp),
        bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = (14f * scale).sp, lineHeight = (20f * scale).sp),
        labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = (12f * scale).sp, lineHeight = (16f * scale).sp)
    )
}

@Composable
fun LuminaTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    var scheme = if (settings.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        paletteColors(settings.accentPalette, isDark)
    }

    if (isDark && settings.amoledPureBlack) {
        scheme = scheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainer = Color(0xFF0A0A0D)
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = luminaTypography(settings.uiDensity),
        content = content
    )
}
