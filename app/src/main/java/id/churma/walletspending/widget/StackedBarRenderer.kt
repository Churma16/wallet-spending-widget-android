package id.churma.walletspending.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import id.churma.walletspending.data.CategoryGroupTotal
import id.churma.walletspending.data.ExpenseAggregator

object StackedBarRenderer {
    fun render(
        groups: List<CategoryGroupTotal>,
        widthPx: Int = 720,
        heightPx: Int = 28,
        muted: Boolean = false,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = heightPx / 2f

        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2C2C2E.toInt() }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), bgPaint)

        val positive = groups.filter { it.cents > 0L }
        val total = positive.sumOf { it.cents }
        if (total <= 0L) return bitmap

        val gapPx = 4f
        val availableWidth = (widthPx - gapPx * (positive.size - 1).coerceAtLeast(0)).coerceAtLeast(1f)
        var x = 0f

        for ((index, g) in positive.withIndex()) {
            val segWidth = if (index == positive.lastIndex) {
                (widthPx - x).coerceAtLeast(0f)
            } else {
                (g.cents.toFloat() / total.toFloat()) * availableWidth
            }
            if (segWidth > 0.5f) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ExpenseAggregator.groupColor(g.id, muted = muted)
                }
                canvas.drawRect(x, 0f, x + segWidth, heightPx.toFloat(), paint)
            }
            x += segWidth + gapPx
        }

        return bitmap
    }
}
