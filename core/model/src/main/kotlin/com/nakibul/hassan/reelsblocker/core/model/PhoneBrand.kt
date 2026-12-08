package com.nakibul.hassan.reelsblocker.core.model

/** Phone makers with their own battery manager on top of Android's (ADR-056). */
enum class PhoneBrand {
    Vivo,
    Xiaomi,
    Oppo,
    Huawei,
    Samsung;

    /**
     * Their cleaner force-stops apps it thinks are idle, and on these phones that also switches the
     * accessibility service off. Samsung only puts apps to sleep, which battery settings fix.
     */
    val closesBackgroundApps: Boolean get() = this != Samsung

    companion object {
        fun of(manufacturer: String): PhoneBrand? =
            when (manufacturer.trim().lowercase()) {
                "vivo", "iqoo" -> Vivo
                "xiaomi", "redmi", "poco" -> Xiaomi
                "oppo", "realme", "oneplus" -> Oppo
                "huawei", "honor" -> Huawei
                "samsung" -> Samsung
                else -> null
            }
    }
}

/** The keep-alive notification: the user's choice, else on for brands that close background apps. */
fun AppPreferences.keepAliveOn(manufacturer: String): Boolean =
    keepAliveNotification ?: (PhoneBrand.of(manufacturer)?.closesBackgroundApps == true)
