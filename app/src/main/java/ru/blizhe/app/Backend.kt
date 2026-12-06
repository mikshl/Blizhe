package ru.blizhe.app

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.hypot

interface Backend {
    fun beginRegistration(email: String, password: String)
    fun confirmRegistration(email: String, password: String, code: String): AuthResult
    fun login(email: String, password: String): AuthResult
    fun me(): Person
    fun updateMe(name: String, age: Int, bio: String): Person
    fun setAvatarPreset(id: String): Person
    fun uploadAvatar(bytes: ByteArray): Person
    fun feed(cursor: Int, limit: Int = 5, lat: Double, lon: Double): FeedPage
    fun updateLocation(lat: Double, lon: Double)
    fun user(id: String): Person
    fun chats(): List<ChatPreview>
    fun openChat(targetUserId: String): String
    fun messages(chatId: String): List<Message>
    fun send(chatId: String, text: String): Message
    fun poll(chatId: String, afterId: Int): List<Message>
    fun report(userId: String, reason: String, comment: String)
    fun block(userId: String)
    fun unblock(userId: String)
    fun blocked(): List<Person>
    fun logout()
}

private val replies = listOf(
    "О, привет! Ты тоже где-то рядом?",
    "Привет. Как проходит день?",
    "Звучит здорово. Расскажешь ещё?",
    "Я сейчас недалеко, пиши.",
)

private fun palette(seed: String): Look {
    val presets = listOf(
        Look(0xFFFFD6E8, 0xFFE6B15A, 0xFF1F6F78, 0xFFF6C7AE),
        Look(0xFFFFE4F0, 0xFF3C2A2A, 0xFFF28AB0, 0xFFF3C6AE),
        Look(0xFFE7F0FA, 0xFF2A2420, 0xFF3E6B8A, 0xFFE0B089),
        Look(0xFFFDE8DC, 0xFF6B3A2A, 0xFFC45A78, 0xFFF0C0A4),
        Look(0xFFF8EDE4, 0xFF4A3428, 0xFFD06A4A, 0xFFD7A888),
        Look(0xFFF3E8FF, 0xFF222222, 0xFF7A4EA3, 0xFFF4C8B0),
        Look(0xFFE7F6EE, 0xFF1E1E1E, 0xFF2F6B4F, 0xFFC99878),
        Look(0xFFFFF0F4, 0xFFA84848, 0xFFE07A92, 0xFFF6D0C0),
    )
    val index = seed.fold(0) { acc, ch -> acc + ch.code } % presets.size
    return presets[index]
}

private fun clock(epochMs: Long = System.currentTimeMillis()): String {
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}

class FakeBackend : Backend {
    private data class Account(
        val userId: String,
        var name: String,
        var age: Int,
        var bio: String,
        var avatar: Look,
        val northKm: Double,
        val eastKm: Double,
        val online: Boolean,
        val isSeed: Boolean,
        val email: String?,
        val password: String?,
    )

    private data class StoredMessage(
        val id: Int,
        val senderId: String,
        val text: String,
        val time: String,
        val sentAt: Long,
        var read: Boolean,
    )

    private data class StoredChat(
        val chatId: String,
        val members: MutableSet<String>,
        val messages: MutableList<StoredMessage>,
    )

    private data class PendingReply(
        val dueAt: Long,
        val chatId: String,
        val senderId: String,
        val text: String,
    )

    private val users = mutableListOf<Account>()
    private val chats = mutableListOf<StoredChat>()
    private val blocks = mutableListOf<Pair<String, String>>()
    private val reports = mutableListOf<Triple<String, String, String>>()
    private val pending = mutableListOf<PendingReply>()
    private var nextMessageId = 1046
    private var meId: String? = null

    init {
        val people = listOf(
            arrayOf("550e8400-e29b-41d4-a716-446655440000", "Джолин", 21, "Наполовину ангел — лучший в мире!", 5.0, 0.3),
            arrayOf("550e8400-e29b-41d4-a716-446655440001", "Алиса", 23, "Люблю утренний кофе и длинные прогулки.", 8.2, -1.4),
            arrayOf("550e8400-e29b-41d4-a716-446655440002", "Марат", 24, "Бегаю в парке и ищу компанию на настолки.", 11.0, 2.2),
            arrayOf("550e8400-e29b-41d4-a716-446655440003", "Софья", 20, "Рисую, слушаю инди и опаздываю красиво.", 14.4, -0.8),
            arrayOf("550e8400-e29b-41d4-a716-446655440004", "Лев", 27, "Готовлю пасту и спорю про кино.", 17.5, 3.1),
            arrayOf("550e8400-e29b-41d4-a716-446655440005", "Ника", 22, "Ищу, с кем сходить на выставку в выходные.", 20.0, 1.2),
            arrayOf("550e8400-e29b-41d4-a716-446655440006", "Тимур", 25, "Велосипед, джаз и собака по имени Хлеб.", 23.6, -2.5),
            arrayOf("550e8400-e29b-41d4-a716-446655440007", "Ева", 19, "Учусь, читаю фантастику, пью какао.", 27.2, 0.6),
            arrayOf("550e8400-e29b-41d4-a716-446655440008", "Глеб", 26, "Снимаю город на плёнку. Покажу любимые дворы.", 31.0, 4.0),
            arrayOf("550e8400-e29b-41d4-a716-446655440009", "Кира", 23, "Танцую свинг и ищу пару на практику.", 34.5, -1.8),
            arrayOf("550e8400-e29b-41d4-a716-446655440010", "Олег", 28, "После работы обычно у реки. Можно с мороженым.", 38.0, 2.8),
            arrayOf("550e8400-e29b-41d4-a716-446655440011", "Мира", 21, "Собираю плейлисты и знаю лучшую шаверму рядом.", 42.0, -3.2),
        )
        people.forEach { row ->
            val id = row[0] as String
            users += Account(
                userId = id,
                name = row[1] as String,
                age = row[2] as Int,
                bio = row[3] as String,
                avatar = palette(id),
                northKm = row[4] as Double,
                eastKm = row[5] as Double,
                online = true,
                isSeed = true,
                email = null,
                password = null,
            )
        }
        val demoId = "a1b2c3d4-e5f6-4789-a012-3456789abcde"
        users += Account(
            userId = demoId,
            name = "Алекс",
            age = 22,
            bio = "Ищу, с кем выпить кофе после пар.",
            avatar = Look(0xFFFFE4EF, 0xFF4A3428, 0xFFF85888, 0xFFF0C2A4),
            northKm = 0.0,
            eastKm = 0.0,
            online = true,
            isSeed = false,
            email = "demo@mail.ru",
            password = "123456",
        )
        chats += StoredChat(
            chatId = "7c9e6679-7425-40de-944b-e07fc1f90ae7",
            members = mutableSetOf(demoId, people[0][0] as String),
            messages = mutableListOf(
                StoredMessage(1045, people[0][0] as String, "Привет!", clock(Instant.parse("2023-10-25T14:30:00Z").toEpochMilli()), Instant.parse("2023-10-25T14:30:00Z").toEpochMilli(), false),
            ),
        )
    }

    private fun meAccount(): Account {
        val id = meId ?: throw ApiException("Нужно войти")
        return users.first { it.userId == id }
    }

    private fun account(id: String) = users.firstOrNull { it.userId == id }
        ?: throw ApiException("Пользователь не найден")

    private fun blockedWith(me: String, other: String) =
        blocks.any { (a, b) -> (a == me && b == other) || (a == other && b == me) }

    private fun hidden(me: String) = blocks.mapNotNull { (a, b) ->
        when (me) {
            a -> b
            b -> a
            else -> null
        }
    }.toSet()

    private fun toPerson(account: Account, withDistance: Boolean) = Person(
        userId = account.userId,
        name = account.name,
        age = account.age,
        bio = account.bio,
        avatar = account.avatar,
        distanceKm = if (withDistance) hypot(account.northKm, account.eastKm) else null,
        online = account.online,
    )

    private fun flush() {
        val now = System.currentTimeMillis()
        val due = pending.filter { it.dueAt <= now }
        if (due.isEmpty()) return
        pending.removeAll(due.toSet())
        due.forEach { reply ->
            val chat = chats.firstOrNull { it.chatId == reply.chatId } ?: return@forEach
            val other = chat.members.first { it != reply.senderId }
            if (blockedWith(other, reply.senderId)) return@forEach
            val sentAt = System.currentTimeMillis()
            chat.messages += StoredMessage(nextMessageId++, reply.senderId, reply.text, clock(sentAt), sentAt, false)
        }
    }

    private var pendingMail: String? = null
    private var pendingPassword: String? = null

    override fun beginRegistration(email: String, password: String) {
        val mail = email.trim().lowercase()
        if (!mail.contains("@") || !mail.substringAfter("@").contains(".")) {
            throw ApiException("Нужна почта вида name@mail.ru")
        }
        if (password.length < 4) throw ApiException("Пароль должен быть не короче 4 символов")
        if (users.any { it.email == mail }) throw ApiException("Такая почта уже зарегистрирована")
        pendingMail = mail
        pendingPassword = password
    }

    override fun confirmRegistration(email: String, password: String, code: String): AuthResult {
        val mail = email.trim().lowercase()
        if (code != "1234") throw ApiException("Неверный код")
        if (pendingMail != mail || pendingPassword != password) {
            throw ApiException("Сначала начните регистрацию")
        }
        val id = UUID.randomUUID().toString()
        users += Account(
            userId = id,
            name = mail.substringBefore("@").take(40),
            age = 18,
            bio = "",
            avatar = palette(mail),
            northKm = 0.0,
            eastKm = 0.0,
            online = true,
            isSeed = false,
            email = mail,
            password = password,
        )
        pendingMail = null
        pendingPassword = null
        meId = id
        return AuthResult("local-$id", id)
    }

    override fun login(email: String, password: String): AuthResult {
        val mail = email.trim().lowercase()
        val user = users.firstOrNull { it.email == mail && it.password == password }
            ?: throw ApiException("Неверная почта или пароль")
        meId = user.userId
        return AuthResult("local-${user.userId}", user.userId)
    }

    override fun me() = toPerson(meAccount(), false)

    override fun updateMe(name: String, age: Int, bio: String): Person {
        val account = meAccount()
        val cleanName = name.trim()
        if (cleanName.isEmpty() || cleanName.length > 40) {
            throw ApiException("Имя должно быть от 1 до 40 символов")
        }
        if (age !in 16..99) throw ApiException("Возраст может быть только от 16 до 99")
        if (bio.length > 300) throw ApiException("Описание длиннее 300 символов")
        account.name = cleanName
        account.age = age
        account.bio = bio.trim()
        return toPerson(account, false)
    }

    override fun setAvatarPreset(id: String): Person {
        val account = meAccount()
        account.avatar = AvatarCatalog.byId(id)?.look ?: account.avatar
        return toPerson(account, false)
    }

    override fun uploadAvatar(bytes: ByteArray): Person = setAvatarPreset("f1")

    override fun feed(cursor: Int, limit: Int, lat: Double, lon: Double): FeedPage {
        flush()
        val me = meAccount()
        val hidden = hidden(me.userId)
        val rows = users
            .filter { it.userId != me.userId && it.userId !in hidden && it.isSeed }
            .map { toPerson(it, true) }
            .sortedBy { it.distanceKm }
        val page = rows.drop(cursor).take(limit)
        val next = if (cursor + limit < rows.size) cursor + limit else null
        return FeedPage(page, next)
    }

    override fun updateLocation(lat: Double, lon: Double) = Unit

    override fun user(id: String): Person {
        val me = meAccount()
        if (blockedWith(me.userId, id)) throw ApiException("Пользователь недоступен")
        return toPerson(account(id), false)
    }

    override fun chats(): List<ChatPreview> {
        flush()
        val me = meAccount().userId
        return chats.mapNotNull { chat ->
            if (me !in chat.members) return@mapNotNull null
            val peerId = chat.members.first { it != me }
            if (blockedWith(me, peerId)) return@mapNotNull null
            val peer = account(peerId)
            val last = chat.messages.lastOrNull()
            ChatPreview(
                chatId = chat.chatId,
                peer = toPerson(peer, false),
                lastText = last?.text ?: "Диалог пуст",
                unread = chat.messages.count { it.senderId != me && !it.read },
            )
        }.reversed()
    }

    override fun openChat(targetUserId: String): String {
        val me = meAccount().userId
        account(targetUserId)
        if (targetUserId == me) throw ApiException("Собеседник не найден")
        if (blockedWith(me, targetUserId)) throw ApiException("Пользователь заблокирован")
        val existing = chats.firstOrNull { it.members == setOf(me, targetUserId) }
        if (existing != null) return existing.chatId
        val created = StoredChat(UUID.randomUUID().toString(), mutableSetOf(me, targetUserId), mutableListOf())
        chats += created
        return created.chatId
    }

    private fun ownChat(chatId: String): StoredChat {
        val me = meAccount().userId
        val chat = chats.firstOrNull { it.chatId == chatId && me in it.members }
            ?: throw ApiException("Диалог не найден")
        val peer = chat.members.first { it != me }
        if (blockedWith(me, peer)) throw ApiException("Пользователь заблокирован")
        return chat
    }

    override fun messages(chatId: String): List<Message> {
        flush()
        val me = meAccount().userId
        val chat = ownChat(chatId)
        chat.messages.filter { it.senderId != me }.forEach { it.read = true }
        return chat.messages.map { Message(it.id, it.senderId, it.text, it.time, it.sentAt) }
    }

    override fun send(chatId: String, text: String): Message {
        val clean = text.trim()
        if (clean.isEmpty()) throw ApiException("Пустое сообщение")
        if (clean.length > 2000) throw ApiException("Сообщение длиннее 2000 символов")
        val me = meAccount().userId
        val chat = ownChat(chatId)
        val sentAt = System.currentTimeMillis()
        val message = StoredMessage(nextMessageId++, me, clean, clock(sentAt), sentAt, true)
        chat.messages += message
        val peerId = chat.members.first { it != me }
        val peer = account(peerId)
        if (peer.isSeed) {
            pending += PendingReply(
                System.currentTimeMillis() + 1200,
                chatId,
                peerId,
                replies[nextMessageId % replies.size],
            )
        }
        return Message(message.id, message.senderId, message.text, message.time, message.sentAt)
    }

    override fun poll(chatId: String, afterId: Int): List<Message> {
        flush()
        val me = meAccount().userId
        val chat = ownChat(chatId)
        val fresh = chat.messages.filter { it.id > afterId }
        fresh.filter { it.senderId != me }.forEach { it.read = true }
        return fresh.map { Message(it.id, it.senderId, it.text, it.time, it.sentAt) }
    }

    override fun report(userId: String, reason: String, comment: String) {
        val me = meAccount().userId
        if (userId == me) throw ApiException("Нельзя жаловаться на себя")
        account(userId)
        if (reason !in setOf("spam", "insult", "fake", "other")) {
            throw ApiException("Выберите причину жалобы")
        }
        reports += Triple(me, userId, reason + ":" + comment.take(500))
    }

    override fun block(userId: String) {
        val me = meAccount().userId
        if (userId == me) throw ApiException("Нельзя заблокировать себя")
        account(userId)
        if (blocks.none { it.first == me && it.second == userId }) {
            blocks += me to userId
        }
    }

    override fun unblock(userId: String) {
        val me = meAccount().userId
        blocks.removeAll { it.first == me && it.second == userId }
    }

    override fun blocked(): List<Person> {
        val me = meAccount().userId
        return blocks.filter { it.first == me }.map { toPerson(account(it.second), false) }
    }

    override fun logout() {
        meId = null
    }
}

/** Клиент будущего сервера. Включается флагом [ApiConfig.useRemote]. */
class RemoteBackend(private val baseUrl: String, initialToken: String? = null) : Backend {
    var token: String? = initialToken
        private set

    private fun request(method: String, path: String, body: JSONObject? = null, auth: Boolean = true): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (auth && token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null && method != "GET") {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (code !in 200..299) throw ApiException(json.optString("error", "Ошибка сервера"))
            return json
        } catch (error: ApiException) {
            throw error
        } catch (error: Exception) {
            val reason = error.message?.take(80) ?: error.javaClass.simpleName
            throw ApiException("Нет связи с $baseUrl ($reason)")
        } finally {
            connection.disconnect()
        }
    }

    private fun person(json: JSONObject): Person {
        val userId = json.getString("user_id")
        val preset = json.optString("avatar_preset").ifBlank { null }
        val look = AvatarCatalog.byId(preset)?.look ?: AvatarCatalog.fallback(userId)
        val photo = if (json.optBoolean("has_photo")) {
            val path = json.optString("avatar_url").ifBlank { "/assets/avatar/$userId" }
            "$baseUrl$path?v=${json.optInt("avatar_rev")}"
        } else {
            null
        }
        return Person(
            userId = userId,
            name = json.optString("name"),
            age = json.optInt("age"),
            bio = json.optString("bio"),
            avatar = look,
            photoUrl = photo,
            distanceKm = if (json.has("distance_km") && !json.isNull("distance_km")) json.getDouble("distance_km") else null,
            online = json.optBoolean("is_online"),
        )
    }

    private fun message(json: JSONObject): Message {
        val sentAt = runCatching { Instant.parse(json.optString("timestamp")).toEpochMilli() }
            .getOrDefault(System.currentTimeMillis())
        return Message(
            id = json.getInt("message_id"),
            senderId = json.getString("sender_id"),
            text = json.optString("text"),
            time = clock(sentAt),
            sentAt = sentAt,
        )
    }

    override fun beginRegistration(email: String, password: String) {
        request(
            "POST",
            "/api/v1/register",
            JSONObject().put("email", email).put("password", password),
            auth = false,
        )
    }

    override fun confirmRegistration(email: String, password: String, code: String): AuthResult {
        val json = request(
            "POST",
            "/api/v1/register/confirm",
            JSONObject().put("email", email).put("password", password).put("code", code),
            auth = false,
        )
        token = json.getString("token")
        return AuthResult(token!!, json.getString("user_id"))
    }

    override fun login(email: String, password: String): AuthResult {
        val json = request("POST", "/api/v1/login", JSONObject().put("email", email).put("password", password), auth = false)
        token = json.getString("token")
        return AuthResult(token!!, json.getString("user_id"))
    }

    override fun me() = person(request("GET", "/api/v1/users/me"))

    override fun updateMe(name: String, age: Int, bio: String): Person {
        val body = JSONObject().put("name", name).put("age", age).put("short_bio", bio)
        return person(request("PUT", "/api/v1/users/me", body))
    }

    override fun setAvatarPreset(id: String): Person {
        return person(request("PUT", "/api/v1/users/me/avatar", JSONObject().put("preset", id)))
    }

    override fun uploadAvatar(bytes: ByteArray): Person {
        val connection = (URL(baseUrl.trimEnd('/') + "/api/v1/users/me/avatar").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8000
            connection.readTimeout = 15000
            connection.setRequestProperty("Content-Type", "image/jpeg")
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.doOutput = true
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (text.isBlank()) JSONObject() else JSONObject(text)
            if (code !in 200..299) throw ApiException(json.optString("error", "Не удалось загрузить фото"))
            return person(json)
        } catch (error: ApiException) {
            throw error
        } catch (error: Exception) {
            throw ApiException(error.message ?: "Не удалось загрузить фото")
        } finally {
            connection.disconnect()
        }
    }

    override fun feed(cursor: Int, limit: Int, lat: Double, lon: Double): FeedPage {
        val json = request("GET", "/api/v1/users/feed?limit=$limit&cursor=$cursor&lat=$lat&lon=$lon")
        val items = json.getJSONArray("items")
        val people = buildList { for (i in 0 until items.length()) add(person(items.getJSONObject(i))) }
        val next = if (json.isNull("next_cursor")) null else json.optInt("next_cursor")
        return FeedPage(people, next)
    }

    override fun updateLocation(lat: Double, lon: Double) {
        request("POST", "/api/v1/users/me/location", JSONObject().put("lat", lat).put("lon", lon))
    }

    override fun user(id: String) = person(request("GET", "/api/v1/users/$id"))

    override fun chats(): List<ChatPreview> {
        val json = request("GET", "/api/v1/chats?limit=20&cursor=0")
        val array = json.getJSONArray("chats")
        return buildList {
            for (i in 0 until array.length()) {
                val chat = array.getJSONObject(i)
                val peer = person(chat.getJSONObject("peer"))
                val last = chat.optJSONObject("last_message")
                add(
                    ChatPreview(
                        chatId = chat.getString("chat_id"),
                        peer = peer,
                        lastText = last?.optString("text") ?: "Диалог пуст",
                        unread = chat.optInt("unread_count"),
                    ),
                )
            }
        }
    }

    override fun openChat(targetUserId: String): String {
        val json = request("POST", "/api/v1/chats", JSONObject().put("target_user_id", targetUserId))
        return json.getString("chat_id")
    }

    override fun messages(chatId: String): List<Message> {
        val json = request("GET", "/api/v1/chats/$chatId/messages?limit=50")
        val array = json.getJSONArray("messages")
        return buildList { for (i in 0 until array.length()) add(message(array.getJSONObject(i))) }
    }

    override fun send(chatId: String, text: String): Message {
        return message(request("POST", "/api/v1/chats/$chatId/messages", JSONObject().put("text", text).put("chat_id", chatId)))
    }

    override fun poll(chatId: String, afterId: Int): List<Message> {
        val json = request("GET", "/api/v1/chats/$chatId/messages/poll?after_id=$afterId")
        val array = json.getJSONArray("messages")
        return buildList { for (i in 0 until array.length()) add(message(array.getJSONObject(i))) }
    }

    override fun report(userId: String, reason: String, comment: String) {
        request("POST", "/api/v1/users/$userId/reports", JSONObject().put("reason", reason).put("comment", comment))
    }

    override fun block(userId: String) {
        request("POST", "/api/v1/users/$userId/block", JSONObject())
    }

    override fun unblock(userId: String) {
        request("DELETE", "/api/v1/users/$userId/block")
    }

    override fun blocked(): List<Person> {
        val json = request("GET", "/api/v1/users/blocked")
        val array = json.getJSONArray("users")
        return buildList { for (i in 0 until array.length()) add(person(array.getJSONObject(i))) }
    }

    override fun logout() {
        try {
            if (token != null) request("POST", "/api/v1/logout", JSONObject())
        } finally {
            token = null
        }
    }

    fun forget() {
        token = null
    }
}
