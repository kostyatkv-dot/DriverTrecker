package ua.kv.planner.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import ua.kv.planner.data.PlannerData
import ua.kv.planner.data.PlannerRepository

/**
 * Зберігає копію даних у прихованій папці застосунку на Google Drive (appDataFolder).
 * Її бачить лише цей застосунок; вона не займає місця у видимих файлах.
 */
class DriveSync(private val api: GoogleApi, private val prefs: SyncPrefs) {

    private val json = PlannerRepository.json

    private fun findFileId(): String? {
        val q = GoogleApi.enc("name='$FILE_NAME'")
        val res = api.json("GET", "$FILES?spaces=appDataFolder&q=$q&fields=files(id,modifiedTime)&orderBy=modifiedTime%20desc")
        return res.objects("files").firstOrNull()?.str("id")
    }

    /** Завантажує дані з Drive або null, якщо файлу ще немає. */
    fun download(): PlannerData? {
        val id = prefs.driveFileId?.takeIf { exists(it) } ?: findFileId()
        prefs.driveFileId = id
        if (id == null) return null
        val text = api.request("GET", "$FILES/$id?alt=media")
        if (text.isBlank()) return null
        return json.decodeFromString(PlannerData.serializer(), text)
    }

    fun upload(data: PlannerData) {
        val content = json.encodeToString(PlannerData.serializer(), data)
        val id = prefs.driveFileId
        if (id != null) {
            try {
                api.request("PATCH", "$UPLOAD/$id?uploadType=media", content)
                return
            } catch (e: ApiException) {
                if (e.code != 404) throw e
                prefs.driveFileId = null
            }
        }
        val boundary = "planner_boundary_${System.currentTimeMillis()}"
        val body = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append("""{"name":"$FILE_NAME","parents":["appDataFolder"]}""")
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(content)
            append("\r\n--$boundary--\r\n")
        }
        val text = api.request("POST", "$UPLOAD?uploadType=multipart&fields=id", body, "multipart/related; boundary=$boundary")
        prefs.driveFileId = (Json.parseToJsonElement(text) as JsonObject).str("id")
    }

    private fun exists(id: String): Boolean = try {
        api.request("GET", "$FILES/$id?fields=id")
        true
    } catch (e: ApiException) {
        if (e.code == 404) false else throw e
    }

    companion object {
        private const val FILE_NAME = "planner.json"
        private const val FILES = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
    }
}
