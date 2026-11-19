package cz.dxffinder.data

data class DxfFile(val name: String, val url: String, val path: String) {
    override fun toString(): String = name
}
