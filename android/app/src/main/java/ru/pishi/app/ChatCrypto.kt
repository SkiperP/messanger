package ru.pishi.app

import org.json.JSONArray
import org.json.JSONObject

internal fun resolveChatKey(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?): ByteArray {
    val chatId = chat.getInt("id")
    store.chatKey(chatId)?.let { return CryptoBox.unb64(it) }
    val myId = me?.getInt("id") ?: api.get("/api/me").getJSONObject("user").getInt("id")
    val members = chat.getJSONArray("members")
    if (chat.getString("kind") == "direct") {
        var peerKey: String? = null
        for (i in 0 until members.length()) {
            val member = members.getJSONObject(i)
            if (member.getInt("id") != myId) peerKey = member.optString("publicKey")
        }
        if (peerKey.isNullOrBlank()) throw ApiException(409, "Собеседник ещё не опубликовал ключ")
        val shared = CryptoBox.sharedSecret(CryptoBox.unb64(store.privateKey!!), CryptoBox.unb64(peerKey))
        val ids = (0 until members.length()).map { members.getJSONObject(it).getInt("id") }.sorted()
        val key = CryptoBox.hkdf(shared, "pishi-direct-${ids[0]}-${ids[1]}")
        store.saveChatKey(chatId, CryptoBox.b64(key))
        return key
    }
    val wrapped = api.get("/api/chats/$chatId/keys/me").optString("wrappedKey")
    if (wrapped.isNotBlank() && wrapped != "null") {
        val wrap = JSONObject(wrapped)
        val fromId = wrap.getInt("fromUserId")
        var fromKey: String? = null
        for (i in 0 until members.length()) {
            val member = members.getJSONObject(i)
            if (member.getInt("id") == fromId) fromKey = member.optString("publicKey")
        }
        if (fromKey.isNullOrBlank()) throw ApiException(409, "Нет ключа отправителя обёртки")
        val key = CryptoBox.unwrapKey(CryptoBox.unb64(store.privateKey!!), CryptoBox.unb64(fromKey), wrapped, chatId)
        store.saveChatKey(chatId, CryptoBox.b64(key))
        return key
    }
    val key = CryptoBox.randomKey()
    val wraps = JSONArray()
    for (i in 0 until members.length()) {
        val member = members.getJSONObject(i)
        val publicKey = member.optString("publicKey")
        if (publicKey.isBlank()) continue
        val wrappedKey = JSONObject(CryptoBox.wrapKey(CryptoBox.unb64(store.privateKey!!), CryptoBox.unb64(publicKey), key, chatId))
            .put("fromUserId", myId)
            .toString()
        wraps.put(JSONObject().put("userId", member.getInt("id")).put("wrappedKey", wrappedKey))
    }
    api.put("/api/chats/$chatId/keys", JSONObject().put("wraps", wraps))
    store.saveChatKey(chatId, CryptoBox.b64(key))
    return key
}

internal fun sendText(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, text: String) {
    val key = resolveChatKey(store, api, chat, me)
    val envelope = CryptoBox.sealEnvelope(key, JSONObject().put("type", "text").put("text", text))
    api.post("/api/chats/${chat.getInt("id")}/messages", JSONObject().put("envelope", envelope), auth = true)
}

internal fun sendMedia(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, bytes: ByteArray, mime: String, type: String) {
    val key = resolveChatKey(store, api, chat, me)
    val fileKey = CryptoBox.randomKey()
    val (nonce, ciphertext) = CryptoBox.encrypt(fileKey, bytes)
    val packed = CryptoBox.unb64(nonce) + CryptoBox.unb64(ciphertext)
    val attachmentId = api.upload(chat.getInt("id"), packed, mime)
    val envelope = CryptoBox.sealEnvelope(
        key,
        JSONObject().put("type", type).put("attachmentId", attachmentId).put("fileKey", CryptoBox.b64(fileKey)).put("mime", mime)
    )
    api.post("/api/chats/${chat.getInt("id")}/messages", JSONObject().put("envelope", envelope), auth = true)
}

internal fun envelopeOf(raw: Any?): JSONObject? {
    return when (raw) {
        is JSONObject -> raw
        is String -> runCatching { JSONObject(raw) }.getOrNull()
        else -> null
    }
}

internal fun openBody(key: ByteArray, envelope: JSONObject?): JSONObject? {
    if (envelope == null) return null
    return runCatching { CryptoBox.openEnvelope(key, envelope) }.getOrNull()
}

internal fun decryptAttachment(api: ApiClient, body: JSONObject): ByteArray {
    val packed = api.download(body.getInt("attachmentId"))
    if (packed.size < 13) throw ApiException(400, "Файл повреждён")
    val fileKey = CryptoBox.unb64(body.getString("fileKey"))
    val nonce = packed.copyOfRange(0, 12)
    val cipher = packed.copyOfRange(12, packed.size)
    return CryptoBox.decrypt(fileKey, CryptoBox.b64(nonce), CryptoBox.b64(cipher))
}

internal fun previewFor(body: JSONObject?, mine: Boolean): String {
    val prefix = if (mine) "Вы: " else ""
    return when (body?.optString("type")) {
        "photo" -> prefix + "Фото"
        "voice" -> (if (mine) "Вы: " else "") + "Голосовое"
        "text" -> {
            val text = body.optString("text")
            if (mine) "Вы: $text" else text
        }
        else -> "Сообщение"
    }
}

internal fun memberName(chat: JSONObject, userId: Int): String {
    val members = chat.optJSONArray("members") ?: return ""
    for (i in 0 until members.length()) {
        val member = members.getJSONObject(i)
        if (member.getInt("id") == userId) return member.optString("name").ifBlank { member.optString("phone") }
    }
    return ""
}
