package com.cvnt.distribution

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val CvntCyan = Color(0xFF22D3EE)
val CvntViolet = Color(0xFFA855F7)
val CvntGold = Color(0xFFF5C451)
val CvntGreen = Color(0xFF4ADE80)
val CvntRed = Color(0xFFF87171)
val CvntMuted = Color(0xFFA5A5B8)
val CvntCard = Color(0x1FFFFFFF)
val CvntLine = Color(0x26FFFFFF)

val CvntFont = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

private val CvntColors = darkColorScheme(
    primary = CvntCyan,
    onPrimary = Color.Black,
    secondary = CvntViolet,
    background = Color(0xFF07070D),
    onBackground = Color.White,
    surface = Color(0xFF101018),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF181824),
    onSurfaceVariant = CvntMuted,
    outline = Color(0xFF2C2C3C),
)

private val CvntTypography = Typography(
    headlineLarge = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W800, fontSize = 32.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W700, fontSize = 26.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W700, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W600, fontSize = 16.sp),
    titleSmall = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W600, fontSize = 14.sp),
    bodyLarge = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W400, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W400, fontSize = 13.sp),
    bodySmall = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W400, fontSize = 11.sp),
    labelLarge = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W700, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W600, fontSize = 11.sp),
    labelSmall = TextStyle(fontFamily = CvntFont, fontWeight = FontWeight.W600, fontSize = 9.sp),
)

@Composable
fun CvntTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            }
        }
    }
    MaterialTheme(colorScheme = CvntColors, typography = CvntTypography, content = content)
}

@Composable
fun CvntBackdrop(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0A18), Color(0xFF13102B), Color(0xFF07070D))
                )
            )
    ) {
        content()
    }
}

fun Modifier.studioCard(
    corner: Dp = 22.dp,
    tint: Color = CvntCard,
    borderColor: Color = CvntLine,
): Modifier = this
    .clip(RoundedCornerShape(corner))
    .background(tint)
    .border(1.dp, borderColor, RoundedCornerShape(corner))
