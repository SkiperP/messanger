package ru.pishi.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiException(val status: Int, message: String, val code: String? = null) : Exception(message)

class ApiClient(private val baseUrl: String = BuildConfig.API_BASE) {
    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    var token: String? = null

    fun post(path: String, body: JSONObject, auth: Boolean = false): JSONObject {
        return request("POST", path, body, auth)
    }

    fun put(path: String, body: JSONObject): JSONObject = request("PUT", path, body, true)

    fun get(path: String): JSONObject = request("GET", path, null, true)

    fun upload(chatId: Int, bytes: ByteArray, mime: String): Int {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("mime", mime)
            .addFormDataPart("file", "blob.bin", bytes.toRequestBody("application/octet-stream".toMediaType()))
            .build()
        val request = Request.Builder()
            .url("$baseUrl/api/chats/$chatId/attachments")
            .header("Authorization", "Bearer $token")
            .post(body)
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = JSONObject(if (text.isBlank()) "{}" else text)
            if (!response.isSuccessful) throw ApiException(response.code, json.optString("error", "Ошибка загрузки"))
            return json.getInt("attachmentId")
        }
    }

    fun download(attachmentId: Int): ByteArray {
        val request = Request.Builder()
            .url("$baseUrl/api/attachments/$attachmentId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ApiException(response.code, "Файл не найден")
            return response.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun request(method: String, path: String, body: JSONObject?, auth: Boolean): JSONObject {
        val builder = Request.Builder().url("$baseUrl$path")
        if (auth) builder.header("Authorization", "Bearer $token")
        val payload = (body ?: JSONObject()).toString().toRequestBody(jsonType)
        when (method) {
            "GET" -> builder.get()
            "PUT" -> builder.put(payload)
            else -> builder.post(payload)
        }
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = JSONObject(if (text.isBlank()) "{}" else text)
            if (!response.isSuccessful) {
                throw ApiException(response.code, json.optString("error", "Ошибка запроса"), json.optString("code").ifBlank { null })
            }
            return json
        }
    }
}

fun JSONObject.objList(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: JSONArray()
    return (0 until array.length()).map { array.getJSONObject(it) }
}
