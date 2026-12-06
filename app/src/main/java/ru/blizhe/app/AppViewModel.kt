package ru.blizhe.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.util.ArrayDeque
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val session = SessionStore(app)
    private val backend: Backend = if (ApiConfig.useRemote) {
        RemoteBackend(ApiConfig.baseUrl, session.token)
    } else {
        FakeBackend()
    }
    private val stack = ArrayDeque<Screen>()

    var screen by mutableStateOf(Screen.Auth)
        private set
    var me by mutableStateOf<Person?>(null)
        private set
    var feed by mutableStateOf<List<Person>>(emptyList())
        private set
    var feedNext by mutableStateOf<Int?>(null)
        private set
    var profile by mutableStateOf<Person?>(null)
        private set
    var chats by mutableStateOf<List<ChatPreview>>(emptyList())
        private set
    var chatId by mutableStateOf<String?>(null)
        private set
    var messages by mutableStateOf<List<Message>>(emptyList())
        private set
    var sheet by mutableStateOf<Sheet?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var blocked by mutableStateOf<List<Person>>(emptyList())
        private set
    var restoring by mutableStateOf(false)
        private set
    var awaitingCode by mutableStateOf(false)
        private set

    private var hereLat = Double.NaN
    private var hereLon = Double.NaN
    private var pendingEmail = ""
    private var pendingPassword = ""

    init {
        if (ApiConfig.useRemote && session.token != null) restore()
    }

    val showBack: Boolean
        get() = screen == Screen.Feed || screen == Screen.Profile || screen == Screen.Chat || screen == Screen.Blocked

    fun notify(text: String) {
        notice = text
    }

    fun consumeNotice() {
        notice = null
    }

    private fun go(next: Screen) {
        stack.addLast(screen)
        screen = next
        sheet = null
    }

    fun back() {
        sheet = null
        screen = if (stack.isEmpty()) Screen.Home else stack.removeLast()
        refresh()
    }

    private fun root(next: Screen) {
        if (me == null) {
            notify("Сначала войдите")
            return
        }
        stack.clear()
        sheet = null
        screen = next
        refresh()
    }

    fun tabSearch() = root(Screen.Home)
    fun tabChats() = root(Screen.Chats)
    fun tabMe() = root(Screen.Me)
    fun openBlocked() {
        go(Screen.Blocked)
        refresh()
    }

    fun closeSheet() {
        sheet = null
    }

    fun login(email: String, password: String) = auth { backend.login(email, password) }

    fun register(email: String, password: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.beginRegistration(email, password) }
                pendingEmail = email.trim()
                pendingPassword = password
                awaitingCode = true
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось начать регистрацию")
            } finally {
                busy = false
            }
        }
    }

    fun confirmCode(code: String) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val person = withContext(Dispatchers.IO) {
                    val result = backend.confirmRegistration(pendingEmail, pendingPassword, code.trim())
                    if (ApiConfig.useRemote) session.token = result.token
                    backend.me()
                }
                awaitingCode = false
                me = person
                stack.clear()
                screen = Screen.Home
            } catch (error: ApiException) {
                notify(error.message ?: "Неверный код")
            } finally {
                busy = false
            }
        }
    }

    fun cancelCode() {
        awaitingCode = false
    }

    private fun restore() {
        restoring = true
        viewModelScope.launch {
            try {
                me = withContext(Dispatchers.IO) { backend.me() }
                screen = Screen.Home
            } catch (error: ApiException) {
                if (error.message == "Нужно войти") {
                    session.clear()
                    (backend as? RemoteBackend)?.forget()
                } else {
                    notify(error.message ?: "Не удалось восстановить вход")
                }
            } finally {
                restoring = false
            }
        }
    }

    private fun auth(call: () -> AuthResult) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val person = withContext(Dispatchers.IO) {
                    val result = call()
                    if (ApiConfig.useRemote) session.token = result.token
                    backend.me()
                }
                me = person
                stack.clear()
                screen = Screen.Home
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось войти")
            } finally {
                busy = false
            }
        }
    }

    fun find(lat: Double, lon: Double) {
        if (screen != Screen.Home || busy) return
        busy = true
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { backend.feed(0, 5, lat, lon) }
                hereLat = lat
                hereLon = lon
                feed = page.items
                feedNext = page.nextCursor
                go(Screen.Feed)
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось загрузить ленту")
            } finally {
                busy = false
            }
        }
    }

    fun updateLocation(lat: Double, lon: Double) {
        if (me == null) return
        hereLat = lat
        hereLon = lon
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.updateLocation(lat, lon) }
            } catch (_: ApiException) {
            }
        }
    }

    fun nextPage() {
        val cursor = feedNext
        if (cursor == null) {
            notify("Больше никого рядом")
            return
        }
        if (hereLat.isNaN() || hereLon.isNaN()) {
            notify("Сначала нужно определить местоположение")
            return
        }
        val lat = hereLat
        val lon = hereLon
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) { backend.feed(cursor, 5, lat, lon) }
                feed = page.items
                feedNext = page.nextCursor
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось загрузить ленту")
            }
        }
    }

    fun openProfile(userId: String) {
        if (screen != Screen.Feed) return
        viewModelScope.launch {
            try {
                profile = withContext(Dispatchers.IO) { backend.user(userId) }
                go(Screen.Profile)
            } catch (error: ApiException) {
                notify(error.message ?: "Профиль недоступен")
            }
        }
    }

    fun startChat() {
        val person = profile ?: return
        if (screen != Screen.Profile) return
        viewModelScope.launch {
            try {
                val opened = withContext(Dispatchers.IO) {
                    val id = backend.openChat(person.userId)
                    id to backend.messages(id)
                }
                chatId = opened.first
                messages = opened.second
                go(Screen.Chat)
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось открыть чат")
            }
        }
    }

    fun openDialog(id: String) {
        if (chats.isEmpty()) {
            notify("Список диалогов пуст")
            return
        }
        val chat = chats.firstOrNull { it.chatId == id } ?: return
        viewModelScope.launch {
            try {
                val history = withContext(Dispatchers.IO) { backend.messages(id) }
                chatId = id
                profile = chat.peer
                messages = history
                go(Screen.Chat)
            } catch (error: ApiException) {
                notify(error.message ?: "Диалог недоступен")
            }
        }
    }

    fun send(text: String) {
        val id = chatId ?: return
        viewModelScope.launch {
            try {
                val message = withContext(Dispatchers.IO) { backend.send(id, text) }
                if (messages.none { it.id == message.id }) messages = messages + message
            } catch (error: ApiException) {
                notify(error.message ?: "Сообщение не отправлено")
            }
        }
    }

    fun refreshChat() {
        val id = chatId ?: return
        if (screen != Screen.Chat) return
        val after = messages.lastOrNull()?.id ?: 0
        viewModelScope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) { backend.poll(id, after) }
                if (screen != Screen.Chat || chatId != id || fresh.isEmpty()) return@launch
                val known = messages.map { it.id }.toSet()
                val extra = fresh.filter { it.id !in known }
                if (extra.isNotEmpty()) messages = messages + extra
            } catch (_: ApiException) {
            }
        }
    }

    fun refreshChats() {
        if (screen != Screen.Chats || me == null) return
        viewModelScope.launch {
            try {
                chats = withContext(Dispatchers.IO) { backend.chats() }
            } catch (_: ApiException) {
            }
        }
    }

    fun saveMe(name: String, age: Int, bio: String) {
        viewModelScope.launch {
            try {
                me = withContext(Dispatchers.IO) { backend.updateMe(name, age, bio) }
                notify("Сохранено")
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось сохранить")
            }
        }
    }

    fun setAvatarPreset(id: String) {
        viewModelScope.launch {
            try {
                me = withContext(Dispatchers.IO) { backend.setAvatarPreset(id) }
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось сменить аватар")
            }
        }
    }

    fun uploadPhoto(bytes: ByteArray) {
        viewModelScope.launch {
            try {
                me = withContext(Dispatchers.IO) { backend.uploadAvatar(bytes) }
                notify("Фото сохранено")
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось загрузить фото")
            }
        }
    }

    fun openSafety(userId: String, name: String) {
        sheet = Sheet.Menu(userId, name)
    }

    fun showReport() {
        val menu = sheet as? Sheet.Menu ?: return
        sheet = Sheet.Report(menu.userId, menu.name)
    }

    fun selectReason(reason: String) {
        val report = sheet as? Sheet.Report ?: return
        sheet = report.copy(reason = reason)
    }

    fun askBlock() {
        val menu = sheet as? Sheet.Menu ?: return
        sheet = Sheet.ConfirmBlock(menu.userId, menu.name)
    }

    fun sendReport(comment: String) {
        val report = sheet as? Sheet.Report ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.report(report.userId, report.reason, comment) }
                sheet = null
                notify("Жалоба отправлена")
            } catch (error: ApiException) {
                notify(error.message ?: "Жалоба не отправилась")
            }
        }
    }

    fun confirmBlock() {
        val confirm = sheet as? Sheet.ConfirmBlock ?: return
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.block(confirm.userId) }
                sheet = null
                notify("Пользователь заблокирован")
                feed = feed.filter { it.userId != confirm.userId }
                chats = chats.filter { it.peer.userId != confirm.userId }
                if (screen == Screen.Chat && profile?.userId == confirm.userId) {
                    stack.clear()
                    screen = Screen.Chats
                } else if (screen == Screen.Profile && profile?.userId == confirm.userId) {
                    screen = if (stack.isEmpty()) Screen.Home else stack.removeLast()
                }
                refresh()
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось заблокировать")
            }
        }
    }

    fun unblock(userId: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.unblock(userId) }
                notify("Блокировка снята")
                refresh()
            } catch (error: ApiException) {
                notify(error.message ?: "Не удалось снять блокировку")
            }
        }
    }

    fun logout() {
        feed = emptyList()
        chats = emptyList()
        profile = null
        session.clear()
        me = null
        stack.clear()
        sheet = null
        screen = Screen.Auth
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { backend.logout() }
            } catch (_: ApiException) {
            }
            notify("Вы вышли")
        }
    }

    private fun refresh() {
        val target = screen
        val id = chatId
        viewModelScope.launch {
            try {
                when (target) {
                    Screen.Chats -> chats = withContext(Dispatchers.IO) { backend.chats() }
                    Screen.Me -> me = withContext(Dispatchers.IO) { backend.me() }
                    Screen.Blocked -> blocked = withContext(Dispatchers.IO) { backend.blocked() }
                    Screen.Chat -> if (id != null) messages = withContext(Dispatchers.IO) { backend.messages(id) }
                    else -> Unit
                }
            } catch (error: ApiException) {
                notify(error.message ?: "Ошибка")
            }
        }
    }
}
