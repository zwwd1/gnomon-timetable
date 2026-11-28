package cn.scvtc.campus.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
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
    initiallyRead: Boolean,
    onReadingConfirmed: () -> Unit,
    onFinish: () -> Unit,
    onWelcomeVisibilityChanged: (Boolean) -> Unit = {},
    lessons: @Composable (onBack: () -> Unit, onComplete: () -> Unit) -> Unit
) {
    var step by rememberSaveable { mutableStateOf(GuideStep.initial(initialPage, initiallyRead)) }
    var acknowledged by rememberSaveable { mutableStateOf(initiallyRead) }
    val showWelcome = step == GuideStep.Welcome
    LaunchedEffect(showWelcome) { onWelcomeVisibilityChanged(showWelcome) }
    var entering by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(if (showWelcome) 0f else 1f) }
    val scope = rememberCoroutineScope()
    var rootPosition by remember { mutableStateOf(Offset.Zero) }
    var buttonPosition by remember { mutableStateOf(Offset.Unspecified) }
    val start: () -> Unit = {
        if (!entering) scope.launch {
            entering = true
            reveal.snapTo(0f)
            if (!reduceMotion) reveal.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            step = GuideStep.afterWelcome(acknowledged)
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
                val center = if (buttonPosition.isSpecified) buttonPosition else Offset(size.width / 2f, size.height * .8f)
                val radius = hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y)) * reveal.value
                val path = Path().apply { addOval(Rect(center - Offset(radius, radius), center + Offset(radius, radius))) }
                clipPath(path) { this@drawWithContent.drawContent() }
            }
            Box(Modifier.fillMaxSize().then(revealModifier)) {
                val visibleStep = if (entering) GuideStep.afterWelcome(acknowledged) else step
                androidx.compose.animation.AnimatedContent(visibleStep,
                    transitionSpec = {
                        if (reduceMotion) androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
                        else (androidx.compose.animation.fadeIn(tween(240, delayMillis = 70)) +
                            androidx.compose.animation.slideInVertically(tween(300)) { it / 24 }) togetherWith
                            androidx.compose.animation.fadeOut(tween(120))
                    }, label = "guideStages") { current ->
                    if (current != GuideStep.Lessons && current != GuideStep.Welcome) BackHandler { step = current.back() }
                    when (current) {
                        GuideStep.Notice -> GuideNotice(acknowledged, { step = current.back() }) {
                            acknowledged = true
                            onReadingConfirmed()
                            step = current.afterReading(true)
                        }
                        GuideStep.Readiness -> GuideReadiness({ step = current.back() }, { step = GuideStep.Lessons })
                        GuideStep.Lessons -> lessons({ step = GuideStep.Readiness }, { step = GuideStep.Complete })
                        GuideStep.Complete -> GuideCompletion(warm, reduceMotion, { step = current.back() }, onFinish)
                        GuideStep.Welcome -> Unit
                    }
                }
            }
        }
        if (entering) {
            BackHandler { }
            Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            })
        }
    }
}

@Composable
private fun WelcomeStage(warm: Boolean, reduceMotion: Boolean, entering: Boolean,
    onClose: () -> Unit, onStart: () -> Unit, modifier: Modifier, onButtonPosition: (Offset) -> Unit) {
    val scale = remember { Animatable(if (reduceMotion) 1f else .86f) }
    val alpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val action = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { scale.snapTo(1f); alpha.snapTo(1f); action.snapTo(1f) }
        else {
            launch { scale.animateTo(1f, spring(dampingRatio = .76f, stiffness = 270f)) }
            launch { delay(40); alpha.animateTo(1f, tween(340)) }
            launch { delay(160); action.animateTo(1f, spring(dampingRatio = .82f, stiffness = 300f)) }
        }
    }
    val ctaEnabled = action.value > .6f && !entering
    Box(modifier.background(Color(0xFF151D2A)).drawWithContent {
        val halo = if (warm) Color(0xFF3F5972) else Color(0xFF374B66)
        drawRect(Brush.radialGradient(
            listOf(halo, Color(0xFF1B2A3B), Color(0xFF151D2A)),
            center = Offset(size.width * .5f, size.height * .38f),
            radius = size.height * .62f
        ))
        drawContent()
    }) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .clip(com.kyant.shapes.Capsule())
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), com.kyant.shapes.Capsule())
                        .clickable(role = Role.Button, onClick = onClose)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("跳过", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.90f))
                }
            }
            Spacer(Modifier.weight(.28f))
            Box(
                Modifier
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
                    .size(112.dp),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.xiaomanjun.sleepdownschedule.R.drawable.brand_app_icon),
                    contentDescription = if (warm) "Gnomon 标志" else "Lumen 标志",
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                if (warm) "Gnomon" else "Lumen",
                fontSize = 42.sp,
                lineHeight = 48.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                color = Color.White,
                modifier = Modifier
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
            )
            Text(
                "校园课程表",
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White.copy(alpha = 0.86f),
                modifier = Modifier.padding(top = 8.dp).graphicsLayer { this.alpha = alpha.value }
            )
            Spacer(Modifier.weight(.32f))
            Row(
                modifier = Modifier
                    .onGloballyPositioned { onButtonPosition(it.boundsInRoot().center) }
                    .graphicsLayer {
                        this.alpha = action.value
                        translationY = if (reduceMotion) 0f else (1f - action.value) * 18.dp.toPx()
                    }
                    .heightIn(min = 54.dp)
                    .clip(com.kyant.shapes.Capsule())
                    .background(Color.White.copy(alpha = if (ctaEnabled) 0.22f else 0.10f))
                    .border(1.2.dp, Color.White.copy(alpha = 0.42f), com.kyant.shapes.Capsule())
                    .clickable(enabled = ctaEnabled, role = Role.Button, onClick = onStart)
                    .semantics { contentDescription = "开始了解，进入操作演示" }
                    .padding(horizontal = 30.dp, vertical = 15.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("开始体验", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(.12f))
        }
    }
}
