package com.example.data.model

import androidx.annotation.DrawableRes

enum class AppearanceMode(val label: String, val subtitle: String) {
    SYSTEM("System default", "Match your device setting"),
    LIGHT("Light mode", "Crisp alabaster canvas"),
    DARK("Dark mode", "Deep obsidian canvas")
}

enum class VisibilityScope(val label: String, val shortLabel: String) {
    EVERYONE("Everyone", "Everyone"),
    FOLLOWERS("Followers only", "Followers"),
    ONLY_ME("Only me", "Private")
}

enum class ReplyScope(val label: String) {
    EVERYONE("Everyone"),
    FOLLOWING("People you follow"),
    MENTIONED("Only mentioned")
}

enum class AuthProvider(val label: String) {
    GOOGLE("Google"),
    EMAIL("Email"),
    PHONE_TWILIO("Phone"),
    META("Meta")
}

enum class ReportReason(val label: String, val description: String) {
    SPAM("Spam or scam", "Unsolicited promotion or suspicious links"),
    HARASSMENT("Harassment or bullying", "Targeted abuse, threats, or intimidation"),
    MISINFORMATION("Misinformation", "False or misleading claims presented as fact"),
    HATE_SPEECH("Hate speech", "Attacks based on protected identity"),
    IMPERSONATION("Impersonation", "Pretending to be another person or brand"),
    INAPPROPRIATE("Inappropriate content", "Graphic, explicit, or unsafe media")
}

enum class ReportStatus(val label: String) {
    RECEIVED("Received"),
    UNDER_REVIEW("Under review"),
    RESOLVED("Resolved")
}

enum class FeedTab(val label: String) {
    FOR_YOU("For you"),
    FOLLOWING("Following")
}

enum class ActivityType {
    LIKE,
    REPLY,
    REPOST,
    FOLLOW,
    MENTION
}

data class PrivacySettings(
    val followingVisibility: VisibilityScope = VisibilityScope.EVERYONE,
    val followersVisibility: VisibilityScope = VisibilityScope.EVERYONE,
    val likesVisibility: VisibilityScope = VisibilityScope.EVERYONE,
    val replyVisibility: ReplyScope = ReplyScope.EVERYONE,
    val isPrivateProfile: Boolean = false
)

data class AppPreferences(
    val appearanceMode: AppearanceMode = AppearanceMode.LIGHT,
    val compactDensity: Boolean = false,
    val autoPlayMedia: Boolean = true,
    val mailchimpOptedIn: Boolean = false
)

enum class SocialPlatform(val label: String, val placeholder: String, val urlPrefix: String) {
    INSTAGRAM("Instagram", "@username", "https://instagram.com/"),
    X_TWITTER("X", "@username", "https://x.com/"),
    YOUTUBE("YouTube", "@channel", "https://youtube.com/@"),
    TIKTOK("TikTok", "@username", "https://tiktok.com/@"),
    LINKEDIN("LinkedIn", "username", "https://linkedin.com/in/"),
    GITHUB("GitHub", "username", "https://github.com/"),
    FACEBOOK("Facebook", "username", "https://facebook.com/");

    fun resolveUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        val handle = trimmed.removePrefix("@")
        return urlPrefix + handle
    }
}

enum class FriendActivityType(val label: String) {
    COMMENT("Commented"),
    STORY("Added a story"),
    VIDEO_REPOST("Reposted a video")
}

data class FriendActivityItem(
    val id: String,
    val friendId: String,
    val friendName: String,
    val friendHandle: String,
    val friendInitials: String,
    val friendColorIndex: Int,
    @DrawableRes val friendAvatarRes: Int? = null,
    val friendAvatarUriString: String? = null,
    val type: FriendActivityType,
    val previewText: String,
    val timestampLabel: String,
    val targetPostId: String? = null,
    val targetStoryId: String? = null
)

data class StoryItem(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorInitials: String,
    val authorColorIndex: Int,
    @DrawableRes val authorAvatarRes: Int? = null,
    val authorAvatarUriString: String? = null,
    val caption: String,
    val backgroundColorIndex: Int = 0,
    val mediaUriString: String? = null,
    val timestampLabel: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class EditedPhotoItem(
    val id: String,
    val uriString: String,
    val filterName: String = "Original",
    val overlayText: String = "",
    val textColorIndex: Int = 0,
    val stickers: List<String> = emptyList(),
    val gifBadge: String? = null,
    val rotationDegrees: Int = 0
)

data class VideoPostSettings(
    val privacy: VisibilityScope = VisibilityScope.EVERYONE,
    val allowCollaboration: Boolean = true,
    val collaboratorHandle: String = "",
    val allowAds: Boolean = false,
    val paidPartnershipDisclosure: Boolean = false
)

data class UserProfile(
    val id: String,
    val handle: String,
    val displayName: String,
    val bio: String = "",
    @DrawableRes val avatarRes: Int? = null,
    val avatarUriString: String? = null,
    val bannerUriString: String? = null,
    val avatarInitials: String = "FX",
    val avatarColorIndex: Int = 0,
    val isVerified: Boolean = false,
    val phoneVerified: Boolean = false,
    val phoneE164: String? = null,
    val email: String? = null,
    val website: String? = null,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val privacy: PrivacySettings = PrivacySettings(),
    val authProvider: AuthProvider = AuthProvider.EMAIL,
    val socialLinks: Map<SocialPlatform, String> = emptyMap(),
    val isActive: Boolean = false,
    val lastActiveLabel: String = ""
)

data class PollData(
    val question: String,
    val options: List<String>,
    val voteCounts: List<Int>,
    val userVotedIndex: Int? = null
) {
    val totalVotes: Int get() = voteCounts.sum()
}

data class QuotedPost(
    val id: String,
    val authorName: String,
    val authorHandle: String,
    val authorVerified: Boolean,
    val content: String,
    val timestampLabel: String
)

data class FlexPost(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    @DrawableRes val authorAvatarRes: Int? = null,
    val authorAvatarUriString: String? = null,
    val authorInitials: String = "FX",
    val authorColorIndex: Int = 0,
    val authorVerified: Boolean = false,
    val parentPostId: String? = null,
    val content: String,
    val timestampLabel: String,
    val createdAtMillis: Long,
    val topic: String? = null,
    @DrawableRes val mediaResId: Int? = null,
    val mediaUriString: String? = null,
    val mediaUriStrings: List<String> = emptyList(),
    val editedPhotos: List<EditedPhotoItem> = emptyList(),
    val videoUriString: String? = null,
    val videoDurationSeconds: Int = 0,
    val mediaType: String? = null,
    val song: String? = null,
    val quotedPost: QuotedPost? = null,
    val poll: PollData? = null,
    val baseLikesCount: Int = 0,
    val baseRepostsCount: Int = 0,
    val baseRepliesCount: Int = 0,
    val threadPosition: Int? = null,
    val threadTotal: Int? = null,
    val authorLikesVisibility: VisibilityScope = VisibilityScope.EVERYONE,
    val postPrivacy: VisibilityScope = VisibilityScope.EVERYONE,
    val allowCollaboration: Boolean = false,
    val collaboratorHandle: String? = null,
    val allowAds: Boolean = false,
    val paidPartnership: Boolean = false,
    val repostedByFriendId: String? = null,
    val repostedByFriendName: String? = null
)

data class BlockedUserEntry(
    val userId: String,
    val handle: String,
    val displayName: String,
    val blockedAtLabel: String,
    val reason: String? = null
)

data class ReportEntry(
    val id: String,
    val targetPostId: String?,
    val targetUserId: String,
    val targetHandle: String,
    val targetPreview: String,
    val reason: ReportReason,
    val details: String,
    val status: ReportStatus,
    val createdAtLabel: String
)

data class ActivityItem(
    val id: String,
    val type: ActivityType,
    val actorName: String,
    val actorHandle: String,
    val actorColorIndex: Int,
    val actorInitials: String,
    val postPreview: String? = null,
    val timestampLabel: String,
    val isUnread: Boolean = false
)

data class TrendingTopic(
    val tag: String,
    val category: String,
    val postCountLabel: String
)

data class CustomFeedTab(
    val id: String,
    val label: String,
    val topicFilter: String? = null,
    val keywords: List<String> = emptyList(),
    val isBuiltIn: Boolean = false,
    val isSparkle: Boolean = false,
    val isAiGenerated: Boolean = false
)

data class DirectMessage(
    val id: String,
    val senderId: String,
    val text: String,
    val timestampLabel: String,
    val isFromMe: Boolean
)

data class Conversation(
    val id: String,
    val peerId: String,
    val peerName: String,
    val peerHandle: String,
    val peerInitials: String,
    val peerColorIndex: Int,
    val peerVerified: Boolean = false,
    val messages: List<DirectMessage> = emptyList(),
    val unreadCount: Int = 0,
    val isActive: Boolean = false,
    val lastActiveLabel: String = "",
    val isPeerTyping: Boolean = false
)

data class LastAccountInfo(
    val email: String,
    val displayName: String,
    val handle: String,
    val avatarUrl: String? = null
)

data class AuthPromptState(
    val isVisible: Boolean = false,
    val reasonMessage: String = "Sign in to join the conversation on Flex.",
    val initialTab: AuthSheetTab = AuthSheetTab.SIGN_IN,
    val pendingOtpPhone: String? = null,
    val otpSent: Boolean = false,
    val emailOtpSent: Boolean = false,
    val pendingVerificationEmail: String? = null,
    val pendingVerificationName: String? = null,
    val pendingVerificationHandle: String? = null,
    val emailResendCooldownSeconds: Int = 0,
    val isForgotPasswordMode: Boolean = false,
    val forgotPasswordEmailSent: Boolean = false,
    val pendingResetEmail: String? = null,
    val isResetPasswordMode: Boolean = false,
    val recoveryAccessToken: String? = null,
    val lastAccount: LastAccountInfo? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val promptLoginForExistingAccount: Boolean = false,
    val existingAccountIdentifier: String? = null,
    val isExistingAccountPhone: Boolean = false,
    val usernameSuggestions: List<String> = emptyList()
)

fun generateUsernameSuggestions(
    rawHandle: String,
    takenHandles: Set<String>,
    maxSuggestions: Int = 4
): List<String> {
    val normalizedTaken = takenHandles.map { it.trim().removePrefix("@").lowercase() }.toSet()
    val base = rawHandle.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
    if (base.length < 3) return emptyList()
    val candidates = buildList {
        add("${base}_flex")
        add("${base}_official")
        add("the_$base")
        add("${base}24")
        add("${base}_01")
        add("${base}1")
        add("${base}_app")
        add("${base}99")
        add("${base}_hq")
        add("${base}_real")
    }
    return candidates
        .map { it.take(24) }
        .distinct()
        .filter { it !in normalizedTaken && it != base }
        .take(maxSuggestions)
}

enum class AuthSheetTab(val label: String) {
    SIGN_IN("Sign in"),
    SIGN_UP("Sign up"),
    PHONE("Phone")
}

enum class EditProfileField(val routeKey: String, val title: String) {
    NAME("name", "Name"),
    USERNAME("username", "Username"),
    BIO("bio", "Bio"),
    EMAIL("email", "Email"),
    WEBSITE("website", "Website");

    companion object {
        fun fromKey(key: String?): EditProfileField =
            entries.firstOrNull { it.routeKey == key } ?: NAME
    }
}

const val MAX_BIO_WORDS = 80

fun countWords(text: String): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
}

data class PhoneLinkState(
    val isDialogOpen: Boolean = false,
    val pendingPhoneE164: String? = null,
    val otpSent: Boolean = false,
    val unbondMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

data class FlexUiState(
    val currentUser: UserProfile? = null,
    val profiles: List<UserProfile> = emptyList(),
    val posts: List<FlexPost> = emptyList(),
    val likedPostIds: Set<String> = emptySet(),
    val repostedPostIds: Set<String> = emptySet(),
    val bookmarkedPostIds: Set<String> = emptySet(),
    val followingUserIds: Set<String> = emptySet(),
    val followerUserIds: Set<String> = emptySet(),
    val blockedUsers: List<BlockedUserEntry> = emptyList(),
    val reports: List<ReportEntry> = emptyList(),
    val activityItems: List<ActivityItem> = emptyList(),
    val friendActivities: List<FriendActivityItem> = emptyList(),
    val stories: List<StoryItem> = emptyList(),
    val viewedStoryIds: Set<String> = emptySet(),
    val conversations: List<Conversation> = emptyList(),
    val trendingTopics: List<TrendingTopic> = emptyList(),
    val customFeedTabs: List<CustomFeedTab> = listOf(
        CustomFeedTab("tab_for_you", "For You", isBuiltIn = true),
        CustomFeedTab("tab_following", "Following", isBuiltIn = true)
    ),
    val selectedCustomTabId: String = "tab_for_you",
    val selectedFeedTab: FeedTab = FeedTab.FOR_YOU,
    val selectedTopicFilter: String = "All",
    val searchQuery: String = "",
    val isRefreshing: Boolean = false,
    val preferences: AppPreferences = AppPreferences(),
    val isSupabaseConfigured: Boolean = false,
    val isTwilioConfigured: Boolean = false,
    val isMailchimpConfigured: Boolean = false,
    val authPrompt: AuthPromptState = AuthPromptState(),
    val phoneLink: PhoneLinkState = PhoneLinkState(),
    val reportTargetPost: FlexPost? = null,
    val quoteTargetPost: FlexPost? = null,
    val viewingProfileId: String? = null,
    val activeStoryViewerAuthorId: String? = null,
    val snackbarMessage: String? = null,
    val isSyncing: Boolean = false,
    val isUploadingPost: Boolean = false,
    val uploadPostError: String? = null
) {
    val isSignedIn: Boolean get() = currentUser != null

    val blockedUserIds: Set<String>
        get() = blockedUsers.map { it.userId }.toSet()

    val mutualFriendIds: Set<String>
        get() = followingUserIds.intersect(followerUserIds) - blockedUserIds

    fun storiesForAuthor(authorId: String): List<StoryItem> =
        stories.filter { it.authorId == authorId && it.authorId !in blockedUserIds }
            .sortedBy { it.createdAtMillis }

    fun hasActiveStory(authorId: String): Boolean =
        stories.any { it.authorId == authorId && it.authorId !in blockedUserIds }

    fun hasUnviewedStory(authorId: String): Boolean =
        stories.any { it.authorId == authorId && it.authorId !in blockedUserIds && it.id !in viewedStoryIds }

    fun likesCountFor(post: FlexPost): Int {
        // Strict rule: each user (including the author) can add at most +1 like.
        val userAdded = if (likedPostIds.contains(post.id)) 1 else 0
        return post.baseLikesCount + userAdded
    }

    fun repostsCountFor(post: FlexPost): Int {
        val userAdded = if (repostedPostIds.contains(post.id)) 1 else 0
        return post.baseRepostsCount + userAdded
    }

    fun repliesCountFor(post: FlexPost): Int {
        val actualChildren = posts.count { it.parentPostId == post.id && it.authorId !in blockedUserIds }
        return maxOf(post.baseRepliesCount, actualChildren)
    }

    fun canSeeLikesCount(post: FlexPost): Boolean {
        val effectiveVisibility = if (currentUser?.id == post.authorId) {
            currentUser.privacy.likesVisibility
        } else {
            post.authorLikesVisibility
        }
        return when (effectiveVisibility) {
            VisibilityScope.EVERYONE -> true
            VisibilityScope.FOLLOWERS -> currentUser?.id == post.authorId || post.authorId in followingUserIds
            VisibilityScope.ONLY_ME -> currentUser?.id == post.authorId
        }
    }

    fun canSeeFollowingList(profile: UserProfile): Boolean {
        if (currentUser?.id == profile.id) return true
        return when (profile.privacy.followingVisibility) {
            VisibilityScope.EVERYONE -> true
            VisibilityScope.FOLLOWERS -> profile.id in followingUserIds
            VisibilityScope.ONLY_ME -> false
        }
    }

    fun canSeeFollowersList(profile: UserProfile): Boolean {
        if (currentUser?.id == profile.id) return true
        return when (profile.privacy.followersVisibility) {
            VisibilityScope.EVERYONE -> true
            VisibilityScope.FOLLOWERS -> profile.id in followingUserIds
            VisibilityScope.ONLY_ME -> false
        }
    }
}
