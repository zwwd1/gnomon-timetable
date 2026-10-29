package cn.scvtc.campus.guide
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorOpenDurationMillis
import com.xiaomanjun.sleepdownschedule.feature.course.editor.CourseEditorCloseDurationMillis
import com.xiaomanjun.sleepdownschedule.feature.course.editor.legacyCourseEditorMorphSpec
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.CourseShortcutOpenSpring
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphInput
import com.xiaomanjun.sleepdownschedule.glass.LiquidMorphDirection
private val demoSource=Rect(12f,112f,24f,144f)
private val demoTarget=Rect(4f,58f,96f,166f)
private val demoMorph=legacyCourseEditorMorphSpec(demoSource,demoTarget,2.5f,7f,10f,0f,0f,true)
internal fun guideCourseOpenMillis()=CourseEditorOpenDurationMillis.toFloat()
internal fun guideCourseCloseMillis()=CourseEditorCloseDurationMillis.toFloat()
internal fun guideCoursePose(raw:Float,closing:Boolean):GuideCoursePose {
 val frame=demoMorph.frame(LiquidMorphInput(demoSource,demoTarget,raw,if(closing)LiquidMorphDirection.Closing else LiquidMorphDirection.Opening))
 return GuideCoursePose(frame.rect,frame.content.sourceAlpha,frame.content.destinationContentAlpha,frame.cornerRadiusPx)
}
internal fun guideSheetProgress(ms:Float)=demoSpring(ms,.78f,210f)
internal fun guideMenuProgress(ms:Float)=demoSpring(ms,CourseShortcutOpenSpring.dampingRatio,CourseShortcutOpenSpring.stiffness)
@Composable internal fun currentGuideSceneLook():GuideSceneLook {
 val config=LocalGuideExampleConfig.current
 return GuideSceneLook(corner=(4f+(config?.weekCardCornerProgress?:.5f)*12f)/4f,opacity=config?.cardAlpha?:1f,highlight=.35f,pressAmplitude=.025f)
}

internal const val guidePrivacySummary = "Gnomon 基于 SleepDown，由 zwwd1 维护。学校登录与教务查询连接学校服务；凭据使用本机安全存储。普通课程、作息与登录凭据的保护方式不同，普通 Room 数据不是逐字段 AES 密文。系统自动备份关闭；主动导出的文件可能含课程与地点，请自行保管。可选 AI、天气、项目更新和适配器可能连接各自服务，不能把整个应用说成完全离线。\n\n本项目自己的界面与动效用于演示；开场交互参考 HyperCeiler，场景组织参考 HyperMusicCover。请从应用隐私政策和项目来源入口查看完整说明。"
