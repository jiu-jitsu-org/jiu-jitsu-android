package kr.bjj_oss.profile.model

import java.net.URI
import java.net.URISyntaxException
import kr.bjj_oss.model.CommunityProfileInfo
import kr.bjj_oss.model.UserProfileInfo

data class ProfileUiState(
    val isGuest: Boolean = true,
    val sessionReady: Boolean = false,
    val sessionNickname: String = "",
    val community: CommunityProfileInfo? = null,
    val user: UserProfileInfo? = null,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val saving: Boolean = false,
    val pendingHeaderPattern: String? = null,
    val beltPromotion: BeltPromotion? = null,
    val avatarSession: Long = 0,
    val promotionDismissals: Int = 0,
    val avatarPreview: String? = null,
    val imageOperation: ImageOperation? = null,
    val loadFailed: Boolean = false,
    val orderDraft: List<String>? = null,
) {
    val avatarUrl = user?.profileImageUrl?.takeIf { value ->
        try {
            val uri = URI(value)
            (uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) && !uri.host.isNullOrBlank()
        } catch (_: URISyntaxException) {
            false
        }
    }
    val showsAcademyPrompt get() = !isGuest && community != null && community.academyName == null
    val headerPattern get() = pendingHeaderPattern ?: community?.backgroundPattern
    val nickname get() = community?.nickname?.takeIf { it.isNotBlank() } ?: sessionNickname
    val showsDefault get() = community?.let {
        it.favoritePosition == null && it.favoriteTechnique == null && it.favoriteSubmission == null && it.competitions.isNullOrEmpty()
    } ?: true
    val busy get() = saving || imageOperation != null
}

enum class ImageOperation { UPLOAD, DELETE, VERIFICATION }
