package com.glasstube.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glasstube.app.ui.theme.MonochromeColors

/**
 * Shared ultra-smooth motion curves used across the redesigned app.
 */
object ConceptMotion {
    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.80f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> bouncySpring() = spring<T>(
        dampingRatio = 0.68f,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Subtle tactile press-scale bounce applied to buttons, cards, and pills.
 */
fun Modifier.pressScale(targetScale: Float = 0.96f): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessHigh),
        label = "pressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Signature thumbnail silhouette: rounded 16:9 rectangle with a smooth concave
 * circular cutout in the bottom-right corner cradling the red play triangle.
 */
class NotchedThumbnailShape(
    private val cornerRadius: Dp = 18.dp,
    private val notchDiameter: Dp = 38.dp
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val r = with(density) { cornerRadius.toPx() }.coerceAtMost(size.minDimension / 3f)
        val notchR = with(density) { notchDiameter.toPx() / 2f }.coerceAtMost(size.minDimension * 0.36f)
        val outer = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(r, r)))
        }
        val cutout = Path().apply {
            val cx = size.width - notchR * 0.72f
            val cy = size.height - notchR * 0.72f
            addOval(Rect(cx - notchR, cy - notchR, cx + notchR, cy + notchR))
        }
        val result = Path().apply {
            fillType = PathFillType.EvenOdd
            op(outer, cutout, androidx.compose.ui.graphics.PathOperation.Difference)
        }
        return Outline.Generic(result)
    }
}

/**
 * Full-bleed rounded-top bottom navigation sheet with a smooth U-shaped concave
 * cradle notch in the top center edge. [notchFraction] animates cleanly 1f -> 0f
 * when the mini-player expands upward inside the unified #242424 dock.
 */
class NotchedBottomNavBarShape(
    private val topCornerRadius: Dp = 26.dp,
    private val fabRadius: Dp = 29.dp,
    private val notchPadding: Dp = 8.dp,
    private val notchFraction: Float = 1f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cr = with(density) { topCornerRadius.toPx() }.coerceAtMost(size.height / 2f)
        val nr = with(density) { (fabRadius + notchPadding).toPx() }
        val depth = nr * 0.88f * notchFraction.coerceIn(0f, 1f)
        val cx = size.width / 2f
        val shoulder = nr * 1.45f * notchFraction.coerceIn(0f, 1f)

        val path = Path().apply {
            moveTo(0f, cr)
            quadraticTo(0f, 0f, cr, 0f)

            if (depth > 1f) {
                lineTo(cx - shoulder, 0f)
                cubicTo(
                    cx - shoulder * 0.65f, 0f,
                    cx - nr * 0.90f, depth,
                    cx, depth
                )
                cubicTo(
                    cx + nr * 0.90f, depth,
                    cx + shoulder * 0.65f, 0f,
                    cx + shoulder, 0f
                )
            }

            lineTo(size.width - cr, 0f)
            quadraticTo(size.width, 0f, size.width, cr)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * Signature YouTube-concept notched video thumbnail with bottom-right red play triangle
 * and optional top-left solid red "Live" pill.
 */
@Composable
fun NotchedVideoThumbnail(
    thumbnailUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isLive: Boolean = false,
    cornerRadius: Dp = 18.dp,
    notchDiameter: Dp = 38.dp,
    playIconSize: Dp = 15.dp,
    watchedProgress: Float = 0f,
    aspectRatioValue: Float = 16f / 9f
) {
    val shape = remember(cornerRadius, notchDiameter) {
        NotchedThumbnailShape(cornerRadius = cornerRadius, notchDiameter = notchDiameter)
    }
    Box(
        modifier = modifier.aspectRatio(aspectRatioValue)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(MonochromeColors.Graphite)
        ) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MonochromeColors.LiveAccent)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Live",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MonochromeColors.PureLight,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            if (watchedProgress > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x66000000))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(watchedProgress.coerceIn(0f, 1f))
                            .background(MonochromeColors.LiveAccent)
                    )
                }
            }
        }

        // Solid YouTube-red play triangle nestled right inside the concave cutout notch
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 3.dp, bottom = 3.dp)
                .size(playIconSize)
        ) {
            val w = size.width
            val h = size.height
            val tri = Path().apply {
                moveTo(w * 0.22f, h * 0.14f)
                lineTo(w * 0.88f, h * 0.50f)
                lineTo(w * 0.22f, h * 0.86f)
                close()
            }
            drawPath(tri, color = MonochromeColors.LiveAccent, style = Fill)
            drawPath(
                tri,
                color = MonochromeColors.LiveAccent,
                style = Stroke(width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/**
 * Monochrome brand wordmark: crisp white rounded rectangle play badge + dark play triangle + white wordmark.
 */
@Composable
fun PixcleTubeBrandLogo(
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    showText: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .width(iconSize * 1.32f)
                .height(iconSize * 0.92f)
                .clip(RoundedCornerShape(iconSize * 0.28f))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(iconSize * 0.48f)) {
                val w = size.width
                val h = size.height
                val p = Path().apply {
                    moveTo(w * 0.20f, h * 0.10f)
                    lineTo(w * 0.88f, h * 0.50f)
                    lineTo(w * 0.20f, h * 0.90f)
                    close()
                }
                drawPath(p, color = Color(0xFF09090B), style = Fill)
            }
        }
        if (showText) {
            Text(
                text = "PixcleTube",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 19.sp,
                    letterSpacing = (-0.6).sp,
                    color = MonochromeColors.PureLight
                )
            )
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 14.dp) {
    Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = "Verified",
        tint = MonochromeColors.VerifiedBlue,
        modifier = modifier.size(size)
    )
}

/**
 * Concept tab item with animated short red pill underline indicator below.
 */
@Composable
fun SlidingUnderlineTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) MonochromeColors.PureLight else MonochromeColors.Silver,
        animationSpec = tween(200),
        label = "tabColor"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 22.dp else 0.dp,
        animationSpec = ConceptMotion.snappySpring(),
        label = "tabUnderline"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(MonochromeColors.LiveAccent)
        )
    }
}

/**
 * Full-width-capable monochrome Subscribe pill with unclipped front-layer burst effect.
 */
@Composable
fun SubscribeRedButton(
    isSubscribed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSubscribed) Color(0xFF141417) else Color(0xFFF5F5F7),
        animationSpec = tween(260),
        label = "subBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSubscribed) Color(0xFF343438) else Color(0xFFF5F5F7),
        animationSpec = tween(260),
        label = "subBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSubscribed) Color(0xFFE5E5EA) else Color(0xFF000000),
        animationSpec = tween(260),
        label = "subText"
    )

    val burstProgress = remember { Animatable(0f) }
    val popScale = remember { Animatable(1f) }
    var prevSubscribed by remember { mutableStateOf(isSubscribed) }
    var burstTicket by remember { mutableStateOf(0) }

    LaunchedEffect(isSubscribed) {
        if (isSubscribed && !prevSubscribed) {
            burstTicket++
            popScale.snapTo(0.86f)
            popScale.animateTo(
                targetValue = 1.07f,
                animationSpec = tween(140, easing = CubicBezierEasing(0.2f, 0f, 0.2f, 1f))
            )
            popScale.animateTo(
                targetValue = 1.0f,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
            )
        } else if (!isSubscribed && prevSubscribed) {
            popScale.snapTo(0.93f)
            popScale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
        }
        prevSubscribed = isSubscribed
    }

    LaunchedEffect(burstTicket) {
        if (burstTicket > 0) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 620, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
            )
        }
    }

    val checkScale by animateFloatAsState(
        targetValue = if (isSubscribed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
        label = "subCheckScale"
    )

    Box(
        modifier = modifier.graphicsLayer { clip = false },
        propagateMinConstraints = true,
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .height(height)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
                .clip(RoundedCornerShape(50))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(50))
                .clickable {
                    if (!isSubscribed) {
                        burstTicket++
                    }
                    onClick()
                }
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSubscribed) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = labelColor,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = if (isSubscribed) "Subscribed" else "Subscribe",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = labelColor,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        // Paint burst overlay ABOVE the pill so ring, flash, and radial particles are clearly visible
        val p = burstProgress.value
        if (p in 0.01f..0.99f) {
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { clip = false }
            ) {
                val fade = (1f - p).coerceIn(0f, 1f)
                val flashAlpha = ((1f - p * 2.2f).coerceIn(0f, 1f)) * 0.55f
                if (flashAlpha > 0.01f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = flashAlpha),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                }

                val outerExpandX = p * 22.dp.toPx()
                val outerExpandY = p * 18.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = fade * 0.90f),
                    topLeft = Offset(-outerExpandX / 2f, -outerExpandY / 2f),
                    size = Size(size.width + outerExpandX, size.height + outerExpandY),
                    cornerRadius = CornerRadius((size.height + outerExpandY) / 2f),
                    style = Stroke(width = (2.4f * fade + 0.5f).dp.toPx())
                )

                val innerP = (p * 0.65f).coerceIn(0f, 1f)
                val innerX = innerP * 10.dp.toPx()
                val innerY = innerP * 9.dp.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = fade * 0.45f),
                    topLeft = Offset(-innerX / 2f, -innerY / 2f),
                    size = Size(size.width + innerX, size.height + innerY),
                    cornerRadius = CornerRadius((size.height + innerY) / 2f),
                    style = Stroke(width = (1.1f * fade + 0.3f).dp.toPx())
                )

                val cx = size.width / 2f
                val cy = size.height / 2f
                val rxBase = size.width * 0.46f
                val ryBase = size.height * 0.50f
                val travel = p * 16.dp.toPx()
                val count = 12
                for (i in 0 until count) {
                    val angle = (i * (2.0 * PI / count)) + 0.2
                    val px = cx + ((rxBase + travel) * cos(angle)).toFloat()
                    val py = cy + ((ryBase + travel * 0.72f) * sin(angle)).toFloat()
                    val radius = (3.4f * (1f - p * 0.65f)).dp.toPx()
                    drawCircle(
                        color = Color.White.copy(alpha = fade * 0.95f),
                        radius = radius,
                        center = Offset(px, py)
                    )
                }
            }
        }
    }
}
