package cn.scvtc.campus.guide

import android.graphics.Paint
import cn.scvtc.campus.motion.CoursePressFeedbackMotion
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.*

@Immutable
internal data class GuideSceneLook(val corner: Float = 3f, val opacity: Float = .9f,
    val highlight: Float = .35f, val pressAmplitude: Float = .03f,
    val start: String = "08:30", val end: String = "09:15") {
    val startHour = start.substringBefore(':').toIntOrNull()?.coerceIn(0,23) ?: 8
    val startMinute = start.substringAfter(':',"30").toIntOrNull()?.coerceIn(0,59) ?: 30
    val endHour = end.substringBefore(':').toIntOrNull()?.coerceIn(0,23) ?: 9
    val endMinute = end.substringAfter(':',"15").toIntOrNull()?.coerceIn(0,59) ?: 15
}

internal data class GuideCoursePose(val rect: Rect, val sourceAlpha: Float,
    val contentAlpha: Float, val corner: Float)

internal fun sceneCaption(page: Int, variant: Int, warm: Boolean): String = when (page) {
    0 -> listOf("学校账号登录", "遇到学校验证", "离线查看课表")
    1 -> listOf("点按看详情", if (warm) "长按编辑复制" else "长按提醒复制", "切换视图周次")
    2 -> listOf("设第一周周一", "调整每节时间", "提醒与通知")
    3 -> listOf("手动刷新课表", "成绩与学分", "会话过期重连")
    4 -> if (warm) listOf("创建完整备份", "导出课表文件", "恢复前核对")
        else listOf("CSV 表格", "ICS 日历", "HTML 课表")
    else -> listOf("玻璃与圆角", "桌面小组件", "校园服务与 AI")
}[variant.coerceIn(0, 2)]

private val GuideCameraEase = CubicBezierEasing(.4f,0f,.2f,1f)
private val GuideFingerXEase = CubicBezierEasing(.15f,.7f,.3f,1f)
private val GuideFingerYEase = CubicBezierEasing(.45f,0f,.25f,1f)

/** Each feature owns three separate scenes. Only its settled, visible scene has a frame clock. */
@Composable
internal fun GuideScenePlayer(page: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduceMotion: Boolean, modifier: Modifier = Modifier, look: GuideSceneLook? = null,
    onStep: (Int) -> Unit) {
    // Matching end pages let the loop continue forward without a two-page reverse jump.
    val pager = key(page) { rememberPagerState(initialPage = 1) { 5 } }
    val scope = rememberCoroutineScope()
    val callback by rememberUpdatedState(onStep)
    val currentLook = look ?: currentGuideSceneLook()
    val (visible, bounds) = rememberGuidePreviewVisibility()
    var replay by remember { mutableIntStateOf(0) }
    val selectedVariant = (pager.settledPage + 2) % 3
    LaunchedEffect(page, pager.settledPage) {
        if (!pager.isScrollInProgress) when (pager.settledPage) {
            0 -> pager.scrollToPage(3)
            4 -> pager.scrollToPage(1)
            else -> callback(selectedVariant)
        }
    }
    val palette = guideCanvasColors(dark)
    val stageBg = if (dark) Color(0xFF0B1429) else Color(0xFFE9EFFC)
    Column(modifier.fillMaxWidth().onGloballyPositioned(bounds)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(276.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(stageBg)
        ) {
            HorizontalPager(
                pager,
                Modifier.fillMaxSize().semantics {
                    collectionInfo = CollectionInfo(1, 3)
                },
                beyondViewportPageCount = 0
            ) { slot ->
                val variant = (slot + 2) % 3
                SceneActor(
                    page, variant, warm, dark,
                    active && visible && slot in 1..3 && !pager.isScrollInProgress && pager.settledPage == slot,
                    reduceMotion, currentLook, replay
                ) {
                    scope.launch {
                        if (!active || !visible || pager.isScrollInProgress || pager.settledPage != slot) return@launch
                        pager.animateScrollToPage(slot + 1, animationSpec = tween(220, easing = GuideCameraEase))
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { index ->
                val isSelected = selectedVariant == index
                val pillFill by animateColorAsState(
                    targetValue = if (isSelected) palette.accentSoft else Color.Transparent,
                    animationSpec = if (reduceMotion) snap() else tween(180),
                    label = "scene-tab-fill"
                )
                val pillBorder by animateColorAsState(
                    targetValue = if (isSelected) palette.accentBorder else palette.cardBorder.copy(alpha = if (dark) 0.08f else 0.7f),
                    animationSpec = if (reduceMotion) snap() else tween(180),
                    label = "scene-tab-border"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(Capsule())
                        .background(pillFill)
                        .border(1.dp, pillBorder, Capsule())
                        .clickable(role = Role.Tab) {
                            scope.launch {
                                if (!pager.isScrollInProgress && selectedVariant == index) replay++
                                else if (reduceMotion) pager.scrollToPage(index + 1)
                                else pager.animateScrollToPage(index + 1, animationSpec = tween(220, easing = GuideCameraEase))
                            }
                        }
                        .semantics {
                            contentDescription = sceneCaption(page, index, warm)
                            selected = isSelected
                        }
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = sceneCaption(page, index, warm),
                        fontSize = 10.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) palette.accent else palette.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneActor(page: Int, variant: Int, warm: Boolean, dark: Boolean, active: Boolean,
    reduced: Boolean, look: GuideSceneLook, replay: Int, onDone: () -> Unit) {
    val clock = remember(page, variant) { Animatable(if (reduced) guideReducedSceneElapsed(page,variant,warm) else 0f) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
    } }
    val focused = LocalWindowInfo.current.isWindowFocused
    val latestLook by rememberUpdatedState(look)
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(page, variant, warm, active, focused, reduced, replay) {
        if (reduced) clock.snapTo(guideReducedSceneElapsed(page,variant,warm))
        else if (active && focused) {
            clock.snapTo(0f)
            val duration = guideSceneDurationMillis(page, variant, warm)
            clock.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
            done()
        }
    }
    Canvas(Modifier.fillMaxSize().clipToBounds().semantics {
        contentDescription = "操作示意：${sceneCaption(page, variant, warm)}。示例不操作真实账号或课表。"
    }) { ScenePainter(this, paint, warm, dark, latestLook).draw(page, variant, clock.value, reduced) }
}

private fun ease(a: Float, b: Float, p: Float): Float {
    val q = ((p-a)/(b-a)).coerceIn(0f, 1f); return q*q*(3f-2f*q)
}

internal fun demoSpring(ms: Float, damping: Float, stiffness: Float): Float {
    if (ms <= 0) return 0f
    val w = sqrt(stiffness); val t = ms / 1000f
    if (damping >= .999f) return 1f - (1f+w*t)*exp(-w*t)
    val d = sqrt(1f-damping*damping)
    return 1f-exp(-damping*w*t)*(cos(w*d*t)+damping/d*sin(w*d*t))
}

private class ScenePainter(private val s: DrawScope, private val paint: Paint,
    private val g: Boolean, private val dark: Boolean, private val look: GuideSceneLook) {
    private val phone = Color(if (dark) 0xFF1A2234 else 0xFFF9FBFF)
    private val phoneWallTop = Color(if (dark) 0xFF1B2949 else 0xFFE9F0FF)
    private val phoneWallBottom = Color(if (dark) 0xFF141C2E else 0xFFF8FAFF)
    private val stroke = Color(if (dark) 0xFF6D7E9D else 0xFFBAC5D8)
    private val tile = Color(if (dark) 0xFF28344B else 0xFFE8EEF8)
    private val panel = Color(if (dark) 0xFF253047 else 0xFFFFFFFF)
    private val ink = Color(if (dark) 0xFFEDF2FC else 0xFF1E293B)
    private val muted = Color(if (dark) 0xFF99A9C4 else 0xFF64748B)
    private val blue = Color(if (dark) 0xFF4D94FF else 0xFF1E6FFF)
    private val green = Color(if (dark) 0xFF30D158 else 0xFF22C55E)
    private val coral = Color(if (dark) 0xFFEC4899 else 0xFFF43F5E)
    private val teal = Color(if (dark) 0xFF14B8A6 else 0xFF0D9488)
    private val violet = Color(if (dark) 0xFF8B5CF6 else 0xFF7C3AED)
    private val amber = Color(if (dark) 0xFFF59E0B else 0xFFD97706)
    private var fingerX = 52f; private var fingerY = 139f
    private var arrival = 350f; private var travel = 370f; private var lift = 820f
    private var pressure = 0f

    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 5f, c: Color = tile, a: Float = 1f) = with(s) {
        drawRoundRect(c.copy(alpha = c.alpha * a.coerceIn(0f, 1f)), Offset(x, y), Size(w, h), CornerRadius(r))
    }
    private fun edge(x: Float, y: Float, w: Float, h: Float, r: Float = 5f, a: Float = .6f, c: Color = stroke) = with(s) {
        drawRoundRect(c.copy(alpha = a.coerceIn(0f, 1f)), Offset(x, y), Size(w, h), CornerRadius(r), style = Stroke(.6f))
    }
    private fun text(value: String, x: Float, y: Float, size: Float = 4.5f, c: Color = ink, a: Float = 1f) {
        paint.textAlign = Paint.Align.LEFT
        paint.color = c.copy(alpha = c.alpha * a.coerceIn(0f, 1f)).toArgb(); paint.textSize = size
        s.drawContext.canvas.nativeCanvas.drawText(value, x, y, paint)
    }
    private fun textCentered(value: String, cx: Float, cy: Float, size: Float = 4.5f, c: Color = ink, a: Float = 1f) {
        paint.textAlign = Paint.Align.CENTER
        paint.color = c.copy(alpha = c.alpha * a.coerceIn(0f, 1f)).toArgb(); paint.textSize = size
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        s.drawContext.canvas.nativeCanvas.drawText(value, cx, baseline, paint)
        paint.textAlign = Paint.Align.LEFT
    }
    private fun line(x: Float, y: Float, endX: Float, endY: Float, a: Float = .25f, c: Color = stroke) = with(s) {
        drawLine(c.copy(alpha = a.coerceIn(0f, 1f)), Offset(x, y), Offset(endX, endY), .4f)
    }
    private fun vecPlus(cx: Float, cy: Float, r: Float, c: Color = ink, a: Float = 1f) = with(s) {
        val color = c.copy(alpha = a.coerceIn(0f, 1f))
        drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), 0.75f, StrokeCap.Round)
        drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), 0.75f, StrokeCap.Round)
    }
    private fun vecDots(cx: Float, cy: Float, c: Color = ink, a: Float = 1f) = with(s) {
        val color = c.copy(alpha = a.coerceIn(0f, 1f))
        listOf(-2.1f, 0f, 2.1f).forEach { dx -> drawCircle(color, 0.72f, Offset(cx + dx, cy)) }
    }
    private fun vecRefresh(cx: Float, cy: Float, r: Float, c: Color = ink, a: Float = 1f) = with(s) {
        val color = c.copy(alpha = a.coerceIn(0f, 1f))
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 275f,
            useCenter = false,
            topLeft = Offset(cx - r, cy - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(0.75f, cap = StrokeCap.Round)
        )
        val ax = cx + r * 0.57f
        val ay = cy - r * 0.82f
        val head = Path().apply {
            moveTo(ax + 1.4f, ay + 0.1f)
            lineTo(ax - 0.7f, ay - 1.1f)
            lineTo(ax - 0.6f, ay + 1.1f)
            close()
        }
        drawPath(head, color)
    }
    private fun vecChevronRight(cx: Float, cy: Float, r: Float, c: Color = muted, a: Float = 1f) = with(s) {
        val p = Path().apply {
            moveTo(cx - r * 0.4f, cy - r)
            lineTo(cx + r * 0.55f, cy)
            lineTo(cx - r * 0.4f, cy + r)
        }
        drawPath(p, c.copy(alpha = a.coerceIn(0f, 1f)), style = Stroke(0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    private fun vecChevronDown(cx: Float, cy: Float, r: Float, c: Color = muted, a: Float = 1f) = with(s) {
        val p = Path().apply {
            moveTo(cx - r, cy - r * 0.35f)
            lineTo(cx, cy + r * 0.55f)
            lineTo(cx + r, cy - r * 0.35f)
        }
        drawPath(p, c.copy(alpha = a.coerceIn(0f, 1f)), style = Stroke(0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    private fun vecCloseX(cx: Float, cy: Float, r: Float, c: Color = muted, a: Float = 1f) = with(s) {
        val color = c.copy(alpha = a.coerceIn(0f, 1f))
        drawLine(color, Offset(cx - r, cy - r), Offset(cx + r, cy + r), 0.75f, StrokeCap.Round)
        drawLine(color, Offset(cx + r, cy - r), Offset(cx - r, cy + r), 0.75f, StrokeCap.Round)
    }
    private fun drawSwitch(x: Float, y: Float, progress: Float) {
        val trackColor = lerp(muted.copy(alpha = 0.35f), green, progress.coerceIn(0f, 1f))
        box(x, y, 16f, 8.6f, 4.3f, trackColor, 1f)
        box(x + 1.1f + 7.2f * progress.coerceIn(0f, 1f), y + 1.1f, 6.6f, 6.4f, 3.2f, Color.White, .96f)
    }
    private fun drawCourseTile(
        x: Float, y: Float, w: Float, h: Float,
        tint: Color, nameLine1: String, nameLine2: String, room: String,
        r: Float = 3f, alpha: Float = 1f
    ) {
        val fill = tint.copy(alpha = (if (dark) 0.28f else 0.16f) * look.opacity.coerceIn(0.45f, 1f))
        box(x, y, w, h, r, fill, alpha)
        edge(x, y, w, h, r, 0.45f * alpha, tint)
        box(x + 0.9f, y + 2.4f, 0.9f, h - 4.8f, 0.45f, tint, 0.85f * alpha)
        val labelInk = if (dark) Color.White else Color(0xFF1E293B)
        text(nameLine1, x + 2.4f, y + 6.0f, 3.0f, labelInk, alpha)
        text(nameLine2, x + 2.4f, y + 9.8f, 3.0f, labelInk, alpha)
        text(room, x + 2.4f, y + 15.2f, 2.35f, muted, alpha)
    }
    private fun press(t: Float, a: Float, b: Float, c: Float, d: Float) = ease(a, b, t) * (1 - ease(c, d, t))
    private fun cardPress(t: Float, down: Float, up: Float): Float {
        val reached = demoSpring(min(t, up) - down, CoursePressFeedbackMotion.Damping, CoursePressFeedbackMotion.Stiffness)
        return (reached * (1 - demoSpring(t - up, CoursePressFeedbackMotion.Damping, CoursePressFeedbackMotion.Stiffness))).coerceIn(0f, 1f)
    }
    private fun shine(x: Float, y: Float, w: Float, h: Float, r: Float, p: Float) = with(s) {
        if (p <= .001f) return@with
        val amount = p.coerceIn(0f, 1f)
        val brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = .5f), Color.Transparent),
            center = Offset(fingerX.coerceIn(x, x + w), fingerY.coerceIn(y, y + h)), radius = max(w, h) * 1.2f
        )
        drawRoundRect(brush, Offset(x, y), Size(w, h), CornerRadius(r), alpha = amount * look.highlight.coerceIn(0f, .8f))
        drawRoundRect(Color.White.copy(alpha = .68f * amount), Offset(x, y), Size(w, h), CornerRadius(r), style = Stroke(.8f))
    }
    private fun finger(x: Float, y: Float, from: Float = 350f, ms: Float = 370f, up: Float = 820f) {
        fingerX = x; fingerY = y; arrival = from; travel = ms; lift = up
    }

    fun draw(page: Int, variant: Int, time: Float, reduced: Boolean) = with(s) {
        val t = guideSceneSourceTime(page, variant, time)
        val duration = guideSceneDurationMillis(page, variant, g).toFloat()
        val focus = if (reduced) 1f else GuideCameraEase.transform((time / 380f).coerceIn(0f, 1f)) *
            (1 - GuideCameraEase.transform(((time - duration + 420f) / 360f).coerceIn(0f, 1f)))
        val detailFocus = ease(820f, 1250f, t) * (1 - ease(2480f, 2900f, t))
        val targetY = when {
            page == 1 && variant == 0 -> if (g) 122f - 14f * detailFocus else 82f + 56f * detailFocus
            page == 1 && variant == 1 -> if (g) 106f else 102f
            page == 1 -> 108f - 46f * ease(1750f, 2250f, t)
            page == 2 && g && variant == 1 -> 112f - 44f * ease(3450f, 3820f, t) * (1 - ease(4380f, 4800f, t))
            page == 2 -> 114f
            else -> 116f
        }
        val base = min(size.width / 118f, size.height / 232f)
        val wideScale = base * .94f
        val nearScale = base * (if (page == 2) 1.28f else if (page == 1) 1.22f else 1.18f)
        val scale = wideScale + (nearScale - wideScale) * focus
        val wideOrigin = Offset(size.width / 2f - 50f * wideScale, size.height / 2f - 108f * wideScale)
        val nearOrigin = Offset(size.width / 2f - 50f * nearScale, size.height / 2f - targetY * nearScale)
        val origin = wideOrigin + (nearOrigin - wideOrigin) * focus
        pressure = press(t, 720f, 810f, 820f, 1010f)
        withTransform({ translate(origin.x, origin.y); scale(scale, scale, Offset.Zero) }) {
            // 柔和机身阴影与液态玻璃渐变壁纸内衬
            drawRoundRect(
                Color.Black.copy(alpha = if (dark) 0.34f else 0.10f),
                Offset(-1.2f, 2.2f), Size(102.4f, 217.6f), CornerRadius(14.5f)
            )
            drawRoundRect(
                Brush.verticalGradient(listOf(phoneWallTop, phoneWallBottom)),
                Offset.Zero, Size(100f, 216f), CornerRadius(13.5f)
            )
            edge(0f, 0f, 100f, 216f, 13.5f, if (dark) .48f else .85f, if (dark) stroke else Color.White)
            // 顶部灵动岛胶囊与底部 Home 指示条
            box(40f, 4.0f, 20f, 3.2f, 1.6f, Color.Black, if (dark) .68f else .22f)
            box(37f, 209f, 26f, 1.8f, 1f, stroke, .48f)
            if (page != 1 && !(g && page == 2 && variant == 1)) {
                text(
                    when (page) {
                        2 -> "课表设置"
                        3 -> "教务与成绩"
                        4 -> "备份与导出"
                        5 -> "外观与工具"
                        else -> "连接学校"
                    },
                    9f, 17f, 5.2f
                )
            }
            when (page) {
                0 -> connection(variant, t)
                1 -> if (variant == 2) weekSwitch(t) else course(variant, t)
                2 -> when (variant) { 0 -> calendar(t); 1 -> bell(t); else -> notification(t) }
                3 -> when (variant) { 0 -> sync(t); 1 -> grades(t); else -> reconnect(t) }
                4 -> backup(variant, t)
                else -> when (variant) { 0 -> appearance(t); 1 -> widget(t); else -> services(t) }
            }
        }
        if (!reduced) {
            val a = ((t - arrival) / travel).coerceIn(0f, 1f)
            val ax = GuideFingerXEase.transform(a); val ay = GuideFingerYEase.transform(a)
            val shown = ease(arrival, arrival + 100, t) * (1 - ease(lift, lift + 300, t))
            val at = origin + Offset(fingerX + 14 * (1 - ax), fingerY - 13 * (1 - ay)) * scale
            val r = 6.5.dp.toPx()
            val pClamped = pressure.coerceIn(0f, 1f)
            if (shown > .001f) {
                drawCircle(blue.copy(alpha = .24f * shown * (0.45f + pClamped)), r * (1.25f + .7f * pClamped), at)
                drawCircle(Color.White.copy(alpha = .85f * shown), r * (0.95f - .12f * pClamped), at)
                drawCircle(blue.copy(alpha = .78f * shown), r * (0.72f - .10f * pClamped), at)
            }
            val ring = ease(lift, lift + 560, t)
            if (ring > 0 && ring < 1) {
                drawCircle(
                    blue.copy(alpha = .50f * (1 - ring)),
                    r * (1.15f + 2.2f * ring),
                    origin + Offset(fingerX, fingerY) * scale,
                    style = Stroke(1.3.dp.toPx())
                )
            }
        }
    }

    private val courseRect get() = if (g) Rect(12f, 112f, 24f, 144f) else Rect(17f, 48f, 27.7f, 77f)
    private val courseName get() = if (g) "高等数学" else "数据结构"
    private fun scheduleHeader(week: Int = 8, day: Boolean = false) {
        if (g) {
            text("第 ${week} 周", 6f, 13f, 3.1f, muted)
            text("10月30日 周五", 6f, 20.5f, 5.6f)
            listOf(65f, 78f, 90f).forEach { x ->
                box(x - 5f, 10f, 10f, 10f, 5f, panel, .85f)
                edge(x - 5f, 10f, 10f, 10f, 5f, .45f)
            }
            vecPlus(65f, 15f, 2.3f, ink)
            vecDots(78f, 15f, ink)
            vecRefresh(90f, 15f, 2.3f, blue)
        } else {
            text("10月30日", 5f, 18f, 7.2f)
            vecChevronDown(32f, 16f, 1.5f, muted)
            text("开学日期待设置", 6f, 25f, 3.1f, muted)
            box(55f, 9f, 22f, 11f, 5.5f, tile, .6f)
            box(if (day) 56f else 66f, 10f, 10f, 9f, 4.5f, panel, .9f)
            textCentered("日", 61f, 14.5f, 3.7f)
            textCentered("周", 71f, 14.5f, 3.7f)
            box(80f, 9f, 8.5f, 11f, 4.5f, panel, .7f); edge(80f, 9f, 8.5f, 11f, 4.5f, .45f); vecDots(84.2f, 14.5f, ink)
            box(90f, 9f, 8.5f, 11f, 4.5f, panel, .7f); edge(90f, 9f, 8.5f, 11f, 4.5f, .45f); vecRefresh(94.2f, 14.5f, 2.1f, blue)
        }
        if (!g || !day) listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, v ->
            val cx = if (g) 18f + i * 12f else 22.5f + i * 11f
            val y = if (g) 28.5f else 33.5f
            if (i == 4) box(cx - 4.4f, y - 4.2f, 8.8f, 12.2f, 4.4f, blue, .18f)
            textCentered(v, cx, y - 0.5f, 3.0f, if (i == 4) blue else muted)
            textCentered(listOf("26", "27", "28", "29", "30", "31", "1")[i], cx, y + 4.8f, 3.7f, if (i == 4) blue else ink)
        }
        if (g) {
            box(25f, 193f, 50f, 12.5f, 6.2f, panel, .92f); edge(25f, 193f, 50f, 12.5f, 6.2f, .55f)
            box(42.5f, 194.4f, 15f, 9.7f, 4.8f, blue, .16f)
            textCentered("成绩", 33.5f, 199.2f, 2.8f, muted)
            textCentered("课表", 50f, 199.2f, 2.8f, blue)
            textCentered("我的", 66.5f, 199.2f, 2.8f, muted)
        } else {
            box(4f, 193f, 92f, 12.5f, 6.2f, panel, .9f)
            listOf("课程", "课表", "服务中心", "设置").forEachIndexed { i, v -> textCentered(v, 15.5f + i * 23f, 199.2f, 2.8f) }
        }
    }
    private fun grid(week: Int = 8) {
        scheduleHeader(week)
        val starts = GuidePeriodStarts
        val ends = GuidePeriodEnds
        if (!g) edge(5f, 46f, 90f, 145f, 7f, .45f)
        if (g) {
            val ys = listOf(40f, 56f, 80f, 96f, 112f, 128f, 155f, 172f)
            ys.forEachIndexed { i, y ->
                val period = i + 2
                textCentered("${period + 1}", 6.5f, y + 3.2f, 3.5f, ink)
                text(starts[period], 2.4f, y + 8.5f, 2.15f, muted); text(ends[period], 2.4f, y + 12f, 2.15f, muted)
            }
            box(3f, 72.5f, 94f, 5.2f, 2.6f, tile, .55f); textCentered("午休 12:10–14:00", 50f, 75.1f, 2.35f, muted)
            box(3f, 146.5f, 94f, 5.2f, 2.6f, tile, .55f); textCentered("晚休 17:30–19:20", 50f, 149.1f, 2.35f, muted)
            // 多门柔和彩色课程块，呈现真实的 Gnomon 课表视觉
            drawCourseTile(24.5f, 40f, 11.4f, 31f, coral, "大学", "英语", "B108")
            drawCourseTile(36.5f, 80f, 11.4f, 30f, teal, "离散", "数学", "A301")
            drawCourseTile(48.5f, 40f, 11.4f, 31f, violet, "数据", "结构", "C204")
            drawCourseTile(60.5f, 112f, 11.4f, 32f, amber, "软件", "工程", "B405")
        } else repeat(10) { i ->
            val y = 48f + i * 14.2f; text("${i + 1}", 9f, y + 4, 3.8f)
            text(starts[i], 6f, y + 8, 2f, muted); text(ends[i], 6f, y + 11, 2f, muted)
            if (i > 0) line(16f, y - 1, 95f, y - 1, .15f)
        }
        if (!g) {
            repeat(8) { line(16f + it * 11, 46f, 16f + it * 11, 191f, .19f) }
            listOf(Rect(50f, 48f, 60.7f, 77f), Rect(61f, 48f, 71.7f, 77f), Rect(17f, 77f, 27.7f, 106f), Rect(39f, 77f, 49.7f, 106f), Rect(50f, 106f, 60.7f, 135f)).forEachIndexed { i, r ->
                box(r.left, r.top, r.width, r.height, 3f, tile, .5f); edge(r.left, r.top, r.width, r.height, 3f, .55f)
                box(r.left + .3f, r.top + 3, .6f, r.height - 6, .3f, stroke, .5f)
                text(if (i % 2 == 0) "大学" else "课程", r.left + 1, r.top + 5, 3.1f, muted); text(if (i % 2 == 0) "英语" else "安排", r.left + 1, r.top + 9, 3.1f, muted)
            }
        }
    }
    private fun course(variant: Int, t: Float) {
        grid()
        val long = cardPress(t, 3320f, 3830f); val p = if (variant == 1) long else cardPress(t, 720f, 820f)
        val shrink = 1 - look.pressAmplitude.coerceIn(0f, .08f) * p.coerceIn(0f, 1f)
        val source = courseRect; val cx = source.center.x; val cy = source.center.y
        val radius = look.corner.coerceIn(.8f, min(source.width, source.height) * .5f)
        val opening = t < 2480f
        val raw = if (opening) ((t - 820f) / guideCourseOpenMillis()).coerceIn(0f, 1f) else 1 - ((t - 2480f) / guideCourseCloseMillis()).coerceIn(0f, 1f)
        val morphPose = if (g && variant == 0 && t >= 820f && raw > 0f) guideCoursePose(raw, !opening) else null
        val homeAlpha = if (morphPose == null) 1f else 0f
        fingerX = cx; fingerY = cy
        with(s) {
            withTransform({ translate(cx, cy); scale(shrink, shrink, Offset.Zero); translate(-cx, -cy) }) {
                if (g) {
                    val fill = blue.copy(alpha = (if (dark) 0.34f else 0.22f) * look.opacity)
                    box(source.left, source.top, source.width, source.height, radius, fill, homeAlpha)
                    edge(source.left, source.top, source.width, source.height, radius, 0.72f * homeAlpha, blue)
                    box(source.left + .9f, source.top + 2.4f, .9f, source.height - 4.8f, .45f, blue, .95f * homeAlpha)
                    text("高等", source.left + 2.4f, source.top + 6.0f, 3.1f, ink, homeAlpha)
                    text("数学", source.left + 2.4f, source.top + 9.8f, 3.1f, ink, homeAlpha)
                    text("A203", source.left + 2.4f, source.top + 16.0f, 2.45f, muted, homeAlpha)
                    text("示例师", source.left + 2.4f, source.top + 21.0f, 2.35f, muted, homeAlpha)
                } else {
                    box(source.left, source.top, source.width, source.height, radius, tile, look.opacity * .55f * homeAlpha)
                    edge(source.left, source.top, source.width, source.height, radius); box(source.left + .4f, source.top + 3, .7f, source.height - 6, .3f, stroke, .65f)
                    text("数据", source.left + 1, source.top + 5, 3.4f, ink, homeAlpha); text("结构", source.left + 1, source.top + 9, 3.4f, ink, homeAlpha)
                    text("示例", source.left + 1, source.top + 15, 2.7f, muted, homeAlpha); text("教师", source.left + 1, source.top + 19, 2.7f, muted, homeAlpha); text("A203", source.left + 1, source.top + 25, 2.7f, muted, homeAlpha)
                }
                shine(source.left, source.top, source.width, source.height, radius, p * homeAlpha)
            }
        }
        if (variant == 0) {
            if (t >= 820 && raw > 0) {
                box(0f, 0f, 100f, 216f, 13.5f, Color.Black, .20f * raw)
                if (g) {
                    val pose = morphPose ?: guideCoursePose(raw, !opening); val r = pose.rect
                    box(r.left, r.top, r.width, r.height, pose.corner, panel, .98f)
                    edge(r.left, r.top, r.width, r.height, pose.corner, .55f, blue)
                    with(s) {
                        clipRect(r.left, r.top, r.right, r.bottom) {
                            if (pose.sourceAlpha > .001f) {
                                val k = min(r.width / source.width, r.height / source.height)
                                withTransform({ translate(r.left, r.top); scale(k, k, Offset.Zero) }) {
                                    text("高等", 2.4f, 6.0f, 3.1f, ink, pose.sourceAlpha); text("数学", 2.4f, 9.8f, 3.1f, ink, pose.sourceAlpha)
                                    text("A203", 2.4f, 16.0f, 2.45f, muted, pose.sourceAlpha)
                                }
                            }
                            val a = pose.contentAlpha; val x = r.left; val y = r.top
                            text("第 8 周 · 周一", x + 7, y + 11, 3.6f, blue, a)
                            box(x + r.width - 18f, y + 5.5f, 12f, 8f, 4f, tile, a * .8f)
                            textCentered("关闭", x + r.width - 12f, y + 9.5f, 3.3f, ink, a)
                            text("高等数学", x + 7, y + 23, 6.8f, ink, a)
                            box(x + 7, y + 29, r.width - 14f, 20f, 4f, tile, a * .55f)
                            text("上课时间", x + 11, y + 36.5f, 3.2f, muted, a); text("15:50–17:30", x + 11, y + 44.5f, 4.9f, ink, a)
                            box(x + 7, y + 53, r.width - 14f, 20f, 4f, tile, a * .55f)
                            text("上课地点", x + 11, y + 60.5f, 3.2f, muted, a); text("教学楼 A203", x + 11, y + 68.5f, 4.9f, ink, a)
                            text("授课教师 · 示例教师", x + 7, y + 81, 3.5f, muted, a); text("上课周次 · 1–18 周", x + 7, y + 89, 3.5f, muted, a)
                            box(x + r.width - 28f, y + r.height - 15f, 21f, 9.5f, 4.7f, blue, a)
                            textCentered("编辑课程", x + r.width - 17.5f, y + r.height - 10.2f, 3.5f, Color.White, a)
                        }
                    }
                } else {
                    val open = if (opening) guideSheetProgress(t - 820) else raw; val y = 216 - 110 * open
                    box(4f, y, 92f, 106f, 8f, panel); edge(4f, y, 92f, 106f, 8f); box(46f, y + 3, 8f, 1.1f, 1f, stroke, .6f)
                    text("课程详情", 11f, y + 12, 3.6f, muted); vecCloseX(89f, y + 11.5f, 1.8f, muted); text(courseName, 11f, y + 23, 7f)
                    box(10f, y + 30, 38f, 27f); box(52f, y + 30, 38f, 27f); text("上课时间", 13f, y + 37, 3.5f, muted); text("08:30–10:10", 13f, y + 45, 4.1f); text("周一 · 第 1–2 节", 13f, y + 52, 3.4f)
                    text("上课地点", 55f, y + 37, 3.5f, muted); text("教学楼 A203", 55f, y + 47, 4.1f); text("教师  示例教师", 11f, y + 66, 4f, muted); text("周次  1–18 周", 11f, y + 75, 4f, muted)
                    box(10f, y + 83, 80f, 17f); text("课程提醒", 15f, y + 93, 4f); drawSwitch(70f, y + 87.2f, 0.8f)
                }
            }
            finger(
                if (t >= 2100) { if (g) 85f else 89f } else cx,
                if (t >= 2100) { if (g) 68f else 120f } else cy,
                if (t >= 2100) 2140f else 350f,
                if (t >= 2100) 260f else 370f,
                if (t >= 2100) 2480f else 820f
            )
            pressure = if (t >= 2100) cardPress(t, 2400f, 2480f) else p
        } else {
            finger(cx, cy, 3000f, 320f, 3830f); pressure = long
            val menu = guideMenuProgress(t - 3830) * (1 - ease(5400f, 5580f, t))
            if (menu > .001f) {
                val x = if (g) 12f else 9f; val y = if (g) 64f else 88f; val w = if (g) 48f else 82f; val h = if (g) 45f else 48f
                with(s) {
                    withTransform({ translate(x + w / 2, y + h * .9f); scale(.86f + .14f * menu, .86f + .14f * menu, Offset.Zero); translate(-x - w / 2, -y - h * .9f) }) {
                        box(x, y, w, h, 7f, panel, menu * .98f); edge(x, y, w, h, 7f, .55f * menu)
                        if (!g) text(courseName, x + 7, y + 9, 4.5f, muted, menu)
                        (if (g) listOf("快速编辑模式", "编辑单节课", "复制课程", "移除课程") else listOf("开启提醒", "复制教室")).forEachIndexed { i, v ->
                            val at = y + (if (g) 8.5f else 23f) + i * (if (g) 10.2f else 14f)
                            val c = if (g && i == 3) Color(0xFFE5484D) else ink
                            drawCircle(c.copy(alpha = .75f * menu), 1.4f, Offset(x + 6.5f, at - 1.5f))
                            text(v, x + 11f, at, 4.3f, c, menu)
                        }
                    }
                }
            }
        }
    }
    private fun weekSwitch(t: Float) {
        val day = ease(if (g) 3500f else 3100f, if (g) 3820f else 3450f, t)
        if (day < .5f) {
            grid()
            val r = courseRect
            drawCourseTile(r.left, r.top, r.width, r.height, blue, if (g) "高等" else "数据", if (g) "数学" else "结构", "A203")
        } else {
            scheduleHeader(day = true)
            if (g) {
                box(8f, 44f, 84f, 34f, 7f, panel, .85f); edge(8f, 44f, 84f, 34f, 7f, .45f)
                textCentered("今天没有课程", 50f, 57f, 5.2f, ink)
                textCentered("可点顶部「+」添加日程", 50f, 67f, 3.3f, muted)
            } else {
                textCentered("设置开学日期后显示当天课程", 50f, 72f, 4.2f, muted); textCentered("设置开学日期", 50f, 88f, 4.6f)
            }
        }
        if (g && t > 2250 && t < 4500) {
            val a = guideMenuProgress(t - 2250) * (1 - ease(4300f, 4500f, t))
            box(35f, 23f, 51f, 82f, 7.5f, panel, a * .98f); edge(35f, 23f, 51f, 82f, 7.5f, a * .55f)
            box(39f, 27.5f, 20f, 14f, 4.5f, if (day > .5f) blue else tile, if (day > .5f) a else a * .6f)
            box(62f, 27.5f, 20f, 14f, 4.5f, if (day > .5f) tile else blue, if (day > .5f) a * .6f else a)
            textCentered("日视图", 49f, 34.5f, 3.8f, if (day > .5f) Color.White else ink, a)
            textCentered("周视图", 72f, 34.5f, 3.8f, if (day > .5f) ink else Color.White, a)
            line(40f, 45.5f, 81f, 45.5f, .3f * a)
            listOf("手动添加一节课", "从文件或文本导入", "从学校教务导入", "课程管理", "跳转周数", "课表设置").forEachIndexed { i, v -> text(v, 42f, 53f + i * 8.8f, 3.7f, ink, a) }
        }
        when {
            t < 1950 -> { finger(if (g) 78f else 61f, 15f, 1950f, 230f, 2250f); pressure = 0f }
            !g -> { finger(61f, 14f, 2700f, 350f, 3100f); pressure = press(t, 3000f, 3100f, 3200f, 3400f) }
            t < 2700 -> { finger(78f, 15f, 1950f, 230f, 2250f); pressure = press(t, 2170f, 2250f, 2290f, 2450f) }
            t < 3900 -> { finger(49f, 35f, 2780f, 330f, 3500f); pressure = press(t, 3400f, 3500f, 3560f, 3740f) }
            else -> { finger(78f, 15f, 3950f, 230f, 4300f); pressure = press(t, 4200f, 4300f, 4350f, 4500f) }
        }
    }
    private fun bell(t: Float) {
        if (g) { gnomonBell(t); return }
        fun digits(value: Int) = value.toString().padStart(2, '0')
        val sh = look.startHour; val sm = (look.startMinute / 5f).roundToInt().coerceIn(0, 11) * 5
        val eh = look.endHour; val em = (look.endMinute / 5f).roundToInt().coerceIn(0, 11) * 5
        val valid = eh * 60 + em > sh * 60 + sm
        val step = if (sm < 55 && eh * 60 + em > sh * 60 + sm + 5) 5 else if (sm > 0) -5 else 0
        val selected = digits(sh) + ":" + digits(sm + step)
        val result = if (t >= 3550f && valid) selected + "–" + digits(eh) + ":" + digits(em) else look.start + "–" + look.end
        text("节次时间", 9f, 35f, 4.2f, muted)
        listOf(result, "09:25–10:10", "10:30–11:15", "11:25–12:10").forEachIndexed { i, value ->
            val y = 49f + i * 24; box(7f, y, 86f, 22f, 5f, tile, .6f); text("第 " + (i + 1) + " 节", 12f, y + 13, 4.3f)
            box(49f, y + 4, 38f, 14f, 7f, panel); textCentered(value, 68f, y + 11f, 3.6f)
        }
        finger(69f, 60f); shine(49f, 53f, 38f, 14f, 7f, pressure)
        val show = guideMenuProgress(t - 820f) * (if (valid) 1 - ease(3300f, 3550f, t) else 1f)
        if (show > .001f) {
            box(0f, 0f, 100f, 216f, 13.5f, Color.Black, .18f * show.coerceIn(0f, 1f))
            box(6f, 79f, 88f, 88f, 9f, panel, show * .98f); edge(6f, 79f, 88f, 88f, 9f, .55f * show)
            text("第 1 节", 13f, 91f, 6.8f); textCentered("开始", 30f, 101f, 3.9f, muted); textCentered("结束", 70f, 101f, 3.9f, muted)
            box(12f, 116f, 35f, 12f, 4f); box(52f, 116f, 35f, 12f, 4f)
            textCentered(digits(sh), 22f, 122f, 5.6f); if (sh > 0) textCentered(digits(sh - 1), 22f, 111f, 4.3f, muted); if (sh < 23) textCentered(digits(sh + 1), 22f, 133f, 4.3f, muted)
            val shift = 11f * (step / 5f) * ease(1850f, 2240f, t)
            with(s) {
                clipRect(31f, 106f, 47f, 138f) {
                    for (i in -1..2) {
                        val value = sm + i * 5; val y = 122f + i * 11f - shift
                        if (value in 0..55) {
                            val weight = (1 - abs(y - 122f) / 11f).coerceIn(0f, 1f)
                            textCentered(digits(value), 39f, y, 4.3f + 1.3f * weight, if (weight > .5f) ink else muted)
                        }
                    }
                }
            }
            textCentered(digits(eh), 61f, 122f, 5.6f); if (eh > 0) textCentered(digits(eh - 1), 61f, 111f, 4.3f, muted); if (eh < 23) textCentered(digits(eh + 1), 61f, 133f, 4.3f, muted)
            textCentered(digits(em), 79f, 122f, 5.6f); if (em > 0) textCentered(digits(em - 5), 79f, 111f, 4.3f, muted); if (em < 55) textCentered(digits(em + 5), 79f, 133f, 4.3f, muted)
            if (!valid) text("结束时间须晚于开始", 12f, 143f, 3.5f, Color(0xFFE5574B))
            box(12f, 146f, 35f, 13f, 6.5f, tile); box(52f, 146f, 35f, 13f, 6.5f, if (valid) blue else tile)
            textCentered("取消", 29.5f, 152.5f, 4.1f); textCentered("保存", 69.5f, 152.5f, 4.1f, if (valid) Color.White else muted)
        }
        if (t in 1450f..2680f) { finger(40f, 124f - 11f * (step / 5f) * ease(1850f, 2240f, t), 1500f, 300f, 2300f); pressure = press(t, 1780f, 1850f, 2300f, 2470f) }
        if (t >= 2750f && valid) { finger(70f, 152f, 2770f, 300f, 3300f); pressure = press(t, 3100f, 3200f, 3300f, 3470f); shine(52f, 146f, 35f, 13f, 7f, pressure) }
    }
    private fun gnomonBell(t: Float) {
        val hour = look.startHour; val minute = look.startMinute
        val endHour = look.endHour; val endMinute = look.endMinute
        val step = if (minute < 59 && endHour * 60 + endMinute > hour * 60 + minute + 1) 1 else if (minute > 0) -1 else 0
        fun digits(value: Int) = value.toString().padStart(2, '0')
        val changed = digits(hour) + ":" + digits(minute + step)
        val editing = t >= 820f && t < 4300f
        if (editing) {
            text("取消", 7f, 17f, 4.0f, muted); textCentered("逐节编辑作息", 50f, 15.5f, 4.6f, ink)
            box(76f, 10f, 17f, 10.5f, 5.2f, blue); textCentered("完成", 84.5f, 15.2f, 3.8f, Color.White)
            text("开始与结束分别选择，核对后完成", 8f, 35f, 3.4f, muted); text("上午", 9f, 52f, 3.8f, muted)
            box(7f, 58f, 86f, 62f, 7f, panel, .95f); edge(7f, 58f, 86f, 62f, 7f, .45f)
            text("第 1 节 · 开始", 13f, 77f, 4.0f); box(60f, 68f, 27f, 13f, 6.5f, blue.copy(alpha = .14f)); textCentered(if (t >= 3300f) changed else look.start, 73.5f, 74.5f, 4.1f, blue)
            line(12f, 89f, 88f, 89f); text("结束", 13f, 107f, 4.0f); textCentered(look.end, 73.5f, 105f, 4.1f, muted)
            box(7f, 128f, 86f, 52f, 7f, panel, .90f); edge(7f, 128f, 86f, 52f, 7f, .40f)
            text("第 2 节 · 开始", 13f, 146f, 3.9f); textCentered("09:25", 73.5f, 144.5f, 3.9f, muted)
            line(12f, 154f, 88f, 154f); text("结束", 13f, 170f, 3.9f); textCentered("10:10", 73.5f, 168.5f, 3.9f, muted)
        } else {
            text("编辑作息", 10f, 29f, 5.0f, ink)
            box(7f, 36f, 86f, 34f, 7f, panel, .95f); edge(7f, 36f, 86f, 34f, 7f, .45f)
            text("作息名称", 13f, 50f, 4.2f); text("默认作息", 65f, 50f, 3.9f, muted); text("生效方式 · 始终生效", 13f, 62f, 3.5f, muted)
            box(7f, 76f, 36f, 13f, 6.5f, blue.copy(alpha = .16f)); edge(7f, 76f, 36f, 13f, 6.5f, .55f, blue); textCentered("逐节编辑", 25f, 82.5f, 3.7f, blue)
            box(46f, 76f, 47f, 13f, 6.5f, panel, .65f); textCentered("时间轴与课间", 69.5f, 82.5f, 3.7f, muted)
            text("上午", 11f, 99f, 3.6f, muted)
            box(7f, 104f, 86f, 84f, 7f, panel, .95f); edge(7f, 104f, 86f, 84f, 7f, .45f)
            listOf((if (t >= 4300f) changed else look.start) + "–" + look.end, "09:25–10:10", "10:30–11:15", "11:25–12:10").forEachIndexed { i, value ->
                val y = 117f + i * 19.5f; text("第 ${i + 1} 节", 13f, y, 4.0f); text(value, 51f, y, 3.7f, if (i == 0) blue else muted); vecChevronRight(85f, y - 1.3f, 1.4f, muted)
            }
        }
        finger(71f, 114f); shine(50f, 106f, 38f, 16f, 6f, pressure)
        val show = guideMenuProgress(t - 820f) * (1 - ease(3300f, 3550f, t))
        if (show > .001f) {
            box(0f, 0f, 100f, 216f, 13.5f, Color.Black, .20f * show.coerceIn(0f, 1f))
            box(6f, 79f, 88f, 88f, 9f, panel, show * .98f); edge(6f, 79f, 88f, 88f, 9f, .55f * show)
            textCentered("选择时间", 50f, 92f, 6.2f, ink)
            box(12f, 116f, 76f, 12f, 4.5f, blue.copy(alpha = .14f))
            textCentered(digits((hour + 23) % 24) + "时", 33f, 111f, 4.3f, muted)
            textCentered(digits(hour) + "时", 33f, 122f, 5.6f, ink)
            textCentered(digits((hour + 1) % 24) + "时", 33f, 133f, 4.3f, muted)
            val shift = 11f * step * ease(1850f, 2240f, t)
            with(s) {
                clipRect(54f, 103f, 87f, 141f) {
                    for (i in -2..2) {
                        val value = minute + i; val y = 122f + i * 11f - shift; val weight = (1 - abs(y - 122f) / 11f).coerceIn(0f, 1f)
                        if (value in 0..59) textCentered(digits(value) + "分", 69f, y, 4.3f + 1.3f * weight, if (weight > .5f) ink else muted)
                    }
                }
            }
            box(12f, 146f, 35f, 13f, 6.5f, tile); box(52f, 146f, 35f, 13f, 6.5f, blue)
            textCentered("取消", 29.5f, 152.5f, 4.1f, ink); textCentered("确定", 69.5f, 152.5f, 4.1f, Color.White)
        }
        if (t in 1450f..2680f) { finger(73f, 124f - 11f * step * ease(1850f, 2240f, t), 1500f, 300f, 2300f); pressure = press(t, 1780f, 1850f, 2300f, 2470f) }
        if (t >= 2750f && t < 3450f) { finger(70f, 152f, 2770f, 300f, 3300f); pressure = press(t, 3100f, 3200f, 3300f, 3470f); shine(52f, 146f, 35f, 13f, 7f, pressure) }
        if (t >= 3450f) { finger(84f, 15f, 3500f, 350f, 4150f); pressure = press(t, 4000f, 4100f, 4150f, 4300f); shine(76f, 10f, 17f, 10.5f, 5.2f, pressure) }
    }
    private fun calendar(t: Float) {
        text("学期与周次", 10f, 39f, 5.2f)
        box(8f, 54f, 84f, 24f, 6f, panel, .95f); edge(8f, 54f, 84f, 24f, 6f, .45f)
        text(if (g) "学期开始日期" else "第一周开始日期", 14f, 68f, 4.3f)
        box(58f, 59.5f, 28f, 13f, 6.5f, blue.copy(alpha = .14f)); textCentered("10/26", 72f, 66f, 4.0f, blue)
        finger(72f, 66f)
        val p = guideMenuProgress(t - 820) * (1 - ease(3500f, 3750f, t))
        if (p > .001f) {
            box(0f, 0f, 100f, 216f, 13.5f, Color.Black, .20f * p.coerceIn(0f, 1f))
            box(6f, 78f, 88f, 93f, 9f, panel, p * .98f); edge(6f, 78f, 88f, 93f, 9f, .55f * p)
            textCentered(if (g) "选择日期" else "选择第一周日期", 50f, 90f, 5.8f, ink)
            box(12f, 116f, 76f, 12f, 4.5f, blue.copy(alpha = .14f))
            textCentered("2025年", 25f, 109f, 4.2f, muted); textCentered("2026年", 25f, 122f, 5.2f, ink); textCentered("2027年", 25f, 135f, 4.2f, muted)
            textCentered("9月", 52f, 109f, 4.2f, muted); textCentered("10月", 52f, 122f, 5.2f, ink); textCentered("11月", 52f, 135f, 4.2f, muted)
            val move = 13 * ease(1850f, 2300f, t)
            with(s) {
                clipRect(66f, 103f, 87f, 141f) {
                    textCentered("25日", 76f, 96f + move, 4.2f, muted); textCentered("26日", 76f, 109f + move, 5.2f, ink)
                    textCentered("27日", 76f, 122f + move, 5.2f, ink); textCentered("28日", 76f, 135f + move, 4.2f, muted)
                }
            }
            box(12f, 148f, 35f, 14f, 7f, tile); box(52f, 148f, 35f, 14f, 7f, blue)
            textCentered("取消", 29.5f, 155f, 4.2f, ink); textCentered("确定", 69.5f, 155f, 4.2f, Color.White)
        }
        if (t in 1450f..2700f) { finger(76f, 118 + 13 * ease(1850f, 2300f, t), 1500f, 300f, 2350f); pressure = press(t, 1780f, 1850f, 2350f, 2500f) }
        if (t >= 2800) { finger(70f, 155f, 2800f, 300f, 3500f); pressure = press(t, 3300f, 3400f, 3500f, 3650f) }
        if (t > 3750) textCentered("按所在周的周一核对周次", 50f, 102f, 4f, muted)
    }
    private fun notification(t: Float) {
        text(if (t < 1700) "上课提醒" else "系统通知设置", 10f, 37f, 5.8f)
        box(8f, 56f, 84f, 28f, 7f, panel, .95f); edge(8f, 56f, 84f, 28f, 7f, .45f)
        text(if (t < 1700) "上课前提醒" else "允许通知", 14f, 72f, 4.6f)
        val on = ease(2400f, 2670f, t)
        drawSwitch(69f, 65.7f, on)
        text(if (on > .5f) "已开启 · 返回应用核对提前时间" else "按需要开启通知权限", 11f, 108f, 4.0f, if (on > .5f) blue else muted)
        box(8f, 126f, 84f, 24f, 7f, panel, .95f); edge(8f, 126f, 84f, 24f, 7f, .45f)
        text("提前时间", 14f, 140f, 4.3f); text("15 分钟", 69f, 140f, 4.1f, blue)
        finger(77f, 70f, 1600f, 400f, 2400f); pressure = press(t, 2200f, 2400f, 2670f, 2820f)
    }
    private fun connection(v: Int, t: Float) {
        if (v == 2) { grid(); box(8f, 178f, 84f, 11f, 5.5f, panel, .92f); textCentered("已保存课表可离线查看", 50f, 183.5f, 3.8f, blue); finger(52f, 139f); return }
        text(if (v == 0) "学校账号登录" else "学校补充验证", 10f, 39f, 5.8f); text("统一身份认证", 10f, 50f, 3.7f, muted)
        box(9f, 64f, 82f, 22f, 6f, panel, .95f); edge(9f, 64f, 82f, 22f, 6f, .45f)
        text(if (v == 0) "学号  2026••••" else "按学校页面提示操作", 15f, 77f, 4.3f, muted)
        box(9f, 92f, 82f, 22f, 6f, panel, .95f); edge(9f, 92f, 82f, 22f, 6f, .45f)
        text(if (v == 0) "学校密码  ••••••" else "需要时由本人完成", 15f, 105f, 4.3f, muted)
        box(9f, 128f, 82f, 20f, 10f, blue)
        textCentered(if (v == 0) "登录并自动同步" else "完成后返回同步", 50f, 138f, 4.5f, Color.White)
        finger(52f, 138f); shine(9f, 128f, 82f, 20f, 10f, pressure)
        textCentered("登录与课程保存是两个步骤", 50f, 174f, 3.8f, muted)
    }
    private fun sync(t: Float) {
        text("最近一次保存", 10f, 41f, 4.7f)
        box(9f, 50f, 82f, 34f, 7f, panel, .95f); edge(9f, 50f, 82f, 34f, 7f, .45f)
        text("已有课表可离线查看", 15f, 64.5f, 4.1f); text("失败不会自动清空课表", 15f, 76f, 3.5f, muted)
        box(9f, 126f, 82f, 21f, 10.5f, blue)
        textCentered("手动同步", 50f, 136.5f, 4.7f, Color.White)
        finger(52f, 136.5f); shine(9f, 126f, 82f, 21f, 10.5f, pressure)
        if (t > 1000) textCentered(if (t < 3200) "正在刷新课程…" else "请查看实际同步结果", 50f, 108f, 4.3f, blue)
    }
    private fun grades(t: Float) {
        text("成绩与学分", 10f, 37f, 5.8f)
        box(8f, 47f, 84f, 19f, 7f, panel, .95f); edge(8f, 47f, 84f, 19f, 7f, .45f)
        text(if (t > 1800) "往期学期" else "当前学期", 14f, 58.5f, 4.4f); vecChevronDown(82f, 56.5f, 1.6f, muted)
        box(8f, 73f, 84f, 84f, 7f, panel, .95f); edge(8f, 73f, 84f, 84f, 7f, .45f)
        listOf("高等数学", "大学英语", "数据结构").forEachIndexed { i, v ->
            val y = 84f + i * 25f
            if (i > 0) line(13f, y - 8f, 87f, y - 8f, .22f)
            text(v, 14f, y + 6f, 4.4f)
            box(70f, y - 2.5f, 16f, 11f, 5.5f, blue.copy(alpha = .14f))
            textCentered(listOf("90", "88", "92")[i], 78f, y + 3f, 4.8f, blue)
        }
        textCentered("示例成绩 · 学分以教务为准", 50f, 180f, 3.7f, muted); finger(72f, 56.5f)
    }
    private fun reconnect(t: Float) {
        sync(0f)
        box(7f, 82f, 86f, 58f, 8.5f, panel, .98f); edge(7f, 82f, 86f, 58f, 8.5f, .55f, blue)
        text("学校会话已过期", 14f, 97f, 5.4f, ink); text("重新登录后继续同步", 14f, 108f, 3.9f, muted); text("保留已保存课表", 14f, 117f, 3.6f, muted)
        box(56f, 119f, 30f, 14f, 7f, blue); textCentered("重新连接", 71f, 126f, 4.1f, Color.White)
        finger(71f, 126f); shine(56f, 119f, 30f, 14f, 7f, pressure)
        if (t > 1800) textCentered("学校验证仍由本人完成", 50f, 180f, 3.8f, muted)
    }
    private fun backup(v: Int, t: Float) {
        val label = if (g) listOf("创建完整备份", "导出课表文件", "备份恢复预览")[v] else listOf("CSV 表格导出", "ICS 日历导出", "HTML 课表导出")[v]
        text(label, 9f, 42f, 5.4f)
        box(9f, 55f, 82f, 46f, 7f, panel, .95f); edge(9f, 55f, 82f, 46f, 7f, .45f)
        text(if (g && v == 2) "恢复前检查课程与设置" else "选择要导出的课表", 15f, 72f, 4.3f)
        text(if (g) "备份与普通导出内容不同" else "课程导出不等于完整备份", 15f, 88f, 3.5f, muted)
        box(9f, 130f, 82f, 21f, 10.5f, blue)
        textCentered(if (g && v == 2) "核对预览后确认" else "选择保存位置", 50f, 140.5f, 4.5f, Color.White)
        finger(52f, 140.5f); shine(9f, 130f, 82f, 21f, 10.5f, pressure)
        if (t > 1150) {
            val a = ease(1150f, 1430f, t)
            box(5f, 128f, 90f, 67f, 8.5f, panel, a * .98f); edge(5f, 128f, 90f, 67f, 8.5f, a * .55f)
            text(if (g && v == 2) "课程 · 作息 · 提醒" else "选择保存位置", 12f, 144f, 4.7f, ink, a)
            text(if (g) { if (v == 1) "我的课表.json" else "课表备份.sleepdown" } else listOf("我的课表.csv", "我的课表.ics", "我的课表.html")[v], 12f, 159f, 4.0f, muted, a)
            box(58f, 173f, 28f, 13f, 6.5f, blue, a)
            textCentered(if (g && v == 2) "确认恢复" else "保存", 72f, 179.5f, 4.1f, Color.White, a)
        }
    }
    private fun appearance(t: Float) {
        val q = ease(1850f, 2350f, t); val radius = (look.corner + q * 2.5f).coerceIn(1.5f, 9f)
        val cardFill = blue.copy(alpha = (if (dark) 0.30f else 0.20f) * look.opacity.coerceIn(0.45f, 1f))
        box(8f, 42f, 84f, 48f, radius, cardFill, 1f); edge(8f, 42f, 84f, 48f, radius, .75f, blue)
        box(10.5f, 48f, 1.5f, 36f, 0.75f, blue, .9f)
        text("高等数学", 16f, 57f, 5.8f); text("教学楼 A203", 16f, 68.5f, 3.9f, muted); text("15:50–17:30", 16f, 79f, 3.9f, blue)
        shine(8f, 42f, 84f, 48f, radius, pressure)
        text("课程卡片", 10f, 108f, 4.6f)
        box(8f, 114f, 84f, 64f, 7f, panel, .95f); edge(8f, 114f, 84f, 64f, 7f, .45f)
        text("圆角与透明度", 14f, 129f, 4.2f, muted)
        box(14f, 141f, 72f, 3f, 1.5f, tile)
        val knob = 28 + 44 * q
        box(14f, 141f, knob - 14, 3f, 1.5f, blue)
        with(s) {
            drawCircle(Color.White, 4.2f, Offset(knob, 142.5f))
            drawCircle(blue.copy(alpha = .5f), 4.2f, Offset(knob, 142.5f), style = Stroke(.7f))
        }
        text("按压与高光", 14f, 165f, 4.2f, muted)
        if (t < 1500) finger(50f, 65f) else { finger(knob, 142.5f, 1500f, 350f, 2400f); pressure = press(t, 1800f, 1850f, 2400f, 2580f) }
    }
    private fun widget(t: Float) {
        text("桌面小组件", 10f, 37f, 5.8f)
        val iconColors = listOf(blue, coral, teal, amber, violet, green, Color(0xFF0EA5E9), Color(0xFFF97316))
        repeat(8) { i -> box(13f + (i % 4) * 20.5f, 49f + (i / 4) * 22f, 13f, 13f, 4f, iconColors[i], .26f) }
        val p = ease(820f, 1250f, t)
        box(9f, 102f, 82f, 62f, 9f, panel, p * .96f); edge(9f, 102f, 82f, 62f, 9f, .60f * p, blue)
        box(13f, 110f, 2f, 46f, 1f, blue, p)
        text("下一节课", 19f, 117f, 4.0f, blue, p)
        text("高等数学", 19f, 131f, 6.2f, ink, p)
        text("15:50 · 教学楼 A203", 19f, 144f, 3.8f, muted, p)
        textCentered("添加后按桌面需要调整大小", 50f, 182f, 3.7f, muted); finger(51f, 131f)
    }
    private fun services(t: Float) {
        text("校园服务", 10f, 37f, 5.8f)
        val tints = listOf(blue, teal, amber, violet)
        listOf("教务官网", "校历", "成绩与学分", "学习助手").forEachIndexed { i, v ->
            val x = 9f + (i % 2) * 43; val y = 51f + (i / 2) * 35
            box(x, y, 39f, 29f, 6.5f, panel, .95f); edge(x, y, 39f, 29f, 6.5f, .45f)
            box(x + 4.5f, y + 4.5f, 7f, 7f, 3.5f, tints[i], .24f)
            text(v, x + 5f, y + 21f, 4.2f)
        }
        finger(71f, 98f)
        if (t > 1500) {
            val a = ease(1500f, 1850f, t)
            box(5f, 126f, 90f, 67f, 8.5f, panel, a * .98f); edge(5f, 126f, 90f, 67f, 8.5f, a * .55f, violet)
            text("AI 服务需自行配置", 12f, 142f, 4.8f, ink, a)
            text("只发送你选择的内容", 12f, 155f, 3.9f, muted, a)
            text("学校密码不用于 AI", 12f, 167f, 3.7f, muted, a)
            box(60f, 172f, 27f, 13f, 6.5f, blue, a)
            textCentered("去配置", 73.5f, 178.5f, 4.0f, Color.White, a)
        }
    }
}
