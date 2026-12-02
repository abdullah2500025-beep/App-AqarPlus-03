package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JakartaFontFamily

private val SplashDarkBg = Color(0xFF08100E)
private val SplashDarkBgBottom = Color(0xFF060C0A)
private val SplashDarkWireframe = Color(0xFF2D584D)
private val SplashDarkTitle = Color(0xFF147A53)
private val SplashDarkSpinnerArc = Color(0xFF147A53)
private val SplashDarkSpinnerTrack = Color(0xFF10B981).copy(alpha = 0.14f)

private val SplashLightBgTop = Color(0xFFEAF6F0)
private val SplashLightBgMid = Color(0xFFDAF0E5)
private val SplashLightBgBottom = Color(0xFFC7E9DA)
private val SplashLightWireframe = Color(0xFF146342)
private val SplashLightTitle = Color(0xFF0D4A30)
private val SplashLightSpinnerArc = Color(0xFF146342)
private val SplashLightSpinnerTrack = Color(0xFF146342).copy(alpha = 0.12f)

private val SplashSubtitleGold = Color(0xFF9A7B38)

@Composable
fun LaunchSplashScreen(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        entered = true
    }

    val emblemScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.94f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "splashEmblemScale"
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = LinearEasing),
        label = "splashContentAlpha"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "splashSpinnerTransition")
    val spinnerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "splashSpinnerAngle"
    )

    val backgroundBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(SplashDarkBg, SplashDarkBg, SplashDarkBgBottom)
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(SplashLightBgTop, SplashLightBgMid, SplashLightBgBottom)
            )
        }
    }

    val titleColor = if (isDark) SplashDarkTitle else SplashLightTitle
    val spinnerArcColor = if (isDark) SplashDarkSpinnerArc else SplashLightSpinnerArc
    val spinnerTrackColor = if (isDark) SplashDarkSpinnerTrack else SplashLightSpinnerTrack
    val loadingDesc = stringResource(R.string.splash_loading_desc)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .testTag("launch_splash_screen")
    ) {
        // Subtle ambient emerald radial glows
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = minOf(size.width, size.height)
            if (isDark) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF10B981).copy(alpha = 0.09f),
                            Color(0xFF10B981).copy(alpha = 0.03f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.37f),
                        radius = minDim * 0.68f
                    ),
                    radius = minDim * 0.68f,
                    center = Offset(size.width * 0.5f, size.height * 0.37f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0D9488).copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.85f),
                        radius = minDim * 0.52f
                    ),
                    radius = minDim * 0.52f,
                    center = Offset(size.width * 0.85f, size.height * 0.85f)
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.65f),
                            Color(0xFF34D399).copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.36f),
                        radius = minDim * 0.68f
                    ),
                    radius = minDim * 0.68f,
                    center = Offset(size.width * 0.5f, size.height * 0.36f)
                )
            }
        }

        // Architectural isometric skyscraper wireframe with top/bottom vertical fade
        ArchitecturalSkyscrapersWireframe(
            isDark = isDark,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Soft emerald glow directly behind emblem
                Canvas(
                    modifier = Modifier
                        .size(210.dp)
                        .graphicsLayer { alpha = contentAlpha }
                ) {
                    val glowColor = if (isDark) {
                        Color(0xFF1E8E64).copy(alpha = 0.16f)
                    } else {
                        Color(0xFF10B981).copy(alpha = 0.14f)
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = center,
                            radius = size.minDimension * 0.5f
                        )
                    )
                }

                Image(
                    painter = painterResource(id = R.drawable.ic_splash_emblem_mark),
                    contentDescription = stringResource(R.string.splash_emblem_desc),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            scaleX = emblemScale
                            scaleY = emblemScale
                            alpha = contentAlpha
                        }
                        .testTag("launch_splash_emblem")
                )
            }

            // Bottom brand lockup + open emerald spinner
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp)
                        .graphicsLayer { alpha = contentAlpha },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "AqarPlus",
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                        letterSpacing = 0.6.sp,
                        color = titleColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("launch_splash_title")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Abdullah AbdulHamid",
                        fontFamily = JakartaFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        letterSpacing = 0.4.sp,
                        color = SplashSubtitleGold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.testTag("launch_splash_subtitle")
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Canvas(
                        modifier = Modifier
                            .size(32.dp)
                            .semantics { contentDescription = loadingDesc }
                            .testTag("launch_splash_spinner")
                    ) {
                        val trackStroke = 2.6.dp.toPx()
                        val arcStroke = 2.8.dp.toPx()
                        val inset = arcStroke / 2f
                        val arcSize = Size(
                            width = size.width - arcStroke,
                            height = size.height - arcStroke
                        )
                        drawCircle(
                            color = spinnerTrackColor,
                            radius = (size.minDimension - trackStroke) / 2f,
                            style = Stroke(width = trackStroke)
                        )
                        drawArc(
                            color = spinnerArcColor,
                            startAngle = spinnerAngle - 90f,
                            sweepAngle = 104f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = arcStroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchitecturalSkyscrapersWireframe(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val strokeColor = if (isDark) {
        SplashDarkWireframe.copy(alpha = 0.25f)
    } else {
        SplashLightWireframe.copy(alpha = 0.16f)
    }
    val dashedStrokeColor = if (isDark) {
        SplashDarkWireframe.copy(alpha = 0.16f)
    } else {
        SplashLightWireframe.copy(alpha = 0.10f)
    }

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        val targetWidth = minOf(size.width * 1.15f, 600.dp.toPx())
        val targetHeight = size.height * 0.78f
        val scale = minOf(targetWidth / 500f, targetHeight / 800f)
        val drawWidth = 500f * scale
        val drawHeight = 800f * scale
        val offsetX = (size.width - drawWidth) / 2f
        val offsetY = size.height * 0.02f

        fun pt(x: Float, y: Float): Offset = Offset(offsetX + x * scale, offsetY + y * scale)

        val lineStroke = Stroke(
            width = 1.1f * scale,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val strokeWidthPx = 1.1f * scale
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(3f * scale, 4f * scale), 0f)

        fun DrawScope.wireLine(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(
                color = strokeColor,
                start = pt(x1, y1),
                end = pt(x2, y2),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round
            )
        }

        fun DrawScope.dashedLine(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(
                color = dashedStrokeColor,
                start = pt(x1, y1),
                end = pt(x2, y2),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round,
                pathEffect = dashEffect
            )
        }

        // Far Left Background Tower
        drawPath(
            path = Path().apply {
                moveTo(pt(-10f, 320f).x, pt(-10f, 320f).y)
                lineTo(pt(50f, 285f).x, pt(50f, 285f).y)
                lineTo(pt(110f, 320f).x, pt(110f, 320f).y)
                lineTo(pt(110f, 650f).x, pt(110f, 650f).y)
                lineTo(pt(-10f, 650f).x, pt(-10f, 650f).y)
                close()
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(50f, 285f, 50f, 650f)
        wireLine(-10f, 360f, 50f, 325f)
        wireLine(-10f, 400f, 50f, 365f)
        wireLine(-10f, 440f, 50f, 405f)
        wireLine(50f, 325f, 110f, 360f)
        wireLine(50f, 365f, 110f, 400f)
        wireLine(50f, 405f, 110f, 440f)

        // Mid-Left Slanted Roof Tower
        drawPath(
            path = Path().apply {
                moveTo(pt(40f, 490f).x, pt(40f, 490f).y)
                lineTo(pt(40f, 210f).x, pt(40f, 210f).y)
                lineTo(pt(120f, 165f).x, pt(120f, 165f).y)
                lineTo(pt(185f, 202f).x, pt(185f, 202f).y)
                lineTo(pt(185f, 550f).x, pt(185f, 550f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(120f, 165f, 120f, 550f)
        wireLine(40f, 250f, 120f, 205f)
        wireLine(40f, 290f, 120f, 245f)
        wireLine(40f, 330f, 120f, 285f)
        wireLine(40f, 370f, 120f, 325f)
        wireLine(40f, 410f, 120f, 365f)
        wireLine(120f, 205f, 185f, 242f)
        wireLine(120f, 245f, 185f, 282f)
        wireLine(120f, 285f, 185f, 322f)
        wireLine(120f, 325f, 185f, 362f)
        dashedLine(80f, 187f, 80f, 520f)
        dashedLine(152f, 183f, 152f, 520f)

        // Left Tower Closer to Center
        drawPath(
            path = Path().apply {
                moveTo(pt(110f, 480f).x, pt(110f, 480f).y)
                lineTo(pt(110f, 135f).x, pt(110f, 135f).y)
                lineTo(pt(190f, 90f).x, pt(190f, 90f).y)
                lineTo(pt(230f, 113f).x, pt(230f, 113f).y)
                lineTo(pt(230f, 520f).x, pt(230f, 520f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(190f, 90f, 190f, 520f)
        wireLine(110f, 175f, 190f, 130f)
        wireLine(110f, 215f, 190f, 170f)
        wireLine(110f, 255f, 190f, 210f)
        wireLine(110f, 295f, 190f, 250f)
        wireLine(190f, 130f, 230f, 153f)
        wireLine(190f, 170f, 230f, 193f)
        wireLine(190f, 210f, 230f, 233f)
        wireLine(190f, 250f, 230f, 273f)

        // Center Tower / Apex Structure
        drawPath(
            path = Path().apply {
                moveTo(pt(190f, 520f).x, pt(190f, 520f).y)
                lineTo(pt(190f, 80f).x, pt(190f, 80f).y)
                lineTo(pt(250f, 45f).x, pt(250f, 45f).y)
                lineTo(pt(310f, 80f).x, pt(310f, 80f).y)
                lineTo(pt(310f, 520f).x, pt(310f, 520f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(250f, 45f, 250f, 520f)
        wireLine(190f, 115f, 250f, 80f)
        wireLine(190f, 150f, 250f, 115f)
        wireLine(190f, 185f, 250f, 150f)
        wireLine(190f, 220f, 250f, 185f)
        wireLine(190f, 255f, 250f, 220f)
        wireLine(190f, 290f, 250f, 255f)
        wireLine(250f, 80f, 310f, 115f)
        wireLine(250f, 115f, 310f, 150f)
        wireLine(250f, 150f, 310f, 185f)
        wireLine(250f, 185f, 310f, 220f)
        wireLine(250f, 220f, 310f, 255f)
        wireLine(250f, 255f, 310f, 290f)
        dashedLine(220f, 62f, 220f, 520f)
        dashedLine(280f, 62f, 280f, 520f)

        // Right Tower Closer to Center
        drawPath(
            path = Path().apply {
                moveTo(pt(270f, 520f).x, pt(270f, 520f).y)
                lineTo(pt(270f, 113f).x, pt(270f, 113f).y)
                lineTo(pt(310f, 90f).x, pt(310f, 90f).y)
                lineTo(pt(390f, 135f).x, pt(390f, 135f).y)
                lineTo(pt(390f, 480f).x, pt(390f, 480f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(310f, 90f, 310f, 520f)
        wireLine(270f, 153f, 310f, 130f)
        wireLine(270f, 193f, 310f, 170f)
        wireLine(270f, 233f, 310f, 210f)
        wireLine(270f, 273f, 310f, 250f)
        wireLine(310f, 130f, 390f, 175f)
        wireLine(310f, 170f, 390f, 215f)
        wireLine(310f, 210f, 390f, 255f)
        wireLine(310f, 250f, 390f, 295f)

        // Mid-Right Slanted Tower
        drawPath(
            path = Path().apply {
                moveTo(pt(315f, 550f).x, pt(315f, 550f).y)
                lineTo(pt(315f, 202f).x, pt(315f, 202f).y)
                lineTo(pt(380f, 165f).x, pt(380f, 165f).y)
                lineTo(pt(460f, 210f).x, pt(460f, 210f).y)
                lineTo(pt(460f, 490f).x, pt(460f, 490f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(380f, 165f, 380f, 550f)
        wireLine(315f, 242f, 380f, 205f)
        wireLine(315f, 282f, 380f, 245f)
        wireLine(315f, 322f, 380f, 285f)
        wireLine(315f, 362f, 380f, 325f)
        wireLine(380f, 205f, 460f, 250f)
        wireLine(380f, 245f, 460f, 290f)
        wireLine(380f, 285f, 460f, 330f)
        wireLine(380f, 325f, 460f, 370f)
        dashedLine(348f, 183f, 348f, 520f)
        dashedLine(420f, 187f, 420f, 520f)

        // Far Right Background Tower
        drawPath(
            path = Path().apply {
                moveTo(pt(390f, 650f).x, pt(390f, 650f).y)
                lineTo(pt(390f, 320f).x, pt(390f, 320f).y)
                lineTo(pt(450f, 285f).x, pt(450f, 285f).y)
                lineTo(pt(510f, 320f).x, pt(510f, 320f).y)
                lineTo(pt(510f, 650f).x, pt(510f, 650f).y)
            },
            color = strokeColor,
            style = lineStroke
        )
        wireLine(450f, 285f, 450f, 650f)
        wireLine(390f, 360f, 450f, 325f)
        wireLine(390f, 400f, 450f, 365f)
        wireLine(390f, 440f, 450f, 405f)
        wireLine(450f, 325f, 510f, 360f)
        wireLine(450f, 365f, 510f, 400f)
        wireLine(450f, 405f, 510f, 440f)

        // Smooth top and bottom vertical fade mask matching SVG linearGradient mask
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.15f to Color.White,
                0.70f to Color.White,
                0.95f to Color.Transparent,
                startY = offsetY,
                endY = offsetY + drawHeight
            ),
            topLeft = Offset(0f, offsetY),
            size = Size(size.width, drawHeight + 2f),
            blendMode = BlendMode.DstIn
        )
    }
}
