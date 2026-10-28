package cn.scvtc.campus.guide

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.xiaomanjun.sleepdownschedule.R

/** Bundled artist-drawn vectors: no network, shader, bitmap decode or repeating animation. */
@Composable
internal fun PaperGuideArt(page: Int, warm: Boolean, dark: Boolean, modifier: Modifier = Modifier) {
    val images = if (warm) listOf(R.drawable.guide_paper_sleek, R.drawable.guide_paper_reading_side,
        R.drawable.guide_paper_coffee, R.drawable.guide_paper_sitting_reading,
        R.drawable.guide_paper_plant, R.drawable.guide_paper_running)
    else listOf(R.drawable.guide_paper_plant, R.drawable.guide_paper_sitting_reading,
        R.drawable.guide_paper_reading_side, R.drawable.guide_paper_coffee,
        R.drawable.guide_paper_sleek, R.drawable.guide_paper_running)
    val night = remember { ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        -.87f,0f,0f,0f,243f, 0f,-.87f,0f,0f,243f, 0f,0f,-.87f,0f,243f, 0f,0f,0f,1f,0f))) }
    Image(painterResource(images[page.coerceIn(0, 5)]), null, modifier, contentScale = ContentScale.Fit,
        colorFilter = if (dark) night else null)
}
