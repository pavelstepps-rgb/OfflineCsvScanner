package cz.dxffinder.dxf

import java.io.ByteArrayInputStream

/**
 * Initializes Kabeja when available. The project also parses common ASCII DXF
 * group-code records directly to build a renderer-independent geometry model.
 * Reflection avoids coupling the viewer to Kabeja's legacy API signatures.
 */
object KabejaLoader {
    fun tryLoad(bytes: ByteArray): String {
        return try {
            val builder = Class.forName("org.kabeja.parser.ParserBuilder")
            val parser = builder.getMethod("createDefaultParser").invoke(null)
            val parseMethod = parser.javaClass.methods.firstOrNull {
                it.name == "parse" && it.parameterTypes.size == 2
            } ?: return "Kabeja API parse nebylo nalezeno; použit interní ASCII parser."
            parseMethod.invoke(parser, ByteArrayInputStream(bytes), "UTF-8")
            parser.javaClass.methods.firstOrNull { it.name == "getDocument" }?.invoke(parser)
            "Kabeja načetl dokument; geometrie je normalizována interním rendererem."
        } catch (e: Exception) {
            "Kabeja nebyla použitelná (${e.javaClass.simpleName}); použit interní ASCII parser."
        }
    }
}
