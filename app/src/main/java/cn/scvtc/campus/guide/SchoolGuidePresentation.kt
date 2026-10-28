package cn.scvtc.campus.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/** Welcome is a separate full-screen stage, before the detailed interactive lessons. */
@Composable
fun SchoolGuidePresentation(
    warm: Boolean,
    initialPage: Int,
    reduceMotion: Boolean,
    onClose: () -> Unit,
    lessons: @Composable (onBackToWelcome: () -> Unit) -> Unit
) {
    // Existing reading progress is respected; finishing the guide resets it to the welcome stage.
    var showWelcome by rememberSaveable { mutableStateOf(initialPage == 0) }
    var entering by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(if (showWelcome) 0f else 1f) }
    val scope = rememberCoroutineScope()
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    var buttonPosition by remember { mutableStateOf(Offset.Unspecified) }
    val start: () -> Unit = {
        if (!entering) scope.launch {
            entering = true
            reveal.snapTo(0f)
            if (!reduceMotion) reveal.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
            showWelcome = false
            entering = false
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { rootPosition = it.positionInRoot() }) {
        if (showWelcome) {
            BackHandler(onBack = onClose)
            WelcomeStage(warm, reduceMotion, entering, onClose, start,
                Modifier.fillMaxSize(), onButtonPosition = { buttonPosition = it - rootPosition })
        }
        if (!showWelcome || entering) {
            val revealModifier = if (!entering) Modifier else Modifier.drawWithContent {
                val p = reveal.value
                val center = if (buttonPosition.isSpecified) buttonPosition else Offset(size.width / 2f, size.height * .8f)
                val farX = max(center.x, size.width - center.x)
                val farY = max(center.y, size.height - center.y)
                val radius = hypot(farX, farY) * p
                val path = Path().apply { addOval(Rect(center - Offset(radius, radius), center + Offset(radius, radius))) }
                clipPath(path) { this@drawWithContent.drawContent() }
            }
            Box(Modifier.fillMaxSize().then(revealModifier)) {
                lessons {
                    showWelcome = true
                    entering = false
                }
            }
        }
        if (entering) {
            BackHandler { /* Finish the short reveal before handling navigation. */ }
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable
private fun WelcomeStage(
    warm: Boolean,
    reduceMotion: Boolean,
    entering: Boolean,
    onClose: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier,
    onButtonPosition: (Offset) -> Unit
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .5f
    val paper = if (dark) Color(0xFF151515) else Color.White
    val ink = if (dark) Color(0xFFF1F1EF) else Color(0xFF242424)
    val muted = if (dark) Color(0xFFB8B8B4) else Color(0xFF686864)
    val art = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val copy = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val action = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { art.snapTo(1f); copy.snapTo(1f); action.snapTo(1f) }
        else {
            // Like the reference provision flow, admission, copy and action have separate timing.
            launch {
                art.animateTo(.92f, tween(480, easing = FastOutSlowInEasing))
                art.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            }
            launch { delay(220); copy.animateTo(1f, tween(850)) }
            launch { delay(800); action.animateTo(1f, tween(420)) }
        }
    }
    BoxWithConstraints(modifier.background(paper).safeDrawingPadding()) {
        val compact = maxHeight < 650.dp
        val artHeight = if (compact) 210.dp else 300.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (warm) "Gnomon" else "Lumen", color = muted, fontSize = 14.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = muted)) { Text("稍后体验", fontSize = 12.sp) }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(if (compact) 8.dp else 35.dp))
                PaperGuideArt(0, warm, dark, Modifier.fillMaxWidth().height(artHeight).graphicsLayer {
                    alpha = art.value
                    scaleX = .72f + .28f * art.value; scaleY = scaleX
                    translationY = (1f - art.value) * 38.dp.toPx()
                })
                Column(Modifier.fillMaxWidth().padding(top = 28.dp).graphicsLayer {
                    alpha = copy.value
                    translationY = (1f - copy.value) * 34.dp.toPx()
                }) {
                    Text(if (warm) "Gnomon" else "Lumen", color = ink, fontSize = 40.sp, lineHeight = 49.sp,
                        fontWeight = if (warm) FontWeight.Normal else FontWeight.Light,
                        fontFamily = if (warm) androidx.compose.ui.text.font.FontFamily.Serif else androidx.compose.ui.text.font.FontFamily.SansSerif)
                    Text("课程表", color = ink, fontSize = 24.sp, modifier = Modifier.padding(top = 2.dp))
                    Text("几步说明，学会查课、同步和提醒。", color = muted, fontSize = 14.sp, lineHeight = 24.sp,
                        modifier = Modifier.padding(top = 18.dp, bottom = 24.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 22.dp).graphicsLayer {
                alpha = action.value; translationY = (1f - action.value) * 12.dp.toPx()
            }, verticalAlignment = Alignment.CenterVertically) {
                Text("开始了解", color = ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
                PaperGuideArrow(warm, dark, reduceMotion, "开始了解，进入操作指南",
                    modifier = Modifier.onGloballyPositioned { onButtonPosition(it.boundsInRoot().center) },
                    enabled = action.value > .95f && !entering, onClick = onStart)
            }
        }
    }
}
