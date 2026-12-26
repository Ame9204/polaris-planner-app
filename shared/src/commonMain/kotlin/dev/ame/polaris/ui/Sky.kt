package dev.ame.polaris.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ame.polaris.Page
import dev.ame.polaris.Palette
import kotlin.random.Random

// The night sky behind every page: one bright star (Polaris), and on Overview a few faint ones.

/** Where Polaris sits on Overview, as a fraction of the window's width and height. */
const val PolarisX = 0.72f
const val PolarisY = 0.2f

/** One faint star for each square this size, somewhere inside it: spread out, but never in rows. */
private val StarSpacing = 130.dp

/**
 * Fills the window. Nothing in the sky moves: Overview has the big star and the faint ones
 * (next to text they'd look like stray dots), other pages just a small star in the corner.
 */
@Composable
fun NightSky(page: Page, modifier: Modifier = Modifier) {
    val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)

    Canvas(modifier.fillMaxSize()) {
        if (page == Page.Overview) {
            val polaris = Offset(size.width * PolarisX, size.height * PolarisY)
            drawFaintStars(awayFrom = polaris)
            drawStar(polaris, radius = 15.dp.toPx(), Palette.Text)
        } else {
            drawStar(Offset(size.width - 28.dp.toPx(), top + 16.dp.toPx()), radius = 6.dp.toPx(), Palette.Text)
        }
    }
}

private fun DrawScope.drawFaintStars(awayFrom: Offset) {
    val step = StarSpacing.toPx()
    for (row in 0..(size.height / step).toInt()) {
        for (column in 0..(size.width / step).toInt()) {
            // Always the same "random" numbers for the same square, so stars stay put
            val random = Random(row * 1_000 + column)
            val at = Offset((column + random.nextFloat()) * step, (row + random.nextFloat()) * step)
            val radius = 0.7f + 0.4f * random.nextFloat()
            if ((at - awayFrom).getDistance() < 40.dp.toPx()) continue
            drawCircle(Palette.FaintStar, radius.dp.toPx(), at)
        }
    }
}

/** A four-pointed star, its sides pulled in towards the centre. */
fun DrawScope.drawStar(center: Offset, radius: Float, color: Color) {
    val (x, y) = center
    val pull = radius * 0.1f // how close the sides come to the centre
    drawPath(
        Path().apply {
            moveTo(x, y - radius)
            quadraticTo(x + pull, y - pull, x + radius, y)
            quadraticTo(x + pull, y + pull, x, y + radius)
            quadraticTo(x - pull, y + pull, x - radius, y)
            quadraticTo(x - pull, y - pull, x, y - radius)
            close()
        },
        color,
    )
}

/** The star as a small mark, e.g. under a calendar day that has something on. */
@Composable
fun StarMark(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Canvas(modifier.size(size)) { drawStar(center, this.size.minDimension / 2, color) }
}
