package cn.scvtc.campus.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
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
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var resumed by remember(life) { mutableStateOf(life.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = life.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer) }
    }
    val scale = remember { Animatable(if (reduceMotion) 1f else .5f) }
    val alpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val action = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var originY by remember { mutableFloatStateOf(.43f) }
    var rootTop by remember { mutableFloatStateOf(0f) }
    var rootHeight by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) { scale.snapTo(1f); alpha.snapTo(1f); action.snapTo(1f) }
        else {
            launch { scale.animateTo(.95f, tween(440, easing = androidx.compose.animation.core.CubicBezierEasing(.39f,.575f,.565f,1f)))
                scale.animateTo(1f, tween(700, easing = androidx.compose.animation.core.CubicBezierEasing(.215f,.61f,.355f,1f))) }
            launch { delay(60); alpha.animateTo(1f, tween(320)) }
            launch { delay(1340); action.animateTo(1f, tween(450)) }
        }
    }
    Box(modifier.background(Color(0xFF060B15)).onGloballyPositioned {
        rootTop = it.positionInRoot().y; rootHeight = it.size.height.toFloat().coerceAtLeast(1f)
    }) {
        androidx.compose.ui.viewinterop.AndroidView(factory = { WelcomeLightField(it) },
            update = { it.configure(warm, resumed, reduceMotion, originY) }, modifier = Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = .72f))) { Text("稍后体验", fontSize = 12.sp) }
            }
            Spacer(Modifier.weight(.30f))
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.xiaomanjun.sleepdownschedule.R.drawable.brand_mark_cutout),
                contentDescription = if (warm) "Gnomon 镂空标志" else "Lumen 镂空标志",
                modifier = Modifier.size(92.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value })
            Spacer(Modifier.height(22.dp))
            Text(if (warm) "Gnomon" else "Lumen", fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Medium,
                color = Color.White, modifier = Modifier.onGloballyPositioned {
                    originY = (it.boundsInRoot().center.y - rootTop) / rootHeight
                }.graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value })
            Text("课程表", fontSize = 17.sp, color = Color.White.copy(alpha = .8f),
                modifier = Modifier.padding(top = 5.dp).graphicsLayer { this.alpha = alpha.value })
            Spacer(Modifier.weight(.32f))
            Text("先看演示，再开始你的校园日常", fontSize = 13.sp, color = Color.White.copy(alpha = .76f),
                modifier = Modifier.graphicsLayer { this.alpha = action.value })
            Spacer(Modifier.height(20.dp))
            PaperGuideArrow(warm, true, reduceMotion, "开始了解，进入操作演示",
                modifier = Modifier.onGloballyPositioned { onButtonPosition(it.boundsInRoot().center) }
                    .graphicsLayer { this.alpha = action.value; scaleX = .9f + .1f * action.value; scaleY = scaleX },
                enabled = action.value > .98f && !entering, circular = true, onClick = onStart)
            Spacer(Modifier.weight(.14f))
        }
    }
}
