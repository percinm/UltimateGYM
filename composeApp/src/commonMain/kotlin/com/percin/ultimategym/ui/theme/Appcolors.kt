package com.percin.ultimategym.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

data class AppColors(
    /** Yeşil — tamamlanma, başlat, sağlık */
    val emerald  : Color,
    /** Mavi — istatistik, süre, bilgi */
    val sapphire : Color,
    /** Amber — streak, motivasyon */
    val amber    : Color,
    /** Kırmızı/pembe — tehlike, sil, rekor */
    val rose     : Color,
    /** Mor — ağırlık gelişimi, egzersiz */
    val violet   : Color,
    /** Takviye kart rengi — her gün yeşil */
    val suppGreen: Color,
)

val DarkAppColors = AppColors(
    emerald   = Color(0xFF00C896),
    sapphire  = Color(0xFF5AABFF),
    amber     = Color(0xFFFFBB40),
    rose      = Color(0xFFFF6B8A),
    violet    = Color(0xFFA884FF),
    suppGreen = Color(0xFF00C896),
)

val LightAppColors = AppColors(
    emerald   = Color(0xFF006B4F),
    sapphire  = Color(0xFF1565C0),
    amber     = Color(0xFFC77000),
    rose      = Color(0xFFC62828),
    violet    = Color(0xFF5E35B1),
    suppGreen = Color(0xFF00695C),
)

@Composable
@ReadOnlyComposable
fun appColors(): AppColors =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkAppColors
    else LightAppColors

val AppLightColorScheme = lightColorScheme(
    primary               = Color(0xFF006B4F),
    onPrimary             = Color(0xFFFFFFFF),
    primaryContainer      = Color(0xFF8AF5C8),
    onPrimaryContainer    = Color(0xFF002116),
    secondary             = Color(0xFF4A6358),
    onSecondary           = Color(0xFFFFFFFF),
    secondaryContainer    = Color(0xFFCCE8D8),
    onSecondaryContainer  = Color(0xFF072018),
    tertiary              = Color(0xFFAD6800),
    onTertiary            = Color(0xFFFFFFFF),
    tertiaryContainer     = Color(0xFFFFDFA0),
    onTertiaryContainer   = Color(0xFF351F00),
    background            = Color(0xFFF5FAF7),
    onBackground          = Color(0xFF181C1A),
    surface               = Color(0xFFFFFFFF),
    onSurface             = Color(0xFF181C1A),
    surfaceVariant        = Color(0xFFDAE5DD),
    onSurfaceVariant      = Color(0xFF404945),
    outline               = Color(0xFF6F7E78),
    outlineVariant        = Color(0xFFBEC8C2),
    error                 = Color(0xFFBA1A1A),
    onError               = Color(0xFFFFFFFF),
    errorContainer        = Color(0xFFFFDAD6),
    onErrorContainer      = Color(0xFF410002),
    inverseSurface        = Color(0xFF2D322F),
    inverseOnSurface      = Color(0xFFECF2EC),
    inversePrimary        = Color(0xFF6BDBA8),
)

val AppDarkColorScheme = darkColorScheme(
    primary               = Color(0xFF00C896),
    onPrimary             = Color(0xFF003724),
    primaryContainer      = Color(0xFF005138),
    onPrimaryContainer    = Color(0xFF8AF5C8),
    secondary             = Color(0xFFB1CCBC),
    onSecondary           = Color(0xFF1D3528),
    secondaryContainer    = Color(0xFF334B3D),
    onSecondaryContainer  = Color(0xFFCCE8D8),
    tertiary              = Color(0xFFFFBB40),
    onTertiary            = Color(0xFF3E2C00),
    tertiaryContainer     = Color(0xFF574100),
    onTertiaryContainer   = Color(0xFFFFDFA0),
    background            = Color(0xFF0F1411),
    onBackground          = Color(0xFFDEE4DF),
    surface               = Color(0xFF161C18),
    onSurface             = Color(0xFFDEE4DF),
    surfaceVariant        = Color(0xFF222B26),
    onSurfaceVariant      = Color(0xFFBEC8C2),
    outline               = Color(0xFF89938D),
    outlineVariant        = Color(0xFF404945),
    error                 = Color(0xFFFF6B8A),
    onError               = Color(0xFF680023),
    errorContainer        = Color(0xFF93002B),
    onErrorContainer      = Color(0xFFFFDAD9),
    inverseSurface        = Color(0xFFDEE4DF),
    inverseOnSurface      = Color(0xFF2D322F),
    inversePrimary        = Color(0xFF006B4F),
)