package com.headphone.music

import android.app.Activity
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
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

val AccentPink = Color(0xFFFF2D6F)
val AccentRed = Color(0xFFFA2D48)
val AccentViolet = Color(0xFF8B5CF6)
val CVNTGold = Color(0xFFF5C451)
val GlassText = Color(0xFFFFFFFF)
val GlassMuted = Color(0xFFB9B9C6)

val SFPro = FontFamily(
    Font(R.font.sf_pro_display_regular, FontWeight.W400),
    Font(R.font.sf_pro_display_medium, FontWeight.W500),
    Font(R.font.sf_pro_display_semibold, FontWeight.W600),
    Font(R.font.sf_pro_display_bold, FontWeight.W700),
    Font(R.font.sf_pro_display_heavy, FontWeight.W800),
)

private val HeadPhoneColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    background = Color(0xFF050507),
    onBackground = Color.White,
    surface = Color(0xFF111116),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C24),
    onSurfaceVariant = GlassMuted,
    outline = Color(0xFF2C2C38),
)

private val HeadPhoneTypography = Typography(
    headlineLarge = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W700, fontSize = 28.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W600, fontSize = 17.sp),
    titleSmall = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W600, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W400, fontSize = 14.sp),
    bodySmall = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W400, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W600, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W500, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = SFPro, fontWeight = FontWeight.W500, fontSize = 10.sp),
)

@Composable
fun HeadPhoneTheme(content: @Composable () -> Unit) {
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
    MaterialTheme(colorScheme = HeadPhoneColors, typography = HeadPhoneTypography, content = content)
}

/** Apple Music-style dark Liquid Glass backdrop with soft colour clouds. */
@Composable
fun LiquidGlassBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0B0B14), Color(0xFF15122B), Color(0xFF0A0A12), Color(0xFF040406))
                )
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            fun cloud(cx: Float, cy: Float, radius: Float, color: Color) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = Offset(cx, cy),
                        radius = radius
                    ),
                    radius = radius,
                    center = Offset(cx, cy)
                )
            }
            cloud(w * 0.15f, h * 0.10f, w * 0.75f, Color(0x55FF2D6F))
            cloud(w * 0.95f, h * 0.30f, w * 0.85f, Color(0x557B5CF6))
            cloud(w * 0.20f, h * 0.72f, w * 0.75f, Color(0x4422D3EE))
            cloud(w * 0.85f, h * 0.92f, w * 0.65f, Color(0x4463E6A0))
        }
        content()
    }
}

fun Modifier.glass(
    corner: Dp = 24.dp,
    tint: Color = Color(0x1FFFFFFF),
    borderColor: Color = Color(0x2EFFFFFF),
): Modifier = this
    .clip(RoundedCornerShape(corner))
    .background(tint)
    .border(1.dp, borderColor, RoundedCornerShape(corner))
