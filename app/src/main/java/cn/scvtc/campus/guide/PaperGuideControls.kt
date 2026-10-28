package cn.scvtc.campus.guide

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.dp

/** Press feedback follows the Gnomon surface's elastic highlight without sampling a backdrop. */
@Composable
internal fun PaperGuideArrow(warm: Boolean, dark: Boolean, reduceMotion: Boolean,
    description: String, modifier: Modifier = Modifier, enabled: Boolean = true, circular: Boolean = false, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val amount by animateFloatAsState(if (pressed) 1f else 0f,
        if (reduceMotion) snap() else spring(dampingRatio = .68f, stiffness = 550f), label = "paper-press")
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interactions) { interactions.interactions.collect {
        if (it is PressInteraction.Press) touch = it.pressPosition
    } }
    val accent = if (warm) Color(0xFF4385EF) else Color(0xFF2AA991)
    val ink = if (dark) Color.White.copy(alpha = .15f) else accent.copy(alpha = .10f)
    val paper = if (dark) Color.White else accent
    val corner = if (circular || !warm) 32.dp else 22.dp
    Box(modifier.size(64.dp).graphicsLayer {
        val scale = 1f + (if (warm) .045f else .035f) * amount
        scaleX = scale; scaleY = scale
        alpha = if (enabled) 1f else .45f
    }.clip(RoundedCornerShape(corner)).drawWithCache {
        val spot = if (touch.isSpecified) touch else Offset(size.width / 2f, size.height / 2f)
        val shine = Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color.Transparent),
            center = spot, radius = size.maxDimension * 1.2f)
        val radius = CornerRadius(corner.toPx())
        onDrawBehind {
            val p = amount.coerceIn(0f, 1f)
            drawRect(ink)
            drawRoundRect(Color.White.copy(alpha = if (dark) .18f else .68f), cornerRadius = radius, style = Stroke(1.dp.toPx()))
            drawRect(shine, alpha = p * .7f)
            drawRoundRect(paper.copy(alpha = p * .45f), cornerRadius = radius, style = Stroke(1.2.dp.toPx()))
        }
    }.clickable(interactionSource = interactions, indication = null, enabled = enabled,
        role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = paper, modifier = Modifier.size(25.dp))
    }
}
