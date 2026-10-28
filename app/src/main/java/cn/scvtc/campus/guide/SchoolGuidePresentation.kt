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
import androidx.compose.ui.viewinterop.AndroidView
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
    val ink = if (dark) Color(0xFFF4F5FA) else Color(0xFF20283C)
    val secondary = if (dark) Color(0xFFCBD1DF) else Color(0xFF5C6476)
    val accent = if (warm) { if (dark) Color(0xFFF3CDA0) else Color(0xFF886133) }
        else if (dark) Color(0xFFBBC9FF) else Color(0xFF465B9B)
    val logo = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val copy = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val action = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            logo.snapTo(1f); copy.snapTo(1f); action.snapTo(1f)
        } else {
            launch { logo.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
            launch { delay(220); copy.animateTo(1f, tween(900)) }
            launch { delay(850); action.animateTo(1f, tween(450)) }
        }
    }
    Box(modifier) {
        AndroidView(factory = { WelcomeLightField(it) }, modifier = Modifier.matchParentSize(),
            update = { it.configure(warm, dark, !reduceMotion && !entering) })
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val compact = maxHeight < 500.dp
            val heroGap = if (compact) 22.dp else maxHeight * .17f
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) { Text("稍后体验", color = secondary) }
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(heroGap))
                    Box(Modifier.size(92.dp).graphicsLayer {
                        alpha = logo.value
                        scaleX = .55f + .45f * logo.value
                        scaleY = scaleX
                    }.clip(RoundedCornerShape(if (warm) 32.dp else 28.dp))
                        .background(Brush.linearGradient(if (warm) listOf(Color(0xFFEBC79C).copy(alpha = .42f), Color(0xFFB9987B).copy(alpha = .12f))
                            else listOf(Color(0xFFA9D9FF).copy(alpha = .45f), Color(0xFF9E8DDF).copy(alpha = .17f))))
                        .border(.8.dp, Color.White.copy(alpha = if (dark) .5f else .8f), RoundedCornerShape(if (warm) 32.dp else 28.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(if (warm) Icons.Outlined.WbSunny else Icons.Outlined.AutoAwesome, null, tint = ink, modifier = Modifier.size(48.dp))
                    }
                    Column(Modifier.fillMaxWidth().padding(top = 23.dp).graphicsLayer {
                        alpha = copy.value
                        translationY = (1f - copy.value) * 28.dp.toPx()
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (warm) "Gnomon" else "Lumen", color = ink, fontSize = 46.sp, lineHeight = 54.sp,
                            fontWeight = FontWeight.Light, letterSpacing = 1.sp, textAlign = TextAlign.Center)
                        Text("课程表", color = secondary, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                        Spacer(Modifier.height(20.dp))
                        Text(if (warm) "把时间，留给热爱的事" else "一束微光，照亮校园",
                            color = ink, fontSize = 18.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
                        Text("课表 · 成绩 · 校园", color = secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                    Spacer(Modifier.height(28.dp))
                }
                Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = if (compact) 12.dp else 40.dp)
                    .graphicsLayer { alpha = action.value; scaleX = .9f + .1f * action.value; scaleY = scaleX },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(68.dp).onGloballyPositioned { onButtonPosition(it.boundsInRoot().center) }
                        .clip(CircleShape).background(if (dark) Color.White.copy(alpha = .17f) else Color.White.copy(alpha = .7f))
                        .border(1.dp, Color.White.copy(alpha = if (dark) .55f else .95f), CircleShape)
                        .clickable(enabled = action.value > .95f && !entering, role = Role.Button, onClick = onStart)
                        .semantics { contentDescription = "开始探索，进入六步图文指南" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = ink, modifier = Modifier.size(27.dp))
                    }
                    Text("开始探索", color = ink, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
                    Text("按自己的节奏，认识你的校园生活", color = secondary, fontSize = 11.sp,
                        modifier = Modifier.padding(top = 10.dp), textAlign = TextAlign.Center)
                }
            }
        }
    }
}
