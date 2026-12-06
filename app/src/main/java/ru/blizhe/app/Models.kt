package ru.blizhe.app

enum class Screen {
    Auth, Home, Feed, Profile, Chats, Chat, Me, Blocked
}

data class Look(
    val bg: Long,
    val hair: Long,
    val shirt: Long,
    val skin: Long,
    val female: Boolean = true,
)

data class Person(
    val userId: String,
    val name: String,
    val age: Int,
    val bio: String,
    val avatar: Look,
    val photoUrl: String? = null,
    val distanceKm: Double? = null,
    val online: Boolean = false,
)

data class FeedPage(
    val items: List<Person>,
    val nextCursor: Int?,
)

data class ChatPreview(
    val chatId: String,
    val peer: Person,
    val lastText: String,
    val unread: Int,
)

data class Message(
    val id: Int,
    val senderId: String,
    val text: String,
    val time: String,
    val sentAt: Long,
)

data class AuthResult(
    val token: String,
    val userId: String,
)

class ApiException(message: String) : Exception(message)

/** Адрес сервера на этом компьютере. Телефоны должны быть в той же Wi-Fi сети. */
object ApiConfig {
    const val useRemote = true
    const val baseUrl = "http://192.168.1.150:8765"
}

sealed class Sheet {
    data class Menu(val userId: String, val name: String) : Sheet()
    data class Report(val userId: String, val name: String, val reason: String = "spam") : Sheet()
    data class ConfirmBlock(val userId: String, val name: String) : Sheet()
}
