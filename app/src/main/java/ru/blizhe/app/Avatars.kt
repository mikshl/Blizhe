package ru.blizhe.app

data class AvatarPreset(val id: String, val look: Look)

object AvatarCatalog {
    val female = listOf(
        AvatarPreset("f1", Look(0xFFFFD6E8, 0xFFE6B15A, 0xFFF85888, 0xFFF6C7AE, true)),
        AvatarPreset("f2", Look(0xFFFFE4F0, 0xFF3C2A2A, 0xFFC45A78, 0xFFF3C6AE, true)),
        AvatarPreset("f3", Look(0xFFFFF0F4, 0xFFA84848, 0xFFE07A92, 0xFFF6D0C0, true)),
        AvatarPreset("f4", Look(0xFFF3E8FF, 0xFF6B3A2A, 0xFF7A4EA3, 0xFFF0C0A4, true)),
    )
    val male = listOf(
        AvatarPreset("m1", Look(0xFFE7F0FA, 0xFF2A2420, 0xFF3E6B8A, 0xFFE0B089, false)),
        AvatarPreset("m2", Look(0xFFE7F6EE, 0xFF4A3428, 0xFF2F6B4F, 0xFFD7A888, false)),
        AvatarPreset("m3", Look(0xFFEEF2F6, 0xFF1E1E1E, 0xFF44556A, 0xFFC99878, false)),
        AvatarPreset("m4", Look(0xFFF8EDE4, 0xFF8A4B22, 0xFF8A5A44, 0xFFE2B896, false)),
    )

    fun byId(id: String?): AvatarPreset? = (female + male).firstOrNull { it.id == id }

    fun fallback(seed: String): Look = (female + male)[seed.fold(0) { acc, ch -> acc + ch.code } % (female.size + male.size)].look
}
