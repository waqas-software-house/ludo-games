package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen cinematic 3D studio backdrop supporting Dark & Light themes
 * with overhead spotlight glow and radial depth falloff.
 */
@Composable
fun CinematicStudioStage(
    accentColor: Color,
    is3DActive: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ext = LocalArcadeExtendedColors.current
    val bgTop = ext.stageTop
    val bgMid = MaterialTheme.colorScheme.background
    val bgBot = ext.stageBottom
    val glowAlpha = if (ext.isDark) 0.22f else 0.14f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(bgTop, bgMid, bgBot)
                )
            )
            .drawBehind {
                if (is3DActive) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = glowAlpha),
                                accentColor.copy(alpha = glowAlpha * 0.25f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.34f),
                            radius = size.maxDimension * 0.58f
                        ),
                        radius = size.maxDimension * 0.58f,
                        center = Offset(size.width * 0.5f, size.height * 0.34f)
                    )
                }
            },
        content = content
    )
}

object Board3DProjector {
    private val PITCH_RAD = Math.toRadians(42.0)
    private val COS_P = cos(PITCH_RAD).toFloat()
    private val SIN_P = sin(PITCH_RAD).toFloat()
    private const val CAM_DIST = 2.02f
    private const val SCALE_3D = 0.77f
    private const val CENTER_Y_FRAC = 0.52f

    data class ProjectedPoint(
        val offset: Offset,
        val scale: Float,
        val depth: Float
    )

    fun project(
        nx: Float,
        ny: Float,
        height: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        is3D: Boolean
    ): ProjectedPoint {
        if (!is3D) {
            return ProjectedPoint(
                offset = Offset(nx * canvasWidth, ny * canvasHeight),
                scale = 1f,
                depth = ny
            )
        }
        val xRel = nx - 0.5f
        val yRel = ny - 0.5f
        val z = (CAM_DIST - yRel * SIN_P).coerceAtLeast(0.5f)
        val persp = CAM_DIST / z
        val span = canvasWidth * SCALE_3D
        val sx = canvasWidth * 0.5f + xRel * span * persp
        val sy = canvasHeight * CENTER_Y_FRAC + (yRel * COS_P - height * SIN_P) * span * persp
        return ProjectedPoint(
            offset = Offset(sx, sy),
            scale = persp * SCALE_3D,
            depth = z
        )
    }

    fun quadPath(p0: Offset, p1: Offset, p2: Offset, p3: Offset): Path = Path().apply {
        moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); close()
    }
}
