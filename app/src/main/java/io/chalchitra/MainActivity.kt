package io.chalchitra

import android.app.Activity
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Feed.pixabayKey = Prefs(this).pixabayKey
        ThemeState.mode = Prefs(this).theme
        Auto.ensure(this)
        Upd.ensureJob(this)
        Upd.checkOnOpen(this)
        setContent { ChalchitraTheme { Root() } }
    }
}

/**
 * Puja palette: sindoor red, zari gold, ivory (the white of a laal-paar saree), indigo accents.
 * Dark mode is pure black for AMOLED, with the same red and gold glowing on it.
 */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF9E1B1B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD4),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFF7A5C00),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE08A),
    onSecondaryContainer = Color(0xFF261A00),
    tertiary = Color(0xFF2E4A7D),
    onTertiary = Color.White,
    background = Color(0xFFFFFBF5),
    onBackground = Color(0xFF211A17),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF211A17),
    surfaceVariant = Color(0xFFF5DEDA),
    onSurfaceVariant = Color(0xFF534340),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF3E8),
    surfaceContainer = Color(0xFFF7EDDF),
    surfaceContainerHigh = Color(0xFFF1E6D6),
    surfaceContainerHighest = Color(0xFFEBDFCE),
    outline = Color(0xFF85736F),
    outlineVariant = Color(0xFFD8C2BD),
    error = Color(0xFFBA1A1A),
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFFFB4A8),
    onPrimary = Color(0xFF690003),
    primaryContainer = Color(0xFF8C1313),
    onPrimaryContainer = Color(0xFFFFDAD4),
    secondary = Color(0xFFE9C349),
    onSecondary = Color(0xFF3E2E00),
    secondaryContainer = Color(0xFF584400),
    onSecondaryContainer = Color(0xFFFFE08A),
    tertiary = Color(0xFFAEC6FF),
    onTertiary = Color(0xFF0B2F65),
    background = Color.Black,
    onBackground = Color(0xFFEDE0DC),
    surface = Color.Black,
    onSurface = Color(0xFFEDE0DC),
    surfaceVariant = Color(0xFF534340),
    onSurfaceVariant = Color(0xFFD8C2BD),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C0A09),
    surfaceContainer = Color(0xFF14100E),
    surfaceContainerHigh = Color(0xFF1F1A17),
    surfaceContainerHighest = Color(0xFF2A2420),
    outline = Color(0xFFA08C88),
    outlineVariant = Color(0xFF534340),
)

/** Google Sans on Pixels, the plain system sans everywhere else. No font files shipped. */
private val Sans = FontFamily(android.graphics.Typeface.create("google-sans", android.graphics.Typeface.NORMAL))

private val Type = Typography().let { t ->
    t.copy(
        displayLarge = t.displayLarge.copy(fontFamily = Sans),
        displayMedium = t.displayMedium.copy(fontFamily = Sans),
        displaySmall = t.displaySmall.copy(fontFamily = Sans),
        headlineLarge = t.headlineLarge.copy(fontFamily = Sans),
        headlineMedium = t.headlineMedium.copy(fontFamily = Sans),
        headlineSmall = t.headlineSmall.copy(fontFamily = Sans),
        titleLarge = t.titleLarge.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
        titleMedium = t.titleMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
        titleSmall = t.titleSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
        bodyLarge = t.bodyLarge.copy(fontFamily = Sans),
        bodyMedium = t.bodyMedium.copy(fontFamily = Sans),
        bodySmall = t.bodySmall.copy(fontFamily = Sans),
        labelLarge = t.labelLarge.copy(fontFamily = Sans),
        labelMedium = t.labelMedium.copy(fontFamily = Sans),
        labelSmall = t.labelSmall.copy(fontFamily = Sans),
    )
}

/** Live theme choice; Settings flips it and the whole UI recomposes. */
object ThemeState {
    var mode by mutableIntStateOf(0)
}

@Composable
fun ChalchitraTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val mode = ThemeState.mode
    val useDynamic = mode == 1 && Build.VERSION.SDK_INT >= 31
    val isDark = mode == 2 || dark
    val scheme = when {
        useDynamic -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        mode == 2 -> DarkScheme
        dark -> DarkScheme
        else -> LightScheme
    }
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let {
            WindowCompat.getInsetsController(it, view).apply {
                isAppearanceLightStatusBars = !(if (useDynamic) dark else isDark)
                isAppearanceLightNavigationBars = !(if (useDynamic) dark else isDark)
            }
        }
    }
    // Big arched-feeling corners everywhere.
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(16.dp),
        small = RoundedCornerShape(20.dp),
        medium = RoundedCornerShape(28.dp),
        large = RoundedCornerShape(36.dp),
        extraLarge = RoundedCornerShape(48.dp),
    )
    MaterialTheme(
        colorScheme = scheme,
        shapes = shapes,
        typography = Type,
        content = content,
    )
}
