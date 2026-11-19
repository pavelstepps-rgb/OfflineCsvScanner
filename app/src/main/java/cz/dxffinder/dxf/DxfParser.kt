package cz.dxffinder.dxf

import java.nio.charset.Charset
import kotlin.math.*

object DxfParser {
    private data class PairCode(val code: Int, val value: String)

    fun parse(bytes: ByteArray): DxfModel {
        require(bytes.isNotEmpty()) { "DXF soubor je prázdný." }
        val text = bytes.toString(Charset.forName("ISO-8859-1"))
        require(!text.startsWith("AutoCAD Binary DXF", true)) {
            "Binární DXF není podporován. Uložte výkres jako ASCII DXF."
        }
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val pairs = ArrayList<PairCode>(lines.size / 2)
        var i = 0
        while (i + 1 < lines.size) {
            val code = lines[i].trim().toIntOrNull()
            if (code != null) pairs += PairCode(code, lines[i + 1].trim())
            i += 2
        }

        var unitCode = 0
        for (p in pairs.indices) {
            if (pairs[p].code == 9 && pairs[p].value == "\$INSUNITS") {
                unitCode = pairs.getOrNull(p + 1)?.value?.toIntOrNull() ?: 0
                break
            }
        }
        val (unit, factor) = when (unitCode) {
            4 -> "mm" to 1.0
            5 -> "cm" to 10.0
            6 -> "m" to 1000.0
            1 -> "palce" to 25.4
            2 -> "stopy" to 304.8
            3 -> "míle" to 1_609_344.0
            7 -> "mikrometry" to 0.001
            8 -> "mil" to 0.0254
            9 -> "yardy" to 914.4
            else -> "mm (výchozí)" to 1.0
        }

        val entities = mutableListOf<DxfPrimitive>()
        var entityCount = 0
        var inEntities = false
        var cursor = 0
        while (cursor < pairs.size) {
            val p = pairs[cursor]
            if (p.code == 0 && p.value.equals("SECTION", true)) {
                val sectionName = pairs.getOrNull(cursor + 2)?.value
                inEntities = sectionName.equals("ENTITIES", true)
                cursor += 1
            } else if (p.code == 0 && p.value.equals("ENDSEC", true)) {
                inEntities = false
            } else if (inEntities && p.code == 0) {
                val type = p.value.uppercase()
                val start = cursor + 1
                var end = start
                while (end < pairs.size && pairs[end].code != 0) end++
                val data = pairs.subList(start, end)
                if (type !in setOf("SEQEND", "VERTEX", "ENDSEC")) entityCount++
                fun value(code: Int, default: Double = 0.0) =
                    data.firstOrNull { it.code == code }?.value?.toDoubleOrNull() ?: default
                when (type) {
                    "LINE" -> entities += DxfPrimitive.Line(value(10), value(20), value(11), value(21))
                    "CIRCLE" -> {
                        val r = value(40)
                        if (r > 0) entities += DxfPrimitive.Circle(value(10), value(20), r)
                    }
                    "ARC" -> {
                        val cx = value(10); val cy = value(20); val r = value(40)
                        val a1 = Math.toRadians(value(50)); var a2 = Math.toRadians(value(51))
                        if (a2 < a1) a2 += Math.PI * 2
                        val count = max(8, ((a2 - a1) * 24).toInt())
                        val pts = (0..count).map { n ->
                            val a = a1 + (a2 - a1) * n / count
                            (cx + cos(a) * r) to (cy + sin(a) * r)
                        }
                        if (r > 0) entities += DxfPrimitive.Polyline(pts, false)
                    }
                    "LWPOLYLINE" -> {
                        val pts = mutableListOf<Pair<Double, Double>>()
                        var x: Double? = null
                        data.forEach { item ->
                            if (item.code == 10) {
                                x = item.value.toDoubleOrNull()
                            } else if (item.code == 20 && x != null) {
                                val y = item.value.toDoubleOrNull()
                                if (y != null) pts += x!! to y
                                x = null
                            }
                        }
                        if (pts.size >= 2) entities += DxfPrimitive.Polyline(
                            pts, data.firstOrNull { it.code == 70 }?.value?.toIntOrNull()?.and(1) == 1
                        )
                    }
                    "POINT" -> {
                        val x = value(10); val y = value(20); val s = 0.7
                        entities += DxfPrimitive.Line(x - s, y, x + s, y)
                        entities += DxfPrimitive.Line(x, y - s, x, y + s)
                    }
                    "POLYLINE" -> {
                        val pts = mutableListOf<Pair<Double, Double>>()
                        var j = end
                        while (j < pairs.size && pairs[j].value.uppercase() != "SEQEND") {
                            if (pairs[j].code == 0 && pairs[j].value.equals("VERTEX", true)) {
                                val vx = pairs.subList(j + 1, min(j + 8, pairs.size))
                                val xx = vx.firstOrNull { it.code == 10 }?.value?.toDoubleOrNull()
                                val yy = vx.firstOrNull { it.code == 20 }?.value?.toDoubleOrNull()
                                if (xx != null && yy != null) pts += xx to yy
                            }
                            j++
                        }
                        if (pts.size >= 2) entities += DxfPrimitive.Polyline(
                            pts, data.firstOrNull { it.code == 70 }?.value?.toIntOrNull()?.and(1) == 1
                        )
                    }
                }
                cursor = end - 1
            }
            cursor++
        }

        require(entities.isNotEmpty()) { "Ve výkresu nebyla nalezena podporovaná geometrie." }
        val xs = mutableListOf<Double>(); val ys = mutableListOf<Double>()
        entities.forEach { shape ->
            when (shape) {
                is DxfPrimitive.Line -> { xs += shape.x1; xs += shape.x2; ys += shape.y1; ys += shape.y2 }
                is DxfPrimitive.Circle -> {
                    xs += shape.x - shape.radius; xs += shape.x + shape.radius
                    ys += shape.y - shape.radius; ys += shape.y + shape.radius
                }
                is DxfPrimitive.Polyline -> shape.points.forEach { xs += it.first; ys += it.second }
            }
        }
        return DxfModel(entities, entityCount, xs.min(), ys.min(), xs.max(), ys.max(), unit, factor, KabejaLoader.tryLoad(bytes))
    }
}
