package com.xiaomanjun.sleepdownschedule.core.ui.designsystem

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AppIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.SleepDownDesignTokens.Hero
import kotlin.math.abs

@Composable
internal fun SleepDownHeroCarousel(
    pageCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit
) {
    if (pageCount <= 0) return
    val motion = LocalSleepDownMotionEnabled.current
    val pager = rememberPagerState(pageCount = { pageCount })
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth(),
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = SleepDownMotion.surface(motion)),
            userScrollEnabled = pageCount > 1
        ) { page -> content(page) }
        if (pageCount > 1) {
            Row(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pageCount) { page ->
                    val distance = if (motion) abs(pager.currentPage + pager.currentPageOffsetFraction - page)
                    else if (page == pager.currentPage) 0f else 1f
                    val emphasis = 1f - distance.coerceIn(0f, 1f)
                    val width by animateDpAsState(
                        Hero.IndicatorSize + (Hero.ActiveIndicatorWidth - Hero.IndicatorSize) * emphasis,
                        SleepDownMotion.control(motion),
                        label = "轮播指示点"
                    )
                    Box(
                        Modifier.size(width = width, height = Hero.IndicatorSize)
                            .clip(Capsule())
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.30f + 0.70f * emphasis))
                    )
                }
            }
        }
    }
}

@Composable
internal fun SleepDownHeroContent(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    illustration: @Composable () -> Unit
) {
    Column(
        modifier.fillMaxWidth()
            .heightIn(min = Hero.MinimumHeight)
            .padding(horizontal = Hero.HorizontalPadding, vertical = Hero.VerticalPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        illustration()
        Text(
            title,
            modifier = Modifier.padding(top = 15.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            summary,
            modifier = Modifier.padding(top = 7.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun SleepDownHeroIcon(iconRes: Int, tint: Color = MaterialTheme.colorScheme.primary) {
    Icon(painterResource(iconRes), null, Modifier.size(Hero.IllustrationSize), tint = tint)
}
