package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun QuizWatermarkBackground(
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val watermarkAlpha = if (isDark) 0.15f else 0.20f

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_quiz_emblem),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 520.dp)
                .aspectRatio(1536f / 1896f)
                .alpha(watermarkAlpha)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (size.width > 0f && size.height > 0f) {
                        withTransform({
                            scale(
                                scaleX = 1f,
                                scaleY = size.height / size.width,
                                pivot = center
                            )
                        }) {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black,
                                        0.68f to Color.Black,
                                        0.92f to Color.Black.copy(alpha = 0.45f),
                                        1.0f to Color.Transparent
                                    ),
                                    center = center,
                                    radius = size.width * 0.52f
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        }
                    }
                }
        )
    }
}
