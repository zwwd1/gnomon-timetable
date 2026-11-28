package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.app.ui.LiquidControlToggle
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownDesignTokens.Preferences
import com.xiaomanjun.sleepdownschedule.core.ui.settings.LocalSettingsControlBackdrop
import com.xiaomanjun.sleepdownschedule.core.ui.settings.PreferenceBadge
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.ArrowUpDown

internal enum class SleepDownActionStyle { Primary, Secondary, Warning }

internal enum class SleepDownActionState { Ready, Busy, Done }

internal fun shouldStackPreferenceTail(
    hasStackableTail: Boolean,
    maxWidthDp: Float,
    fontScale: Float
): Boolean = hasStackableTail && maxWidthDp < 252f * fontScale.coerceAtLeast(1f)

internal sealed interface SleepDownRowTail {
    class Arrow(val notificationDescription: String? = null, val onClick: () -> Unit) : SleepDownRowTail
    class Choice(val value: String, val onClick: () -> Unit, val isUnset: Boolean = false) : SleepDownRowTail
    class Toggle(val checked: Boolean, val onChange: (Boolean) -> Unit) : SleepDownRowTail
    class Action(
        val label: String,
        val onClick: () -> Unit,
        val iconRes: Int? = null,
        val style: SleepDownActionStyle = SleepDownActionStyle.Primary,
        val state: SleepDownActionState = SleepDownActionState.Ready
    ) : SleepDownRowTail
}

@Composable
internal fun SleepDownPreferenceRow(
    title: String,
    summary: String?,
    tail: SleepDownRowTail,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    badgeText: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    backdrop: Backdrop? = LocalSettingsControlBackdrop.current
) {
    val palette = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val onClick = when (tail) {
        is SleepDownRowTail.Arrow -> tail.onClick
        is SleepDownRowTail.Choice -> tail.onClick
        else -> null
    }
    val behavior = when {
        tail is SleepDownRowTail.Toggle -> Modifier.toggleable(
            value = tail.checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = interaction,
            indication = null
        ) { checked ->
            haptic.performHapticFeedback(if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            tail.onChange(checked)
        }
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = interaction,
            indication = null
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        }
        else -> Modifier
    }
    val heading: @Composable (Modifier) -> Unit = { headingModifier ->
        Column(headingModifier, verticalArrangement = Arrangement.spacedBy(Preferences.SubtitleGap)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = palette.onSurface.copy(alpha = if (enabled) 1f else 0.58f)
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.58f)
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Text(
                    badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.primary,
                    modifier = Modifier.clip(Capsule())
                        .background(palette.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
    BoxWithConstraints(
        modifier.fillMaxWidth()
            .heightIn(min = Preferences.RowMinHeight)
            .background(palette.onSurface.copy(alpha = if (selected) 0.10f else 0f))
            .then(behavior)
            .padding(horizontal = Preferences.RowHorizontal, vertical = Preferences.RowVertical)
            .then(if (tail is SleepDownRowTail.Action) Modifier else Modifier.sleepDownPressFeedback(interaction)),
        contentAlignment = Alignment.Center
    ) {
        val fontScale = LocalDensity.current.fontScale
        val stackTail = shouldStackPreferenceTail(
            hasStackableTail = tail is SleepDownRowTail.Action || tail is SleepDownRowTail.Choice,
            maxWidthDp = maxWidth.value,
            fontScale = fontScale
        )
        if (stackTail) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Preferences.RowGap)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Preferences.RowGap)
                ) {
                    if (iconRes != null) SleepDownPreferenceIcon(iconRes, Modifier.iconPressMotion(interaction, iconRes))
                    heading(Modifier.weight(1f))
                }
                Box(Modifier.align(Alignment.End)) { SleepDownTail(tail, enabled, backdrop) }
            }
        } else {
            val tailWidth = if (tail is SleepDownRowTail.Action || tail is SleepDownRowTail.Choice) {
                Modifier.widthIn(max = maxWidth * 0.46f)
            } else Modifier
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Preferences.RowGap)
            ) {
                if (iconRes != null) SleepDownPreferenceIcon(iconRes, Modifier.iconPressMotion(interaction, iconRes))
                heading(Modifier.weight(1f))
                Box(tailWidth) { SleepDownTail(tail, enabled, backdrop) }
            }
        }
    }
}

@Composable
private fun SleepDownPreferenceIcon(iconRes: Int, modifier: Modifier) {
    val accent = appIconTint(preferenceCategoryTint(iconRes))
    Box(
        modifier.size(Preferences.IconContainer)
            .clip(RoundedCornerShape(Preferences.IconCorner))
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(iconRes), null, Modifier.size(Preferences.IconSize), tint = accent)
    }
}

internal fun preferenceCategoryTint(iconRes: Int): Color = when (iconRes) {
    R.drawable.ic_school_import -> Color(0xFF277C6C)
    R.drawable.ic_timetable_dock -> Color(0xFF3979C0)
    R.drawable.ic_live_dot -> Color(0xFFD57732)
    R.drawable.ic_agent_overview -> Color(0xFF8F65C8)
    R.drawable.ic_tune, R.drawable.ic_settings -> Color(0xFF6E70C8)
    R.drawable.ic_day_view -> Color(0xFF33899C)
    R.drawable.ic_ai_import -> Color(0xFFAA5A9D)
    R.drawable.ic_agent_settings -> Color(0xFF507BBA)
    R.drawable.ic_material_backup -> Color(0xFFB56B55)
    R.drawable.ic_history, R.drawable.ic_refresh -> Color(0xFF2A9174)
    R.drawable.ic_courses -> Color(0xFFB98637)
    R.drawable.ic_person_center -> Color(0xFFCE7332)
    else -> Color(0xFF6F8095)
}

@Composable
private fun SleepDownTail(tail: SleepDownRowTail, enabled: Boolean, backdrop: Backdrop?) {
    val palette = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val resolvedBackdrop = backdrop ?: LocalSettingsControlBackdrop.current
    when (tail) {
        is SleepDownRowTail.Arrow -> Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tail.notificationDescription?.let { description ->
                Box(Modifier.size(8.dp).background(palette.error, CircleShape).semantics {
                    contentDescription = description
                })
            }
            Icon(
                imageVector = MiuixIcons.Basic.ArrowRight,
                contentDescription = null,
                modifier = Modifier.size(width = 10.dp, height = 16.dp),
                tint = palette.onSurfaceVariant
            )
        }
        is SleepDownRowTail.Choice -> if (tail.isUnset) {
            DialogLiquidButton(
                backdrop = resolvedBackdrop,
                label = tail.value,
                onClick = {
                    if (enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        tail.onClick()
                    }
                },
                role = DialogButtonRole.Cancel,
                destructiveFilled = true
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tail.value,
                    modifier = Modifier.weight(1f, fill = false),
                    color = palette.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.End
                )
                Icon(
                    imageVector = MiuixIcons.Basic.ArrowUpDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = palette.onSurfaceVariant
                )
            }
        }
        is SleepDownRowTail.Toggle -> if (resolvedBackdrop != null) {
            LiquidControlToggle(
                checked = tail.checked,
                onCheckedChange = { checked ->
                    haptic.performHapticFeedback(
                        if (checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                    )
                    tail.onChange(checked)
                },
                backdrop = resolvedBackdrop,
                enabled = enabled
            )
        } else {
            val motion = LocalSleepDownMotionEnabled.current
            val thumbOffset by animateDpAsState(
                if (tail.checked) 22.dp else 4.dp,
                SleepDownMotion.control(motion),
                label = "开关滑块"
            )
            val track by animateColorAsState(
                if (tail.checked) palette.primary else palette.onSurface.copy(alpha = 0.24f),
                SleepDownMotion.control(motion),
                label = "开关底色"
            )
            Box(
                Modifier.width(46.dp).height(28.dp).clip(Capsule())
                    .background(track.copy(alpha = if (enabled) track.alpha else track.alpha * 0.5f)),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    Modifier.offset(x = thumbOffset).size(20.dp).clip(Capsule())
                        .background(Color.White.copy(alpha = if (enabled) 1f else 0.62f))
                )
            }
        }
        is SleepDownRowTail.Action -> SleepDownCapsuleButton(
            label = tail.label,
            iconRes = tail.iconRes,
            style = tail.style,
            state = tail.state,
            enabled = enabled,
            backdrop = resolvedBackdrop,
            onClick = tail.onClick
        )
    }
}

@Composable
internal fun SleepDownCapsuleButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    style: SleepDownActionStyle = SleepDownActionStyle.Primary,
    state: SleepDownActionState = SleepDownActionState.Ready,
    enabled: Boolean = true,
    badgeText: String? = null,
    backdrop: Backdrop? = LocalSettingsControlBackdrop.current
) {
    val palette = MaterialTheme.colorScheme
    val dark = palette.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val resolvedBackdrop = backdrop ?: LocalSettingsControlBackdrop.current
    val canClick = enabled && state != SleepDownActionState.Busy
    val primarySurface = palette.primary
    val neutralSurface = if (dark) Color(0xFF2B2B30) else Color(0xFFF3F4F6)
    val doneTint = if (dark) Color(0xFF30D158) else Color(0xFF1F9D4C)
    val warningColor = Color(0xFFD92D20)
    val foreground = when {
        state == SleepDownActionState.Done -> if (dark) Color(0xFF9BE7B2) else Color(0xFF14532D)
        !enabled -> if (dark) Color(0xFFA8A8B2) else Color(0xFF6B7280)
        style == SleepDownActionStyle.Secondary -> if (dark) Color.White else Color(0xFF17171B)
        else -> Color.White
    }
    val liveRegionModifier = if (state != SleepDownActionState.Ready) {
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    } else Modifier

    if (resolvedBackdrop != null) {
        val tint = when {
            !enabled -> Color.Unspecified
            state == SleepDownActionState.Done -> doneTint
            style == SleepDownActionStyle.Primary -> primarySurface
            style == SleepDownActionStyle.Warning -> warningColor
            else -> Color.Unspecified
        }
        val surfaceColor = when {
            !enabled -> neutralSurface.copy(alpha = if (dark) 0.44f else 0.52f)
            state == SleepDownActionState.Done -> doneTint.copy(alpha = if (dark) 0.30f else 0.20f)
            style == SleepDownActionStyle.Primary -> primarySurface.copy(alpha = 0.84f)
            style == SleepDownActionStyle.Warning -> warningColor.copy(alpha = 0.86f)
            else -> neutralSurface.copy(alpha = if (dark) 0.74f else 0.62f)
        }
        LiquidButton(
            onClick = {
                if (canClick) {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onClick()
                }
            },
            backdrop = resolvedBackdrop,
            modifier = modifier.then(liveRegionModifier),
            isInteractive = canClick,
            clickTargetEnabled = canClick,
            tint = tint,
            surfaceColor = surfaceColor,
            height = 44.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            shadowEnabled = enabled,
            shadowStyle = Shadow.Default,
            highlightEnabled = enabled,
            blurRadius = 6.dp,
            lensHeight = 14.dp,
            lensAmount = 18.dp,
            chromaticAberration = false
        ) {
            CapsuleButtonContent(label, foreground, iconRes, state, badgeText)
        }
        return
    }

    val surface = when {
        !enabled || state == SleepDownActionState.Done -> neutralSurface
        style == SleepDownActionStyle.Primary -> Color(0xFF0069D9)
        style == SleepDownActionStyle.Warning -> Color(0xFFB42318)
        else -> neutralSurface
    }
    val outline = if (surface == neutralSurface) palette.onSurface.copy(alpha = if (enabled) 0.24f else 0.10f)
        else Color.Transparent
    Row(
        modifier.heightIn(min = Preferences.DiscernibleTouchHeight)
            .sleepDownPressFeedback(interaction)
            .clip(Capsule())
            .background(if (surface == neutralSurface) surface.copy(alpha = 0.94f) else surface)
            .border(1.dp, outline, Capsule())
            .clickable(
                enabled = canClick,
                role = Role.Button,
                interactionSource = interaction,
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .then(liveRegionModifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CapsuleButtonContent(label, foreground, iconRes, state, badgeText)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CapsuleButtonContent(
    label: String,
    foreground: Color,
    iconRes: Int?,
    state: SleepDownActionState,
    badgeText: String?
) {
    val hasSpinner = state == SleepDownActionState.Busy && LocalSleepDownMotionEnabled.current
    if (hasSpinner) {
        CircularProgressIndicator(Modifier.size(16.dp), color = foreground, strokeWidth = 2.dp)
    } else if (state != SleepDownActionState.Busy) {
        val visibleIcon = if (state == SleepDownActionState.Done) R.drawable.ic_check else iconRes
        if (visibleIcon != null) {
            Icon(painterResource(visibleIcon), null, Modifier.size(18.dp), tint = foreground)
        }
    }
    Column(
        modifier = Modifier.weight(1f, fill = false),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label,
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        if (badgeText != null) PreferenceBadge(badgeText, foreground)
    }
}

@Composable
internal fun SleepDownPreferenceDivider(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth()
            .padding(horizontal = Preferences.DividerInset)
            .height(Preferences.DividerThickness)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f))
    )
}
