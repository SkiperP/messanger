package ru.pishi.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = try {
            SessionStore(this)
        } catch (_: Exception) {
            setContent {
                PishiTheme {
                    Box(Modifier.fillMaxSize().background(Bg).padding(22.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Не удалось открыть хранилище ключей на этом устройстве. Закройте приложение и откройте его снова.",
                            color = Cream,
                            fontSize = 16.sp,
                        )
                    }
                }
            }
            return
        }
        val api = ApiClient()
        api.token = store.token
        setContent {
            PishiTheme {
                PishiApp(store, api)
            }
        }
    }
}

@Composable
private fun PishiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold,
            background = Bg,
            surface = Panel,
            onPrimary = Bg,
            onBackground = Cream,
        ),
        content = content,
    )
}

private enum class Screen { Create, Login, Code, Register, Password, Reset, Chats, Chat, NewChat, Profile }

@Composable
private fun PishiApp(store: SessionStore, api: ApiClient) {
    val startScreen = remember {
        when {
            store.token != null -> Screen.Chats
            !store.phone.isNullOrBlank() -> Screen.Login
            else -> Screen.Create
        }
    }
    val history = remember { mutableStateListOf(startScreen) }
    var screen by remember { mutableStateOf(startScreen) }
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

    fun show(next: Screen) {
        error = ""
        notListed = false
        if (history.lastOrNull() != next) history.add(next)
        screen = next
    }

    fun replaceRoot(next: Screen) {
        error = ""
        notListed = false
        history.clear()
        history.add(next)
        screen = next
    }

    fun goBack() {
        if (history.size <= 1) return
        history.removeAt(history.lastIndex)
        screen = history.last()
        error = ""
        notListed = false
    }

    fun leaveToAuth() {
        replaceRoot(if (!store.phone.isNullOrBlank()) Screen.Login else Screen.Create)
    }

    BackHandler(enabled = history.size > 1) { goBack() }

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
                show(Screen.Code)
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
                onLogin = { show(Screen.Login) },
            )
            Screen.Login -> LoginScreen(
                phone = phone,
                error = error,
                notListed = notListed,
                busy = busy,
                onPhone = { phone = it; error = ""; notListed = false },
                onLogin = { startPhone() },
                onCreate = { show(Screen.Create) },
                onForgot = { startPhone("reset") },
            )
            Screen.Code -> CodeScreen(
                emailHint = emailHint,
                error = error,
                busy = busy,
                onBack = { goBack() },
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
                            show(
                                when (purpose) {
                                    "register" -> Screen.Register
                                    "reset" -> Screen.Reset
                                    else -> Screen.Password
                                }
                            )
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
                        replaceRoot(Screen.Chats)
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
                        replaceRoot(Screen.Chats)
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
                        replaceRoot(Screen.Login)
                        Toast.makeText(context, "Пароль обновлён", Toast.LENGTH_SHORT).show()
                    } catch (err: Exception) {
                        fail(err)
                    }
                }
            })
            Screen.Chats -> ChatListScreen(store, api, me, onOpen = { activeChat = it; show(Screen.Chat) }, onNew = { show(Screen.NewChat) }, onProfile = { show(Screen.Profile) }, onNeedMe = {
                scope.launch {
                    try {
                        me = withContext(Dispatchers.IO) { api.get("/api/me") }.getJSONObject("user")
                        ensureIdentity(store, api)
                    } catch (err: Exception) {
                        if (err is ApiException && err.status == 401) {
                            store.clearSession()
                            api.token = null
                            leaveToAuth()
                        }
                    }
                }
            })
            Screen.NewChat -> NewChatScreen(
                api,
                onBack = { replaceRoot(Screen.Chats) },
                onCreated = {
                    activeChat = it
                    history.clear()
                    history.add(Screen.Chats)
                    show(Screen.Chat)
                },
            )
            Screen.Chat -> {
                val chat = activeChat
                if (chat == null) {
                    LaunchedEffect(Unit) { replaceRoot(Screen.Chats) }
                } else {
                    ConversationScreen(store, api, chat, me, onBack = { replaceRoot(Screen.Chats) })
                }
            }
            Screen.Profile -> ProfileScreen(me, onChats = { replaceRoot(Screen.Chats) }, onLogout = {
                scope.launch {
                    withContext(Dispatchers.IO) { runCatching { api.post("/api/auth/logout", JSONObject(), auth = true) } }
                    store.clearSession(); api.token = null
                    leaveToAuth()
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
        if (store.privateKey.isNullOrBlank() || store.publicKey.isNullOrBlank()) {
            val identity = CryptoBox.generateIdentity()
            store.privateKey = CryptoBox.b64(identity.privateKey)
            store.publicKey = CryptoBox.b64(identity.publicKey)
        }
        api.put("/api/me/key", JSONObject().put("publicKey", store.publicKey))
        PushHook.registerIfAvailable(api)
    }
}
