package cz.dxffinder.dxf

sealed class DxfPrimitive {
    data class Line(val x1: Double, val y1: Double, val x2: Double, val y2: Double) : DxfPrimitive()
    data class Circle(val x: Double, val y: Double, val radius: Double) : DxfPrimitive()
    data class Polyline(val points: List<Pair<Double, Double>>, val closed: Boolean) : DxfPrimitive()
}

data class DxfModel(
    val primitives: List<DxfPrimitive>,
    val entityCount: Int,
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
    val unitName: String,
    val unitToMm: Double,
    val parserNote: String = ""
) {
    val width: Double get() = maxX - minX
    val height: Double get() = maxY - minY
    fun widthMm() = width * unitToMm
    fun heightMm() = height * unitToMm
}
