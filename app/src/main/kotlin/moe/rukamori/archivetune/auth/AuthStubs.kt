package moe.rukamori.archivetune.auth

data class CapturedSession(
    val cookie: String = "",
    val pageId: String? = null,
    val dataSyncId: String? = null,
    val authUser: String? = null,
    val visitorData: String? = null,
    val clientVersion: String? = null,
    val loggedIn: Boolean = false,
)

data class YouTubeProfile(
    val profileId: String = "",
    val name: String = "",
    val handle: String = "",
    val avatar: String? = null,
    val isBrandAccount: Boolean = false,
) {
    val id: String get() = profileId
    val thumbnailUrl: String? get() = avatar
}

data class GoogleAccountSession(
    val accountId: String = "",
    val email: String = "",
    val name: String = "",
    val thumbnailUrl: String? = null,
    val signedIn: Boolean = false,
    val isBrandAccount: Boolean = false,
    val isProfileLocked: Boolean = false,
    val profiles: List<YouTubeProfile> = emptyList(),
) {
    val id: String get() = accountId
    val avatar: String? get() = thumbnailUrl
    val profileId: String? get() = profiles.firstOrNull()?.profileId
}

enum class WebSessionMode { IN_APP, EXTERNAL, SIGN_IN }
