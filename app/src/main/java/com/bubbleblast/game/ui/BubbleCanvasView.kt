package com.bubbleblast.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GfxCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.bubbleblast.game.engine.BoardGeometry
import com.bubbleblast.game.engine.BubbleEngine
import com.bubbleblast.game.model.*
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun BubbleCanvasView(
    grid: List<GridBubble>,
    projectile: ActiveProjectile?,
    fallingBubbles: List<FallingBubble>,
    popParticles: List<PopParticle>,
    trailPoints: List<Offset>,
    recoilProgress: Float,
    impactCenter: Offset?,
    impactAge: Float,
    currentColor: BubbleColor,
    nextColor: BubbleColor,
    activePowerUp: PowerUpType?,
    aimAngle: Float,
    ceilingOffsetRows: Int,
    gridParity: Int = 0,
    slideOffsetRows: Float = 0f,
    perfectAimEnabled: Boolean,
    canShoot: Boolean,
    onBoardSizeChanged: (IntSize) -> Unit,
    onAimChange: (Float) -> Unit,
    onShoot: (Float) -> Unit,
    onSwap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var boardSize by remember { mutableStateOf(IntSize.Zero) }
    var isAiming by remember { mutableStateOf(false) }
    val ambientTransition = rememberInfiniteTransition(label = "winterAmbient")
    val ambientPhase by ambientTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winterAmbientPhase"
    )

    val latestCanShoot by rememberUpdatedState(canShoot)
    val latestCeilingOffset by rememberUpdatedState(ceilingOffsetRows)
    val latestOnAimChange by rememberUpdatedState(onAimChange)
    val latestOnShoot by rememberUpdatedState(onShoot)
    val latestOnSwap by rememberUpdatedState(onSwap)

    val geom = remember(boardSize, ceilingOffsetRows) {
        BubbleEngine.computeGeometry(
            width = boardSize.width.toFloat().coerceAtLeast(320f),
            height = boardSize.height.toFloat().coerceAtLeast(480f),
            ceilingOffsetRows = ceilingOffsetRows
        )
    }

    val trajectory = remember(grid, aimAngle, geom, perfectAimEnabled, gridParity) {
        BubbleEngine.computeAimTrajectory(
            angle = aimAngle,
            grid = grid,
            geom = geom,
            allowWallBounce = perfectAimEnabled,
            gridParity = gridParity
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                boardSize = size
                onBoardSizeChanged(size)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val curGeom = BubbleEngine.computeGeometry(
                        width = size.width.toFloat(),
                        height = size.height.toFloat(),
                        ceilingOffsetRows = latestCeilingOffset
                    )

                    val swapCenterX = curGeom.launcherX - curGeom.radius * 3.35f
                    val swapCenterY = curGeom.launcherY + curGeom.radius * 0.2f
                    val distToSwap = hypot(down.position.x - swapCenterX, down.position.y - swapCenterY)
                    if (distToSwap <= curGeom.radius * 1.9f) {
                        // Wait for release inside swap zone
                        var released = false
                        while (!released) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            change.consume()
                            if (!change.pressed) {
                                released = true
                                latestOnSwap()
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (!latestCanShoot) return@awaitEachGesture

                    fun updateAngleFrom(pos: Offset): Float? {
                        val dx = pos.x - curGeom.launcherX
                        val dy = pos.y - curGeom.launcherY
                        return if (dy < -14f) {
                            atan2(dy, dx).coerceIn((-PI + 0.16).toFloat(), -0.16f)
                        } else {
                            null
                        }
                    }

                    var lastAngle: Float? = updateAngleFrom(down.position)
                    if (lastAngle != null) {
                        isAiming = true
                        latestOnAimChange(lastAngle)
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        change.consume()
                        if (!change.pressed) {
                            isAiming = false
                            if (latestCanShoot && lastAngle != null) {
                                latestOnShoot(lastAngle)
                            }
                            break
                        }
                        val nextAngle = updateAngleFrom(change.position)
                        if (nextAngle != null) {
                            isAiming = true
                            lastAngle = nextAngle
                            latestOnAimChange(nextAngle)
                        }
                    }
                }
            }
    ) {
        if (boardSize.width <= 0 || boardSize.height <= 0) return@Canvas

        // Bright ocean-blue arena with a light beam rising from the launcher
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF0B1F6B), Color(0xFF123C9C), Color(0xFF0C2A7A))
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF67E8F9).copy(alpha = 0.50f),
                    Color(0xFF38BDF8).copy(alpha = 0.20f),
                    Color(0xFF38BDF8).copy(alpha = 0f)
                ),
                center = Offset(geom.launcherX, geom.launcherY),
                radius = geom.height * 0.78f
            ),
            radius = geom.height * 0.78f,
            center = Offset(geom.launcherX, geom.launcherY)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFEC4899).copy(alpha = 0.16f), Color(0xFFEC4899).copy(alpha = 0f)),
                center = Offset(geom.width * 0.85f, geom.height * 0.18f),
                radius = geom.width * 0.6f
            ),
            radius = geom.width * 0.6f,
            center = Offset(geom.width * 0.85f, geom.height * 0.18f)
        )
        // Soft bokeh bubbles floating in the background
        for (k in 0 until 14) {
            val bx = ((k * 61 + 17) % 100) / 100f * geom.width
            val baseBy = ((k * 37 + 43) % 100) / 100f * geom.height
            val by = (baseBy + ambientPhase * geom.height * (0.08f + (k % 3) * 0.025f)) % geom.height
            val br = geom.radius * (0.5f + (k % 4) * 0.35f)
            drawCircle(
                color = Color.White.copy(alpha = 0.05f + (k % 3) * 0.02f),
                radius = br,
                center = Offset(bx, by)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.12f),
                radius = br,
                center = Offset(bx, by),
                style = Stroke(width = 1.2f)
            )
        }

        // Deterministic starfield & glints
        for (s in 0 until 32) {
            val sx = ((s * 97 + 31) % 100) / 100f * geom.width
            val sy = ((s * 173 + 57) % 100) / 100f * geom.height
            val sr = if (s % 5 == 0) 2.2f else 1.2f
            drawCircle(
                color = Color.White.copy(alpha = if (s % 4 == 0) 0.55f else 0.24f),
                radius = sr,
                center = Offset(sx, sy)
            )
        }

        // Neon metallic playfield side rails + end nodes
        val railBottom = geom.launcherY - geom.radius
        drawLine(
            color = Color(0xFFA855F7).copy(alpha = 0.35f),
            start = Offset(geom.sidePad, geom.topMargin),
            end = Offset(geom.sidePad, railBottom),
            strokeWidth = 6f
        )
        drawLine(
            color = Color(0xFFE9D5FF).copy(alpha = 0.65f),
            start = Offset(geom.sidePad, geom.topMargin),
            end = Offset(geom.sidePad, railBottom),
            strokeWidth = 1.8f
        )
        drawLine(
            color = Color(0xFF38BDF8).copy(alpha = 0.35f),
            start = Offset(geom.width - geom.sidePad, geom.topMargin),
            end = Offset(geom.width - geom.sidePad, railBottom),
            strokeWidth = 6f
        )
        drawLine(
            color = Color(0xFFBAE6FD).copy(alpha = 0.65f),
            start = Offset(geom.width - geom.sidePad, geom.topMargin),
            end = Offset(geom.width - geom.sidePad, railBottom),
            strokeWidth = 1.8f
        )
        drawCircle(color = Color(0xFFC084FC), radius = 4.5f, center = Offset(geom.sidePad, railBottom))
        drawCircle(color = Color(0xFF67E8F9), radius = 4.5f, center = Offset(geom.width - geom.sidePad, railBottom))

        // Descending ceiling bar
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF4C1D95).copy(alpha = 0.85f), Color(0xFF7C3AED).copy(alpha = 0.28f))
            ),
            topLeft = Offset(geom.sidePad, 0f),
            size = Size(geom.width - geom.sidePad * 2f, geom.ceilingY)
        )
        drawLine(
            color = Color(0xFFD8B4FE).copy(alpha = 0.85f),
            start = Offset(geom.sidePad, geom.ceilingY),
            end = Offset(geom.width - geom.sidePad, geom.ceilingY),
            strokeWidth = 3.2f
        )

        // Danger line
        drawLine(
            color = Color(0xFFFB7185).copy(alpha = 0.68f),
            start = Offset(geom.sidePad, geom.dangerY),
            end = Offset(geom.width - geom.sidePad, geom.dangerY),
            strokeWidth = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
        )

        // Aiming guide trajectory (short sight normally; full wall bounce when Perfect Aim enabled)
        if (canShoot) {
            val pts = trajectory.points
            for (i in 0 until pts.size - 1) {
                val p1 = pts[i]
                val p2 = pts[i + 1]
                val frac = 1f - (i.toFloat() / maxOf(1, pts.size))
                drawLine(
                    color = (if (perfectAimEnabled) Color(0xFF67E8F9) else Color(0xFF1E293B)).copy(alpha = (0.86f * frac).coerceAtLeast(0.24f)),
                    start = p1,
                    end = p2,
                    strokeWidth = if (perfectAimEnabled) 4.2f else 3.2f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 12f), 0f)
                )
            }
            if (trajectory.snapCell != null) {
                val (sx, sy) = BubbleEngine.cellCenter(trajectory.snapCell.first, trajectory.snapCell.second, geom, gridParity)
                drawCircle(
                    color = (if (perfectAimEnabled) Color(0xFF67E8F9) else currentColor.core).copy(alpha = 0.32f),
                    radius = geom.radius * 0.94f,
                    center = Offset(sx, sy),
                    style = Stroke(width = if (perfectAimEnabled) 3f else 2f)
                )
            } else if (!isAiming && pts.size > 1) {
                for (i in 1..6) {
                    val d = i * geom.radius * 1.4f
                    drawCircle(
                        color = Color.White.copy(alpha = (0.55f - i * 0.07f).coerceAtLeast(0.12f)),
                        radius = 3.5f,
                        center = Offset(geom.launcherX + cos(aimAngle) * d, geom.launcherY + sin(aimAngle) * d)
                    )
                }
            }
        }

        // Grid bubbles with radial neighbor impact ripple wave & upper-layer swipe animation
        for (b in grid) {
            val (bx, by) = BubbleEngine.cellCenter(b.row, b.col, geom, gridParity, slideOffsetRows)
            if (by < geom.topMargin - geom.radius * 0.45f) continue
            var rx = 0f
            var ry = 0f
            if (impactCenter != null && impactAge < 0.45f) {
                val dx = bx - impactCenter.x
                val dy = by - impactCenter.y
                val dist = hypot(dx, dy)
                val maxDist = geom.radius * 5.2f
                if (dist in 1f..maxDist) {
                    val wave = (1f - dist / maxDist) * exp(-impactAge * 7.5f) * sin(impactAge * 32f - dist * 0.06f)
                    rx = (dx / dist) * wave * geom.radius * 0.35f
                    ry = (dy / dist) * wave * geom.radius * 0.35f
                }
            }
            drawStyledBubble(Offset(bx + rx, by + ry), geom.radius, b.color, b.kind, b.iceHp, b.altColor)
        }

        // Expanding impact shockwave ring
        if (impactCenter != null && impactAge < 0.42f) {
            val frac = (impactAge / 0.42f).coerceIn(0f, 1f)
            drawCircle(
                color = Color(0xFFE879F9).copy(alpha = (1f - frac) * 0.65f),
                radius = geom.radius * (0.8f + frac * 3.4f),
                center = impactCenter,
                style = Stroke(width = 4f * (1f - frac))
            )
        }

        // Falling disconnected bubbles
        for (fb in fallingBubbles) {
            drawStyledBubble(Offset(fb.x, fb.y), geom.radius * 0.94f, fb.color, fb.kind, 0)
        }

        // Projectile comet trail
        if (trailPoints.isNotEmpty()) {
            val total = trailPoints.size
            trailPoints.forEachIndexed { idx, pt ->
                val frac = (idx + 1).toFloat() / total.toFloat()
                val tColor = projectile?.powerUp?.accent ?: currentColor.core
                drawCircle(
                    color = tColor.copy(alpha = frac * 0.18f),
                    radius = geom.radius * (0.30f + 0.70f * frac),
                    center = pt
                )
                drawCircle(
                    color = tColor.copy(alpha = frac * 0.60f),
                    radius = geom.radius * (0.16f + 0.34f * frac),
                    center = pt
                )
            }
        }

        // Pop burst particles
        for (p in popParticles) {
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val pr = p.radius * (0.5f + 0.5f * alpha)
            drawCircle(color = p.color.copy(alpha = alpha * 0.28f), radius = pr * 2.4f, center = Offset(p.x, p.y))
            drawCircle(color = p.color.copy(alpha = alpha), radius = pr, center = Offset(p.x, p.y))
            drawCircle(color = Color.White.copy(alpha = alpha * 0.85f), radius = pr * 0.45f, center = Offset(p.x, p.y))
        }

        // Rotating 3D-Styled Open-Breech Dual-Rail Magnetic Cannon Turret
        val recoilShift = recoilProgress * geom.radius * 0.58f
        val aimDeg = (aimAngle * 180.0 / PI + 90.0).toFloat()

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1E1B4B), Color(0xFF0F172A)),
                center = Offset(geom.launcherX, geom.launcherY),
                radius = geom.radius * 1.65f
            ),
            radius = geom.radius * 1.62f,
            center = Offset(geom.launcherX, geom.launcherY)
        )
        drawCircle(
            color = Color(0xFF8B5CF6).copy(alpha = 0.72f),
            radius = geom.radius * 1.62f,
            center = Offset(geom.launcherX, geom.launcherY),
            style = Stroke(width = 3f)
        )

        withTransform({
            rotate(degrees = aimDeg, pivot = Offset(geom.launcherX, geom.launcherY))
            translate(top = recoilShift)
        }) {
            val r = geom.radius
            // Rear breech energy piston
            drawRoundRect(
                color = Color(0xFF1E1B4B),
                topLeft = Offset(geom.launcherX - r * 0.7f, geom.launcherY + r * 0.55f),
                size = Size(r * 1.4f, r * 0.95f),
                cornerRadius = CornerRadius(r * 0.3f, r * 0.3f)
            )
            // Open central firing channel (ball sits clearly inside & shoots out between rails)
            drawRoundRect(
                color = Color(0xFF09061A).copy(alpha = 0.92f),
                topLeft = Offset(geom.launcherX - r * 0.92f, geom.launcherY - r * 2.45f),
                size = Size(r * 1.84f, r * 2.9f),
                cornerRadius = CornerRadius(r * 0.4f, r * 0.4f)
            )
            // Left & right parallel magnetic accelerator rails
            val railBrush = Brush.verticalGradient(
                colors = listOf(Color(0xFF38BDF8), Color(0xFF8B5CF6), Color(0xFF312E81)),
                startY = geom.launcherY - r * 2.55f,
                endY = geom.launcherY + r * 0.25f
            )
            drawRoundRect(
                brush = railBrush,
                topLeft = Offset(geom.launcherX - r * 1.32f, geom.launcherY - r * 2.55f),
                size = Size(r * 0.4f, r * 2.75f),
                cornerRadius = CornerRadius(r * 0.2f, r * 0.2f)
            )
            drawRoundRect(
                brush = railBrush,
                topLeft = Offset(geom.launcherX + r * 0.92f, geom.launcherY - r * 2.55f),
                size = Size(r * 0.4f, r * 2.75f),
                cornerRadius = CornerRadius(r * 0.2f, r * 0.2f)
            )
            // Hollow flared front muzzle ring bars
            drawLine(
                color = if (perfectAimEnabled) Color(0xFF38BDF8) else Color(0xFFA78BFA),
                start = Offset(geom.launcherX - r * 1.42f, geom.launcherY - r * 2.45f),
                end = Offset(geom.launcherX + r * 1.42f, geom.launcherY - r * 2.45f),
                strokeWidth = r * 0.24f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFE0F2FE),
                start = Offset(geom.launcherX - r * 1.18f, geom.launcherY - r * 2.62f),
                end = Offset(geom.launcherX + r * 1.18f, geom.launcherY - r * 2.62f),
                strokeWidth = r * 0.1f,
                cap = StrokeCap.Round
            )
        }

        // Next bubble swap orb (bottom-left of launcher)
        val swapCenter = Offset(geom.launcherX - geom.radius * 3.35f, geom.launcherY + geom.radius * 0.2f)
        drawCircle(
            color = Color(0xFF312E81).copy(alpha = 0.72f),
            radius = geom.radius * 1.05f,
            center = swapCenter
        )
        drawCircle(
            color = Color(0xFFC084FC).copy(alpha = 0.45f),
            radius = geom.radius * 1.05f,
            center = swapCenter,
            style = Stroke(width = 2f)
        )
        drawStyledBubble(swapCenter, geom.radius * 0.68f, nextColor, BubbleKind.NORMAL, 0)

        // Active power-up or current launcher bubble (with velocity squash & stretch when thrown)
        if (projectile == null) {
            if (activePowerUp != null && activePowerUp != PowerUpType.EXTRA_SHOTS) {
                drawPowerUpOrb(Offset(geom.launcherX, geom.launcherY), geom.radius, activePowerUp)
            } else {
                drawStyledBubble(Offset(geom.launcherX, geom.launcherY), geom.radius, currentColor, BubbleKind.NORMAL, 0)
            }
        } else {
            val flyDeg = (atan2(projectile.vy, projectile.vx) * 180.0 / PI).toFloat()
            withTransform({
                rotate(degrees = flyDeg, pivot = Offset(projectile.x, projectile.y))
                scale(scaleX = 1.16f, scaleY = 0.88f, pivot = Offset(projectile.x, projectile.y))
            }) {
                if (projectile.powerUp != null && projectile.powerUp != PowerUpType.EXTRA_SHOTS) {
                    drawPowerUpOrb(Offset(projectile.x, projectile.y), geom.radius, projectile.powerUp)
                } else {
                    drawStyledBubble(Offset(projectile.x, projectile.y), geom.radius, projectile.color, BubbleKind.NORMAL, 0)
                }
            }
        }
    }
}

private fun DrawScope.drawPowerUpOrb(center: Offset, radius: Float, powerUp: PowerUpType) {
    drawCircle(
        color = powerUp.accent.copy(alpha = 0.45f),
        radius = radius * 1.32f,
        center = center
    )
    val brush = when (powerUp) {
        PowerUpType.RAINBOW -> Brush.sweepGradient(
            colors = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Magenta, Color.Red),
            center = center
        )
        PowerUpType.BOMB -> Brush.radialGradient(
            colors = listOf(Color(0xFFFDA4AF), Color(0xFF3F3F46), Color(0xFF09090B)),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
            radius = radius * 1.3f
        )
        PowerUpType.LIGHTNING -> Brush.radialGradient(
            colors = listOf(Color.White, Color(0xFF38BDF8), Color(0xFF0369A1)),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
            radius = radius * 1.3f
        )
        PowerUpType.FIRE -> Brush.radialGradient(
            colors = listOf(Color(0xFFFEF08A), Color(0xFFF97316), Color(0xFF9A3412)),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
            radius = radius * 1.3f
        )
        PowerUpType.EXTRA_SHOTS -> Brush.radialGradient(
            colors = listOf(Color.White, Color(0xFF34D399), Color(0xFF047857)),
            center = center,
            radius = radius * 1.2f
        )
    }
    drawCircle(brush = brush, radius = radius - 0.8f, center = center)
    drawCircle(
        color = Color.White.copy(alpha = 0.52f),
        radius = radius - 1.2f,
        center = center,
        style = Stroke(width = 1.6f)
    )
    drawBubbleGloss(center, radius)
}

private fun DrawScope.drawStyledBubble(
    center: Offset,
    radius: Float,
    color: BubbleColor,
    kind: BubbleKind,
    iceHp: Int,
    altColor: BubbleColor? = null
) {
    if (kind == BubbleKind.STONE || kind == BubbleKind.BLACKHOLE) {
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = radius * 1.02f,
            center = Offset(center.x + radius * 0.10f, center.y + radius * 0.20f)
        )
    }

    if (kind == BubbleKind.STONE) {
        val stoneBrush = Brush.radialGradient(
            colors = listOf(Color(0xFFE2E8F0), Color(0xFF64748B), Color(0xFF1E293B)),
            center = Offset(center.x - radius * 0.35f, center.y - radius * 0.35f),
            radius = radius * 1.3f
        )
        drawCircle(brush = stoneBrush, radius = radius - 0.8f, center = center)
        drawCircle(
            color = Color(0xFF94A3B8),
            radius = radius - 1.6f,
            center = center,
            style = Stroke(width = 2.4f)
        )
        drawCircle(
            color = Color(0xFFCBD5E1),
            radius = 2f,
            center = Offset(center.x - radius * 0.42f, center.y - radius * 0.42f)
        )
        drawCircle(
            color = Color(0xFFCBD5E1),
            radius = 2f,
            center = Offset(center.x + radius * 0.42f, center.y + radius * 0.42f)
        )
        return
    }

    if (kind == BubbleKind.BLACKHOLE) {
        val voidBrush = Brush.radialGradient(
            colors = listOf(Color(0xFF020008), Color(0xFF1E0B3B), Color(0xFF6B21A8)),
            center = center,
            radius = radius * 1.02f
        )
        drawCircle(brush = voidBrush, radius = radius - 0.8f, center = center)
        drawCircle(
            color = Color(0xFFC084FC),
            radius = radius - 1.4f,
            center = center,
            style = Stroke(width = 2.6f)
        )
        drawCircle(
            color = Color(0xFF38BDF8).copy(alpha = 0.72f),
            radius = radius * 0.68f,
            center = center,
            style = Stroke(width = 1.6f)
        )
        // Absorption dots (0 or 1 of 2 balls absorbed)
        val dotColor = if (iceHp >= 1) Color(0xFFF472B6) else Color(0xFFE9D5FF).copy(alpha = 0.45f)
        drawCircle(
            color = if (iceHp >= 1) Color(0xFFF472B6) else Color.White.copy(alpha = 0.25f),
            radius = radius * 0.16f,
            center = Offset(center.x - radius * 0.22f, center.y)
        )
        drawCircle(
            color = dotColor.copy(alpha = 0.35f),
            radius = radius * 0.16f,
            center = Offset(center.x + radius * 0.22f, center.y),
            style = Stroke(width = 1.5f)
        )
        return
    }

    // Glossy candy-glass bubble (pre-rendered sprite, so many bubbles stay smooth)
    if (kind == BubbleKind.DOUBLE && altColor != null) {
        drawBubbleBody(center, radius, color)
        val altBrush = Brush.radialGradient(
            colors = listOf(altColor.core, altColor.mid, altColor.dark),
            center = Offset(center.x + radius * 0.2f, center.y + radius * 0.2f),
            radius = radius * 1.15f
        )
        drawArc(
            brush = altBrush,
            startAngle = -45f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(center.x - (radius - 0.8f), center.y - (radius - 0.8f)),
            size = Size((radius - 0.8f) * 2f, (radius - 0.8f) * 2f)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.82f),
            start = Offset(center.x - radius * 0.68f, center.y + radius * 0.68f),
            end = Offset(center.x + radius * 0.68f, center.y - radius * 0.68f),
            strokeWidth = 2.2f,
            cap = StrokeCap.Round
        )
        drawFruitEmblem(
            center = Offset(center.x - radius * 0.24f, center.y - radius * 0.24f),
            size = radius * 0.44f,
            color = color,
            alpha = 0.78f
        )
        drawFruitEmblem(
            center = Offset(center.x + radius * 0.24f, center.y + radius * 0.24f),
            size = radius * 0.42f,
            color = altColor,
            alpha = 0.78f
        )
        drawBubbleGloss(center, radius)
    } else {
        val withEmblem = kind != BubbleKind.STAR && kind != BubbleKind.NITRO
        val sprite = bubbleSprite(color, radius, withEmblem)
        drawImage(
            image = sprite,
            topLeft = Offset(center.x - sprite.width / 2f, center.y - sprite.height / 2f)
        )
    }

    when (kind) {
        BubbleKind.ICE -> {
            drawCircle(
                color = Color(0xFFBAE6FD).copy(alpha = if (iceHp > 1) 0.78f else 0.48f),
                radius = radius - 1.5f,
                center = center,
                style = Stroke(width = if (iceHp > 1) 4.2f else 2.5f)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(center.x - radius * 0.42f, center.y - radius * 0.14f),
                end = Offset(center.x + radius * 0.38f, center.y + radius * 0.26f),
                strokeWidth = 2.2f
            )
        }
        BubbleKind.STAR -> {
            val starPath = Path()
            val outer = radius * 0.58f
            val inner = radius * 0.26f
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) outer else inner
                val a = (-PI / 2.0) + i * (PI / 5.0)
                val sx = center.x + (cos(a) * r).toFloat()
                val sy = center.y + (sin(a) * r).toFloat()
                if (i == 0) starPath.moveTo(sx, sy) else starPath.lineTo(sx, sy)
            }
            starPath.close()
            drawPath(starPath, color = Color(0xFFFEF08A))
            drawPath(starPath, color = Color(0xFFD97706), style = Stroke(width = 2.2f, join = StrokeJoin.Round))
        }
        BubbleKind.NITRO -> {
            drawCircle(
                color = Color(0xFFFDE047),
                radius = radius * 0.64f,
                center = center,
                style = Stroke(width = 2.6f)
            )
            drawCircle(
                color = Color(0xFFEF4444),
                radius = radius * 0.26f,
                center = center
            )
        }
        BubbleKind.LOCKED -> {
            drawCircle(
                color = Color(0xFFE2E8F0),
                radius = radius - 1.8f,
                center = center,
                style = Stroke(width = 3f)
            )
            drawLine(
                color = Color(0xFF1E293B),
                start = Offset(center.x - radius * 0.5f, center.y - radius * 0.5f),
                end = Offset(center.x + radius * 0.5f, center.y + radius * 0.5f),
                strokeWidth = 3f
            )
            drawLine(
                color = Color(0xFF1E293B),
                start = Offset(center.x + radius * 0.5f, center.y - radius * 0.5f),
                end = Offset(center.x - radius * 0.5f, center.y + radius * 0.5f),
                strokeWidth = 3f
            )
        }
        BubbleKind.CHAMELEON -> {
            drawCircle(
                color = altColor?.core ?: Color.White,
                radius = radius - 2f,
                center = center,
                style = Stroke(width = 3.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
            )
        }
        BubbleKind.FLYING -> {
            val leftWing = Path().apply {
                moveTo(center.x - radius * 0.72f, center.y - radius * 0.08f)
                quadraticTo(center.x - radius * 1.48f, center.y - radius * 0.78f, center.x - radius * 1.24f, center.y + radius * 0.2f)
                close()
            }
            val rightWing = Path().apply {
                moveTo(center.x + radius * 0.72f, center.y - radius * 0.08f)
                quadraticTo(center.x + radius * 1.48f, center.y - radius * 0.78f, center.x + radius * 1.24f, center.y + radius * 0.2f)
                close()
            }
            drawPath(leftWing, color = Color(0xFFE0F2FE).copy(alpha = 0.88f))
            drawPath(rightWing, color = Color(0xFFE0F2FE).copy(alpha = 0.88f))
        }
        BubbleKind.BOSS_CORE -> {
            drawCircle(
                color = Color(0xFFFACC15),
                radius = radius + 1f,
                center = center,
                style = Stroke(width = 3.5f)
            )
            drawCircle(
                color = Color(0xFFFEF08A),
                radius = radius * 0.36f,
                center = center
            )
            for (h in 0 until iceHp.coerceIn(1, 4)) {
                val px = center.x + (h - (iceHp - 1) / 2f) * (radius * 0.34f)
                drawCircle(
                    color = Color.White,
                    radius = 2.4f,
                    center = Offset(px, center.y + radius * 0.56f)
                )
            }
        }
        else -> Unit
    }
}

/** Menu / level road ke liye glossy bubble (fruit emblem ke bina). */
internal fun DrawScope.drawMenuBubble(center: Offset, radius: Float, color: BubbleColor) {
    val sprite = bubbleSprite(color, radius, false)
    drawImage(
        image = sprite,
        topLeft = Offset(center.x - sprite.width / 2f, center.y - sprite.height / 2f)
    )
}

private data class BubbleSpriteKey(val color: BubbleColor, val r10: Int, val emblem: Boolean)

private val bubbleSprites = HashMap<BubbleSpriteKey, ImageBitmap>()

/** Ek baar draw karke cache karta hai; baad mein har bubble sirf ek fast image draw hoti hai. */
private fun DrawScope.bubbleSprite(color: BubbleColor, radius: Float, emblem: Boolean): ImageBitmap {
    val r10 = (radius * 10f).roundToInt()
    val key = BubbleSpriteKey(color, r10, emblem)
    bubbleSprites[key]?.let { return it }
    if (bubbleSprites.size > 160) bubbleSprites.clear()

    val r = r10 / 10f
    val side = ceil(r * 3f).toInt().coerceAtLeast(8)
    val bmp = ImageBitmap(side, side)
    val c = side / 2f
    CanvasDrawScope().draw(this, layoutDirection, GfxCanvas(bmp), Size(side.toFloat(), side.toFloat())) {
        val ctr = Offset(c, c)
        drawBubbleBody(ctr, r, color)
        if (emblem) {
            drawFruitEmblem(Offset(c, c + r * 0.02f), r * 0.80f, color, 0.80f)
        }
        drawBubbleGloss(ctr, r)
    }
    bubbleSprites[key] = bmp
    return bmp
}

/** Glow + soft shadow + rich colored glass body + rim light + bottom caustic glow. */
private fun DrawScope.drawBubbleBody(center: Offset, radius: Float, color: BubbleColor) {
    val body = radius - 0.8f
    val clear = color.core.copy(alpha = 0f)

    // Colored halo just outside the bubble
    drawCircle(
        brush = Brush.radialGradient(
            0f to clear,
            0.70f to clear,
            0.80f to color.mid.copy(alpha = 0.38f),
            1f to color.mid.copy(alpha = 0f),
            center = center,
            radius = radius * 1.32f
        ),
        radius = radius * 1.32f,
        center = center
    )
    // Soft drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.26f),
        radius = radius * 1.0f,
        center = Offset(center.x + radius * 0.10f, center.y + radius * 0.20f)
    )
    // Main glass body (bright center, saturated middle, deep edge)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.core,
            0.50f to color.mid,
            1f to color.dark,
            center = Offset(center.x - radius * 0.30f, center.y - radius * 0.32f),
            radius = radius * 1.30f
        ),
        radius = body,
        center = center
    )
    // Bright rim light, like real soap bubbles
    drawCircle(
        brush = Brush.radialGradient(
            0f to clear,
            0.72f to clear,
            0.95f to color.core.copy(alpha = 0.55f),
            1f to Color.White.copy(alpha = 0.40f),
            center = center,
            radius = body
        ),
        radius = body,
        center = center
    )
    // Bounce light glowing from the bottom-right inside the bubble
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.core.copy(alpha = 0.50f),
            1f to color.core.copy(alpha = 0f),
            center = Offset(center.x + radius * 0.16f, center.y + radius * 0.46f),
            radius = radius * 0.62f
        ),
        radius = body,
        center = center
    )
}

/** Window-style glossy highlight + sparkles on top of a bubble. */
private fun DrawScope.drawBubbleGloss(center: Offset, radius: Float) {
    withTransform({ rotate(degrees = -40f, pivot = center) }) {
        drawOval(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.95f),
                1f to Color.White.copy(alpha = 0.10f),
                startY = center.y - radius * 0.80f,
                endY = center.y - radius * 0.40f
            ),
            topLeft = Offset(center.x - radius * 0.34f, center.y - radius * 0.80f),
            size = Size(radius * 0.68f, radius * 0.40f)
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.60f),
        radius = radius * 0.07f,
        center = Offset(center.x + radius * 0.42f, center.y + radius * 0.34f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.38f),
        radius = (radius * 0.04f).coerceAtLeast(0.8f),
        center = Offset(center.x + radius * 0.30f, center.y + radius * 0.50f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.34f),
        radius = radius - 1.2f,
        center = center,
        style = Stroke(width = (radius * 0.05f).coerceAtLeast(1.2f))
    )
}

private fun DrawScope.drawFruitEmblem(
    center: Offset,
    size: Float,
    color: BubbleColor,
    alpha: Float = 0.72f
) {
    val outline = Color(0xFF060212).copy(alpha = 0.88f)
    val lw = (size * 0.13f).coerceAtLeast(1.5f)

    when (color) {
        BubbleColor.RED -> {
            // Shaded Ruby Apple + leaf + glint
            val apple = Path().apply {
                moveTo(center.x, center.y - size * 0.38f)
                cubicTo(center.x + size * 0.55f, center.y - size * 0.68f, center.x + size * 0.85f, center.y - size * 0.05f, center.x + size * 0.52f, center.y + size * 0.56f)
                cubicTo(center.x + size * 0.32f, center.y + size * 0.84f, center.x + size * 0.08f, center.y + size * 0.76f, center.x, center.y + size * 0.66f)
                cubicTo(center.x - size * 0.08f, center.y + size * 0.76f, center.x - size * 0.32f, center.y + size * 0.84f, center.x - size * 0.52f, center.y + size * 0.56f)
                cubicTo(center.x - size * 0.85f, center.y - size * 0.05f, center.x - size * 0.55f, center.y - size * 0.68f, center.x, center.y - size * 0.38f)
                close()
            }
            val appleBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFFCA5A5).copy(alpha = alpha), Color(0xFFEF4444).copy(alpha = alpha), Color(0xFF991B1B).copy(alpha = alpha)),
                center = Offset(center.x - size * 0.2f, center.y - size * 0.2f),
                radius = size * 0.9f
            )
            drawPath(apple, brush = appleBrush)
            drawPath(apple, color = outline, style = Stroke(width = lw, join = StrokeJoin.Round))
            drawLine(
                color = Color(0xFF78350F).copy(alpha = minOf(1f, alpha + 0.18f)),
                start = Offset(center.x, center.y - size * 0.38f),
                end = Offset(center.x + size * 0.16f, center.y - size * 0.76f),
                strokeWidth = lw * 1.1f,
                cap = StrokeCap.Round
            )
            val leaf = Path().apply {
                moveTo(center.x + size * 0.05f, center.y - size * 0.56f)
                quadraticTo(center.x + size * 0.5f, center.y - size * 0.88f, center.x + size * 0.62f, center.y - size * 0.45f)
                quadraticTo(center.x + size * 0.32f, center.y - size * 0.38f, center.x + size * 0.05f, center.y - size * 0.56f)
                close()
            }
            drawPath(leaf, color = Color(0xFF4ADE80).copy(alpha = alpha))
            drawPath(leaf, color = outline, style = Stroke(width = lw * 0.7f, join = StrokeJoin.Round))
            drawCircle(color = Color.White.copy(alpha = alpha * 0.75f), radius = size * 0.1f, center = Offset(center.x - size * 0.24f, center.y - size * 0.12f))
        }
        BubbleColor.BLUE -> {
            // Sculpted Blueberry with crown & highlight
            val bCenter = Offset(center.x, center.y + size * 0.08f)
            val berryBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFBAE6FD).copy(alpha = alpha), Color(0xFF60A5FA).copy(alpha = alpha), Color(0xFF1D4ED8).copy(alpha = alpha)),
                center = Offset(center.x - size * 0.22f, center.y - size * 0.12f),
                radius = size * 0.75f
            )
            drawCircle(brush = berryBrush, radius = size * 0.62f, center = bCenter)
            drawCircle(color = outline, radius = size * 0.62f, center = bCenter, style = Stroke(width = lw))
            val crown = Path().apply {
                moveTo(center.x - size * 0.28f, center.y - size * 0.44f)
                lineTo(center.x - size * 0.1f, center.y - size * 0.68f)
                lineTo(center.x, center.y - size * 0.52f)
                lineTo(center.x + size * 0.14f, center.y - size * 0.68f)
                lineTo(center.x + size * 0.3f, center.y - size * 0.44f)
                close()
            }
            drawPath(crown, color = Color(0xFFE0F2FE).copy(alpha = alpha))
            drawPath(crown, color = outline, style = Stroke(width = lw * 0.7f, join = StrokeJoin.Round))
            drawCircle(color = Color.White.copy(alpha = alpha * 0.85f), radius = size * 0.13f, center = Offset(center.x - size * 0.22f, center.y - size * 0.04f))
        }
        BubbleColor.GREEN -> {
            // crisp Juicy Watermelon Slice
            drawArc(
                color = Color(0xFF15803D).copy(alpha = alpha),
                startAngle = 10f,
                sweepAngle = 160f,
                useCenter = true,
                topLeft = Offset(center.x - size * 0.74f, center.y - size * 0.62f),
                size = Size(size * 1.48f, size * 1.24f)
            )
            drawArc(
                color = Color(0xFFDCFCE7).copy(alpha = alpha),
                startAngle = 12f,
                sweepAngle = 156f,
                useCenter = true,
                topLeft = Offset(center.x - size * 0.64f, center.y - size * 0.52f),
                size = Size(size * 1.28f, size * 1.06f)
            )
            drawArc(
                color = Color(0xFFF43F5E).copy(alpha = alpha),
                startAngle = 14f,
                sweepAngle = 152f,
                useCenter = true,
                topLeft = Offset(center.x - size * 0.54f, center.y - size * 0.44f),
                size = Size(size * 1.08f, size * 0.9f)
            )
            for ((sx, sy) in listOf(-0.24f to 0.06f, 0f to 0.16f, 0.24f to 0.06f)) {
                drawCircle(color = outline, radius = size * 0.06f, center = Offset(center.x + size * sx, center.y + size * sy))
            }
        }
        BubbleColor.YELLOW -> {
            // Shaded Golden Banana + stem
            val banana = Path().apply {
                moveTo(center.x - size * 0.62f, center.y - size * 0.18f)
                quadraticTo(center.x - size * 0.04f, center.y + size * 0.84f, center.x + size * 0.64f, center.y - size * 0.30f)
                quadraticTo(center.x + size * 0.10f, center.y + size * 0.34f, center.x - size * 0.48f, center.y - size * 0.34f)
                close()
            }
            val banBrush = Brush.linearGradient(
                colors = listOf(Color(0xFFFEF08A).copy(alpha = alpha), Color(0xFFFACC15).copy(alpha = alpha), Color(0xFFCA8A04).copy(alpha = alpha)),
                start = Offset(center.x - size * 0.6f, center.y - size * 0.2f),
                end = Offset(center.x + size * 0.6f, center.y + size * 0.4f)
            )
            drawPath(banana, brush = banBrush)
            drawPath(banana, color = outline, style = Stroke(width = lw, join = StrokeJoin.Round))
            drawCircle(color = Color(0xFF78350F).copy(alpha = minOf(1f, alpha + 0.2f)), radius = size * 0.1f, center = Offset(center.x + size * 0.64f, center.y - size * 0.3f))
        }
        BubbleColor.PURPLE -> {
            // Plump Imperial Grape Bunch + leaf
            drawLine(
                color = Color(0xFF78350F).copy(alpha = minOf(1f, alpha + 0.2f)),
                start = Offset(center.x, center.y - size * 0.34f),
                end = Offset(center.x, center.y - size * 0.7f),
                strokeWidth = lw * 1.1f,
                cap = StrokeCap.Round
            )
            val berries = listOf(
                -0.32f to -0.18f, 0f to -0.2f, 0.32f to -0.18f,
                -0.18f to 0.14f, 0.18f to 0.14f, 0f to 0.44f
            )
            for ((bx, by) in berries) {
                val p = Offset(center.x + size * bx, center.y + size * by)
                drawCircle(color = Color(0xFFC084FC).copy(alpha = alpha), radius = size * 0.24f, center = p)
                drawCircle(color = outline, radius = size * 0.24f, center = p, style = Stroke(width = lw * 0.85f))
                drawCircle(color = Color.White.copy(alpha = alpha * 0.7f), radius = size * 0.06f, center = Offset(p.x - size * 0.08f, p.y - size * 0.08f))
            }
        }
        BubbleColor.PINK -> {
            // Detailed Strawberry + leaves + seeds
            val berry = Path().apply {
                moveTo(center.x, center.y + size * 0.7f)
                cubicTo(center.x + size * 0.7f, center.y + size * 0.24f, center.x + size * 0.66f, center.y - size * 0.36f, center.x, center.y - size * 0.36f)
                cubicTo(center.x - size * 0.66f, center.y - size * 0.36f, center.x - size * 0.7f, center.y + size * 0.24f, center.x, center.y + size * 0.7f)
                close()
            }
            val strawBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFFBCFE8).copy(alpha = alpha), Color(0xFFF43F5E).copy(alpha = alpha), Color(0xFF9D174D).copy(alpha = alpha)),
                center = Offset(center.x - size * 0.18f, center.y - size * 0.14f),
                radius = size * 0.85f
            )
            drawPath(berry, brush = strawBrush)
            drawPath(berry, color = outline, style = Stroke(width = lw, join = StrokeJoin.Round))
            val crown = Path().apply {
                moveTo(center.x - size * 0.42f, center.y - size * 0.34f)
                lineTo(center.x - size * 0.16f, center.y - size * 0.6f)
                lineTo(center.x, center.y - size * 0.42f)
                lineTo(center.x + size * 0.16f, center.y - size * 0.6f)
                lineTo(center.x + size * 0.42f, center.y - size * 0.34f)
                close()
            }
            drawPath(crown, color = Color(0xFF4ADE80).copy(alpha = alpha))
            drawPath(crown, color = outline, style = Stroke(width = lw * 0.7f, join = StrokeJoin.Round))
            for ((sx, sy) in listOf(-0.22f to -0.04f, 0.22f to -0.04f, 0f to 0.14f, -0.14f to 0.34f, 0.14f to 0.34f)) {
                drawCircle(color = Color(0xFFFEF08A).copy(alpha = alpha), radius = size * 0.055f, center = Offset(center.x + size * sx, center.y + size * sy))
            }
        }
    }
}
