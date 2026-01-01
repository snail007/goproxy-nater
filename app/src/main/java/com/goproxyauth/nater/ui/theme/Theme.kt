package com.goproxyauth.nater.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// 蓝色主题 - 科技感深色
private val BluePrimaryDark = Color(0xFF9ECAFF)
private val BlueOnPrimaryDark = Color(0xFF003258)
private val BluePrimaryContainerDark = Color(0xFF00497D)
private val BlueOnPrimaryContainerDark = Color(0xFFCDE5FF)
private val BlueBackgroundDark = Color(0xFF001D36)
private val BlueOnBackgroundDark = Color(0xFFD6E3FF)
private val BlueSurfaceDark = Color(0xFF001D36)
private val BlueOnSurfaceDark = Color(0xFFD6E3FF)
private val BlueSurfaceVariantDark = Color(0xFF00497D)
private val BlueOnSurfaceVariantDark = Color(0xFFC4E0FF)
private val OutlineDark = Color(0xFF7A8BA3)

// 蓝色主题 - 浅色
private val BluePrimary = Color(0xFF0058A3)
private val BlueOnPrimary = Color(0xFFFFFFFF)
private val BluePrimaryContainerLight = Color(0xFFD6E3FF)
private val BlueBackground = Color(0xFFF8F9FF)
private val BlueOnBackground = Color(0xFF1A1C1E)
private val BlueSurface = Color(0xFFF8F9FF)
private val BlueOnSurface = Color(0xFF1A1C1E)
private val BlueSurfaceVariant = Color(0xFFE0E6F0)
private val BlueOnSurfaceVariant = Color(0xFF43474E)

// 辅助颜色
private val SecondaryDark = Color(0xFF9ECAFF)
private val OnSecondaryDark = Color(0xFF003258)
private val TertiaryDark = Color(0xFFE5B8FF)
private val OnTertiaryDark = Color(0xFF3A0066)
private val ErrorDark = Color(0xFFFFB4AB)
private val OnErrorDark = Color(0xFF690005)
private val ErrorContainerDark = Color(0xFF93000A)
private val OnErrorContainerDark = Color(0xFFFFDAD6)
private val Outline = Color(0xFF73777F)

private val Secondary = Color(0xFF535F70)
private val OnSecondary = Color(0xFFFFFFFF)
private val SecondaryContainer = Color(0xFFD7E3F7)
private val OnSecondaryContainer = Color(0xFF101C2B)
private val Tertiary = Color(0xFF6B5778)
private val OnTertiary = Color(0xFFFFFFFF)
private val TertiaryContainer = Color(0xFFF2DAFF)
private val OnTertiaryContainer = Color(0xFF251432)
private val Error = Color(0xFFBA1A1A)
private val OnError = Color(0xFFFFFFFF)
private val ErrorContainer = Color(0xFFFFDAD6)
private val OnErrorContainerLight = Color(0xFF410002)

private val DarkColorScheme = darkColorScheme(
    primary = BluePrimaryDark,
    onPrimary = BlueOnPrimaryDark,
    primaryContainer = BluePrimaryContainerDark,
    onPrimaryContainer = BlueOnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BlueBackgroundDark,
    onBackground = BlueOnBackgroundDark,
    surface = BlueSurfaceDark,
    onSurface = BlueOnSurfaceDark,
    surfaceVariant = BlueSurfaceVariantDark,
    onSurfaceVariant = BlueOnSurfaceVariantDark,
    outline = OutlineDark
)

private val LightColorScheme = lightColorScheme(
    primary = BluePrimary,
    onPrimary = BlueOnPrimary,
    primaryContainer = BluePrimaryContainerLight,
    onPrimaryContainer = Color(0xFF001C38),
    secondary = Secondary,
    onSecondary = OnSecondary,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    tertiary = Tertiary,
    onTertiary = OnTertiary,
    tertiaryContainer = TertiaryContainer,
    onTertiaryContainer = OnTertiaryContainer,
    error = Error,
    onError = OnError,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainerLight,
    background = BlueBackground,
    onBackground = BlueOnBackground,
    surface = BlueSurface,
    onSurface = BlueOnSurface,
    surfaceVariant = BlueSurfaceVariant,
    onSurfaceVariant = BlueOnSurfaceVariant,
    outline = Outline
)

@Composable
fun NaterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
