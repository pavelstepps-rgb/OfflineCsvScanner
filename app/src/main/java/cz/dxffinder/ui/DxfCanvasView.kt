package cz.dxffinder.ui

import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import cz.dxffinder.dxf.DxfModel
import kotlin.math.max
import kotlin.math.min

class DxfCanvasView(context: Context, attrs: android.util.AttributeSet? = null) : View(context, attrs) {
    private val renderer = DxfRenderer()
    private var model: DxfModel? = null
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var measuring = false
    private var measureA: Pair<Double, Double>? = null
    private var measureB: Pair<Double, Double>? = null
    var onMeasurementChanged: ((Double?) -> Unit)? = null

    private val detector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scale = (scale * detector.scaleFactor).coerceIn(0.0001f, 100000f)
            invalidate()
            return true
        }
    })

    fun setModel(value: DxfModel) {
        model = value
        measureA = null; measureB = null
        fitToScreen()
    }

    fun setMeasureMode(enabled: Boolean) {
        measuring = enabled
        if (enabled) { measureA = null; measureB = null; onMeasurementChanged?.invoke(null) }
        invalidate()
    }

    fun fitToScreen() {
        val m = model ?: return
        val w = max(m.width, 1e-6).toFloat()
        val h = max(m.height, 1e-6).toFloat()
        val usableW = max(width - 60, 100).toFloat()
        val usableH = max(height - 60, 100).toFloat()
        scale = min(usableW / w, usableH / h).coerceAtLeast(0.0001f)
        offsetX = width / 2f - ((m.minX + m.maxX) / 2f).toFloat() * scale
        offsetY = height / 2f + ((m.minY + m.maxY) / 2f).toFloat() * scale
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val m = model ?: run { canvas.drawColor(0xFF061827.toInt()); return }
        renderer.draw(canvas, m, scale, offsetX, offsetY, measureA, measureB)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        detector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = event.x; lastY = event.y; return true }
            MotionEvent.ACTION_POINTER_DOWN -> return true
            MotionEvent.ACTION_MOVE -> {
                if (!detector.isInProgress && !measuring && event.pointerCount == 1) {
                    offsetX += event.x - lastX
                    offsetY += event.y - lastY
                    invalidate()
                }
                lastX = event.x; lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (measuring && event.pointerCount == 1) {
                    val m = model ?: return true
                    val point = ((event.x - offsetX) / scale).toDouble() to ((offsetY - event.y) / scale).toDouble()
                    if (measureA == null || measureB != null) {
                        measureA = point; measureB = null
                        onMeasurementChanged?.invoke(null)
                    } else {
                        measureB = point
                        val dx = point.first - measureA!!.first
                        val dy = point.second - measureA!!.second
                        onMeasurementChanged?.invoke(kotlin.math.hypot(dx, dy) * m.unitToMm)
                    }
                    invalidate()
                }
                return true
            }
        }
        return true
    }
}
