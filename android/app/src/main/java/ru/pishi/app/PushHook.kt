package ru.pishi.app

/**
 * Push hook for a later Google / FCM wiring.
 * This first build does not create a Google account, does not include
 * google-services.json, and does not request an FCM token.
 *
 * When push is connected:
 * 1. Obtain a device token from FCM.
 * 2. Send it with ApiClient.post("/api/devices/push-token", ...).
 * 3. On receipt, open the chat. The notification must not show decrypted text
 *    unless the local device has already opened the envelope.
 */
object PushHook {
    const val ENABLED = false

    fun registerIfAvailable(api: ApiClient) {
        if (!ENABLED) return
        // val token = FirebaseMessaging.getInstance().token.await()
        // api.post("/api/devices/push-token", JSONObject().put("token", token).put("platform", "android"))
    }
}
