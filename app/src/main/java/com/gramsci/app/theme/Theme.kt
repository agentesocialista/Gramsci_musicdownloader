package com.gramsci.app.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val Red = androidx.compose.ui.graphics.Color(0xFFC62828)
private val RedDark = androidx.compose.ui.graphics.Color(0xFFEF5350)

private val LightColors = lightColorScheme(
    primary = Red,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF410002),
    secondary = androidx.compose.ui.graphics.Color(0xFF5F6368),
    onSecondary = androidx.compose.ui.graphics.Color.White,
    surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
    onSurface = androidx.compose.ui.graphics.Color(0xFF1A1A1A),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFFF2F2F2),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF49454F),
    outline = androidx.compose.ui.graphics.Color(0xFFCAC4D0),
)

private val DarkColors = darkColorScheme(
    primary = RedDark,
    onPrimary = androidx.compose.ui.graphics.Color(0xFF410002),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF93000A),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
    secondary = androidx.compose.ui.graphics.Color(0xFFC4C7C5),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF333638),
    surface = androidx.compose.ui.graphics.Color(0xFF121212),
    onSurface = androidx.compose.ui.graphics.Color(0xFFEDEDED),
    surfaceVariant = androidx.compose.ui.graphics.Color(0xFF1E1E1E),
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFCAC4D0),
    outline = androidx.compose.ui.graphics.Color(0xFF49454F),
)

@Composable
fun GramsciTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colors,
        content = content,
    )
}
