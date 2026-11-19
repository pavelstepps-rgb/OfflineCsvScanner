package cz.dxffinder.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import cz.dxffinder.dxf.DxfModel
import cz.dxffinder.dxf.DxfPrimitive
import kotlin.math.*

class DxfRenderer {
    private val geometryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        strokeJoin = Paint.Join.ROUND
    }
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF9400.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFA21A.toInt()
        textSize = 18f
        style = Paint.Style.FILL
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
    }

    fun draw(canvas: Canvas, model: DxfModel, scale: Float, offsetX: Float, offsetY: Float,
             measureA: Pair<Double, Double>?, measureB: Pair<Double, Double>?) {
        canvas.drawColor(0xFF061827.toInt())
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF17364C.toInt(); strokeWidth = 1f }
        val step = 28f
        var x = 0f
        while (x < canvas.width) { canvas.drawLine(x, 0f, x, canvas.height.toFloat(), grid); x += step }
        var y = 0f
        while (y < canvas.height) { canvas.drawLine(0f, y, canvas.width.toFloat(), y, grid); y += step }

        fun sx(px: Double) = offsetX + px.toFloat() * scale
        fun sy(py: Double) = offsetY - py.toFloat() * scale
        canvas.save()
        model.primitives.forEach { p ->
            when (p) {
                is DxfPrimitive.Line -> canvas.drawLine(sx(p.x1), sy(p.y1), sx(p.x2), sy(p.y2), geometryPaint)
                is DxfPrimitive.Circle -> canvas.drawCircle(sx(p.x), sy(p.y), (p.radius * scale).toFloat(), geometryPaint)
                is DxfPrimitive.Polyline -> {
                    val path = Path()
                    p.points.forEachIndexed { index, pt ->
                        if (index == 0) path.moveTo(sx(pt.first), sy(pt.second))
                        else path.lineTo(sx(pt.first), sy(pt.second))
                    }
                    if (p.closed) path.close()
                    canvas.drawPath(path, geometryPaint)
                }
            }
        }
        if (measureA != null) drawCross(canvas, sx(measureA.first), sy(measureA.second))
        if (measureB != null) {
            drawCross(canvas, sx(measureB.first), sy(measureB.second))
            if (measureA != null) {
                val ax = sx(measureA.first); val ay = sy(measureA.second)
                val bx = sx(measureB.first); val by = sy(measureB.second)
                canvas.drawLine(ax, ay, bx, by, measurePaint)
                val d = hypot(measureB.first - measureA.first, measureB.second - measureA.second) * model.unitToMm
                canvas.drawText(String.format(java.util.Locale("cs", "CZ"), "%.2f mm", d), (ax + bx) / 2f + 10f, (ay + by) / 2f - 10f, labelPaint)
            }
        }
        canvas.restore()
    }

    private fun drawCross(canvas: Canvas, x: Float, y: Float) {
        canvas.drawCircle(x, y, 8f, measurePaint)
        canvas.drawLine(x - 12, y, x + 12, y, measurePaint)
        canvas.drawLine(x, y - 12, x, y + 12, measurePaint)
    }
}
