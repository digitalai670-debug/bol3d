package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.model.AvatarStyle
import com.example.model.CallPhase
import com.example.model.VisemeState
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Interactive 3D-shaded articulated avatar rendered at 60fps in Jetpack Compose Canvas.
 * Supports real-time phoneme lip-sync, natural blinking, eyebrow emotion, breathing,
 * reactive acoustic halo rings, and touch drag-to-orbit pseudo-3D parallax.
 */
@Composable
fun Avatar3DView(
    avatarStyle: AvatarStyle,
    visemeState: VisemeState,
    callPhase: CallPhase,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "avatar_idle")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "breath",
    )
    val idlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "idle_sway",
    )
    val ringPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring_pulse",
    )

    // Natural randomized blinking loop
    var blinkTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2400L, 5200L))
            blinkTarget = 1f
            delay(130L)
            blinkTarget = 0f
            if (Random.nextFloat() < 0.22f) {
                delay(180L)
                blinkTarget = 1f
                delay(110L)
                blinkTarget = 0f
            }
        }
    }
    val blink by animateFloatAsState(
        targetValue = blinkTarget,
        animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
        label = "blink",
    )

    // Drag-to-orbit interactive parallax
    var dragYaw by remember { mutableFloatStateOf(0f) }
    var dragPitch by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val smoothYaw by animateFloatAsState(
        targetValue = if (isDragging) dragYaw else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "yaw",
    )
    val smoothPitch by animateFloatAsState(
        targetValue = if (isDragging) dragPitch else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "pitch",
    )
    val smoothOpen by animateFloatAsState(
        targetValue = visemeState.mouthOpen,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "mouth_open",
    )
    val smoothWidth by animateFloatAsState(
        targetValue = visemeState.mouthWidth,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "mouth_width",
    )
    val smoothRound by animateFloatAsState(
        targetValue = visemeState.lipRound,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium),
        label = "lip_round",
    )
    val smoothLevel by animateFloatAsState(
        targetValue = visemeState.audioLevel,
        animationSpec = tween(durationMillis = 90),
        label = "audio_level",
    )

    val rimColor = when (callPhase) {
        CallPhase.LISTENING -> LiveEmerald
        CallPhase.TRANSLATING -> ElectricVioletBright
        CallPhase.SPEAKING -> if (avatarStyle == AvatarStyle.MALE) ElectricCyan else ElectricVioletBright
        CallPhase.MUTED -> Color(0xFF475569)
        else -> if (avatarStyle == AvatarStyle.MALE) ElectricCyan else ElectricViolet
    }
    val secondaryRim = if (avatarStyle == AvatarStyle.MALE) ElectricViolet else ElectricCyan

    Box(
        modifier = modifier
            .semantics {
                contentDescription = "${avatarStyle.displayName} interactive 3D avatar, ${callPhase.name.lowercase()}"
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        isDragging = false
                        dragYaw = 0f
                        dragPitch = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragYaw = 0f
                        dragPitch = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragYaw = (dragYaw + dragAmount.x / 260f).coerceIn(-0.85f, 0.85f)
                        dragPitch = (dragPitch + dragAmount.y / 320f).coerceIn(-0.6f, 0.6f)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = min(size.width, size.height)
            val cx = size.width / 2f
            val cy = size.height * 0.49f
            val r = minDim * 0.31f

            // Subtle natural head sway + drag-to-orbit + speech nod
            val nod = if (callPhase == CallPhase.SPEAKING) sin(idlePhase * 7f) * 0.06f * smoothLevel else 0f
            val yaw = smoothYaw + sin(idlePhase) * 0.09f
            val pitch = smoothPitch + cos(idlePhase * 0.8f) * 0.05f + nod
            val breathOffset = (breath - 0.5f) * r * 0.055f

            val headCx = cx + yaw * r * 0.14f
            val headCy = cy + pitch * r * 0.10f + breathOffset * 0.45f

            // 1. Reactive 3D acoustic halo rings
            drawHaloRings(
                cx = cx,
                cy = cy + r * 0.06f,
                baseRadius = r * 1.18f,
                rimColor = rimColor,
                secondaryColor = secondaryRim,
                audioLevel = smoothLevel,
                pulse = ringPulse,
                active = callPhase == CallPhase.LISTENING || callPhase == CallPhase.SPEAKING || callPhase == CallPhase.TRANSLATING,
            )

            // 2. Back hair volume (for Aisha wavy layers)
            if (avatarStyle == AvatarStyle.FEMALE) {
                drawFemaleBackHair(headCx, headCy, r, yaw, pitch, rimColor, secondaryRim)
            }

            // 3. Shoulders, neck & studio top
            drawBust(
                cx = cx,
                headCx = headCx,
                headCy = headCy,
                r = r,
                breathOffset = breathOffset,
                avatarStyle = avatarStyle,
                rimColor = rimColor,
                secondaryRim = secondaryRim,
            )

            // 4. Ears + glowing matte wireless earbuds
            drawEarsAndEarbud(headCx, headCy, r, yaw, pitch, rimColor, avatarStyle)

            // 5. Head & 3D studio subsurface skin shading
            drawHead(headCx, headCy, r, yaw, pitch, avatarStyle, rimColor, secondaryRim)

            // 6. Front sculpted hair
            if (avatarStyle == AvatarStyle.MALE) {
                drawMaleHairAndStubble(headCx, headCy, r, yaw, pitch, rimColor)
            } else {
                drawFemaleFrontHair(headCx, headCy, r, yaw, pitch, rimColor, secondaryRim)
            }

            // 7. Expressive eyes, blinking eyelids, eyebrows
            val featureOffsetX = yaw * r * 0.18f
            val featureOffsetY = pitch * r * 0.14f
            drawEyebrowsAndEyes(
                cx = headCx + featureOffsetX,
                cy = headCy + featureOffsetY,
                r = r,
                blink = blink,
                browRaise = visemeState.browRaise,
                avatarStyle = avatarStyle,
                yaw = yaw,
            )

            // 8. Shaded 3D nose
            drawNose(
                cx = headCx + featureOffsetX * 1.15f,
                cy = headCy + featureOffsetY * 1.05f,
                r = r,
                yaw = yaw,
            )

            // 9. Articulated multi-viseme lip-synced mouth
            drawMouth(
                cx = headCx + featureOffsetX * 1.05f,
                cy = headCy + featureOffsetY * 1.08f,
                r = r,
                open = smoothOpen,
                width = smoothWidth,
                round = smoothRound,
                smile = visemeState.smile,
                avatarStyle = avatarStyle,
            )
        }
    }
}

private fun DrawScope.drawHaloRings(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    rimColor: Color,
    secondaryColor: Color,
    audioLevel: Float,
    pulse: Float,
    active: Boolean,
) {
    // Soft ambient studio glow orb behind head
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                rimColor.copy(alpha = 0.24f + audioLevel * 0.22f),
                secondaryColor.copy(alpha = 0.10f + audioLevel * 0.08f),
                Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = baseRadius * (1.38f + audioLevel * 0.20f),
        ),
        radius = baseRadius * (1.38f + audioLevel * 0.20f),
        center = Offset(cx, cy),
    )

    // Primary crisp circular stage ring
    drawCircle(
        color = rimColor.copy(alpha = if (active) 0.42f + audioLevel * 0.35f else 0.20f),
        radius = baseRadius * (1.04f + audioLevel * 0.07f),
        center = Offset(cx, cy),
        style = Stroke(width = 2.dp.toPx()),
    )

    // Expanding soundwave ring when speaking or listening
    if (active) {
        val waveRadius = baseRadius * (1.04f + pulse * (0.42f + audioLevel * 0.25f))
        val waveAlpha = (1f - pulse) * (0.38f + audioLevel * 0.28f)
        drawCircle(
            color = rimColor.copy(alpha = waveAlpha),
            radius = waveRadius,
            center = Offset(cx, cy),
            style = Stroke(width = (1.5f + audioLevel * 2f).dp.toPx()),
        )
    }

    // Orbiting telemetry arc
    drawArc(
        color = secondaryColor.copy(alpha = if (active) 0.55f else 0.22f),
        startAngle = pulse * 360f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(cx - baseRadius * 1.15f, cy - baseRadius * 1.15f),
        size = Size(baseRadius * 2.30f, baseRadius * 2.30f),
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawBust(
    cx: Float,
    headCx: Float,
    headCy: Float,
    r: Float,
    breathOffset: Float,
    avatarStyle: AvatarStyle,
    rimColor: Color,
    secondaryRim: Color,
) {
    val neckTop = headCy + r * 0.72f
    val shoulderY = headCy + r * 1.46f + breathOffset
    val neckWidth = if (avatarStyle == AvatarStyle.MALE) r * 0.54f else r * 0.44f

    // Neck skin with shadow beneath chin
    val neckPath = Path().apply {
        moveTo(headCx - neckWidth * 0.52f, neckTop)
        lineTo(headCx + neckWidth * 0.52f, neckTop)
        lineTo(cx + neckWidth * 0.62f, shoulderY + r * 0.14f)
        lineTo(cx - neckWidth * 0.62f, shoulderY + r * 0.14f)
        close()
    }
    drawPath(
        path = neckPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF9C6040), Color(0xFFCE8C66), Color(0xFFB5724E)),
            startY = neckTop,
            endY = shoulderY + r * 0.14f,
        ),
    )
    // Chin occlusion shadow
    drawOval(
        color = Color(0x553B1C10),
        topLeft = Offset(headCx - neckWidth * 0.55f, headCy + r * 0.74f),
        size = Size(neckWidth * 1.10f, r * 0.34f),
    )

    // Minimalist dark studio top / shoulders
    val shoulderSpan = if (avatarStyle == AvatarStyle.MALE) r * 1.56f else r * 1.38f
    val torsoPath = Path().apply {
        moveTo(cx - shoulderSpan, headCy + r * 2.15f)
        cubicTo(
            cx - shoulderSpan * 0.96f, shoulderY - r * 0.08f,
            cx - shoulderSpan * 0.52f, shoulderY - r * 0.28f,
            cx - neckWidth * 0.58f, shoulderY - r * 0.24f,
        )
        quadraticTo(cx, shoulderY + (if (avatarStyle == AvatarStyle.MALE) r * 0.14f else -r * 0.14f), cx + neckWidth * 0.58f, shoulderY - r * 0.24f)
        cubicTo(
            cx + shoulderSpan * 0.52f, shoulderY - r * 0.28f,
            cx + shoulderSpan * 0.96f, shoulderY - r * 0.08f,
            cx + shoulderSpan, headCy + r * 2.15f,
        )
        close()
    }
    drawPath(
        path = torsoPath,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF1A2233),
                Color(0xFF0F1420),
                Color(0xFF181F30),
            ),
            start = Offset(cx - shoulderSpan, shoulderY - r * 0.2f),
            end = Offset(cx + shoulderSpan, shoulderY + r * 0.7f),
        ),
    )
    // Rim highlights on shoulders
    drawPath(
        path = torsoPath,
        brush = Brush.horizontalGradient(
            colors = listOf(secondaryRim.copy(alpha = 0.52f), Color.Transparent, rimColor.copy(alpha = 0.60f)),
            startX = cx - shoulderSpan,
            endX = cx + shoulderSpan,
        ),
        style = Stroke(width = 2.dp.toPx()),
    )
    // Aisha high turtleneck collar band
    if (avatarStyle == AvatarStyle.FEMALE) {
        drawRoundRect(
            color = Color(0xFF181F2F),
            topLeft = Offset(cx - neckWidth * 0.64f, shoulderY - r * 0.36f),
            size = Size(neckWidth * 1.28f, r * 0.30f),
            cornerRadius = CornerRadius(r * 0.12f, r * 0.12f),
        )
    }
}

private fun DrawScope.drawEarsAndEarbud(
    cx: Float,
    cy: Float,
    r: Float,
    yaw: Float,
    pitch: Float,
    rimColor: Color,
    avatarStyle: AvatarStyle,
) {
    val earY = cy + r * 0.05f + pitch * r * 0.04f
    val leftEarX = cx - r * 0.80f - yaw * r * 0.06f
    val rightEarX = cx + r * 0.80f - yaw * r * 0.06f
    val earW = r * 0.24f
    val earH = r * 0.38f

    listOf(leftEarX to -1f, rightEarX to 1f).forEach { (ex, side) ->
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE0A079), Color(0xFFB3704D)),
                center = Offset(ex + side * earW * 0.15f, earY),
                radius = earH * 0.7f,
            ),
            topLeft = Offset(ex - earW / 2f, earY - earH / 2f),
            size = Size(earW, earH),
        )
        drawOval(
            color = Color(0x455E2A1A),
            topLeft = Offset(ex - earW * 0.24f, earY - earH * 0.26f),
            size = Size(earW * 0.48f, earH * 0.52f),
        )
    }

    // Sleek matte-black wireless earbud with glowing LED ring on right ear
    val budX = rightEarX + r * 0.02f
    val budY = earY + r * 0.04f
    val budAlpha = if (avatarStyle == AvatarStyle.FEMALE) 0.95f else 1.0f
    drawLine(
        color = Color(0xFF0E131D).copy(alpha = budAlpha),
        start = Offset(budX, budY),
        end = Offset(budX - r * 0.08f, budY + r * 0.24f),
        strokeWidth = r * 0.085f,
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = Color(0xFF141B29),
        radius = r * 0.085f,
        center = Offset(budX, budY),
    )
    drawCircle(
        color = rimColor,
        radius = r * 0.048f,
        center = Offset(budX, budY),
        style = Stroke(width = 1.6.dp.toPx()),
    )
}

private fun DrawScope.drawHead(
    cx: Float,
    cy: Float,
    r: Float,
    yaw: Float,
    pitch: Float,
    avatarStyle: AvatarStyle,
    rimColor: Color,
    secondaryRim: Color,
) {
    val headW = if (avatarStyle == AvatarStyle.MALE) r * 1.56f else r * 1.48f
    val headH = if (avatarStyle == AvatarStyle.MALE) r * 1.88f else r * 1.82f
    val jawTapering = if (avatarStyle == AvatarStyle.MALE) 0.72f else 0.60f

    val headPath = Path().apply {
        moveTo(cx, cy - headH * 0.50f)
        cubicTo(
            cx + headW * 0.54f, cy - headH * 0.48f,
            cx + headW * 0.52f, cy + headH * 0.14f,
            cx + headW * jawTapering * 0.44f, cy + headH * 0.36f,
        )
        quadraticTo(cx, cy + headH * 0.54f, cx - headW * jawTapering * 0.44f, cy + headH * 0.36f)
        cubicTo(
            cx - headW * 0.52f, cy + headH * 0.14f,
            cx - headW * 0.54f, cy - headH * 0.48f,
            cx, cy - headH * 0.50f,
        )
        close()
    }

    // Main 3D studio key-lit subsurface skin shading
    val keyLightX = cx - r * 0.34f + yaw * r * 0.2f
    val keyLightY = cy - r * 0.24f + pitch * r * 0.15f
    drawPath(
        path = headPath,
        brush = Brush.radialGradient(
            colors = if (avatarStyle == AvatarStyle.MALE) {
                listOf(Color(0xFFF3BFA0), Color(0xFFDD9D74), Color(0xFFB8744E))
            } else {
                listOf(Color(0xFFF6C3A4), Color(0xFFDF9E77), Color(0xFFBB7550))
            },
            center = Offset(keyLightX, keyLightY),
            radius = r * 1.55f,
        ),
    )

    clipPath(headPath) {
        // Warm subsurface cheek blush
        val cheekY = cy + r * 0.14f + pitch * r * 0.08f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x45EC6B5E), Color.Transparent),
                center = Offset(cx - r * 0.38f + yaw * r * 0.12f, cheekY),
                radius = r * 0.34f,
            ),
            radius = r * 0.34f,
            center = Offset(cx - r * 0.38f + yaw * r * 0.12f, cheekY),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x45EC6B5E), Color.Transparent),
                center = Offset(cx + r * 0.38f + yaw * r * 0.12f, cheekY),
                radius = r * 0.34f,
            ),
            radius = r * 0.34f,
            center = Offset(cx + r * 0.38f + yaw * r * 0.12f, cheekY),
        )

        // Subtle jaw beard shadow for Zain
        if (avatarStyle == AvatarStyle.MALE) {
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x361B1A22), Color(0x4A181620)),
                    startY = cy + r * 0.18f,
                    endY = cy + headH * 0.56f,
                ),
                topLeft = Offset(cx - headW * 0.48f + yaw * r * 0.1f, cy + r * 0.18f),
                size = Size(headW * 0.96f, headH * 0.42f),
            )
        }

        // Cool directional studio rim lights on left/right edges
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(secondaryRim.copy(alpha = 0.24f), Color.Transparent),
                startX = cx - headW * 0.55f,
                endX = cx - headW * 0.18f,
            ),
            topLeft = Offset(cx - headW * 0.55f, cy - headH * 0.55f),
            size = Size(headW * 0.45f, headH * 1.15f),
        )
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, rimColor.copy(alpha = 0.28f)),
                startX = cx + headW * 0.18f,
                endX = cx + headW * 0.55f,
            ),
            topLeft = Offset(cx + headW * 0.12f, cy - headH * 0.55f),
            size = Size(headW * 0.45f, headH * 1.15f),
        )
    }
}

private fun DrawScope.drawMaleHairAndStubble(
    cx: Float,
    cy: Float,
    r: Float,
    yaw: Float,
    pitch: Float,
    rimColor: Color,
) {
    val hx = cx + yaw * r * 0.06f
    val hy = cy + pitch * r * 0.04f
    val hairPath = Path().apply {
        moveTo(hx - r * 0.78f, hy - r * 0.14f)
        cubicTo(hx - r * 0.90f, hy - r * 0.72f, hx - r * 0.62f, hy - r * 1.18f, hx - r * 0.04f, hy - r * 1.18f)
        cubicTo(hx + r * 0.48f, hy - r * 1.24f, hx + r * 0.92f, hy - r * 0.86f, hx + r * 0.80f, hy - r * 0.14f)
        lineTo(hx + r * 0.69f, hy - r * 0.24f)
        cubicTo(hx + r * 0.66f, hy - r * 0.56f, hx + r * 0.34f, hy - r * 0.62f, hx - r * 0.02f, hy - r * 0.60f)
        cubicTo(hx - r * 0.40f, hy - r * 0.58f, hx - r * 0.66f, hy - r * 0.48f, hx - r * 0.69f, hy - r * 0.22f)
        close()
    }
    drawPath(
        path = hairPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF282E3D), Color(0xFF151923), Color(0xFF0E1118)),
            startY = hy - r * 1.24f,
            endY = hy - r * 0.1f,
        ),
    )
    // Specular swept hair highlights
    drawLine(
        color = rimColor.copy(alpha = 0.26f),
        start = Offset(hx + r * 0.18f, hy - r * 1.04f),
        end = Offset(hx + r * 0.62f, hy - r * 0.70f),
        strokeWidth = 3.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = Color(0x33FFFFFF),
        start = Offset(hx - r * 0.46f, hy - r * 0.86f),
        end = Offset(hx + r * 0.12f, hy - r * 0.98f),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawFemaleBackHair(
    cx: Float,
    cy: Float,
    r: Float,
    yaw: Float,
    pitch: Float,
    rimColor: Color,
    secondaryRim: Color,
) {
    val hx = cx - yaw * r * 0.08f
    val hy = cy + pitch * r * 0.04f
    val backPath = Path().apply {
        moveTo(hx - r * 1.02f, hy + r * 1.22f)
        cubicTo(hx - r * 1.22f, hy + r * 0.20f, hx - r * 1.12f, hy - r * 1.02f, hx, hy - r * 1.16f)
        cubicTo(hx + r * 1.12f, hy - r * 1.02f, hx + r * 1.22f, hy + r * 0.20f, hx + r * 1.02f, hy + r * 1.22f)
        quadraticTo(hx, hy + r * 1.48f, hx - r * 1.02f, hy + r * 1.22f)
        close()
    }
    drawPath(
        path = backPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF262030), Color(0xFF14121D), Color(0xFF0E0D15)),
            startY = hy - r * 1.16f,
            endY = hy + r * 1.4f,
        ),
    )
    // Rim light streaks on wavy outer silhouette
    drawPath(
        path = backPath,
        brush = Brush.horizontalGradient(
            colors = listOf(rimColor.copy(alpha = 0.42f), Color.Transparent, secondaryRim.copy(alpha = 0.42f)),
            startX = hx - r * 1.2f,
            endX = hx + r * 1.2f,
        ),
        style = Stroke(width = 2.5.dp.toPx()),
    )
}

private fun DrawScope.drawFemaleFrontHair(
    cx: Float,
    cy: Float,
    r: Float,
    yaw: Float,
    pitch: Float,
    rimColor: Color,
    secondaryRim: Color,
) {
    val hx = cx + yaw * r * 0.06f
    val hy = cy + pitch * r * 0.04f
    val crownPath = Path().apply {
        moveTo(hx - r * 0.80f, hy + r * 0.02f)
        cubicTo(hx - r * 0.90f, hy - r * 0.72f, hx - r * 0.48f, hy - r * 1.18f, hx + r * 0.04f, hy - r * 1.16f)
        cubicTo(hx + r * 0.56f, hy - r * 1.14f, hx + r * 0.92f, hy - r * 0.70f, hx + r * 0.80f, hy + r * 0.02f)
        cubicTo(hx + r * 0.66f, hy - r * 0.48f, hx + r * 0.34f, hy - r * 0.68f, hx - r * 0.08f, hy - r * 0.56f)
        cubicTo(hx - r * 0.44f, hy - r * 0.46f, hx - r * 0.68f, hy - r * 0.30f, hx - r * 0.80f, hy + r * 0.02f)
        close()
    }
    drawPath(
        path = crownPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF2B2437), Color(0xFF171321), Color(0xFF0F0D16)),
            startY = hy - r * 1.18f,
            endY = hy + r * 0.05f,
        ),
    )
    drawLine(
        color = rimColor.copy(alpha = 0.28f),
        start = Offset(hx - r * 0.55f, hy - r * 0.76f),
        end = Offset(hx - r * 0.04f, hy - r * 0.98f),
        strokeWidth = 2.8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = secondaryRim.copy(alpha = 0.24f),
        start = Offset(hx + r * 0.20f, hy - r * 0.96f),
        end = Offset(hx + r * 0.62f, hy - r * 0.62f),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawEyebrowsAndEyes(
    cx: Float,
    cy: Float,
    r: Float,
    blink: Float,
    browRaise: Float,
    avatarStyle: AvatarStyle,
    yaw: Float,
) {
    val eyeY = cy - r * 0.08f
    val eyeSpacing = r * 0.31f
    val eyeW = if (avatarStyle == AvatarStyle.FEMALE) r * 0.27f else r * 0.25f
    val openFactor = (1f - blink).coerceIn(0.06f, 1f)
    val eyeH = (if (avatarStyle == AvatarStyle.FEMALE) r * 0.20f else r * 0.17f) * openFactor
    val browLift = browRaise * r * 0.08f

    listOf(-1f, 1f).forEach { side ->
        val ex = cx + side * eyeSpacing
        // Eyebrow
        val browY = eyeY - r * 0.24f - browLift
        val browPath = Path().apply {
            moveTo(ex - side * eyeW * 0.45f, browY + r * 0.015f)
            quadraticTo(
                ex, browY - (if (avatarStyle == AvatarStyle.FEMALE) r * 0.065f else r * 0.045f),
                ex + side * eyeW * 0.52f, browY + r * 0.03f,
            )
        }
        drawPath(
            path = browPath,
            color = Color(0xFF1A1518),
            style = Stroke(
                width = (if (avatarStyle == AvatarStyle.MALE) r * 0.068f else r * 0.050f),
                cap = StrokeCap.Round,
            ),
        )

        // Eye socket shading
        if (openFactor > 0.20f) {
            val eyePath = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        left = ex - eyeW / 2f,
                        top = eyeY - eyeH / 2f,
                        right = ex + eyeW / 2f,
                        bottom = eyeY + eyeH / 2f,
                    )
                )
            }
            // Sclera
            drawPath(
                path = eyePath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFD8DEE8), Color(0xFFFDFEFE), Color(0xFFE7ECF2)),
                    startY = eyeY - eyeH / 2f,
                    endY = eyeY + eyeH / 2f,
                ),
            )
            clipPath(eyePath) {
                val irisX = ex + yaw * r * 0.05f
                val irisR = eyeW * 0.34f
                // Warm brown 3D iris
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7B4A28), Color(0xFF472512), Color(0xFF1E0F08)),
                        center = Offset(irisX, eyeY + eyeH * 0.05f),
                        radius = irisR,
                    ),
                    radius = irisR,
                    center = Offset(irisX, eyeY),
                )
                // Pupil
                drawCircle(
                    color = Color(0xFF0A090B),
                    radius = irisR * 0.48f,
                    center = Offset(irisX, eyeY),
                )
                // Dual specular catchlights for lifelike Pixar sparkle
                drawCircle(
                    color = Color.White.copy(alpha = 0.94f),
                    radius = irisR * 0.23f,
                    center = Offset(irisX - irisR * 0.28f, eyeY - irisR * 0.28f),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.60f),
                    radius = irisR * 0.11f,
                    center = Offset(irisX + irisR * 0.24f, eyeY + irisR * 0.22f),
                )
            }
            // Upper lash line
            drawArc(
                color = Color(0xFF141115),
                startAngle = 190f,
                sweepAngle = 160f,
                useCenter = false,
                topLeft = Offset(ex - eyeW / 2f, eyeY - eyeH / 2f),
                size = Size(eyeW, eyeH),
                style = Stroke(
                    width = (if (avatarStyle == AvatarStyle.FEMALE) 3.4.dp else 2.2.dp).toPx(),
                    cap = StrokeCap.Round,
                ),
            )
        } else {
            // Closed blinking curved lash line
            val closedPath = Path().apply {
                moveTo(ex - eyeW * 0.48f, eyeY + r * 0.01f)
                quadraticTo(ex, eyeY + r * 0.06f, ex + eyeW * 0.48f, eyeY + r * 0.01f)
            }
            drawPath(
                path = closedPath,
                color = Color(0xFF1A1418),
                style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

private fun DrawScope.drawNose(cx: Float, cy: Float, r: Float, yaw: Float) {
    val tipY = cy + r * 0.19f
    // Soft nose bridge highlight
    drawLine(
        color = Color(0x35FFF4EB),
        start = Offset(cx, cy - r * 0.02f),
        end = Offset(cx + yaw * r * 0.04f, tipY - r * 0.04f),
        strokeWidth = r * 0.055f,
        cap = StrokeCap.Round,
    )
    // Underside shadow
    drawOval(
        color = Color(0x45733D22),
        topLeft = Offset(cx - r * 0.11f, tipY - r * 0.015f),
        size = Size(r * 0.22f, r * 0.09f),
    )
    // Tip specular dot
    drawOval(
        color = Color(0x48FFE9DB),
        topLeft = Offset(cx - r * 0.055f, tipY - r * 0.065f),
        size = Size(r * 0.11f, r * 0.07f),
    )
}

private fun DrawScope.drawMouth(
    cx: Float,
    cy: Float,
    r: Float,
    open: Float,
    width: Float,
    round: Float,
    smile: Float,
    avatarStyle: AvatarStyle,
) {
    val mouthY = cy + r * 0.42f + open * r * 0.04f
    val halfW = r * (0.14f + width * 0.26f) * (1f - round * 0.24f)
    val openH = r * (0.02f + open * 0.28f)
    val cornerLift = (smile * 0.09f - round * 0.03f) * r

    val lipColorTop = if (avatarStyle == AvatarStyle.FEMALE) Color(0xFFB8545B) else Color(0xFFA96256)
    val lipColorBottom = if (avatarStyle == AvatarStyle.FEMALE) Color(0xFFCD656D) else Color(0xFFBB7164)

    if (open > 0.09f) {
        val cavityPath = Path().apply {
            moveTo(cx - halfW, mouthY - cornerLift)
            quadraticTo(cx, mouthY - openH * 0.42f, cx + halfW, mouthY - cornerLift)
            quadraticTo(cx, mouthY + openH * 1.18f, cx - halfW, mouthY - cornerLift)
            close()
        }

        // Dark 3D oral cavity
        drawPath(
            path = cavityPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF280B10), Color(0xFF531820), Color(0xFF310D14)),
                startY = mouthY - openH * 0.5f,
                endY = mouthY + openH * 1.2f,
            ),
        )

        clipPath(cavityPath) {
            // Upper teeth bar when open
            if (open > 0.14f) {
                drawRoundRect(
                    color = Color(0xFFF5F3F0),
                    topLeft = Offset(cx - halfW * 0.72f, mouthY - openH * 0.42f),
                    size = Size(halfW * 1.44f, (openH * 0.42f).coerceAtLeast(r * 0.045f)),
                    cornerRadius = CornerRadius(r * 0.04f, r * 0.04f),
                )
            }
            // Soft tongue hint at bottom of cavity
            if (open > 0.26f) {
                drawOval(
                    color = Color(0xFFD66A70),
                    topLeft = Offset(cx - halfW * 0.55f, mouthY + openH * 0.28f),
                    size = Size(halfW * 1.10f, openH * 0.75f),
                )
            }
        }

        // Upper lip bow
        val upperLip = Path().apply {
            moveTo(cx - halfW * 1.04f, mouthY - cornerLift)
            quadraticTo(cx - halfW * 0.35f, mouthY - openH * 0.58f - r * 0.03f, cx, mouthY - openH * 0.44f)
            quadraticTo(cx + halfW * 0.35f, mouthY - openH * 0.58f - r * 0.03f, cx + halfW * 1.04f, mouthY - cornerLift)
        }
        drawPath(
            path = upperLip,
            color = lipColorTop,
            style = Stroke(width = (r * 0.048f), cap = StrokeCap.Round),
        )

        // Lower plump lip with specular gloss
        val lowerLip = Path().apply {
            moveTo(cx - halfW * 0.94f, mouthY - cornerLift + r * 0.01f)
            quadraticTo(cx, mouthY + openH * 1.26f, cx + halfW * 0.94f, mouthY - cornerLift + r * 0.01f)
        }
        drawPath(
            path = lowerLip,
            color = lipColorBottom,
            style = Stroke(width = (r * 0.060f), cap = StrokeCap.Round),
        )
    } else {
        // Closed friendly lip smile / MBP pressed state
        val lipPath = Path().apply {
            moveTo(cx - halfW, mouthY - cornerLift)
            quadraticTo(cx, mouthY + r * 0.045f, cx + halfW, mouthY - cornerLift)
        }
        drawPath(
            path = lipPath,
            color = lipColorBottom,
            style = Stroke(width = r * 0.068f, cap = StrokeCap.Round),
        )
        drawPath(
            path = lipPath,
            color = Color(0xFF471B1E),
            style = Stroke(width = r * 0.018f, cap = StrokeCap.Round),
        )
    }
}

/**
 * Compact reactive audio equalizer bars shown below the 3D avatar during active voice.
 */
@Composable
fun VoiceWaveIndicator(
    spectrum: List<Float>,
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        spectrum.forEach { level ->
            val animated by animateFloatAsState(
                targetValue = if (active) level.coerceIn(0.14f, 1f) else 0.12f,
                animationSpec = tween(durationMillis = 75),
                label = "bar",
            )
            Canvas(
                modifier = Modifier
                    .width(4.dp)
                    .height((4 + 28 * animated).dp),
            ) {
                drawRoundRect(
                    color = color.copy(alpha = if (active) 0.55f + animated * 0.45f else 0.25f),
                    cornerRadius = CornerRadius(size.width / 2f, size.width / 2f),
                )
            }
        }
    }
}
