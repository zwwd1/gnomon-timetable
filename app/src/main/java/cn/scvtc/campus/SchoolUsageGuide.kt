package cn.scvtc.campus

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cn.scvtc.campus.guide.SchoolGuideDeck
import cn.scvtc.campus.guide.SchoolGuidePresentation
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.ImmersiveGuideWindow
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

@Composable
fun SchoolUsageGuide(config: ScheduleConfigEntity, backdrop: Backdrop?, onDismiss: () -> Unit, onConnect: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.applicationContext.getSharedPreferences("school-illustrated-guide-v2", Context.MODE_PRIVATE) }
    val initialPage = remember(prefs) { prefs.getInt("page", 0).coerceIn(0, 5) }
    var welcomeVisible by remember { mutableStateOf(initialPage == 0) }
    val reduceMotion = !android.animation.ValueAnimator.areAnimatorsEnabled()
    ImmersiveGuideWindow(onDismiss, lightSystemBars = if (welcomeVisible) false else null) {
      CompositionLocalProvider(cn.scvtc.campus.guide.LocalGuideExampleConfig provides config) {
      SchoolGuidePresentation(warm = true, initialPage = initialPage,
          reduceMotion = reduceMotion, onClose = onDismiss,
          initiallyRead = prefs.getInt("usage_notice_version", 0) >= 2,
          onReadingConfirmed = { prefs.edit().putInt("usage_notice_version", 2).apply() },
          onFinish = { prefs.edit().putInt("page", 0).putBoolean("completed", true).apply(); onDismiss() },
          onWelcomeVisibilityChanged = { welcomeVisible = it }) { backToWelcome, completeGuide ->
        SchoolGuideDeck("Gnomon 课程表", "个人中心", Modifier.fillMaxSize(), initialPage,
            reduceMotion = reduceMotion,
            onPageChanged = { prefs.edit().putInt("page", it).apply() },
            onClose = onDismiss,
            onFinish = completeGuide,
            onConnect = onConnect, onBackToWelcome = backToWelcome)
      }
      }
    }
}
