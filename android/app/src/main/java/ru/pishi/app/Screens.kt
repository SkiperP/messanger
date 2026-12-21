package ru.pishi.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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

@Composable
fun AuthScaffold(footer: @Composable (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 22.dp, vertical = 12.dp)
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            content()
        }
        if (footer != null) {
            Spacer(Modifier.height(16.dp))
            footer()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun CreateAccountScreen(
    phone: String,
    error: String,
    notListed: Boolean,
    busy: Boolean,
    onPhone: (String) -> Unit,
    onCreate: () -> Unit,
    onLogin: () -> Unit,
) {
    AuthScaffold(footer = { FooterSwitch("Уже зарегистрированы?", "Войти в Пиши", onLogin) }) {
        BrandHeader("ДЛЯ СВОИХ")
        Spacer(Modifier.height(48.dp))
        Eyebrow("НОВЫЙ АККАУНТ  /  01")
        Spacer(Modifier.height(14.dp))
        ScreenTitle("Сначала —\nномер.")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Введите номер телефона из списка владельца. Код придёт на привязанную почту. Имя и пароль зададите после кода.")
        Spacer(Modifier.height(32.dp))
        LineField(phone, onPhone, "Номер телефона", "+7", KeyboardType.Phone, error = error.isNotBlank() || notListed)
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Проверяем…" else "Создать аккаунт", enabled = !busy, onClick = onCreate)
        Spacer(Modifier.height(16.dp))
        if (notListed) NoticeCard(NOT_LISTED_MESSAGE, listed = true) else NoticeCard(error)
    }
}

@Composable
fun LoginScreen(
    phone: String,
    error: String,
    notListed: Boolean,
    busy: Boolean,
    onPhone: (String) -> Unit,
    onLogin: () -> Unit,
    onCreate: () -> Unit,
    onForgot: () -> Unit,
) {
    AuthScaffold(footer = {
        Column {
            FooterSwitch("Впервые здесь?", "Создать аккаунт", onCreate)
            Spacer(Modifier.height(10.dp))
            Text("Забыли пароль?", color = Gold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onForgot))
        }
    }) {
        BrandHeader("ВХОД  /  01")
        Spacer(Modifier.height(12.dp))
        LoginArt()
        Spacer(Modifier.height(8.dp))
        Eyebrow("АККАУНТ  ·  ВОЗВРАЩЕНИЕ")
        Spacer(Modifier.height(10.dp))
        ScreenTitle("Снова на связи")
        Spacer(Modifier.height(10.dp))
        ScreenLead("Введите номер телефона. Код придёт на привязанную почту, затем нужен пароль.")
        Spacer(Modifier.height(24.dp))
        LineField(phone, onPhone, "Номер телефона", "+7", KeyboardType.Phone, error = error.isNotBlank() || notListed)
        Spacer(Modifier.height(20.dp))
        if (notListed) NoticeCard(NOT_LISTED_MESSAGE, listed = true) else NoticeCard(error)
        if (error.isNotBlank() || notListed) Spacer(Modifier.height(16.dp))
        GoldAction(if (busy) "Проверяем…" else "Войти", enabled = !busy, onClick = onLogin)
    }
}

@Composable
fun CodeScreen(emailHint: String, error: String, busy: Boolean, onBack: () -> Unit, onSubmit: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    AuthScaffold(footer = { GhostAction("Назад", onBack) }) {
        BrandHeader("КОД")
        Spacer(Modifier.height(40.dp))
        Eyebrow("ПОДТВЕРЖДЕНИЕ  /  02")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Код из письма")
        Spacer(Modifier.height(12.dp))
        ScreenLead(if (emailHint.isBlank()) "Введите код из письма на привязанную почту." else "Код отправлен на почту $emailHint")
        Spacer(Modifier.height(28.dp))
        LineField(code, { code = it }, "Код", "000000", KeyboardType.Number, error = error.isNotBlank())
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Проверяем…" else "Подтвердить", enabled = !busy, onClick = { onSubmit(code) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
    }
}

@Composable
fun RegisterScreen(error: String, busy: Boolean, onSubmit: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberPass by remember { mutableStateOf(true) }
    AuthScaffold {
        BrandHeader("АККАУНТ")
        Spacer(Modifier.height(40.dp))
        Eyebrow("НОВЫЙ АККАУНТ  /  03")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Имя и пароль")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Имя увидят собеседники. Пароль нужен при следующем входе.")
        Spacer(Modifier.height(28.dp))
        LineField(name, { name = it }, "Имя")
        Spacer(Modifier.height(16.dp))
        LineField(password, { password = it }, "Пароль", "Не короче 6 символов", password = true, error = error.isNotBlank())
        RememberRow(rememberPass) { rememberPass = it }
        Spacer(Modifier.height(12.dp))
        GoldAction(if (busy) "Сохраняем…" else "Создать аккаунт", enabled = !busy, onClick = { onSubmit(name, password, rememberPass) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
    }
}

@Composable
fun PasswordScreen(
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
        Spacer(Modifier.height(40.dp))
        Eyebrow("ВХОД  /  ПАРОЛЬ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Пароль")
        Spacer(Modifier.height(12.dp))
        ScreenLead("Номер уже подтверждён кодом из письма.")
        Spacer(Modifier.height(28.dp))
        LineField(password, { password = it }, "Пароль", password = true, error = error.isNotBlank())
        RememberRow(rememberPass) { rememberPass = it }
        Spacer(Modifier.height(8.dp))
        NoticeCard(error)
        if (error.isNotBlank()) Spacer(Modifier.height(16.dp))
        GoldAction(if (busy) "Входим…" else "Войти", enabled = !busy, onClick = { onSubmit(password, rememberPass) })
    }
}

@Composable
fun ResetScreen(error: String, busy: Boolean, onSubmit: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    AuthScaffold {
        BrandHeader("ПАРОЛЬ")
        Spacer(Modifier.height(40.dp))
        Eyebrow("ВОССТАНОВЛЕНИЕ")
        Spacer(Modifier.height(12.dp))
        ScreenTitle("Новый пароль")
        Spacer(Modifier.height(28.dp))
        LineField(password, { password = it }, "Пароль", "Не короче 6 символов", password = true, error = error.isNotBlank())
        Spacer(Modifier.height(22.dp))
        GoldAction(if (busy) "Сохраняем…" else "Сохранить пароль", enabled = !busy, onClick = { onSubmit(password) })
        Spacer(Modifier.height(16.dp))
        NoticeCard(error)
    }
}

private data class ChatListItem(
    val chat: JSONObject,
    val preview: String,
    val stamp: String,
    val unread: Int,
    val sortKey: String,
)

@Composable
fun ChatListScreen(
    store: SessionStore,
    api: ApiClient,
    me: JSONObject?,
    onOpen: (JSONObject) -> Unit,
    onNew: () -> Unit,
    onProfile: () -> Unit,
    onNeedMe: () -> Unit,
) {
    val items = remember { mutableStateListOf<ChatListItem>() }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var unreadOnly by remember { mutableStateOf(false) }
    val myId = me?.optInt("id") ?: 0
    BackHandler(enabled = searching) {
        searching = false
        query = ""
    }

    suspend fun reload() {
        val result = withContext(Dispatchers.IO) { api.get("/api/chats") }
        val next = result.objList("chats").map { chat ->
            val last = chat.optJSONObject("lastMessage")
            val created = last?.optString("createdAt").orEmpty().ifBlank { chat.optString("createdAt") }
            var preview = "Нет сообщений"
            if (last != null) {
                val body = runCatching {
                    val key = resolveChatKey(store, api, chat, me)
                    openBody(key, envelopeOf(last.opt("envelope")))
                }.getOrNull()
                preview = previewFor(body, last.optInt("senderId") == myId)
            }
            val lastId = last?.optInt("id") ?: 0
            val seen = store.lastSeen(chat.getInt("id"))
            val unread = if (lastId > seen && last?.optInt("senderId") != myId) 1 else 0
            ChatListItem(chat, preview, formatChatStamp(created), unread, created)
        }.sortedByDescending { it.sortKey }
        items.clear()
        items.addAll(next)
    }

    LaunchedEffect(me?.optInt("id")) {
        onNeedMe()
        try { reload() } catch (err: Exception) { error = userFacingError(err) }
    }

    val visible = items.filter { item ->
        val matchesQuery = query.isBlank() || item.chat.optString("title").contains(query, ignoreCase = true) || item.preview.contains(query, ignoreCase = true)
        val matchesUnread = !unreadOnly || item.unread > 0
        matchesQuery && matchesUnread
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column {
                    Text("Чаты", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("${chatsCountLabel(items.size)}  ·  сегодня", color = Mute, fontSize = 13.sp)
                }
                Row {
                    IconSquare(onClick = { searching = !searching; if (!searching) query = "" }) { SearchGlyph() }
                    Spacer(Modifier.width(8.dp))
                    IconSquare(onClick = onNew) { PlusGlyph() }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Box(Modifier.width(36.dp).height(2.dp).background(Gold))
            if (searching) {
                Spacer(Modifier.height(12.dp))
                LineField(query, { query = it }, "", "Поиск")
            }
            Spacer(Modifier.height(14.dp))
            Row {
                FilterTab("Все", !unreadOnly) { unreadOnly = false }
                FilterTab("Непрочитанные", unreadOnly) { unreadOnly = true }
            }
            NoticeCard(error)
            LazyColumn(Modifier.weight(1f)) {
                items(visible, key = { it.chat.getInt("id") }) { item ->
                    ChatRow(item.chat.optString("title"), item.preview, item.stamp, item.unread) { onOpen(item.chat) }
                }
            }
        }
        BottomTabs(chatsSelected = true, onChats = {}, onProfile = onProfile)
    }
}

@Composable
fun NewChatScreen(api: ApiClient, onBack: () -> Unit, onCreated: (JSONObject) -> Unit) {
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
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(onClick = onBack).padding(end = 12.dp)) { BackGlyph() }
            Text("Новый чат", color = Cream, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        ScreenLead("Можно написать любому из списка и собрать группу.")
        Spacer(Modifier.height(16.dp))
        LineField(title, { title = it }, "Название группы, если это группа")
        Spacer(Modifier.height(12.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(people) { person ->
                val id = person.getInt("id")
                val on = selected.contains(id)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (on) selected.remove(id) else selected.add(id) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SquareAvatar(person.optString("name"), 42.dp, accent = on)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(person.optString("name"), color = Cream, fontWeight = FontWeight.Medium)
                        Text(formatPhoneDisplay(person.optString("phone")), color = Mute, fontSize = 13.sp)
                    }
                    if (on) Text("✓", color = Gold, fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.7f)))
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
    }
}

private data class Bubble(
    val id: Int,
    val mine: Boolean,
    val sender: String,
    val createdAt: String,
    val body: JSONObject?,
    val failedText: String? = null,
)

@Composable
fun ConversationScreen(store: SessionStore, api: ApiClient, chat: JSONObject, me: JSONObject?, onBack: () -> Unit) {
    val messages = remember { mutableStateListOf<Bubble>() }
    var draft by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var failedText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val chatId = chat.getInt("id")
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    val recorderRef = remember { arrayOfNulls<MediaRecorder>(1) }
    var voiceFile by remember { mutableStateOf<File?>(null) }
    val listState = rememberLazyListState()
    val group = chat.optString("kind") == "group"

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorderRef[0]?.apply { stop(); release() } }
            recorderRef[0] = null
        }
    }

    suspend fun reload() {
        val key = withContext(Dispatchers.IO) { resolveChatKey(store, api, chat, me) }
        val result = withContext(Dispatchers.IO) { api.get("/api/chats/$chatId/messages") }
        val myId = me?.optInt("id")
        val next = result.objList("messages").map { meta ->
            val opened = openBody(key, envelopeOf(meta.opt("envelope")))
            Bubble(
                id = meta.getInt("id"),
                mine = myId != null && meta.getInt("senderId") == myId,
                sender = memberName(chat, meta.getInt("senderId")),
                createdAt = meta.optString("createdAt"),
                body = opened,
            )
        }
        messages.clear()
        messages.addAll(next)
        next.maxOfOrNull { it.id }?.let { store.markSeen(chatId, it) }
    }

    LaunchedEffect(chatId) {
        try { reload() } catch (err: Exception) { error = userFacingError(err) }
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    fun sendDraft(text: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { sendText(store, api, chat, me, text) }
                draft = ""
                failedText = null
                error = ""
                reload()
            } catch (err: Exception) {
                failedText = text
                error = userFacingError(err)
            }
        }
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

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable(onClick = onBack).padding(8.dp)) { BackGlyph() }
            Spacer(Modifier.width(6.dp))
            SquareAvatar(chat.optString("title"), 40.dp, accent = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(chat.optString("title"), color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(if (group) "Группа" else "Личный чат", color = Mute, fontSize = 12.sp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Spacer(Modifier.height(8.dp)) }
            items(messages.size) { index ->
                val bubble = messages[index]
                val prev = messages.getOrNull(index - 1)
                val day = formatDayChip(bubble.createdAt)
                if (prev == null || formatDayChip(prev.createdAt) != day) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            day,
                            color = Mute,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp,
                            modifier = Modifier
                                .border(1.dp, Line, RoundedCornerShape(20.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
                MessageBubble(api, bubble, group)
            }
            if (failedText != null) {
                item {
                    FailedSendBar(failedText.orEmpty()) { sendDraft(failedText.orEmpty()) }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        if (error.isNotBlank() && failedText == null) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) { NoticeCard(error) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(
            Modifier.fillMaxWidth().background(Bg).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.clickable { photoPicker.launch("image/*") }.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ClipGlyph()
                Text("Фото", color = Mute, fontSize = 11.sp)
            }
            Box(Modifier.weight(1f)) { ComposerField(draft, { draft = it }) }
            Spacer(Modifier.width(8.dp))
            if (draft.isBlank()) {
                Box(
                    Modifier
                        .size(44.dp)
                        .border(1.dp, if (recording) Danger else Gold, RoundedCornerShape(2.dp))
                        .background(if (recording) Gold.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(2.dp))
                        .clickable {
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
                                recorder = next; recorderRef[0] = next; voiceFile = file; recording = true
                            } else {
                                recorder?.apply { stop(); release() }
                                recorder = null; recorderRef[0] = null; recording = false
                                val file = voiceFile ?: return@clickable
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { sendMedia(store, api, chat, me, file.readBytes(), "audio/mp4", "voice") }
                                        reload()
                                    } catch (err: Exception) { error = userFacingError(err) }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MicGlyph(if (recording) Danger else Gold)
                }
            } else {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(Gold)
                        .clickable {
                            val text = draft.trim()
                            if (text.isNotEmpty()) sendDraft(text)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text("Пиши", color = Bg, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FailedSendBar(text: String, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, GoldDim, RoundedCornerShape(2.dp))
            .background(Outgoing, RoundedCornerShape(2.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(36.dp).background(Gold))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Не отправлено", color = Gold, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(text.ifBlank { "Нет соединения с интернетом" }, color = Mute, fontSize = 12.sp, maxLines = 1)
        }
        Text("Снова", color = Gold, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onRetry))
    }
}

@Composable
private fun MessageBubble(api: ApiClient, bubble: Bubble, group: Boolean) {
    val type = bubble.body?.optString("type")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (bubble.mine) Alignment.End else Alignment.Start) {
        if (group && !bubble.mine) {
            Text(bubble.sender, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        }
        when (type) {
            "photo" -> PhotoBubble(api, bubble)
            "voice" -> VoiceBubble(api, bubble)
            else -> {
                val text = when (type) {
                    "text" -> bubble.body?.optString("text").orEmpty()
                    else -> "Зашифрованное сообщение"
                }
                Text(
                    text,
                    color = Cream,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .border(1.dp, if (bubble.mine) GoldDim else Line, RoundedCornerShape(10.dp))
                        .background(if (bubble.mine) Outgoing else Incoming, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        Text(
            formatClock(bubble.createdAt),
            color = Mute,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun PhotoBubble(api: ApiClient, bubble: Bubble) {
    var bytes by remember(bubble.id) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(bubble.id, bubble.body?.optInt("attachmentId")) {
        val body = bubble.body ?: return@LaunchedEffect
        bytes = withContext(Dispatchers.IO) { runCatching { decryptAttachment(api, body) }.getOrNull() }
    }
    val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
    Column(
        Modifier
            .widthIn(max = 260.dp)
            .border(1.dp, if (bubble.mine) GoldDim else Line, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(if (bubble.mine) Outgoing else Incoming),
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = "Фото", modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                Text("Фото", color = Mute)
            }
        }
    }
}

@Composable
private fun VoiceBubble(api: ApiClient, bubble: Bubble) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var duration by remember { mutableStateOf("0:00") }
    var file by remember { mutableStateOf<File?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(bubble.id) {
        onDispose { player?.release() }
    }
    LaunchedEffect(bubble.id) {
        val body = bubble.body ?: return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) { runCatching { decryptAttachment(api, body) }.getOrNull() } ?: return@LaunchedEffect
        val out = File(context.cacheDir, "play-${bubble.id}.m4a")
        out.writeBytes(decoded)
        file = out
        duration = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(out.absolutePath)
                val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                retriever.release()
                val sec = (ms / 1000).toInt()
                "%d:%02d".format(sec / 60, sec % 60)
            }.getOrDefault("0:00")
        }
    }
    Row(
        Modifier
            .border(1.dp, if (bubble.mine) GoldDim else Line, RoundedCornerShape(10.dp))
            .background(if (bubble.mine) Outgoing else Incoming, RoundedCornerShape(10.dp))
            .clickable {
                val src = file ?: return@clickable
                if (playing) {
                    player?.pause()
                    playing = false
                } else {
                    player?.release()
                    player = MediaPlayer().apply {
                        setDataSource(src.absolutePath)
                        prepare()
                        start()
                        setOnCompletionListener { playing = false }
                    }
                    playing = true
                }
            }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).background(Gold, RoundedCornerShape(2.dp)), contentAlignment = Alignment.Center) { PlayGlyph() }
        Spacer(Modifier.width(10.dp))
        Waveform()
        Spacer(Modifier.width(10.dp))
        Text(duration, color = Mute, fontSize = 12.sp)
    }
}

@Composable
private fun Waveform() {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        val heights = listOf(8, 14, 10, 18, 12, 16, 9, 15, 11, 17, 8, 13)
        heights.forEach { h ->
            Box(Modifier.width(2.dp).height(h.dp).background(Gold.copy(alpha = 0.85f), RoundedCornerShape(1.dp)))
        }
    }
}

@Composable
fun ProfileScreen(me: JSONObject?, onChats: () -> Unit, onLogout: () -> Unit) {
    val name = me?.optString("name").orEmpty()
    val phone = me?.optString("phone").orEmpty()
    val email = me?.optString("email").orEmpty()
    var detailsOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = detailsOpen) { detailsOpen = false }
    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Профиль", color = Cream, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("ПИШИ  /  01", color = Mute, fontSize = 11.sp, letterSpacing = 1.2.sp)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Box(Modifier.width(36.dp).height(2.dp).background(Gold))
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SquareAvatar(name.ifBlank { "П" }, 78.dp, accent = true)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name.ifBlank { "Пиши" }, color = Cream, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("Имя видят собеседники", color = Mute, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(36.dp).height(2.dp).background(Gold))
            SectionLabel("АККАУНТ")
            Text("Номер телефона", color = Mute, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Text(formatPhoneDisplay(phone), color = Cream, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Row(
                Modifier.fillMaxWidth().clickable { detailsOpen = !detailsOpen }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonGlyph()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Личные данные", color = Cream, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                    Text("Имя, телефон и почта", color = Mute, fontSize = 13.sp)
                }
                Text(if (detailsOpen) "⌄" else "›", color = Mute, fontSize = 20.sp)
            }
            if (detailsOpen) {
                Column(Modifier.padding(start = 36.dp, bottom = 12.dp)) {
                    Text(name, color = Cream)
                    Text(formatPhoneDisplay(phone), color = Mute, fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Почта", color = Mute, fontSize = 13.sp)
                    Text(email, color = Cream)
                    Text("Почту нельзя изменить", color = Mute, fontSize = 13.sp)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Spacer(Modifier.height(22.dp))
            Text("Пиши  ·  версия ${BuildConfig.VERSION_NAME}", color = Mute, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text("Сделано для разговоров, а не для шума.", color = Mute, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            Text("→  Выйти из аккаунта", color = Gold, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onLogout).padding(vertical = 8.dp))
            Spacer(Modifier.height(24.dp))
        }
        BottomTabs(chatsSelected = false, onChats = onChats, onProfile = {})
    }
}
