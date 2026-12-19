package ru.pishi.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Bg = Color(0xFF12110E)
private val Panel = Color(0xFF1C1A16)
private val Gold = Color(0xFFD4AF37)
private val Cream = Color(0xFFF4EFE4)
private val Mute = Color(0xFFA39B8B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SessionStore(this)
        val api = ApiClient()
        api.token = store.token
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Bg, surface = Panel, onPrimary = Bg, onBackground = Cream)) {
                PishiApp(store, api)
            }
        }
    }
}

private enum class Screen { Phone, Code, Register, Password, Reset, Chats, Chat, NewChat, Profile }

@Composable
private fun PishiApp(store: SessionStore, api: ApiClient) {
    var screen by remember { mutableStateOf(if (store.token != null) Screen.Chats else Screen.Phone) }
    var phone by remember { mutableStateOf(store.phone.orEmpty()) }
    var purpose by remember { mutableStateOf("register") }
    var ticket by remember { mutableStateOf("") }
    var emailHint by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var me by remember { mutableStateOf<JSONObject?>(null) }
    var activeChat by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun fail(err: Exception) {
        error = err.message ?: "Ошибка"
    }

    Box(Modifier.fillMaxSize().background(Bg).padding(20.dp)) {
        when (screen) {
            Screen.Phone -> PhoneScreen(phone, error, onPhone = { phone = it }, onContinue = {
                scope.launch {
                    error = ""
                    try {
                        val result = withContext(Dispatchers.IO) { api.post("/api/auth/phone", JSONObject().put("phone", phone)) }
                        phone = result.getString("phone")
                        purpose = result.getString("purpose")
                        emailHint = result.optString("emailHint")
                        store.phone = phone
                        screen = Screen.Code
                    } catch (err: Exception) { fail(err) }
                }
            }, onForgot = {
                scope.launch {
                    error = ""
                    try {
                        val result = withContext(Dispatchers.IO) { api.post("/api/auth/forgot", JSONObject().put("phone", phone)) }
                        phone = result.getString("phone")
                        purpose = "reset"
                        emailHint = result.optString("emailHint")
                        screen = Screen.Code
                    } catch (err: Exception) { fail(err) }
                }
            })
            Screen.Code -> CodeScreen(emailHint, error, onBack = { screen = Screen.Phone }, onSubmit = { code ->
                scope.launch {
                    error = ""
                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post("/api/auth/verify-code", JSONObject().put("phone", phone).put("code", code).put("purpose", purpose))
                        }
                        ticket = result.getString("ticket")
                        screen = when (purpose) {
                            "register" -> Screen.Register
                            "reset" -> Screen.Reset
                            else -> Screen.Password
                        }
                    } catch (err: Exception) { fail(err) }
                }
            })
            Screen.Register -> RegisterScreen(error, onSubmit = { name, password, rememberPass ->
                scope.launch {
                    error = ""
                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post("/api/auth/register", JSONObject().put("phone", phone).put("ticket", ticket).put("name", name).put("password", password))
                        }
                        finishAuth(store, api, result, password, rememberPass)
                        me = result.getJSONObject("user")
                        screen = Screen.Chats
                    } catch (err: Exception) { fail(err) }
                }
            })
            Screen.Password -> PasswordScreen(error, store.rememberedPassword, onSubmit = { password, rememberPass ->
                scope.launch {
                    error = ""
                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post("/api/auth/login", JSONObject().put("phone", phone).put("ticket", ticket).put("password", password))
                        }
                        finishAuth(store, api, result, password, rememberPass)
                        me = result.getJSONObject("user")
                        screen = Screen.Chats
                    } catch (err: Exception) { fail(err) }
                }
            })
            Screen.Reset -> ResetScreen(error, onSubmit = { password ->
                scope.launch {
                    error = ""
                    try {
                        withContext(Dispatchers.IO) {
                            api.post("/api/auth/reset", JSONObject().put("phone", phone).put("ticket", ticket).put("password", password))
                        }
                        store.rememberedPassword = null
                        screen = Screen.Phone
                        Toast.makeText(context, "Пароль обновлён", Toast.LENGTH_SHORT).show()
                    } catch (err: Exception) { fail(err) }
                }
            })
            Screen.Chats -> ChatListScreen(api, me, onOpen = { activeChat = it; screen = Screen.Chat }, onNew = { screen = Screen.NewChat }, onProfile = { screen = Screen.Profile }, onNeedMe = {
                scope.launch {
                    try {
                        me = withContext(Dispatchers.IO) { api.get("/api/me") }.getJSONObject("user")
                        ensureIdentity(store, api)
                    } catch (_: Exception) {
                        store.clearSession(); api.token = null; screen = Screen.Phone
                    }
                }
            })
            Screen.NewChat -> NewChatScreen(api, onBack = { screen = Screen.Chats }, onCreated = { activeChat = it; screen = Screen.Chat })
            Screen.Chat -> activeChat?.let { chat ->
                ConversationScreen(store, api, chat, me, onBack = { screen = Screen.Chats })
            }
            Screen.Profile -> ProfileScreen(me, onBack = { screen = Screen.Chats }, onLogout = {
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { api.post("/api/auth/logout", JSONObject()) } }
                    store.clearSession(); api.token = null; screen = Screen.Phone
                }
            })
        }
    }
}

private suspend fun finishAuth(store: SessionStore, api: ApiClient, result: JSONObject, password: String, rememberPass: Boolean) {
    val token = result.getString("token")
    store.token = token
    api.token = token
    store.rememberedPassword = if (rememberPass) password else null
    withContext(Dispatchers.IO) { ensureIdentity(store, api) }
}

private fun ensureIdentity(store: SessionStore, api: ApiClient) {
    if (store.privateKey == null || store.publicKey == null) {
        val identity = CryptoBox.generateIdentity()
        store.privateKey = CryptoBox.b64(identity.privateKey)
        store.publicKey = CryptoBox.b64(identity.publicKey)
    }
    api.put("/api/me/key", JSONObject().put("publicKey", store.publicKey))
    PushHook.registerIfAvailable(api)
}

@Composable
private fun PhoneScreen(phone: String, error: String, onPhone: (String) -> Unit, onContinue: () -> Unit, onForgot: () -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("Пиши", color = Gold, fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Закрытый мессенджер для своих", color = Mute)
        Spacer(Modifier.height(28.dp))
        Field(phone, onPhone, "Телефон", KeyboardType.Phone)
        Spacer(Modifier.height(16.dp))
        GoldButton("Продолжить", onContinue)
        TextButton(onClick = onForgot) { Text("Забыли пароль?", color = Gold) }
        ErrorText(error)
    }
}

@Composable
private fun CodeScreen(emailHint: String, error: String, onBack: () -> Unit, onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("Код из письма", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Код отправлен на почту $emailHint", color = Mute)
        Spacer(Modifier.height(20.dp))
        Field(code, { code = it }, "Код", KeyboardType.Number)
        Spacer(Modifier.height(16.dp))
        GoldButton("Подтвердить") { onSubmit(code) }
        TextButton(onClick = onBack) { Text("Назад", color = Gold) }
        ErrorText(error)
    }
}

@Composable
private fun RegisterScreen(error: String, onSubmit: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberPass by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("Как вас зовут", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Field(name, { name = it }, "Имя")
        Spacer(Modifier.height(12.dp))
        Field(password, { password = it }, "Пароль", password = true)
        RememberRow(rememberPass) { rememberPass = it }
        GoldButton("Сохранить") { onSubmit(name, password, rememberPass) }
        ErrorText(error)
    }
}

@Composable
private fun PasswordScreen(error: String, remembered: String?, onSubmit: (String, Boolean) -> Unit) {
    var password by remember { mutableStateOf(remembered.orEmpty()) }
    var rememberPass by remember { mutableStateOf(!remembered.isNullOrBlank()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("Пароль", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Field(password, { password = it }, "Пароль", password = true)
        RememberRow(rememberPass) { rememberPass = it }
        GoldButton("Войти") { onSubmit(password, rememberPass) }
        ErrorText(error)
    }
}

@Composable
private fun ResetScreen(error: String, onSubmit: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("Новый пароль", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Field(password, { password = it }, "Пароль", password = true)
        Spacer(Modifier.height(16.dp))
        GoldButton("Сохранить пароль") { onSubmit(password) }
        ErrorText(error)
    }
}

@Composable
private fun ChatListScreen(
    api: ApiClient,
    me: JSONObject?,
    onOpen: (JSONObject) -> Unit,
    onNew: () -> Unit,
    onProfile: () -> Unit,
    onNeedMe: () -> Unit,
) {
    val chats = remember { mutableStateListOf<JSONObject>() }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        onNeedMe()
        try {
            val result = withContext(Dispatchers.IO) { api.get("/api/chats") }
            chats.clear(); chats.addAll(result.objList("chats"))
        } catch (err: Exception) { error = err.message ?: "Ошибка" }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Чаты", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onProfile) { Text(me?.optString("name") ?: "Профиль", color = Gold) }
        }
        Spacer(Modifier.height(12.dp))
        GoldButton("Новый чат", onNew)
        Spacer(Modifier.height(12.dp))
        ErrorText(error)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(chats) { chat ->
                Column(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).clickable { onOpen(chat) }.padding(16.dp)
                ) {
                    Text(chat.optString("title"), color = Cream, fontWeight = FontWeight.SemiBold)
                    Text(if (chat.optString("kind") == "group") "Группа" else "Личный чат", color = Mute, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun NewChatScreen(api: ApiClient, onBack: () -> Unit, onCreated: (JSONObject) -> Unit) {
    val people = remember { mutableStateListOf<JSONObject>() }
    val selected = remember { mutableStateListOf<Int>() }
    var title by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        try {
            val result = withContext(Dispatchers.IO) { api.get("/api/directory") }
            val me = withContext(Dispatchers.IO) { api.get("/api/me") }.getJSONObject("user").getInt("id")
            people.clear()
            people.addAll(result.objList("users").filter { it.getInt("id") != me })
        } catch (err: Exception) { error = err.message ?: "Ошибка" }
    }
    Column(Modifier.fillMaxSize()) {
        Text("Новый чат", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Можно написать любому из списка и собрать группу.", color = Mute)
        Spacer(Modifier.height(12.dp))
        Field(title, { title = it }, "Название группы, если это группа")
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(people) { person ->
                val id = person.getInt("id")
                val on = selected.contains(id)
                Row(
                    Modifier.fillMaxWidth().background(if (on) Gold.copy(alpha = 0.2f) else Panel, RoundedCornerShape(14.dp)).clickable {
                        if (on) selected.remove(id) else selected.add(id)
                    }.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(person.optString("name"), color = Cream)
                    Text(person.optString("phone"), color = Mute)
                }
            }
        }
        ErrorText(error)
        GoldButton("Создать") {
            scope.launch {
                try {
                    val chat = withContext(Dispatchers.IO) {
                        if (selected.size == 1 && title.isBlank()) {
                            api.post("/api/chats/direct", JSONObject().put("userId", selected.first()), auth = true).getJSONObject("chat")
                        } else {
                            api.post(
                                "/api/chats/group",
                                JSONObject().put("title", title.ifBlank { "Группа" }).put("memberIds", JSONArray(selected.toList())),
                                auth = true
                            ).getJSONObject("chat")
                        }
                    }
                    onCreated(chat)
                } catch (err: Exception) { error = err.message ?: "Ошибка" }
            }
        }
        TextButton(onClick = onBack) { Text("Назад", color = Gold) }
    }
}

@Composable
private fun ConversationScreen(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, onBack: () -> Unit) {
    val messages = remember { mutableStateListOf<Pair<JSONObject, JSONObject?>>() }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val chatId = chat.getInt("id")
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var voiceFile by remember { mutableStateOf<File?>(null) }

    suspend fun reload() {
        val key = withContext(Dispatchers.IO) { resolveChatKey(store, api, chat, me) }
        val result = withContext(Dispatchers.IO) { api.get("/api/chats/$chatId/messages") }
        messages.clear()
        for (item in result.objList("messages")) {
            val envelope = JSONObject(item.getString("envelope"))
            val opened = runCatching { CryptoBox.openEnvelope(key, envelope) }.getOrNull()
            messages.add(item to opened)
        }
    }

    LaunchedEffect(chatId) {
        try { reload() } catch (err: Exception) { error = err.message ?: "Ошибка" }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                withContext(Dispatchers.IO) { sendMedia(store, api, chat, me, bytes, "image/jpeg", "photo") }
                reload()
            } catch (err: Exception) { error = err.message ?: "Ошибка" }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) error = "Нужен доступ к микрофону"
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Чаты", color = Gold) }
            Text(chat.optString("title"), color = Cream, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(48.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages) { (meta, body) ->
                val mine = me != null && meta.getInt("senderId") == me.getInt("id")
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = if (mine) Alignment.End else Alignment.Start
                ) {
                    val label = when (body?.optString("type")) {
                        "photo" -> "Фото"
                        "voice" -> "Голосовое сообщение"
                        "text" -> body.optString("text")
                        else -> "Зашифрованное сообщение"
                    }
                    Text(
                        label,
                        color = if (mine) Bg else Cream,
                        modifier = Modifier.background(if (mine) Gold else Panel, RoundedCornerShape(16.dp)).padding(12.dp)
                    )
                }
            }
        }
        ErrorText(error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { photoPicker.launch("image/*") }) { Text("Фото", color = Gold) }
            TextButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    return@TextButton
                }
                if (!recording) {
                    val file = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
                    @Suppress("DEPRECATION")
                    val next = MediaRecorder()
                    next.setAudioSource(MediaRecorder.AudioSource.MIC)
                    next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    next.setOutputFile(file.absolutePath)
                    next.prepare(); next.start()
                    recorder = next; voiceFile = file; recording = true
                } else {
                    recorder?.apply { stop(); release() }
                    recorder = null; recording = false
                    val file = voiceFile ?: return@TextButton
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { sendMedia(store, api, chat, me, file.readBytes(), "audio/mp4", "voice") }
                            reload()
                        } catch (err: Exception) { error = err.message ?: "Ошибка" }
                    }
                }
            }) { Text(if (recording) "Стоп" else "Голос", color = Gold) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Field(draft, { draft = it }, "Сообщение") }
            Spacer(Modifier.width(8.dp))
            GoldButton("Пиши") {
                val text = draft.trim()
                if (text.isEmpty()) return@GoldButton
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { sendText(store, api, chat, me, text) }
                        draft = ""
                        reload()
                    } catch (err: Exception) { error = err.message ?: "Ошибка" }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(me: JSONObject?, onBack: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text("Профиль", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Text(me?.optString("name").orEmpty(), color = Gold, fontSize = 24.sp)
        Spacer(Modifier.height(12.dp))
        Text("Телефон", color = Mute)
        Text(me?.optString("phone").orEmpty(), color = Cream)
        Spacer(Modifier.height(12.dp))
        Text("Почта", color = Mute)
        Text(me?.optString("email").orEmpty(), color = Cream)
        Text("Почту нельзя изменить", color = Mute, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        GoldButton("Выйти", onLogout)
        TextButton(onClick = onBack) { Text("Назад", color = Gold) }
    }
}

private fun resolveChatKey(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?): ByteArray {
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

private fun sendText(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, text: String) {
    val key = resolveChatKey(store, api, chat, me)
    val envelope = CryptoBox.sealEnvelope(key, JSONObject().put("type", "text").put("text", text))
    api.post("/api/chats/${chat.getInt("id")}/messages", JSONObject().put("envelope", envelope), auth = true)
}

private fun sendMedia(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, bytes: ByteArray, mime: String, type: String) {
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

@Composable
private fun Field(value: String, onValue: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text, password: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Gold,
            unfocusedBorderColor = Mute,
            focusedLabelColor = Gold,
            unfocusedLabelColor = Mute,
            focusedTextColor = Cream,
            unfocusedTextColor = Cream,
            cursorColor = Gold
        )
    )
}

@Composable
private fun GoldButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Bg),
        shape = RoundedCornerShape(999.dp)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
private fun RememberRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        Checkbox(checked = checked, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = Gold))
        Text("Запомнить пароль", color = Cream)
    }
}

@Composable
private fun ErrorText(error: String) {
    if (error.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Text(error, color = Color(0xFFE0A0A0))
    }
}
