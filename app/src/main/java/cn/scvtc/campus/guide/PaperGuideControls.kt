package cn.scvtc.campus.guide

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AppIcon as Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule

@Immutable
internal data class GuideCanvasPalette(
    val backdropTop: Color,
    val backdropMid: Color,
    val backdropBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val cardSurface: Color,
    val cardHighlight: Color,
    val cardBorder: Color,
    val accentBorder: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val positiveBg: Color,
    val positiveFg: Color,
    val warnBg: Color,
    val warnFg: Color
)

internal fun guideCanvasColors(dark: Boolean): GuideCanvasPalette = if (dark) {
    GuideCanvasPalette(
        backdropTop = Color(0xFF07132D),
        backdropMid = Color(0xFF0A1432),
        backdropBottom = Color(0xFF060B1B),
        glowPrimary = Color(0xFF2E6BFF).copy(alpha = 0.22f),
        glowSecondary = Color(0xFF7C5CFF).copy(alpha = 0.14f),
        cardSurface = Color(0xFF131D38).copy(alpha = 0.84f),
        cardHighlight = Color(0xFF19284C).copy(alpha = 0.90f),
        cardBorder = Color.White.copy(alpha = 0.13f),
        accentBorder = Color(0xFF569BFF).copy(alpha = 0.65f),
        ink = Color(0xFFF2F5FC),
        muted = Color(0xFFA7B3CC),
        accent = Color(0xFF4D94FF),
        accentSoft = Color(0xFF4D94FF).copy(alpha = 0.18f),
        positiveBg = Color(0xFF28CD67).copy(alpha = 0.18f),
        positiveFg = Color(0xFF83F2AD),
        warnBg = Color(0xFFFFB020).copy(alpha = 0.18f),
        warnFg = Color(0xFFFFCF70)
    )
} else {
    GuideCanvasPalette(
        backdropTop = Color(0xFFEEF3FD),
        backdropMid = Color(0xFFE7ECF9),
        backdropBottom = Color(0xFFF3EEFB),
        glowPrimary = Color(0xFF3E7BFF).copy(alpha = 0.14f),
        glowSecondary = Color(0xFF8A6CFF).copy(alpha = 0.10f),
        cardSurface = Color.White.copy(alpha = 0.82f),
        cardHighlight = Color(0xFFF2F6FF).copy(alpha = 0.94f),
        cardBorder = Color.White.copy(alpha = 0.92f),
        accentBorder = Color(0xFF2D76FF).copy(alpha = 0.55f),
        ink = Color(0xFF141B29),
        muted = Color(0xFF5A657A),
        accent = Color(0xFF1E6FFF),
        accentSoft = Color(0xFF1E6FFF).copy(alpha = 0.11f),
        positiveBg = Color(0xFF16A34A).copy(alpha = 0.12f),
        positiveFg = Color(0xFF15803D),
        warnBg = Color(0xFFD97706).copy(alpha = 0.12f),
        warnFg = Color(0xFFB45309)
    )
}

internal fun Modifier.guideAtmosphericBackdrop(dark: Boolean): Modifier = drawBehind {
    val colors = guideCanvasColors(dark)
    drawRect(
        Brush.verticalGradient(
            listOf(colors.backdropTop, colors.backdropMid, colors.backdropBottom)
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(colors.glowPrimary, Color.Transparent),
            center = Offset(size.width * 0.86f, size.height * 0.08f),
            radius = size.maxDimension * 0.56f
        ),
        center = Offset(size.width * 0.86f, size.height * 0.08f),
        radius = size.maxDimension * 0.56f
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(colors.glowSecondary, Color.Transparent),
            center = Offset(size.width * 0.14f, size.height * 0.88f),
            radius = size.maxDimension * 0.52f
        ),
        center = Offset(size.width * 0.14f, size.height * 0.88f),
        radius = size.maxDimension * 0.52f
    )
}

@Composable
internal fun GuideFrostedCard(
    dark: Boolean,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = guideCanvasColors(dark)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = if (highlighted) palette.cardHighlight else palette.cardSurface,
        border = BorderStroke(
            width = if (highlighted) 1.3.dp else 1.dp,
            color = if (highlighted) palette.accentBorder else palette.cardBorder
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
internal fun GuideActionPill(
    label: String,
    dark: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    padding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val palette = guideCanvasColors(dark)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val amount by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = .70f, stiffness = 560f),
        label = "guide-pill-press"
    )
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            if (it is PressInteraction.Press) touch = it.pressPosition
        }
    }
    val fillColor = when {
        !enabled && primary -> if (dark) Color(0xFF1D2842) else Color(0xFFD2DAE9)
        primary -> palette.accent
        else -> palette.cardSurface
    }
    val contentColor = when {
        !enabled && primary -> palette.muted
        primary -> Color.White
        else -> palette.ink
    }
    val borderColor = when {
        primary -> Color.White.copy(alpha = if (enabled) 0.24f else 0.08f)
        else -> palette.cardBorder
    }
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                val scale = 1f - 0.025f * amount
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.72f
            }
            .clip(Capsule())
            .drawWithCache {
                val spot = if (touch.isSpecified) touch else Offset(size.width / 2f, size.height / 2f)
                val shine = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.40f), Color.Transparent),
                    center = spot,
                    radius = size.maxDimension * 1.15f
                )
                val radius = CornerRadius(size.height / 2f)
                onDrawBehind {
                    drawRect(fillColor)
                    drawRoundRect(borderColor, cornerRadius = radius, style = Stroke(1.dp.toPx()))
                    if (amount > 0.001f) drawRect(shine, alpha = amount * 0.65f)
                }
            }
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (trailing != null) trailing()
    }
}

/** Press feedback follows the Gnomon surface's elastic highlight without sampling a backdrop. */
@Composable
internal fun PaperGuideArrow(
    warm: Boolean,
    dark: Boolean,
    reduceMotion: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    circular: Boolean = false,
    onClick: () -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val amount by animateFloatAsState(
        if (pressed && enabled) 1f else 0f,
        if (reduceMotion) snap() else spring(dampingRatio = .68f, stiffness = 550f),
        label = "paper-press"
    )
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            if (it is PressInteraction.Press) touch = it.pressPosition
        }
    }
    val accent = if (warm) Color(0xFF1E6FFF) else Color(0xFF2AA991)
    val ink = if (dark) Color.White.copy(alpha = .16f) else accent.copy(alpha = .12f)
    val paper = if (dark) Color.White else accent
    val corner = if (circular || !warm) 32.dp else 22.dp
    Box(
        modifier
            .size(56.dp)
            .graphicsLayer {
                val scale = 1f + (if (warm) .04f else .035f) * amount
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else .45f
            }
            .clip(RoundedCornerShape(corner))
            .drawWithCache {
                val spot = if (touch.isSpecified) touch else Offset(size.width / 2f, size.height / 2f)
                val shine = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = .75f), Color.Transparent),
                    center = spot,
                    radius = size.maxDimension * 1.2f
                )
                val radius = CornerRadius(corner.toPx())
                onDrawBehind {
                    val p = amount.coerceIn(0f, 1f)
                    drawRect(ink)
                    drawRoundRect(
                        Color.White.copy(alpha = if (dark) .22f else .75f),
                        cornerRadius = radius,
                        style = Stroke(1.dp.toPx())
                    )
                    drawRect(shine, alpha = p * .7f)
                    drawRoundRect(paper.copy(alpha = p * .45f), cornerRadius = radius, style = Stroke(1.2.dp.toPx()))
                }
            }
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = paper, modifier = Modifier.size(22.dp))
    }
}
