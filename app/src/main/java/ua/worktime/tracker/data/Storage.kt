package ua.worktime.tracker.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Зберігає всі дані в JSON-файлі у внутрішній пам'яті додатку. */
class Storage(ctx: Context) {
    private val dir = ctx.filesDir
    private val file = File(dir, "data.json")

    fun load(): AppData {
        if (!file.exists()) return defaultData()
        return try {
            Codec.parse(JSONObject(file.readText()))
        } catch (e: Exception) {
            // Не затираємо пошкоджений файл — зберігаємо копію
            file.copyTo(File(dir, "data.corrupt.${System.currentTimeMillis()}.json"), overwrite = true)
            defaultData()
        }
    }

    fun save(d: AppData) {
        val tmp = File(dir, "data.json.tmp")
        tmp.writeText(Codec.toJson(d).toString())
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    private fun defaultData() = AppData(rates = listOf(Rate(name = "Основна ставка", hourly = 0.0)))
}
