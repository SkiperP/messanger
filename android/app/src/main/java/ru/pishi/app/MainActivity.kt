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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SessionStore(this)
        val api = ApiClient()
        api.token = store.token
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Gold,
                    background = Bg,
                    surface = Panel,
                    onPrimary = Bg,
                    onBackground = Cream,
                )
            ) {
                PishiApp(store, api)
            }
        }
    }
}

private enum class Screen { Create, Login, Code, Register, Password, Reset, Chats, Chat, NewChat, Profile }

@Composable
private fun PishiApp(store: SessionStore, api: ApiClient) {
    var screen by remember {
        mutableStateOf(
            when {
                store.token != null -> Screen.Chats
                !store.phone.isNullOrBlank() -> Screen.Login
                else -> Screen.Create
            }
        )
    }
    var phone by remember { mutableStateOf(store.phone.orEmpty()) }
    var purpose by remember { mutableStateOf("register") }
    var ticket by remember { mutableStateOf("") }
    var emailHint by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var notListed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var me by remember { mutableStateOf<JSONObject?>(null) }
    var activeChat by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun fail(err: Exception) {
        notListed = isNotListed(err)
        error = userFacingError(err)
        busy = false
    }

    fun startPhone(nextPurposeHint: String? = null) {
        scope.launch {
            error = ""
            notListed = false
            busy = true
            try {
                val path = if (nextPurposeHint == "reset") "/api/auth/forgot" else "/api/auth/phone"
                val result = withContext(Dispatchers.IO) { api.post(path, JSONObject().put("phone", phone)) }
                phone = result.getString("phone")
                purpose = if (nextPurposeHint == "reset") "reset" else result.getString("purpose")
                emailHint = result.optString("emailHint")
                store.phone = phone
                busy = false
                screen = Screen.Code
            } catch (err: Exception) {
                fail(err)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        when (screen) {
            Screen.Create -> CreateAccountScreen(
                phone = phone,
                error = error,
                notListed = notListed,
                busy = busy,
                onPhone = { phone = it; error = ""; notListed = false },
                onCreate = { startPhone() },
                onLogin = { error = ""; notListed = false; screen = Screen.Login },
            )
            Screen.Login -> LoginScreen(
                phone = phone,
                error = error,
                notListed = notListed,
                busy = busy,
                onPhone = { phone = it; error = ""; notListed = false },
                onLogin = { startPhone() },
                onCreate = { error = ""; notListed = false; screen = Screen.Create },
                onForgot = { startPhone("reset") },
            )
            Screen.Code -> CodeScreen(
                emailHint = emailHint,
                error = error,
                busy = busy,
                onBack = { screen = if (purpose == "reset") Screen.Login else if (purpose == "login") Screen.Login else Screen.Create },
                onSubmit = { code ->
                    scope.launch {
                        error = ""
                        notListed = false
                        busy = true
                        try {
                            val result = withContext(Dispatchers.IO) {
                                api.post("/api/auth/verify-code", JSONObject().put("phone", phone).put("code", code).put("purpose", purpose))
                            }
                            ticket = result.getString("ticket")
                            busy = false
                            screen = when (purpose) {
                                "register" -> Screen.Register
                                "reset" -> Screen.Reset
                                else -> Screen.Password
                            }
                        } catch (err: Exception) {
                            fail(err)
                        }
                    }
                },
            )
            Screen.Register -> RegisterScreen(error, busy, onSubmit = { name, password, rememberPass ->
                scope.launch {
                    error = ""
                    busy = true
                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post("/api/auth/register", JSONObject().put("phone", phone).put("ticket", ticket).put("name", name).put("password", password))
                        }
                        finishAuth(store, api, result, phone, password, rememberPass)
                        me = result.getJSONObject("user")
                        busy = false
                        screen = Screen.Chats
                    } catch (err: Exception) {
                        fail(err)
                    }
                }
            })
            Screen.Password -> PasswordScreen(error, busy, store.rememberedPassword, store.rememberPassword, onSubmit = { password, rememberPass ->
                scope.launch {
                    error = ""
                    busy = true
                    try {
                        val result = withContext(Dispatchers.IO) {
                            api.post("/api/auth/login", JSONObject().put("phone", phone).put("ticket", ticket).put("password", password))
                        }
                        finishAuth(store, api, result, phone, password, rememberPass)
                        me = result.getJSONObject("user")
                        busy = false
                        screen = Screen.Chats
                    } catch (err: Exception) {
                        fail(err)
                    }
                }
            })
            Screen.Reset -> ResetScreen(error, busy, onSubmit = { password ->
                scope.launch {
                    error = ""
                    busy = true
                    try {
                        withContext(Dispatchers.IO) {
                            api.post("/api/auth/reset", JSONObject().put("phone", phone).put("ticket", ticket).put("password", password))
                        }
                        store.rememberedPassword = null
                        store.rememberPassword = false
                        busy = false
                        screen = Screen.Login
                        Toast.makeText(context, "Пароль обновлён", Toast.LENGTH_SHORT).show()
                    } catch (err: Exception) {
                        fail(err)
                    }
                }
            })
            Screen.Chats -> ChatListScreen(api, me, onOpen = { activeChat = it; screen = Screen.Chat }, onNew = { screen = Screen.NewChat }, onProfile = { screen = Screen.Profile }, onNeedMe = {
                scope.launch {
                    try {
                        me = withContext(Dispatchers.IO) { api.get("/api/me") }.getJSONObject("user")
                        ensureIdentity(store, api)
                    } catch (err: Exception) {
                        if (err is ApiException && err.status == 401) {
                            store.clearSession()
                            api.token = null
                            screen = if (!store.phone.isNullOrBlank()) Screen.Login else Screen.Create
                        }
                    }
                }
            })
            Screen.NewChat -> NewChatScreen(api, onBack = { screen = Screen.Chats }, onCreated = { activeChat = it; screen = Screen.Chat })
            Screen.Chat -> activeChat?.let { chat ->
                ConversationScreen(store, api, chat, me, onBack = { screen = Screen.Chats })
            }
            Screen.Profile -> ProfileScreen(me, onBack = { screen = Screen.Chats }, onLogout = {
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { api.post("/api/auth/logout", JSONObject(), auth = true) } }
                    store.clearSession(); api.token = null
                    screen = if (!store.phone.isNullOrBlank()) Screen.Login else Screen.Create
                }
            })
        }
    }
}

private suspend fun finishAuth(
    store: SessionStore,
    api: ApiClient,
    result: JSONObject,
    phone: String,
    password: String,
    rememberPass: Boolean,
) {
    val token = result.getString("token")
    store.saveLogin(token, phone, password, rememberPass)
    api.token = token
    ensureIdentity(store, api)
}

private suspend fun ensureIdentity(store: SessionStore, api: ApiClient) {
    withContext(Dispatchers.IO) {
        if (store.privateKey == null || store.publicKey == null) {
            val identity = CryptoBox.generateIdentity()
            store.privateKey = CryptoBox.b64(identity.privateKey)
            store.publicKey = CryptoBox.b64(identity.publicKey)
        }
        api.put("/api/me/key", JSONObject().put("publicKey", store.publicKey))
        PushHook.registerIfAvailable(api)
    }
}

@Composable
private fun AuthScaffold(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        content()
    }
}

@Composable
private fun CreateAccountScreen(
    phone: String,
    error: String,
    notListed: Boolean,
    busy: Boolean,
    onPhone: (String) -> Unit,
    onCreate: () -> Unit,
    onLogin: () -> Unit,
) {
    AuthScaffold {
        BrandHeader("НОВЫЙ АККАУНТ")
        Spacer(Modifier.height(36.dp))
        Eyebrow("НОВЫЙ АККАУНТ  /  01")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Сначала —\nномер.")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Введите номер телефона из списка владельца. Код придёт на привязанную почту.")
        Spacer(Modifier.height(28.dp))
        LineField(phone, onPhone, "Номер телефона", "+7", KeyboardType.Phone)
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Проверяем…" else "Создать аккаунт", enabled = !busy, onClick = onCreate)
        Spacer(Modifier.height(16.dp))
        if (notListed) NoticeCard(NOT_LISTED_MESSAGE, listed = true) else NoticeCard(error)
        Spacer(Modifier.height(28.dp))
        FooterSwitch("Уже есть аккаунт?", "Войти в Пиши", onLogin)
    }
}

@Composable
private fun LoginScreen(
    phone: String,
    error: String,
    notListed: Boolean,
    busy: Boolean,
    onPhone: (String) -> Unit,
    onLogin: () -> Unit,
    onCreate: () -> Unit,
    onForgot: () -> Unit,
) {
    AuthScaffold {
        BrandHeader("ВХОД  /  01")
        Spacer(Modifier.height(28.dp))
        Eyebrow("ВХОД  /  С ВОЗВРАЩЕНИЕМ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Снова на связи")
        Spacer(Modifier.height(10.dp))
        ScreenLead("Введите номер телефона. Код придёт на привязанную почту, затем нужен пароль.")
        Spacer(Modifier.height(28.dp))
        LineField(phone, onPhone, "Номер телефона", "+7", KeyboardType.Phone)
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Проверяем…" else "Войти", enabled = !busy, onClick = onLogin)
        Spacer(Modifier.height(14.dp))
        if (notListed) NoticeCard(NOT_LISTED_MESSAGE, listed = true) else NoticeCard(error)
        Spacer(Modifier.height(18.dp))
        FooterSwitch("Впервые здесь?", "Создать аккаунт", onCreate)
        Spacer(Modifier.height(12.dp))
        Text("Забыли пароль?", color = Gold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onForgot))
    }
}

@Composable
private fun CodeScreen(emailHint: String, error: String, busy: Boolean, onBack: () -> Unit, onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    AuthScaffold {
        BrandHeader("КОД")
        Spacer(Modifier.height(36.dp))
        Eyebrow("ПОДТВЕРЖДЕНИЕ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Код из письма")
        Spacer(Modifier.height(12.dp))
        ScreenLead(if (emailHint.isBlank()) "Введите код из письма на привязанную почту." else "Код отправлен на почту $emailHint")
        Spacer(Modifier.height(28.dp))
        LineField(code, { code = it }, "Код", "000000", KeyboardType.Number)
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Проверяем…" else "Подтвердить", enabled = !busy, onClick = { onSubmit(code) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
        Spacer(Modifier.height(16.dp))
        GhostAction("Назад", onBack)
    }
}

@Composable
private fun RegisterScreen(error: String, busy: Boolean, onSubmit: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberPass by remember { mutableStateOf(true) }
    AuthScaffold {
        BrandHeader("АККАУНТ")
        Spacer(Modifier.height(36.dp))
        Eyebrow("НОВЫЙ АККАУНТ  /  02")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Как вас зовут")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Имя увидят собеседники. Пароль останется на этом устройстве, если его запомнить.")
        Spacer(Modifier.height(28.dp))
        LineField(name, { name = it }, "Имя")
        Spacer(Modifier.height(16.dp))
        LineField(password, { password = it }, "Пароль", password = true)
        RememberRow(rememberPass) { rememberPass = it }
        Spacer(Modifier.height(12.dp))
        GoldAction(if (busy) "Сохраняем…" else "Сохранить", enabled = !busy, onClick = { onSubmit(name, password, rememberPass) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
    }
}

@Composable
private fun PasswordScreen(
    error: String,
    busy: Boolean,
    remembered: String?,
    rememberDefault: Boolean,
    onSubmit: (String, Boolean) -> Unit,
) {
    var password by remember { mutableStateOf(remembered.orEmpty()) }
    var rememberPass by remember { mutableStateOf(rememberDefault || !remembered.isNullOrBlank()) }
    AuthScaffold {
        BrandHeader("ВХОД")
        Spacer(Modifier.height(36.dp))
        Eyebrow("ВХОД  /  ПАРОЛЬ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Пароль")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Номер уже подтверждён кодом из письма.")
        Spacer(Modifier.height(28.dp))
        LineField(password, { password = it }, "Пароль", password = true)
        RememberRow(rememberPass) { rememberPass = it }
        Spacer(Modifier.height(12.dp))
        GoldAction(if (busy) "Входим…" else "Войти", enabled = !busy, onClick = { onSubmit(password, rememberPass) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
    }
}

@Composable
private fun ResetScreen(error: String, busy: Boolean, onSubmit: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    AuthScaffold {
        BrandHeader("ПАРОЛЬ")
        Spacer(Modifier.height(36.dp))
        Eyebrow("ВОССТАНОВЛЕНИЕ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Новый пароль")
        Spacer(Modifier.height(28.dp))
        LineField(password, { password = it }, "Пароль", password = true)
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Сохраняем…" else "Сохранить пароль", enabled = !busy, onClick = { onSubmit(password) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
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
        } catch (err: Exception) { error = userFacingError(err) }
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        BrandHeader("ЧАТЫ")
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Чаты", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Text(me?.optString("name") ?: "Профиль", color = Gold, modifier = Modifier.clickable(onClick = onProfile))
        }
        Spacer(Modifier.height(14.dp))
        GoldAction("Новый чат", onClick = onNew)
        Spacer(Modifier.height(12.dp))
        NoticeCard(error)
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(chats) { chat ->
                OutlinePanel(Modifier.clickable { onOpen(chat) }) {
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
        } catch (err: Exception) { error = userFacingError(err) }
    }
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        BrandHeader("НОВЫЙ ЧАТ")
        Spacer(Modifier.height(18.dp))
        ScreenTitle("Новый чат")
        Spacer(Modifier.height(8.dp))
        ScreenLead("Можно написать любому из списка и собрать группу.")
        Spacer(Modifier.height(16.dp))
        LineField(title, { title = it }, "Название группы, если это группа")
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(people) { person ->
                val id = person.getInt("id")
                val on = selected.contains(id)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (on) Gold else Line, RoundedCornerShape(4.dp))
                        .background(if (on) Gold.copy(alpha = 0.16f) else Panel, RoundedCornerShape(4.dp))
                        .clickable {
                            if (on) selected.remove(id) else selected.add(id)
                        }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(person.optString("name"), color = Cream)
                    Text(person.optString("phone"), color = Mute)
                }
            }
        }
        NoticeCard(error)
        Spacer(Modifier.height(10.dp))
        GoldAction("Создать") {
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
                } catch (err: Exception) { error = userFacingError(err) }
            }
        }
        Spacer(Modifier.height(10.dp))
        GhostAction("Назад", onBack)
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
        try { reload() } catch (err: Exception) { error = userFacingError(err) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
                withContext(Dispatchers.IO) { sendMedia(store, api, chat, me, bytes, "image/jpeg", "photo") }
                reload()
            } catch (err: Exception) { error = userFacingError(err) }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) error = "Нужен доступ к микрофону"
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("← Чаты", color = Gold, modifier = Modifier.clickable(onClick = onBack))
            Text(chat.optString("title"), color = Cream, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(48.dp))
        }
        Spacer(Modifier.height(12.dp))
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
                        modifier = Modifier
                            .border(1.dp, if (mine) Gold else Line, RoundedCornerShape(4.dp))
                            .background(if (mine) Gold else Panel, RoundedCornerShape(4.dp))
                            .padding(12.dp)
                    )
                }
            }
        }
        NoticeCard(error)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Фото", color = Gold, modifier = Modifier.clickable { photoPicker.launch("image/*") }.padding(8.dp))
            Text(if (recording) "Стоп" else "Голос", color = Gold, modifier = Modifier.clickable {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    return@clickable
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
                    val file = voiceFile ?: return@clickable
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { sendMedia(store, api, chat, me, file.readBytes(), "audio/mp4", "voice") }
                            reload()
                        } catch (err: Exception) { error = userFacingError(err) }
                    }
                }
            }.padding(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { LineField(draft, { draft = it }, "Сообщение") }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.width(110.dp)) {
                GoldAction("Пиши") {
                    val text = draft.trim()
                    if (text.isEmpty()) return@GoldAction
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { sendText(store, api, chat, me, text) }
                            draft = ""
                            reload()
                        } catch (err: Exception) { error = userFacingError(err) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(me: JSONObject?, onBack: () -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        BrandHeader("ПРОФИЛЬ")
        Spacer(Modifier.height(20.dp))
        ScreenTitle("Профиль")
        Spacer(Modifier.height(20.dp))
        Text(me?.optString("name").orEmpty(), color = Gold, fontSize = 24.sp)
        Spacer(Modifier.height(16.dp))
        OutlinePanel {
            Text("Телефон", color = Mute)
            Text(me?.optString("phone").orEmpty(), color = Cream)
            Spacer(Modifier.height(12.dp))
            Text("Почта", color = Mute)
            Text(me?.optString("email").orEmpty(), color = Cream)
            Text("Почту нельзя изменить", color = Mute, fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
        GoldAction("Выйти", onClick = onLogout)
        Spacer(Modifier.height(10.dp))
        GhostAction("Назад", onBack)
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
