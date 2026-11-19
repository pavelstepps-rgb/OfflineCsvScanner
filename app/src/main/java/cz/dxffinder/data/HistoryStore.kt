package cz.dxffinder.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class HistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("dxf_history", Context.MODE_PRIVATE)

    fun add(file: DxfFile) {
        val items = read().filterNot { it.url == file.url }.toMutableList()
        items.add(0, file)
        val json = JSONArray()
        items.take(20).forEach {
            json.put(JSONObject().put("name", it.name).put("url", it.url).put("path", it.path))
        }
        prefs.edit().putString("items", json.toString()).apply()
    }

    fun read(): List<DxfFile> = try {
        val array = JSONArray(prefs.getString("items", "[]") ?: "[]")
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            DxfFile(o.getString("name"), o.getString("url"), o.getString("path"))
        }
    } catch (_: Exception) { emptyList() }
}
