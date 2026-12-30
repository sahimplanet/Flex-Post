package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiTopicTabRepository
import com.example.data.ai.PlaceholderTopicTabRepository
import com.example.data.cache.FlexCacheStore
import com.example.data.model.ActivityItem
import com.example.data.model.ActivityType
import com.example.data.model.AppearanceMode
import com.example.data.model.AuthPromptState
import com.example.data.model.AuthProvider
import com.example.data.model.AuthSheetTab
import com.example.data.model.BlockedUserEntry
import com.example.data.model.CustomFeedTab
import com.example.data.model.DirectMessage
import com.example.data.model.EditProfileField
import com.example.data.model.EditedPhotoItem
import com.example.data.model.FeedTab
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.model.FriendActivityItem
import com.example.data.model.FriendActivityType
import com.example.data.model.LastAccountInfo
import com.example.data.model.MAX_BIO_WORDS
import com.example.data.model.PhoneLinkState
import com.example.data.model.PollData
import com.example.data.model.PrivacySettings
import com.example.data.model.QuotedPost
import com.example.data.model.ReplyScope
import com.example.data.model.ReportEntry
import com.example.data.model.ReportReason
import com.example.data.model.ReportStatus
import com.example.data.model.SocialPlatform
import com.example.data.model.StoryItem
import com.example.data.model.UserProfile
import com.example.data.model.generateUsernameSuggestions
import com.example.data.model.VideoPostSettings
import com.example.data.model.VisibilityScope
import com.example.data.model.countWords
import com.example.data.preferences.FlexPreferencesStore
import com.example.data.remote.EmailSignUpOutcome
import com.example.data.remote.FlexRemoteClient
import com.example.data.remote.ServiceConfig
import com.example.data.remote.SupabaseAuthManager
import com.example.data.remote.SupabaseAuthManager.toFlexSession
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class FlexViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsStore = FlexPreferencesStore(application)
    private val cacheStore = FlexCacheStore(application)
    private val remote = FlexRemoteClient(File(application.cacheDir, "flex_http_cache"))
    val aiTopicTabRepository: AiTopicTabRepository = PlaceholderTopicTabRepository()

    private val _uiState = MutableStateFlow(
        FlexUiState(
            isSupabaseConfigured = ServiceConfig.isSupabaseConfigured,
            isTwilioConfigured = if (ServiceConfig.isSupabaseConfigured) true else ServiceConfig.isTwilioConfigured,
            isMailchimpConfigured = ServiceConfig.isMailchimpConfigured
        )
    )
    val uiState: StateFlow<FlexUiState> = _uiState.asStateFlow()

    private var savedAvatarUri: String? = null
    private var savedBannerUri: String? = null
    private var cachedProfilesMap: MutableMap<String, UserProfile> = mutableMapOf()
    private var pendingPhoneChange: Boolean = false
    private var activeUserIdForPrefs: String? = null
    private val typingJobs: MutableMap<String, Job> = mutableMapOf()
    private var emailResendJob: Job? = null

    init {
        viewModelScope.launch {
            prefsStore.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            prefsStore.privacyFlow.collect { privacy ->
                _uiState.update { state ->
                    val updatedUser = state.currentUser?.copy(privacy = privacy)
                    state.copy(
                        currentUser = updatedUser,
                        profiles = if (updatedUser != null) {
                            state.profiles.map { if (it.id == updatedUser.id) updatedUser else it }
                        } else state.profiles
                    )
                }
            }
        }
        viewModelScope.launch {
            prefsStore.profileMediaFlow.collect { (avatar, banner) ->
                savedAvatarUri = avatar
                savedBannerUri = banner
                _uiState.update { state ->
                    val current = state.currentUser ?: return@update state
                    val nextAvatar = current.avatarUriString?.takeIf { it.startsWith("https://") } ?: avatar ?: current.avatarUriString
                    val nextBanner = current.bannerUriString?.takeIf { it.startsWith("https://") } ?: banner ?: current.bannerUriString
                    if (nextAvatar == current.avatarUriString && nextBanner == current.bannerUriString) {
                        return@update state
                    }
                    val updated = current.copy(avatarUriString = nextAvatar, bannerUriString = nextBanner)
                    state.copy(
                        currentUser = updated,
                        profiles = state.profiles.map { if (it.id == current.id) updated else it },
                        posts = state.posts.map {
                            if (it.authorId == current.id) it.copy(authorAvatarUriString = nextAvatar) else it
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            prefsStore.lastAccountFlow.collect { lastAccount ->
                _uiState.update { state ->
                    state.copy(
                        authPrompt = state.authPrompt.copy(lastAccount = lastAccount)
                    )
                }
            }
        }

        // Hydrate cached data immediately for instant startup & offline resilience
        viewModelScope.launch {
            val cachedProfiles = cacheStore.loadProfiles()
            cachedProfiles.forEach { cachedProfilesMap[it.id] = it }
            val cachedPosts = cacheStore.loadPosts()
            val cachedCustomTabs = cacheStore.loadCustomTabs()
            val cachedStories = cacheStore.loadStories()
            val cachedSession = cacheStore.loadSession()

            if (cachedCustomTabs.isNotEmpty() || (!ServiceConfig.isSupabaseConfigured && cachedStories.isNotEmpty())) {
                _uiState.update { state ->
                    val builtIns = state.customFeedTabs.filter { it.isBuiltIn }
                    val mergedTabs = (builtIns + cachedCustomTabs).distinctBy { it.id }
                    val mergedStories = if (ServiceConfig.isSupabaseConfigured) {
                        state.stories
                    } else {
                        (cachedStories + state.stories).distinctBy { it.id }
                    }
                    state.copy(
                        customFeedTabs = mergedTabs,
                        stories = mergedStories
                    )
                }
            }

            if (cachedSession != null) {
                remote.restoreSession(cachedSession)
                val restoredProfile = cachedProfilesMap[cachedSession.userId] ?: buildDefaultProfile(
                    userId = cachedSession.userId,
                    displayName = cachedSession.displayName
                        ?: cachedSession.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                        ?: "Flex Member",
                    handle = (cachedSession.displayName ?: cachedSession.email?.substringBefore("@") ?: "flex")
                        .lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "flex_${cachedSession.userId.takeLast(4)}" },
                    email = cachedSession.email,
                    phoneE164 = cachedSession.phone,
                    phoneVerified = cachedSession.phoneVerified,
                    provider = detectProvider(cachedSession.provider)
                )
                activeUserIdForPrefs = restoredProfile.id
                val engagement = cacheStore.loadEngagement(restoredProfile.id)
                _uiState.update { state ->
                    val mergedProfiles = if (ServiceConfig.isSupabaseConfigured) {
                        mergeProfiles(cachedProfiles.filterNot { it.id.startsWith("u_") }, emptyList(), restoredProfile)
                    } else {
                        mergeProfiles(cachedProfiles, state.profiles, restoredProfile)
                    }
                    val mergedPosts = if (ServiceConfig.isSupabaseConfigured) {
                        cachedPosts.filter { isUuid(it.id) }
                    } else if (cachedPosts.isNotEmpty()) {
                        cachedPosts
                    } else state.posts
                    state.copy(
                        currentUser = restoredProfile,
                        profiles = mergedProfiles,
                        posts = mergedPosts,
                        likedPostIds = if (ServiceConfig.isSupabaseConfigured) emptySet() else engagement.likedPostIds,
                        repostedPostIds = engagement.repostedPostIds,
                        bookmarkedPostIds = engagement.bookmarkedPostIds,
                        followingUserIds = if (ServiceConfig.isSupabaseConfigured) emptySet() else engagement.followingUserIds,
                        blockedUsers = engagement.blockedUsers,
                        reports = engagement.reports
                    )
                }
            } else if (!ServiceConfig.isSupabaseConfigured) {
                val engagement = cacheStore.loadEngagement(null)
                _uiState.update { state ->
                    val mergedProfiles = if (cachedProfiles.isNotEmpty()) {
                        mergeProfiles(cachedProfiles, state.profiles, null)
                    } else state.profiles
                    val mergedPosts = if (cachedPosts.isNotEmpty()) cachedPosts else state.posts
                    state.copy(
                        profiles = mergedProfiles,
                        posts = mergedPosts,
                        likedPostIds = engagement.likedPostIds,
                        repostedPostIds = engagement.repostedPostIds,
                        bookmarkedPostIds = engagement.bookmarkedPostIds,
                        blockedUsers = engagement.blockedUsers,
                        reports = engagement.reports
                    )
                }
            }

            if (ServiceConfig.isSupabaseConfigured) {
                observeSupabaseAuthSession()
                syncFromRemote()
            }
        }
    }

    private fun observeSupabaseAuthSession() {
        viewModelScope.launch {
            SupabaseAuthManager.sessionStatusFlow.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val flexSession = status.session.toFlexSession()
                        if (flexSession.userId.isBlank()) return@collect
                        remote.restoreSession(flexSession)
                        cacheStore.saveSession(flexSession)
                        val existing = _uiState.value.currentUser
                        val activeAuthCall = (_uiState.value.authPrompt.isVisible && _uiState.value.authPrompt.isLoading) ||
                            _uiState.value.authPrompt.isResetPasswordMode
                        if (!activeAuthCall && (existing == null || existing.id != flexSession.userId)) {
                            val displayName = flexSession.displayName
                                ?: flexSession.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                                ?: "Flex Member"
                            val handle = (flexSession.displayName ?: flexSession.email?.substringBefore("@") ?: "flex")
                                .lowercase().replace(Regex("[^a-z0-9_]"), "")
                                .ifBlank { "flex_${flexSession.userId.takeLast(4)}" }
                            val restored = cachedProfilesMap[flexSession.userId] ?: buildDefaultProfile(
                                userId = flexSession.userId,
                                displayName = displayName,
                                handle = handle,
                                email = flexSession.email,
                                phoneE164 = flexSession.phone,
                                phoneVerified = flexSession.phoneVerified,
                                provider = detectProvider(flexSession.provider)
                            )
                            cachedProfilesMap[restored.id] = restored
                            activeUserIdForPrefs = restored.id
                            restored.email?.takeIf { it.isNotBlank() }?.let { email ->
                                prefsStore.saveLastAccount(
                                    LastAccountInfo(
                                        email = email,
                                        displayName = restored.displayName,
                                        handle = restored.handle,
                                        avatarUrl = FlexRemoteClient.sanitizeRemoteMediaUrl(restored.avatarUriString)
                                    )
                                )
                            }
                            val engagement = cacheStore.loadEngagement(restored.id)
                            _uiState.update { state ->
                                state.copy(
                                    currentUser = restored,
                                    profiles = mergeProfiles(cachedProfilesMap.values.toList(), emptyList(), restored),
                                    likedPostIds = emptySet(),
                                    repostedPostIds = engagement.repostedPostIds,
                                    bookmarkedPostIds = engagement.bookmarkedPostIds,
                                    followingUserIds = emptySet(),
                                    followerUserIds = emptySet(),
                                    blockedUsers = engagement.blockedUsers,
                                    reports = engagement.reports
                                )
                            }
                            syncFromRemote()
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (status.isSignOut && _uiState.value.currentUser != null) {
                            clearLocalUserState(snackbarMessage = null, callSupabaseSignOut = false)
                        }
                    }
                    is SessionStatus.RefreshFailure -> {
                        // Keep offline cached profile usable and lastAccount ready for quick sign-in if session expires
                    }
                    is SessionStatus.Initializing -> Unit
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Remote Sync & Persistence Helpers
    // -------------------------------------------------------------------------

    private suspend fun syncFromRemote() {
        if (!ServiceConfig.isSupabaseConfigured) return
        _uiState.update { it.copy(isSyncing = true) }

        val currentUser = _uiState.value.currentUser
        val ownRemoteProfile = remote.fetchOwnProfile().getOrNull()
        if (ownRemoteProfile != null && ownRemoteProfile.id == currentUser?.id) {
            val existing = cachedProfilesMap[ownRemoteProfile.id]
            val merged = ownRemoteProfile.copy(
                avatarUriString = ownRemoteProfile.avatarUriString ?: existing?.avatarUriString?.takeIf { it.startsWith("https://") },
                bannerUriString = ownRemoteProfile.bannerUriString ?: existing?.bannerUriString?.takeIf { it.startsWith("https://") },
                email = ownRemoteProfile.email ?: currentUser.email ?: existing?.email,
                phoneE164 = ownRemoteProfile.phoneE164 ?: currentUser.phoneE164 ?: existing?.phoneE164,
                phoneVerified = ownRemoteProfile.phoneVerified || (existing?.phoneVerified == true && ownRemoteProfile.phoneE164 == existing.phoneE164),
                authProvider = currentUser.authProvider
            )
            cachedProfilesMap[merged.id] = merged
            merged.email?.takeIf { it.isNotBlank() }?.let { email ->
                prefsStore.saveLastAccount(
                    LastAccountInfo(
                        email = email,
                        displayName = merged.displayName,
                        handle = merged.handle,
                        avatarUrl = FlexRemoteClient.sanitizeRemoteMediaUrl(merged.avatarUriString)
                    )
                )
            }
        }

        // Load public profiles so posts/stories from other users always display real names & avatars
        val remoteProfilesList = remote.fetchProfiles().getOrDefault(emptyList())
        val authorIdsFromPosts = remote.fetchRawPostAuthorIds()
        val missingIds = authorIdsFromPosts.filter { id -> remoteProfilesList.none { it.id == id } }.toSet()
        val extraProfilesMap = if (missingIds.isNotEmpty()) {
            remote.fetchPublicProfilesByIds(missingIds).getOrDefault(emptyMap())
        } else emptyMap()

        val allProfilesMap = HashMap<String, UserProfile>()
        cachedProfilesMap.values.filterNot { it.id.startsWith("u_") }.forEach { allProfilesMap[it.id] = it }
        remoteProfilesList.forEach { p -> allProfilesMap[p.id] = p }
        extraProfilesMap.forEach { (id, p) -> allProfilesMap[id] = p }

        // Load exact follow rows from Supabase (no defaults — new users start with 0/0)
        val followEdgesResult = remote.fetchFollowEdges()
        val followEdges = followEdgesResult.getOrNull()

        // Apply exact follower/following counts onto every loaded profile
        if (followEdges != null) {
            allProfilesMap.keys.toList().forEach { uid ->
                val p = allProfilesMap[uid] ?: return@forEach
                allProfilesMap[uid] = p.copy(
                    followersCount = followEdges.followersCountByUser[uid] ?: 0,
                    followingCount = followEdges.followingCountByUser[uid] ?: 0
                )
            }
        }

        val activeUserAfterProfiles = currentUser?.let { cu ->
            val base = allProfilesMap[cu.id] ?: cachedProfilesMap[cu.id] ?: cu
            base.copy(
                email = cu.email ?: base.email,
                authProvider = cu.authProvider,
                followersCount = followEdges?.followersCountByUser?.get(cu.id) ?: 0,
                followingCount = followEdges?.followingCountByUser?.get(cu.id) ?: 0
            ).also {
                cachedProfilesMap[cu.id] = it
                allProfilesMap[cu.id] = it
            }
        }

        // Load posts newest-first from Supabase (never fall back to hardcoded starter posts!)
        val postsResult = remote.fetchPosts(allProfilesMap)
        val fetchedPostsRaw = postsResult.getOrNull()

        // Load real like counts & current user's liked post IDs from `likes` table
        val likesSnapshot = remote.fetchLikesSnapshot().getOrNull()
        val effectiveLiked = likesSnapshot?.myLikedPostIds ?: _uiState.value.likedPostIds

        // Load stories from Supabase
        val remoteStories = remote.fetchStories(allProfilesMap).getOrNull()

        val repostedIds = if (remote.session != null) {
            remote.fetchUserPostIdsFromTable("post_reposts").getOrNull()
        } else emptySet()
        val bookmarkedIds = if (remote.session != null) {
            remote.fetchUserPostIdsFromTable("bookmarks").getOrNull()
        } else emptySet()

        _uiState.update { state ->
            val finalPosts = if (fetchedPostsRaw != null) {
                fetchedPostsRaw
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAtMillis }
                    .map { post ->
                        val author = allProfilesMap[post.authorId]
                        val liveTotalLikes = likesSnapshot?.countsByPostId?.get(post.id) ?: post.baseLikesCount
                        // FlexUiState.likesCountFor adds +1 when post.id is in likedPostIds
                        val adjustedBaseLikes = (liveTotalLikes - if (post.id in effectiveLiked) 1 else 0).coerceAtLeast(0)
                        val adjustedReposts = (post.baseRepostsCount - if (repostedIds != null && post.id in repostedIds) 1 else 0).coerceAtLeast(0)
                        post.copy(
                            authorName = author?.displayName ?: post.authorName,
                            authorHandle = author?.handle ?: post.authorHandle,
                            authorAvatarUriString = author?.avatarUriString ?: post.authorAvatarUriString,
                            authorInitials = author?.avatarInitials ?: post.authorInitials,
                            authorVerified = author?.isVerified ?: post.authorVerified,
                            authorLikesVisibility = author?.privacy?.likesVisibility ?: post.authorLikesVisibility,
                            baseLikesCount = adjustedBaseLikes,
                            baseRepostsCount = adjustedReposts
                        )
                    }
            } else {
                state.posts
            }

            val finalProfiles = allProfilesMap.values.toList()
                .sortedWith(compareByDescending<UserProfile> { it.id == activeUserAfterProfiles?.id }.thenBy { it.handle })

            state.copy(
                currentUser = activeUserAfterProfiles,
                profiles = finalProfiles,
                posts = finalPosts,
                stories = remoteStories ?: state.stories,
                likedPostIds = effectiveLiked,
                repostedPostIds = repostedIds ?: state.repostedPostIds,
                bookmarkedPostIds = bookmarkedIds ?: state.bookmarkedPostIds,
                followingUserIds = followEdges?.myFollowingIds ?: emptySet(),
                followerUserIds = followEdges?.myFollowerIds ?: emptySet(),
                isSyncing = false,
                snackbarMessage = postsResult.exceptionOrNull()?.message ?: state.snackbarMessage
            )
        }
        persistAllToCache()
    }

    fun loadUserProfileData(userId: String) {
        if (!ServiceConfig.isSupabaseConfigured || userId.isBlank()) return
        viewModelScope.launch {
            syncFromRemote()
        }
    }

    private fun persistAllToCache() {
        val snapshot = _uiState.value
        val uid = snapshot.currentUser?.id ?: activeUserIdForPrefs
        snapshot.currentUser?.let { cachedProfilesMap[it.id] = it }
        snapshot.profiles.forEach { p ->
            if (!p.id.startsWith("u_")) {
                cachedProfilesMap[p.id] = p
            }
        }
        viewModelScope.launch {
            cacheStore.saveProfiles(cachedProfilesMap.values.toList())
            cacheStore.savePosts(snapshot.posts)
            cacheStore.saveCustomTabs(snapshot.customFeedTabs)
            cacheStore.saveStories(snapshot.stories)
            cacheStore.saveEngagement(
                userId = uid,
                likedPostIds = snapshot.likedPostIds,
                repostedPostIds = snapshot.repostedPostIds,
                bookmarkedPostIds = snapshot.bookmarkedPostIds,
                followingUserIds = snapshot.followingUserIds,
                blockedUsers = snapshot.blockedUsers,
                reports = snapshot.reports
            )
        }
    }

    private fun mergeProfiles(
        remoteProfiles: List<UserProfile>,
        existing: List<UserProfile>,
        currentUser: UserProfile?
    ): List<UserProfile> {
        val map = LinkedHashMap<String, UserProfile>()
        currentUser?.let { map[it.id] = it }
        remoteProfiles.forEach { map[it.id] = it }
        existing.forEach { map.putIfAbsent(it.id, it) }
        return map.values.toList()
    }

    private fun isUuid(value: String): Boolean =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$").matches(value)

    private fun detectProvider(raw: String?): AuthProvider = when (raw?.lowercase()) {
        "google" -> AuthProvider.GOOGLE
        "facebook", "meta" -> AuthProvider.META
        "phone" -> AuthProvider.PHONE_TWILIO
        "email" -> AuthProvider.EMAIL
        else -> AuthProvider.EMAIL
    }

    private fun buildDefaultProfile(
        userId: String,
        displayName: String,
        handle: String,
        email: String?,
        phoneE164: String?,
        phoneVerified: Boolean,
        provider: AuthProvider
    ): UserProfile {
        val initials = displayName.split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifBlank { "FX" }
        return UserProfile(
            id = userId,
            handle = handle,
            displayName = displayName,
            bio = "",
            avatarUriString = savedAvatarUri,
            bannerUriString = savedBannerUri,
            avatarInitials = initials,
            avatarColorIndex = (userId.hashCode() and 0x7fffffff) % 6,
            isVerified = phoneVerified,
            phoneVerified = phoneVerified,
            phoneE164 = phoneE164,
            email = email,
            followersCount = 0,
            followingCount = _uiState.value.followingUserIds.size,
            privacy = _uiState.value.currentUser?.privacy ?: PrivacySettings(),
            authProvider = provider
        )
    }

    // -------------------------------------------------------------------------
    // Auth Gate & Providers (Google, Email)
    // -------------------------------------------------------------------------

    fun requireAuth(reason: String, initialTab: AuthSheetTab = AuthSheetTab.SIGN_IN): Boolean {
        if (_uiState.value.isSignedIn) return true
        _uiState.update {
            it.copy(
                authPrompt = AuthPromptState(
                    isVisible = true,
                    reasonMessage = reason,
                    initialTab = initialTab
                )
            )
        }
        return false
    }

    fun openAuthSheet(initialTab: AuthSheetTab = AuthSheetTab.SIGN_IN) {
        _uiState.update {
            it.copy(
                authPrompt = AuthPromptState(
                    isVisible = true,
                    reasonMessage = "Sign in or create an account to post, like, repost, and reply.",
                    initialTab = initialTab
                )
            )
        }
    }

    fun dismissAuthSheet() {
        pendingPhoneChange = false
        emailResendJob?.cancel()
        _uiState.update { it.copy(authPrompt = AuthPromptState(isVisible = false)) }
    }

    fun clearAuthFeedback() {
        _uiState.update {
            it.copy(
                authPrompt = it.authPrompt.copy(
                    errorMessage = null,
                    statusMessage = null,
                    promptLoginForExistingAccount = false,
                    existingAccountIdentifier = null,
                    isExistingAccountPhone = false
                )
            )
        }
    }

    fun clearUsernameSuggestions() {
        _uiState.update {
            it.copy(authPrompt = it.authPrompt.copy(usernameSuggestions = emptyList()))
        }
    }

    fun takenHandlesExcluding(excludeUserId: String? = null): Set<String> =
        _uiState.value.profiles
            .filter { excludeUserId == null || it.id != excludeUserId }
            .map { it.handle.trim().removePrefix("@").lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

    suspend fun suggestAvailableHandlesIfTaken(
        rawHandle: String,
        excludeUserId: String? = null
    ): List<String> {
        val clean = rawHandle.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (clean.length < 3) return emptyList()
        val localTaken = takenHandlesExcluding(excludeUserId)
        val isTaken = (clean in localTaken) ||
            (ServiceConfig.isSupabaseConfigured && remote.isHandleTaken(clean, excludeUserId))
        if (!isTaken) return emptyList()

        val initialCandidates = generateUsernameSuggestions(clean, localTaken, maxSuggestions = 10)
        val remoteTaken = if (ServiceConfig.isSupabaseConfigured) {
            remote.findExistingHandles(initialCandidates, excludeUserId)
        } else emptySet()
        return generateUsernameSuggestions(clean, localTaken + remoteTaken, maxSuggestions = 4)
    }

    fun checkUsernameAvailabilityForSignUp(rawHandle: String) {
        val clean = rawHandle.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
        if (clean.length < 3) {
            clearUsernameSuggestions()
            return
        }
        viewModelScope.launch {
            val suggestions = suggestAvailableHandlesIfTaken(clean, excludeUserId = null)
            _uiState.update {
                it.copy(
                    authPrompt = it.authPrompt.copy(
                        usernameSuggestions = suggestions
                    )
                )
            }
        }
    }

    private fun isEmailAlreadyRegisteredError(message: String?): Boolean {
        val lower = message?.lowercase().orEmpty()
        return "already registered" in lower ||
            "already exists" in lower ||
            "user_already_exists" in lower ||
            "email address is already" in lower ||
            "email already" in lower
    }

    private fun isPhoneAlreadyRegisteredError(message: String?): Boolean {
        val lower = message?.lowercase().orEmpty()
        return "already registered" in lower ||
            "already exists" in lower ||
            "phone_exists" in lower ||
            "phone already" in lower
    }

    fun signInWithEmail(email: String, password: String) {
        val cleanEmail = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            setAuthError("Please enter a valid email address.")
            return
        }
        if (password.length < 6) {
            setAuthError("Password must be at least 6 characters.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            if (ServiceConfig.isSupabaseConfigured) {
                SupabaseAuthManager.signInWithEmail(cleanEmail, password).fold(
                    onSuccess = { session ->
                        remote.restoreSession(session)
                        val name = session.displayName
                            ?: cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                        val handle = name.lowercase().replace(Regex("[^a-z0-9_]"), "")
                            .ifBlank { cleanEmail.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_]"), "") }
                        completeSignIn(
                            userId = session.userId,
                            displayName = name,
                            handle = handle,
                            email = session.email ?: cleanEmail,
                            phoneE164 = session.phone,
                            phoneVerified = session.phoneVerified,
                            provider = AuthProvider.EMAIL
                        )
                    },
                    onFailure = { err ->
                        val lower = err.message?.lowercase().orEmpty()
                        if ("email not confirmed" in lower || "not verified" in lower) {
                            _uiState.update {
                                it.copy(
                                    authPrompt = it.authPrompt.copy(
                                        isLoading = false,
                                        emailOtpSent = true,
                                        pendingVerificationEmail = cleanEmail,
                                        errorMessage = null,
                                        statusMessage = "Please verify $cleanEmail with the code sent to your inbox, or tap Resend code."
                                    )
                                )
                            }
                        } else {
                            setAuthError(
                                FlexRemoteClient.sanitizeUserMessage(
                                    err.message,
                                    "Unable to sign in right now. Please check your email and password."
                                )
                            )
                        }
                    }
                )
            } else {
                setAuthError("Sign-in is temporarily unavailable. Please try again shortly.")
            }
        }
    }

    fun signUpWithEmail(displayName: String, handle: String, email: String, password: String) {
        val cleanName = displayName.trim()
        val cleanHandle = handle.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
        val cleanEmail = email.trim()
        if (cleanName.length < 2) {
            setAuthError("Enter your display name (at least 2 characters).")
            return
        }
        if (cleanHandle.length < 3) {
            setAuthError("Choose a handle with at least 3 letters or numbers.")
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            setAuthError("Please enter a valid email address.")
            return
        }
        if (password.length < 8) {
            setAuthError("Use a strong password (at least 8 characters).")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            val takenSuggestions = suggestAvailableHandlesIfTaken(cleanHandle, excludeUserId = null)
            if (takenSuggestions.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        authPrompt = it.authPrompt.copy(
                            isLoading = false,
                            usernameSuggestions = takenSuggestions,
                            errorMessage = "@$cleanHandle is already taken. Try one of the suggestions above."
                        )
                    )
                }
                return@launch
            }
            if (ServiceConfig.isSupabaseConfigured) {
                SupabaseAuthManager.signUpWithEmail(
                    email = cleanEmail,
                    password = password,
                    displayName = cleanName,
                    handle = cleanHandle
                ).fold(
                    onSuccess = { outcome ->
                        when (outcome) {
                            is EmailSignUpOutcome.SignedIn -> {
                                remote.restoreSession(outcome.session)
                                completeSignIn(
                                    userId = outcome.session.userId,
                                    displayName = cleanName,
                                    handle = cleanHandle,
                                    email = outcome.session.email ?: cleanEmail,
                                    phoneE164 = null,
                                    phoneVerified = false,
                                    provider = AuthProvider.EMAIL
                                )
                            }
                            is EmailSignUpOutcome.AlreadyRegistered -> {
                                _uiState.update {
                                    it.copy(
                                        authPrompt = it.authPrompt.copy(
                                            isLoading = false,
                                            promptLoginForExistingAccount = true,
                                            existingAccountIdentifier = outcome.email,
                                            isExistingAccountPhone = false,
                                            statusMessage = null,
                                            errorMessage = "An account with ${outcome.email} already exists. Please log in instead."
                                        )
                                    )
                                }
                            }
                            is EmailSignUpOutcome.NeedsVerification -> {
                                _uiState.update {
                                    it.copy(
                                        authPrompt = it.authPrompt.copy(
                                            isLoading = false,
                                            emailOtpSent = true,
                                            pendingVerificationEmail = outcome.email,
                                            pendingVerificationName = cleanName,
                                            pendingVerificationHandle = cleanHandle,
                                            errorMessage = null,
                                            statusMessage = "We sent a verification code to ${outcome.email}. Enter it below."
                                        )
                                    )
                                }
                                startEmailResendCooldown()
                            }
                        }
                    },
                    onFailure = { err ->
                        if (isEmailAlreadyRegisteredError(err.message)) {
                            _uiState.update {
                                it.copy(
                                    authPrompt = it.authPrompt.copy(
                                        isLoading = false,
                                        promptLoginForExistingAccount = true,
                                        existingAccountIdentifier = cleanEmail,
                                        isExistingAccountPhone = false,
                                        statusMessage = null,
                                        errorMessage = "An account with $cleanEmail already exists. Please log in instead."
                                    )
                                )
                            }
                        } else {
                            setAuthError(
                                FlexRemoteClient.sanitizeUserMessage(
                                    err.message,
                                    "Could not create your account. Please try again."
                                )
                            )
                        }
                    }
                )
            } else {
                setAuthError("Sign-up is temporarily unavailable. Please try again shortly.")
            }
        }
    }

    fun verifyEmailSignupCode(codeInput: String) {
        val code = codeInput.trim().filter { it.isDigit() }
        val prompt = _uiState.value.authPrompt
        val targetEmail = prompt.pendingVerificationEmail?.trim()
        if (targetEmail.isNullOrBlank()) {
            setAuthError("Enter your email and create your account first.")
            return
        }
        if (code.length < 6 || code.length > 8) {
            setAuthError("Enter the verification code sent to your email.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            SupabaseAuthManager.verifyEmailSignupOtp(targetEmail, code).fold(
                onSuccess = { session ->
                    emailResendJob?.cancel()
                    remote.restoreSession(session)
                    val displayName = prompt.pendingVerificationName?.takeIf { it.isNotBlank() }
                        ?: session.displayName
                        ?: targetEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                    val handle = prompt.pendingVerificationHandle?.takeIf { it.isNotBlank() }
                        ?: displayName.lowercase().replace(Regex("[^a-z0-9_]"), "")
                            .ifBlank { "flex_${session.userId.takeLast(4)}" }
                    completeSignIn(
                        userId = session.userId,
                        displayName = displayName,
                        handle = handle,
                        email = session.email ?: targetEmail,
                        phoneE164 = session.phone,
                        phoneVerified = session.phoneVerified,
                        provider = AuthProvider.EMAIL
                    )
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Invalid or expired verification code. Please check your email and try again."
                        )
                    )
                }
            )
        }
    }

    fun resendEmailVerificationCode() {
        val prompt = _uiState.value.authPrompt
        val targetEmail = prompt.pendingVerificationEmail?.trim()
        if (targetEmail.isNullOrBlank()) {
            setAuthError("Enter your email address first.")
            return
        }
        if (prompt.emailResendCooldownSeconds > 0 || prompt.isLoading) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    authPrompt = it.authPrompt.copy(
                        isLoading = true,
                        errorMessage = null,
                        statusMessage = null
                    )
                )
            }
            SupabaseAuthManager.resendEmailSignupOtp(targetEmail).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                errorMessage = null,
                                statusMessage = "A new verification code was sent to $targetEmail."
                            )
                        )
                    }
                    startEmailResendCooldown()
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Could not resend the code right now. Please wait a moment and try again."
                        )
                    )
                }
            )
        }
    }

    fun resetEmailVerification() {
        emailResendJob?.cancel()
        _uiState.update {
            it.copy(
                authPrompt = it.authPrompt.copy(
                    emailOtpSent = false,
                    pendingVerificationEmail = null,
                    pendingVerificationName = null,
                    pendingVerificationHandle = null,
                    emailResendCooldownSeconds = 0,
                    isLoading = false,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }
    }

    fun openForgotPassword() {
        emailResendJob?.cancel()
        _uiState.update {
            it.copy(
                authPrompt = it.authPrompt.copy(
                    isForgotPasswordMode = true,
                    forgotPasswordEmailSent = false,
                    isResetPasswordMode = false,
                    emailOtpSent = false,
                    emailResendCooldownSeconds = 0,
                    isLoading = false,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }
    }

    fun sendPasswordResetEmail(email: String) {
        val cleanEmail = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            setAuthError("Please enter a valid email address.")
            return
        }
        val prompt = _uiState.value.authPrompt
        if (prompt.forgotPasswordEmailSent && prompt.emailResendCooldownSeconds > 0) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    authPrompt = it.authPrompt.copy(
                        isLoading = true,
                        errorMessage = null,
                        statusMessage = null
                    )
                )
            }
            if (!ServiceConfig.isSupabaseConfigured) {
                setAuthError("Password reset is temporarily unavailable. Please try again shortly.")
                return@launch
            }
            SupabaseAuthManager.sendPasswordResetEmail(cleanEmail).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                isForgotPasswordMode = true,
                                forgotPasswordEmailSent = true,
                                pendingResetEmail = cleanEmail,
                                errorMessage = null,
                                statusMessage = "Reset email sent to $cleanEmail. Open the link or enter the code."
                            )
                        )
                    }
                    startEmailResendCooldown()
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Could not send the reset email right now. Please try again."
                        )
                    )
                }
            )
        }
    }

    fun verifyPasswordRecoveryCode(email: String, codeInput: String) {
        val cleanEmail = email.trim().ifBlank { _uiState.value.authPrompt.pendingResetEmail.orEmpty() }
        val code = codeInput.trim().filter { it.isDigit() }
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            setAuthError("Please enter your account email address.")
            return
        }
        if (code.length < 6 || code.length > 8) {
            setAuthError("Enter the recovery code sent to your email.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            SupabaseAuthManager.verifyRecoveryOtp(cleanEmail, code).fold(
                onSuccess = { session ->
                    emailResendJob?.cancel()
                    remote.restoreSession(session)
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                isForgotPasswordMode = false,
                                forgotPasswordEmailSent = false,
                                isResetPasswordMode = true,
                                recoveryAccessToken = session.accessToken,
                                emailResendCooldownSeconds = 0,
                                errorMessage = null,
                                statusMessage = "Code verified. Choose a new password."
                            )
                        )
                    }
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Invalid or expired recovery code. Please check your email and try again."
                        )
                    )
                }
            )
        }
    }

    fun updatePasswordAfterRecovery(newPassword: String, confirmPassword: String) {
        if (newPassword.length < 8) {
            setAuthError("Use a strong password (at least 8 characters).")
            return
        }
        if (newPassword != confirmPassword) {
            setAuthError("Passwords do not match.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            SupabaseAuthManager.updatePassword(newPassword).fold(
                onSuccess = { session ->
                    emailResendJob?.cancel()
                    if (session != null) {
                        remote.restoreSession(session)
                        val displayName = session.displayName
                            ?: session.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                            ?: "Flex Member"
                        val handle = displayName.lowercase().replace(Regex("[^a-z0-9_]"), "")
                            .ifBlank { "flex_${session.userId.takeLast(4)}" }
                        completeSignIn(
                            userId = session.userId,
                            displayName = displayName,
                            handle = handle,
                            email = session.email,
                            phoneE164 = session.phone,
                            phoneVerified = session.phoneVerified,
                            provider = AuthProvider.EMAIL
                        )
                        _uiState.update { it.copy(snackbarMessage = "Password updated! You're signed in.") }
                    } else {
                        _uiState.update {
                            it.copy(
                                authPrompt = it.authPrompt.copy(
                                    isLoading = false,
                                    isResetPasswordMode = false,
                                    isForgotPasswordMode = false,
                                    forgotPasswordEmailSent = false,
                                    recoveryAccessToken = null,
                                    errorMessage = null,
                                    statusMessage = "Password updated! You can now log in."
                                )
                            )
                        }
                    }
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Could not update your password right now. Please request a new reset link."
                        )
                    )
                }
            )
        }
    }

    fun resetPasswordFlow() {
        emailResendJob?.cancel()
        _uiState.update {
            it.copy(
                authPrompt = it.authPrompt.copy(
                    isForgotPasswordMode = false,
                    forgotPasswordEmailSent = false,
                    pendingResetEmail = null,
                    isResetPasswordMode = false,
                    recoveryAccessToken = null,
                    emailResendCooldownSeconds = 0,
                    isLoading = false,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }
    }

    private fun startEmailResendCooldown(seconds: Int = 60) {
        emailResendJob?.cancel()
        emailResendJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining >= 0) {
                _uiState.update {
                    it.copy(authPrompt = it.authPrompt.copy(emailResendCooldownSeconds = remaining))
                }
                if (remaining == 0) break
                delay(1_000L)
                remaining--
            }
        }
    }

    fun signInWithGoogleToken(idToken: String?, fallbackName: String = "Flex Member", fallbackEmail: String = "") {
        viewModelScope.launch {
            setAuthLoading(true)
            if (!ServiceConfig.isSupabaseConfigured) {
                setAuthError("Google sign-in is temporarily unavailable. Please try again shortly.")
                return@launch
            }
            if (idToken.isNullOrBlank()) {
                signInWithGoogleOAuthBrowser()
                return@launch
            }
            remote.signInWithGoogleIdToken(idToken).fold(
                onSuccess = { session ->
                    val name = session.displayName
                        ?: fallbackName.takeIf { it.isNotBlank() }
                        ?: session.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                        ?: "Flex Member"
                    val handle = name.lowercase().replace(Regex("[^a-z0-9_]"), "")
                        .ifBlank { "flex_${session.userId.takeLast(4)}" }
                    completeSignIn(
                        userId = session.userId,
                        displayName = name,
                        handle = handle,
                        email = session.email ?: fallbackEmail.ifBlank { null },
                        phoneE164 = session.phone,
                        phoneVerified = session.phoneVerified,
                        provider = AuthProvider.GOOGLE
                    )
                },
                onFailure = {
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            it.message,
                            "Google sign-in failed. Please try again."
                        )
                    )
                }
            )
        }
    }

    fun signInWithGoogleOAuthBrowser() {
        val oauthUrl = remote.buildGoogleOAuthUrl()
        if (oauthUrl != null) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                getApplication<Application>().startActivity(intent)
                setAuthLoading(false)
            }.onFailure {
                setAuthError("Could not open Google sign-in in your browser.")
            }
        } else {
            setAuthError("Google sign-in is temporarily unavailable. Please try again shortly.")
        }
    }

    fun reportAuthError(message: String) {
        setAuthError(
            FlexRemoteClient.sanitizeUserMessage(
                message,
                "Sign-in could not be completed. Please try again."
            )
        )
    }

    fun sendSignInPhoneOtp(phoneInput: String, isSignUpAttempt: Boolean = false) {
        val e164 = normalizePhoneE164(phoneInput)
        if (e164 == null) {
            setAuthError("Enter your phone number with country code, e.g. +254 712 345 678.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    authPrompt = it.authPrompt.copy(
                        isLoading = true,
                        errorMessage = null,
                        statusMessage = null,
                        promptLoginForExistingAccount = false,
                        existingAccountIdentifier = null,
                        isExistingAccountPhone = false
                    )
                )
            }
            if (!ServiceConfig.isSupabaseConfigured && !ServiceConfig.isTwilioConfigured) {
                setAuthError("Phone sign-in is temporarily unavailable. Try email or Google.")
                return@launch
            }
            if (isSignUpAttempt && ServiceConfig.isSupabaseConfigured) {
                val phoneExists = remote.isPhoneRegistered(e164)
                if (phoneExists) {
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                otpSent = false,
                                promptLoginForExistingAccount = true,
                                existingAccountIdentifier = e164,
                                isExistingAccountPhone = true,
                                statusMessage = null,
                                errorMessage = "An account with $e164 is already registered. Please log in instead."
                            )
                        )
                    }
                    return@launch
                }
            }
            remote.sendPhoneOtp(e164, isSignedIn = false).fold(
                onSuccess = { outcome ->
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                pendingOtpPhone = e164,
                                otpSent = true,
                                errorMessage = null,
                                statusMessage = outcome.noticeMessage
                                    ?.let { msg ->
                                        FlexRemoteClient.sanitizeUserMessage(
                                            msg,
                                            "Enter the verification code sent to $e164."
                                        )
                                    }
                                    ?: "Verification code sent to $e164. Enter it below."
                            )
                        )
                    }
                },
                onFailure = { err ->
                    if (isPhoneAlreadyRegisteredError(err.message)) {
                        _uiState.update {
                            it.copy(
                                authPrompt = it.authPrompt.copy(
                                    isLoading = false,
                                    otpSent = false,
                                    promptLoginForExistingAccount = true,
                                    existingAccountIdentifier = e164,
                                    isExistingAccountPhone = true,
                                    statusMessage = null,
                                    errorMessage = "An account with $e164 is already registered. Please log in instead."
                                )
                            )
                        }
                        return@fold
                    }
                    // Still allow PIN entry in case the SMS arrived despite a network hiccup
                    _uiState.update {
                        it.copy(
                            authPrompt = it.authPrompt.copy(
                                isLoading = false,
                                pendingOtpPhone = e164,
                                otpSent = true,
                                errorMessage = null,
                                statusMessage = FlexRemoteClient.sanitizeUserMessage(
                                    err.message,
                                    "If your SMS code arrived at $e164, enter it below to sign in."
                                )
                            )
                        )
                    }
                }
            )
        }
    }

    fun verifySignInPhoneOtp(codeInput: String) {
        val code = codeInput.trim().filter { it.isDigit() }
        val phone = _uiState.value.authPrompt.pendingOtpPhone
        if (phone.isNullOrBlank()) {
            setAuthError("Enter your phone number and request a code first.")
            return
        }
        if (code.length < 4 || code.length > 8) {
            setAuthError("Enter the verification code sent to your phone.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            remote.verifyPhoneOtp(phone, code, isPhoneChange = false).fold(
                onSuccess = { result ->
                    if (result.approved && result.session != null) {
                        val session = result.session
                        val fallbackHandle = "flex_${phone.takeLast(4)}"
                        completeSignIn(
                            userId = session.userId,
                            displayName = session.displayName ?: "Flex Member",
                            handle = (session.displayName ?: fallbackHandle)
                                .lowercase()
                                .replace(Regex("[^a-z0-9_]"), "")
                                .ifBlank { fallbackHandle },
                            email = session.email,
                            phoneE164 = session.phone ?: phone,
                            phoneVerified = true,
                            provider = AuthProvider.PHONE_TWILIO
                        )
                    } else if (result.approved) {
                        setAuthError("Code verified, but sign-in could not finish. Please try email or Google.")
                    } else {
                        setAuthError("That code didn't match or expired. Check your SMS and try again.")
                    }
                },
                onFailure = { err ->
                    setAuthError(
                        FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "Could not verify that code right now. Please try again."
                        )
                    )
                }
            )
        }
    }

    fun resetAuthPhoneOtp() {
        _uiState.update {
            it.copy(
                authPrompt = it.authPrompt.copy(
                    otpSent = false,
                    pendingOtpPhone = null,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // Account Settings: Bond, Verify, or Verified-Unbond Phone Number
    // -------------------------------------------------------------------------

    fun openPhoneLinkDialog() {
        _uiState.update {
            it.copy(
                phoneLink = PhoneLinkState(
                    isDialogOpen = true,
                    pendingPhoneE164 = it.currentUser?.phoneE164
                )
            )
        }
    }

    fun dismissPhoneLinkDialog() {
        pendingPhoneChange = false
        _uiState.update { it.copy(phoneLink = PhoneLinkState(isDialogOpen = false)) }
    }

    fun clearPhoneLinkFeedback() {
        _uiState.update {
            it.copy(phoneLink = it.phoneLink.copy(errorMessage = null, statusMessage = null))
        }
    }

    fun resetPhoneLinkStep() {
        _uiState.update {
            it.copy(
                phoneLink = it.phoneLink.copy(
                    otpSent = false,
                    unbondMode = false,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }
    }

    fun openManualPinEntry(phoneInput: String, forUnbond: Boolean = false) {
        val e164 = normalizePhoneE164(phoneInput) ?: _uiState.value.currentUser?.phoneE164
        if (e164 == null) {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Enter a valid phone number with country code (e.g. +14155550123)."))
            }
            return
        }
        _uiState.update {
            it.copy(
                phoneLink = it.phoneLink.copy(
                    pendingPhoneE164 = e164,
                    otpSent = true,
                    unbondMode = forUnbond,
                    errorMessage = null,
                    statusMessage = "Enter the SMS verification code sent to $e164."
                )
            )
        }
    }

    fun startVerifiedPhoneRemoval() {
        val phone = _uiState.value.currentUser?.phoneE164
        if (phone.isNullOrBlank()) return
        sendPhoneLinkCode(phoneInput = phone, forUnbond = true)
    }

    fun savePhoneNumberToAccount(phoneInput: String) {
        val current = _uiState.value.currentUser ?: run {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Please sign in first to link a phone number."))
            }
            return
        }
        val e164 = normalizePhoneE164(phoneInput) ?: run {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Enter a valid phone number with country code (e.g. +14155550123)."))
            }
            return
        }
        val changed = e164 != current.phoneE164
        val updated = current.copy(
            phoneE164 = e164,
            phoneVerified = if (changed) false else current.phoneVerified
        )
        applyUserUpdate(updated)
        _uiState.update {
            it.copy(
                phoneLink = PhoneLinkState(isDialogOpen = false),
                snackbarMessage = "Phone number linked to your account"
            )
        }
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.upsertProfile(updated)
            }
        }
    }

    fun removeLinkedPhoneNumber() {
        val current = _uiState.value.currentUser ?: return
        val updated = current.copy(phoneE164 = null, phoneVerified = false)
        applyUserUpdate(updated)
        _uiState.update {
            it.copy(
                phoneLink = PhoneLinkState(isDialogOpen = false),
                snackbarMessage = "Phone number removed from your account"
            )
        }
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.upsertProfile(updated)
            }
        }
    }

    fun sendPhoneLinkCode(phoneInput: String, forUnbond: Boolean = false) {
        val current = _uiState.value.currentUser ?: run {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Please sign in first to verify a phone number."))
            }
            return
        }
        val e164 = normalizePhoneE164(phoneInput) ?: run {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Enter a valid phone number with country code (e.g. +14155550123)."))
            }
            return
        }

        if (!forUnbond) {
            // Bond number right away so it stays linked even if user verifies later.
            val updated = current.copy(
                phoneE164 = e164,
                phoneVerified = if (e164 != current.phoneE164) false else current.phoneVerified
            )
            applyUserUpdate(updated)
        }

        _uiState.update { state ->
            state.copy(
                phoneLink = state.phoneLink.copy(
                    isLoading = true,
                    pendingPhoneE164 = e164,
                    unbondMode = forUnbond,
                    errorMessage = null,
                    statusMessage = null
                )
            )
        }

        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured || ServiceConfig.isTwilioConfigured) {
                remote.sendPhoneOtp(e164, isSignedIn = true).fold(
                    onSuccess = { outcome ->
                        pendingPhoneChange = outcome.usedPhoneChange
                        // ALWAYS advance to the PIN entry box so the user can enter any SMS code they received.
                        _uiState.update {
                            it.copy(
                                phoneLink = it.phoneLink.copy(
                                    isLoading = false,
                                    pendingPhoneE164 = e164,
                                    otpSent = true,
                                    unbondMode = forUnbond,
                                    errorMessage = null,
                                    statusMessage = outcome.noticeMessage
                                        ?: if (forUnbond) {
                                            "Verification code sent to $e164. Enter it below to remove this number."
                                        } else {
                                            "Verification code sent to $e164. Enter the code below."
                                        }
                                )
                            )
                        }
                    },
                    onFailure = {
                        // Even on network delay, still reveal the PIN text box so a received code can be entered immediately.
                        _uiState.update { state ->
                            state.copy(
                                phoneLink = state.phoneLink.copy(
                                    isLoading = false,
                                    pendingPhoneE164 = e164,
                                    otpSent = true,
                                    unbondMode = forUnbond,
                                    errorMessage = null,
                                    statusMessage = "If you received an SMS code at $e164, enter it below to validate."
                                )
                            )
                        }
                    }
                )
            } else {
                _uiState.update {
                    it.copy(
                        phoneLink = it.phoneLink.copy(
                            isLoading = false,
                            pendingPhoneE164 = e164,
                            otpSent = true,
                            unbondMode = forUnbond,
                            errorMessage = null,
                            statusMessage = "Enter the SMS verification code sent to $e164."
                        )
                    )
                }
            }
        }
    }

    fun resendPhoneLinkCode() {
        val link = _uiState.value.phoneLink
        val phone = link.pendingPhoneE164 ?: _uiState.value.currentUser?.phoneE164 ?: return
        sendPhoneLinkCode(phone, forUnbond = link.unbondMode)
    }

    fun verifyPhoneLinkCode(codeInput: String) {
        val link = _uiState.value.phoneLink
        val phone = link.pendingPhoneE164 ?: _uiState.value.currentUser?.phoneE164 ?: return
        val code = codeInput.trim()
        if (!Regex("^\\d{4,8}$").matches(code)) {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(errorMessage = "Enter the digit code sent to your phone."))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(phoneLink = it.phoneLink.copy(isLoading = true, errorMessage = null))
            }
            if (!ServiceConfig.isSupabaseConfigured && !ServiceConfig.isTwilioConfigured) {
                _uiState.update {
                    it.copy(phoneLink = it.phoneLink.copy(isLoading = false, errorMessage = "Verification is temporarily unavailable."))
                }
                return@launch
            }
            remote.verifyPhoneOtp(phone, code, isPhoneChange = pendingPhoneChange).fold(
                onSuccess = { result ->
                    if (!result.approved) {
                        _uiState.update {
                            it.copy(
                                phoneLink = it.phoneLink.copy(
                                    isLoading = false,
                                    errorMessage = "Invalid or expired verification code. Please try again."
                                )
                            )
                        }
                        return@fold
                    }
                    pendingPhoneChange = false
                    remote.session?.let { cacheStore.saveSession(it) }
                    val existing = _uiState.value.currentUser
                    if (existing != null) {
                        if (link.unbondMode) {
                            val updated = existing.copy(phoneE164 = null, phoneVerified = false, isVerified = false)
                            applyUserUpdate(updated)
                            _uiState.update {
                                it.copy(
                                    phoneLink = PhoneLinkState(isDialogOpen = false),
                                    snackbarMessage = "Verified and removed phone number"
                                )
                            }
                            if (ServiceConfig.isSupabaseConfigured) remote.upsertProfile(updated)
                        } else {
                            val updated = existing.copy(phoneVerified = true, isVerified = true, phoneE164 = phone)
                            applyUserUpdate(updated)
                            _uiState.update {
                                it.copy(
                                    phoneLink = PhoneLinkState(isDialogOpen = false),
                                    snackbarMessage = "Phone number verified and linked"
                                )
                            }
                            if (ServiceConfig.isSupabaseConfigured) remote.upsertProfile(updated)
                        }
                    } else {
                        dismissPhoneLinkDialog()
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            phoneLink = state.phoneLink.copy(
                                isLoading = false,
                                errorMessage = FlexRemoteClient.sanitizeUserMessage(
                                    it.message,
                                    "Invalid or expired verification code. Please try again."
                                )
                            )
                        )
                    }
                }
            )
        }
    }

    private fun normalizePhoneE164(phoneInput: String): String? {
        val cleaned = phoneInput.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
        if (cleaned.isBlank()) return null
        val e164 = if (cleaned.startsWith("+")) cleaned else "+$cleaned"
        return if (Regex("^\\+[1-9]\\d{7,14}$").matches(e164)) e164 else null
    }

    fun handleOAuthCallback(uri: Uri) {
        val isOAuthCallback = uri.scheme == SupabaseAuthManager.REDIRECT_SCHEME && uri.host == SupabaseAuthManager.REDIRECT_HOST
        val isResetPasswordLink = uri.scheme == SupabaseAuthManager.RESET_PASSWORD_SCHEME && uri.host == SupabaseAuthManager.RESET_PASSWORD_HOST
        if (!isOAuthCallback && !isResetPasswordLink) return
        val fragment = uri.fragment.orEmpty()
        val params = fragment.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx > 0) part.substring(0, idx) to Uri.decode(part.substring(idx + 1)) else null
        }.toMap()
        val errorDesc = params["error_description"] ?: uri.getQueryParameter("error_description")
            ?: params["error"] ?: uri.getQueryParameter("error")
        if (!errorDesc.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    authPrompt = it.authPrompt.copy(
                        isVisible = true,
                        isLoading = false,
                        errorMessage = FlexRemoteClient.sanitizeUserMessage(
                            errorDesc,
                            "Link expired or could not be verified. Please try again."
                        )
                    )
                )
            }
            return
        }

        val rawLinkType = (params["type"] ?: uri.getQueryParameter("type")).orEmpty().lowercase()
        val linkType = if (isResetPasswordLink) "recovery" else rawLinkType
        val pkceCode = uri.getQueryParameter("code") ?: params["code"]

        if (!pkceCode.isNullOrBlank()) {
            viewModelScope.launch {
                setAuthLoading(true)
                SupabaseAuthManager.exchangeCodeForSession(pkceCode).fold(
                    onSuccess = { session ->
                        emailResendJob?.cancel()
                        remote.restoreSession(session)
                        if (linkType == "recovery") {
                            _uiState.update {
                                it.copy(
                                    currentUser = null,
                                    authPrompt = it.authPrompt.copy(
                                        isVisible = true,
                                        isLoading = false,
                                        emailOtpSent = false,
                                        isForgotPasswordMode = false,
                                        forgotPasswordEmailSent = false,
                                        isResetPasswordMode = true,
                                        recoveryAccessToken = session.accessToken,
                                        errorMessage = null,
                                        statusMessage = "Link verified! Set your new password below."
                                    )
                                )
                            }
                        } else {
                            val displayName = session.displayName
                                ?: session.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                                ?: "Flex Member"
                            val handle = displayName.lowercase().replace(Regex("[^a-z0-9_]"), "")
                                .ifBlank { "flex_${session.userId.takeLast(4)}" }
                            completeSignIn(
                                userId = session.userId,
                                displayName = displayName,
                                handle = handle,
                                email = session.email,
                                phoneE164 = session.phone,
                                phoneVerified = session.phoneVerified,
                                provider = detectProvider(session.provider)
                            )
                            if (linkType == "signup") {
                                _uiState.update { it.copy(snackbarMessage = "Email confirmed! Welcome to Flex.") }
                            }
                        }
                    },
                    onFailure = { err ->
                        val msg = FlexRemoteClient.sanitizeUserMessage(
                            err.message,
                            "This email link is invalid or expired. Please request a new one."
                        )
                        _uiState.update { state ->
                            state.copy(
                                authPrompt = state.authPrompt.copy(
                                    isVisible = true,
                                    isLoading = false,
                                    errorMessage = msg
                                )
                            )
                        }
                    }
                )
            }
            return
        }

        val accessToken = params["access_token"] ?: uri.getQueryParameter("access_token")
        val refreshToken = params["refresh_token"] ?: uri.getQueryParameter("refresh_token").orEmpty()
        if (accessToken.isNullOrBlank()) return
        viewModelScope.launch {
            setAuthLoading(true)
            if (linkType == "recovery") {
                // Establish the PASSWORD_RECOVERY session inside supabase-kt so updateUser works reliably
                SupabaseAuthManager.importRecoveryAccessToken(accessToken, refreshToken).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                currentUser = null,
                                authPrompt = it.authPrompt.copy(
                                    isVisible = true,
                                    isLoading = false,
                                    emailOtpSent = false,
                                    isForgotPasswordMode = false,
                                    forgotPasswordEmailSent = false,
                                    isResetPasswordMode = true,
                                    recoveryAccessToken = accessToken,
                                    errorMessage = null,
                                    statusMessage = "Link verified! Set your new password below."
                                )
                            )
                        }
                    },
                    onFailure = {
                        // Fallback verification via REST if token import failed
                        remote.fetchCurrentUser(accessToken).fold(
                            onSuccess = {
                                _uiState.update {
                                    it.copy(
                                        currentUser = null,
                                        authPrompt = it.authPrompt.copy(
                                            isVisible = true,
                                            isLoading = false,
                                            emailOtpSent = false,
                                            isForgotPasswordMode = false,
                                            forgotPasswordEmailSent = false,
                                            isResetPasswordMode = true,
                                            recoveryAccessToken = accessToken,
                                            errorMessage = null,
                                            statusMessage = "Link verified! Set your new password below."
                                        )
                                    )
                                }
                            },
                            onFailure = { err ->
                                setAuthError(
                                    FlexRemoteClient.sanitizeUserMessage(
                                        err.message,
                                        "This reset link is invalid or expired. Please request a new one."
                                    )
                                )
                            }
                        )
                    }
                )
                return@launch
            }

            remote.fetchCurrentUser(accessToken).fold(
                onSuccess = { session ->
                    val detectedProvider = detectProvider(session.provider)
                    val displayName = session.displayName
                        ?: session.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
                        ?: "Flex Member"
                    val handle = displayName.lowercase().replace(Regex("[^a-z0-9_]"), "")
                        .ifBlank { "flex_${session.userId.takeLast(4)}" }
                    completeSignIn(
                        userId = session.userId,
                        displayName = displayName,
                        handle = handle,
                        email = session.email,
                        phoneE164 = session.phone,
                        phoneVerified = session.phoneVerified,
                        provider = detectedProvider
                    )
                    if (linkType == "signup") {
                        _uiState.update { it.copy(snackbarMessage = "Email confirmed! Welcome to Flex.") }
                    }
                },
                onFailure = {
                    val msg = FlexRemoteClient.sanitizeUserMessage(
                        it.message,
                        "Could not finish signing in. Please try again."
                    )
                    _uiState.update { state ->
                        state.copy(
                            authPrompt = state.authPrompt.copy(
                                isVisible = true,
                                isLoading = false,
                                errorMessage = msg
                            )
                        )
                    }
                }
            )
        }
    }

    fun resetPhoneStep() {
        resetPhoneLinkStep()
    }

    private fun clearLocalUserState(snackbarMessage: String?, callSupabaseSignOut: Boolean) {
        val lastAccount = _uiState.value.authPrompt.lastAccount
        emailResendJob?.cancel()
        savedAvatarUri = null
        savedBannerUri = null
        activeUserIdForPrefs = null
        pendingPhoneChange = false
        remote.signOut()
        _uiState.update { state ->
            state.copy(
                currentUser = null,
                profiles = if (ServiceConfig.isSupabaseConfigured) emptyList() else state.profiles,
                posts = if (ServiceConfig.isSupabaseConfigured) emptyList() else state.posts,
                stories = if (ServiceConfig.isSupabaseConfigured) emptyList() else state.stories,
                likedPostIds = emptySet(),
                repostedPostIds = emptySet(),
                bookmarkedPostIds = emptySet(),
                followingUserIds = emptySet(),
                followerUserIds = emptySet(),
                blockedUsers = emptyList(),
                reports = emptyList(),
                quoteTargetPost = null,
                phoneLink = PhoneLinkState(),
                isUploadingPost = false,
                uploadPostError = null,
                authPrompt = AuthPromptState(lastAccount = lastAccount),
                snackbarMessage = snackbarMessage
            )
        }
        viewModelScope.launch {
            if (callSupabaseSignOut) {
                SupabaseAuthManager.signOut()
            }
            cacheStore.saveSession(null)
            prefsStore.clearProfileMedia()
        }
    }

    fun signOut() {
        // Save current profile/posts/engagement cache BEFORE clearing active session
        persistAllToCache()
        clearLocalUserState(snackbarMessage = "Signed out of Flex", callSupabaseSignOut = true)
    }

    private fun completeSignIn(
        userId: String,
        displayName: String,
        handle: String,
        email: String?,
        phoneE164: String?,
        phoneVerified: Boolean,
        provider: AuthProvider
    ) {
        activeUserIdForPrefs = userId
        val cached = cachedProfilesMap[userId]
        val profile = (cached ?: buildDefaultProfile(
            userId = userId,
            displayName = displayName,
            handle = handle,
            email = email,
            phoneE164 = phoneE164,
            phoneVerified = phoneVerified,
            provider = provider
        )).copy(
            email = email ?: cached?.email,
            phoneE164 = cached?.phoneE164 ?: phoneE164,
            phoneVerified = (cached?.phoneVerified == true) || phoneVerified,
            isVerified = (cached?.isVerified == true) || phoneVerified,
            authProvider = provider,
            avatarUriString = cached?.avatarUriString?.takeIf { it.startsWith("https://") },
            bannerUriString = cached?.bannerUriString?.takeIf { it.startsWith("https://") }
        )
        cachedProfilesMap[userId] = profile

        val lastAccountInfo = profile.email?.takeIf { it.isNotBlank() }?.let { safeEmail ->
            LastAccountInfo(
                email = safeEmail,
                displayName = profile.displayName,
                handle = profile.handle,
                avatarUrl = FlexRemoteClient.sanitizeRemoteMediaUrl(profile.avatarUriString)
            )
        }

        viewModelScope.launch {
            cacheStore.saveSession(remote.session)
            if (lastAccountInfo != null) {
                prefsStore.saveLastAccount(lastAccountInfo)
            }
            val engagement = cacheStore.loadEngagement(userId)
            _uiState.update { state ->
                val mergedProfiles = mergeProfiles(cachedProfilesMap.values.toList(), state.profiles, profile)
                state.copy(
                    currentUser = profile,
                    profiles = if (ServiceConfig.isSupabaseConfigured) listOf(profile) else mergedProfiles,
                    posts = if (ServiceConfig.isSupabaseConfigured) emptyList() else state.posts,
                    stories = if (ServiceConfig.isSupabaseConfigured) emptyList() else state.stories,
                    likedPostIds = if (ServiceConfig.isSupabaseConfigured) emptySet() else engagement.likedPostIds,
                    repostedPostIds = engagement.repostedPostIds,
                    bookmarkedPostIds = engagement.bookmarkedPostIds,
                    followingUserIds = if (ServiceConfig.isSupabaseConfigured) emptySet() else engagement.followingUserIds,
                    followerUserIds = emptySet(),
                    blockedUsers = engagement.blockedUsers,
                    reports = engagement.reports,
                    authPrompt = AuthPromptState(isVisible = false, lastAccount = lastAccountInfo ?: state.authPrompt.lastAccount),
                    snackbarMessage = "Welcome to Flex, ${profile.displayName}"
                )
            }
            if (ServiceConfig.isSupabaseConfigured) {
                // Only seed a remote profile row if one does not already exist, so logging back in
                // never overwrites saved bio, website, avatar, or social links.
                val existingRemote = remote.fetchOwnProfile().getOrNull()
                if (existingRemote == null) {
                    remote.upsertProfile(profile)
                }
                syncFromRemote()
            } else {
                persistAllToCache()
            }
        }
    }

    private fun applyUserUpdate(updated: UserProfile) {
        cachedProfilesMap[updated.id] = updated
        _uiState.update { state ->
            state.copy(
                currentUser = updated,
                profiles = if (state.profiles.any { it.id == updated.id }) {
                    state.profiles.map { if (it.id == updated.id) updated else it }
                } else listOf(updated) + state.profiles,
                posts = state.posts.map {
                    if (it.authorId == updated.id) {
                        it.copy(
                            authorName = updated.displayName,
                            authorHandle = updated.handle,
                            authorAvatarUriString = updated.avatarUriString,
                            authorVerified = updated.isVerified
                        )
                    } else it
                }
            )
        }
        persistAllToCache()
    }

    private fun setAuthLoading(loading: Boolean) {
        _uiState.update {
            it.copy(authPrompt = it.authPrompt.copy(isLoading = loading, errorMessage = null))
        }
    }

    private fun setAuthError(msg: String) {
        _uiState.update {
            it.copy(authPrompt = it.authPrompt.copy(isLoading = false, errorMessage = msg))
        }
    }

    // -------------------------------------------------------------------------
    // Feed, Threads, Composer & Strict One-Like Rule
    // -------------------------------------------------------------------------

    fun selectFeedTab(tab: FeedTab) {
        _uiState.update {
            it.copy(
                selectedFeedTab = tab,
                selectedCustomTabId = if (tab == FeedTab.FOR_YOU) "tab_for_you" else "tab_following",
                selectedTopicFilter = "All"
            )
        }
    }

    fun selectCustomTab(tab: CustomFeedTab) {
        _uiState.update {
            when (tab.id) {
                "tab_for_you" -> it.copy(
                    selectedCustomTabId = tab.id,
                    selectedFeedTab = FeedTab.FOR_YOU,
                    selectedTopicFilter = "All"
                )
                "tab_following" -> it.copy(
                    selectedCustomTabId = tab.id,
                    selectedFeedTab = FeedTab.FOLLOWING,
                    selectedTopicFilter = "All"
                )
                else -> it.copy(
                    selectedCustomTabId = tab.id,
                    selectedFeedTab = FeedTab.FOR_YOU,
                    selectedTopicFilter = tab.topicFilter ?: tab.label
                )
            }
        }
    }

    suspend fun createAiTopicTab(topicPrompt: String): com.example.data.ai.GeneratedTabResult? {
        val clean = topicPrompt.trim()
        if (clean.length < 2) return null
        val result = aiTopicTabRepository.generateTopicTab(clean)
        val tab = result.tab
        _uiState.update { state ->
            val exists = state.customFeedTabs.any { it.id == tab.id }
            val updatedTabs = if (exists) state.customFeedTabs else state.customFeedTabs + tab
            state.copy(
                customFeedTabs = updatedTabs,
                selectedCustomTabId = tab.id,
                selectedFeedTab = FeedTab.FOR_YOU,
                selectedTopicFilter = tab.label,
                snackbarMessage = if (exists) "${tab.label} tab is already pinned" else "Created ${tab.label} tab"
            )
        }
        persistAllToCache()
        return result
    }

    fun removeCustomFeedTab(tabId: String) {
        _uiState.update { state ->
            val target = state.customFeedTabs.firstOrNull { it.id == tabId } ?: return@update state
            if (target.isBuiltIn) return@update state
            val nextTabs = state.customFeedTabs.filterNot { it.id == tabId }
            val nextSelected = if (state.selectedCustomTabId == tabId) "tab_for_you" else state.selectedCustomTabId
            state.copy(
                customFeedTabs = nextTabs,
                selectedCustomTabId = nextSelected,
                selectedFeedTab = if (nextSelected == "tab_for_you") FeedTab.FOR_YOU else state.selectedFeedTab,
                selectedTopicFilter = if (nextSelected == "tab_for_you") "All" else state.selectedTopicFilter
            )
        }
        persistAllToCache()
    }

    fun addCustomFeedTab(rawLabel: String) {
        val clean = rawLabel.trim().removePrefix("#")
        if (clean.length < 2) return
        val id = "tab_${clean.lowercase().replace(Regex("[^a-z0-9]"), "_")}"
        if (_uiState.value.customFeedTabs.any { it.id == id }) {
            showSnackbar("$clean feed tab is already pinned.")
            return
        }
        val newTab = CustomFeedTab(
            id = id,
            label = clean.replaceFirstChar { it.uppercase() },
            topicFilter = clean,
            keywords = listOf(clean.lowercase()),
            isBuiltIn = false,
            isSparkle = true
        )
        _uiState.update {
            it.copy(
                customFeedTabs = it.customFeedTabs + newTab,
                selectedCustomTabId = newTab.id,
                selectedFeedTab = FeedTab.FOR_YOU,
                selectedTopicFilter = newTab.label,
                snackbarMessage = "Added ${newTab.label} feed tab"
            )
        }
        persistAllToCache()
    }

    fun refreshFeed() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            if (ServiceConfig.isSupabaseConfigured) {
                syncFromRemote()
            } else {
                delay(350L)
            }
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    snackbarMessage = it.snackbarMessage ?: "Timeline refreshed"
                )
            }
        }
    }

    fun sendDirectMessage(conversationId: String, text: String) {
        if (!requireAuth("Sign in to send direct messages on Flex.")) return
        val clean = text.trim()
        if (clean.isEmpty()) return
        val msg = DirectMessage(
            id = "dm_${UUID.randomUUID().toString().take(8)}",
            senderId = _uiState.value.currentUser?.id ?: "me",
            text = clean,
            timestampLabel = "now",
            isFromMe = true
        )
        val isActivePeer = _uiState.value.conversations.firstOrNull { it.id == conversationId }?.isActive == true
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.map { convo ->
                    if (convo.id == conversationId) {
                        convo.copy(messages = convo.messages + msg, unreadCount = 0)
                    } else convo
                }
            )
        }
        if (isActivePeer) {
            triggerPeerTypingIndicator(conversationId, durationMs = 2600L)
        }
    }

    fun markConversationRead(conversationId: String) {
        val convo = _uiState.value.conversations.firstOrNull { it.id == conversationId }
        _uiState.update { state ->
            state.copy(
                conversations = state.conversations.map { c ->
                    if (c.id == conversationId) c.copy(unreadCount = 0) else c
                }
            )
        }
        if (convo?.isActive == true && convo.messages.isNotEmpty()) {
            triggerPeerTypingIndicator(conversationId, durationMs = 2200L)
        }
    }

    fun triggerPeerTypingIndicator(conversationId: String, durationMs: Long = 2400L) {
        typingJobs[conversationId]?.cancel()
        typingJobs[conversationId] = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    conversations = state.conversations.map { c ->
                        if (c.id == conversationId) c.copy(isPeerTyping = true) else c
                    }
                )
            }
            delay(durationMs)
            _uiState.update { state ->
                state.copy(
                    conversations = state.conversations.map { c ->
                        if (c.id == conversationId) c.copy(isPeerTyping = false) else c
                    }
                )
            }
        }
    }

    fun selectTopicFilter(topic: String) {
        _uiState.update { it.copy(selectedTopicFilter = topic) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    /**
     * Strict rule: every account can like a post AT MOST ONCE (including their own post).
     * Tapping again toggles your single like off (0 <-> 1).
     */
    fun toggleLike(post: FlexPost) {
        if (!requireAuth("Sign in to like posts on Flex.")) return
        val currentlyLiked = _uiState.value.likedPostIds.contains(post.id)
        val nextLiked = !currentlyLiked
        _uiState.update { state ->
            val updatedLikes = if (nextLiked) state.likedPostIds + post.id else state.likedPostIds - post.id
            state.copy(likedPostIds = updatedLikes)
        }
        persistAllToCache()
        if (ServiceConfig.isSupabaseConfigured && isUuid(post.id)) {
            viewModelScope.launch {
                remote.toggleLike(post.id, nextLiked).fold(
                    onSuccess = {
                        // Re-sync live count from `likes` table so count stays exact across users
                        remote.fetchLikesSnapshot().onSuccess { snapshot ->
                            _uiState.update { state ->
                                state.copy(
                                    likedPostIds = snapshot.myLikedPostIds,
                                    posts = state.posts.map { p ->
                                        val serverCount = snapshot.countsByPostId[p.id] ?: 0
                                        val adjustedBase = (serverCount - if (p.id in snapshot.myLikedPostIds) 1 else 0).coerceAtLeast(0)
                                        p.copy(baseLikesCount = adjustedBase)
                                    }
                                )
                            }
                            persistAllToCache()
                        }
                    },
                    onFailure = { err ->
                        // Revert optimistic UI update if DB write failed
                        _uiState.update { state ->
                            val revertedLikes = if (currentlyLiked) state.likedPostIds + post.id else state.likedPostIds - post.id
                            state.copy(
                                likedPostIds = revertedLikes,
                                snackbarMessage = FlexRemoteClient.sanitizeUserMessage(
                                    err.message,
                                    "Could not update like. Please try again."
                                )
                            )
                        }
                        persistAllToCache()
                    }
                )
            }
        }
    }

    fun toggleRepost(post: FlexPost) {
        if (!requireAuth("Sign in to repost threads.")) return
        val next = !_uiState.value.repostedPostIds.contains(post.id)
        _uiState.update { state ->
            val updated = if (next) state.repostedPostIds + post.id else state.repostedPostIds - post.id
            state.copy(
                repostedPostIds = updated,
                snackbarMessage = if (next) "Reposted to your profile" else "Repost removed"
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(post.id)) {
                remote.toggleRepost(post.id, next)
            }
        }
    }

    fun toggleBookmark(post: FlexPost) {
        if (!requireAuth("Sign in to save posts for later.")) return
        val next = !_uiState.value.bookmarkedPostIds.contains(post.id)
        _uiState.update { state ->
            val updated = if (next) state.bookmarkedPostIds + post.id else state.bookmarkedPostIds - post.id
            state.copy(
                bookmarkedPostIds = updated,
                snackbarMessage = if (next) "Saved to bookmarks" else "Removed from bookmarks"
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(post.id)) {
                remote.toggleBookmark(post.id, next)
            }
        }
    }

    fun voteInPoll(postId: String, optionIndex: Int) {
        if (!requireAuth("Sign in to vote in polls.")) return
        _uiState.update { state ->
            val updatedPosts = state.posts.map { post ->
                if (post.id == postId && post.poll != null && post.poll.userVotedIndex == null) {
                    val newCounts = post.poll.voteCounts.toMutableList()
                    if (optionIndex in newCounts.indices) {
                        newCounts[optionIndex] = newCounts[optionIndex] + 1
                    }
                    post.copy(
                        poll = post.poll.copy(
                            voteCounts = newCounts,
                            userVotedIndex = optionIndex
                        )
                    )
                } else post
            }
            state.copy(posts = updatedPosts)
        }
        persistAllToCache()
    }

    fun publishThread(
        parts: List<String>,
        topic: String?,
        mediaUri: Uri?,
        pollQuestion: String?,
        pollOptions: List<String>,
        quotedPost: FlexPost?
    ): Boolean {
        val user = _uiState.value.currentUser ?: run {
            requireAuth("Sign in or create an account before posting on Flex.")
            return false
        }
        val cleanParts = parts.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanParts.isEmpty()) return false

        val now = System.currentTimeMillis()
        val cleanPoll = if (!pollQuestion.isNullOrBlank()) {
            val opts = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
            if (opts.size >= 2) PollData(pollQuestion.trim(), opts, List(opts.size) { 0 }) else null
        } else null

        val quoted = quotedPost?.let {
            QuotedPost(
                id = it.id,
                authorName = it.authorName,
                authorHandle = it.authorHandle,
                authorVerified = it.authorVerified,
                content = it.content,
                timestampLabel = it.timestampLabel
            )
        }

        val rootId = "p_${UUID.randomUUID().toString().take(8)}"
        val newPosts = cleanParts.mapIndexed { idx, body ->
            val postId = if (idx == 0) rootId else "${rootId}_${idx + 1}"
            FlexPost(
                id = postId,
                authorId = user.id,
                authorName = user.displayName,
                authorHandle = user.handle,
                authorAvatarRes = user.avatarRes,
                authorAvatarUriString = user.avatarUriString,
                authorInitials = user.avatarInitials,
                authorColorIndex = user.avatarColorIndex,
                authorVerified = user.isVerified,
                parentPostId = if (idx == 0) null else rootId,
                content = body,
                timestampLabel = "now",
                createdAtMillis = now + idx,
                topic = topic?.takeIf { it != "All" },
                mediaUriString = if (idx == 0) mediaUri?.toString() else null,
                quotedPost = if (idx == 0) quoted else null,
                poll = if (idx == 0) cleanPoll else null,
                threadPosition = if (cleanParts.size > 1) idx + 1 else null,
                threadTotal = if (cleanParts.size > 1) cleanParts.size else null,
                authorLikesVisibility = user.privacy.likesVisibility
            )
        }

        if (!ServiceConfig.isSupabaseConfigured) {
            _uiState.update { state ->
                state.copy(
                    posts = newPosts + state.posts,
                    quoteTargetPost = null,
                    snackbarMessage = if (cleanParts.size > 1) "Thread (${cleanParts.size} parts) posted!" else "Posted to Flex!"
                )
            }
            persistAllToCache()
            return true
        }

        _uiState.update { it.copy(quoteTargetPost = null, isUploadingPost = true, uploadPostError = null) }
        viewModelScope.launch {
            if (remote.fetchOwnProfile().getOrNull() == null) {
                remote.upsertProfile(user)
            }
            var uploadedMediaUrl: String? = null
            if (mediaUri != null) {
                val saved = copyPickedImageToInternal(mediaUri, prefix = "post", maxDimension = 1440)
                if (saved == null) {
                    val msg = "Could not prepare photo for upload. Please try another image."
                    _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) { runCatching { File(saved.path).readBytes() }.getOrNull() }
                if (bytes == null || bytes.isEmpty()) {
                    val msg = "Selected photo could not be read. Please try again."
                    _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
                    return@launch
                }
                val uploadRes = remote.uploadMediaToBucket("posts", bytes, saved.contentType)
                uploadedMediaUrl = uploadRes.getOrElse { err ->
                    val msg = err.message?.takeIf { it.isNotBlank() }
                        ?: "Photo upload failed. Please check storage setup and try again."
                    _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
                    return@launch
                }
            }

            var serverRootId: String? = null
            var failedMessage: String? = null
            newPosts.forEachIndexed { idx, p ->
                if (failedMessage != null) return@forEachIndexed
                val parentForDb = if (idx == 0) null else serverRootId
                val mediaForDb = if (idx == 0) uploadedMediaUrl else null
                val mediaTypeForDb = if (mediaForDb != null) "image" else null
                remote.insertPost(
                    content = p.content,
                    topic = p.topic,
                    parentPostId = parentForDb,
                    mediaUrl = mediaForDb,
                    mediaType = mediaTypeForDb
                ).fold(
                    onSuccess = { createdId ->
                        if (idx == 0) serverRootId = createdId
                    },
                    onFailure = { err ->
                        failedMessage = err.message?.takeIf { it.isNotBlank() }
                            ?: "Could not publish your post. Please try again."
                    }
                )
            }

            if (failedMessage != null) {
                _uiState.update { it.copy(isUploadingPost = false, uploadPostError = failedMessage, snackbarMessage = failedMessage) }
            } else {
                _uiState.update {
                    it.copy(
                        isUploadingPost = false,
                        uploadPostError = null,
                        snackbarMessage = if (cleanParts.size > 1) "Thread (${cleanParts.size} parts) posted!" else "Posted to Flex!"
                    )
                }
                syncFromRemote()
            }
        }
        return true
    }

    fun getVideoDurationSeconds(uri: Uri): Int {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(getApplication<Application>(), uri)
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                ((durationMs + 500L) / 1000L).toInt()
            } finally {
                retriever.release()
            }
        }.getOrDefault(0)
    }

    fun clearUploadPostError() {
        _uiState.update { it.copy(uploadPostError = null) }
    }

    /**
     * Uploads a picked photo or video to Supabase Storage bucket "media",
     * inserts the row into `posts` with (user_id, media_url, media_type, caption, song),
     * shows loading state while uploading, and returns a clear error on failure.
     */
    suspend fun uploadAndPublishMediaPost(
        mediaUri: Uri,
        isVideo: Boolean,
        caption: String,
        song: String,
        topic: String? = null,
        videoDurationSeconds: Int = 0
    ): Result<Unit> {
        val user = _uiState.value.currentUser ?: run {
            requireAuth("Sign in or create an account before posting on Flex.")
            return Result.failure(IllegalStateException("Please sign in to post."))
        }
        if (isVideo && videoDurationSeconds > 30) {
            val msg = "Videos must be 30 seconds or shorter."
            _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg) }
            return Result.failure(IllegalStateException(msg))
        }

        val cleanCaption = caption.trim()
        val cleanSong = song.trim().ifBlank { null }
        val mediaType = if (isVideo) "video" else "image"

        _uiState.update { it.copy(isUploadingPost = true, uploadPostError = null) }

        if (!ServiceConfig.isSupabaseConfigured) {
            val postId = "p_${UUID.randomUUID().toString().take(8)}"
            val newPost = FlexPost(
                id = postId,
                authorId = user.id,
                authorName = user.displayName,
                authorHandle = user.handle,
                authorAvatarRes = user.avatarRes,
                authorAvatarUriString = user.avatarUriString,
                authorInitials = user.avatarInitials,
                authorColorIndex = user.avatarColorIndex,
                authorVerified = user.isVerified,
                content = cleanCaption,
                timestampLabel = "now",
                createdAtMillis = System.currentTimeMillis(),
                topic = topic?.takeIf { it != "All" },
                mediaUriString = if (isVideo) null else mediaUri.toString(),
                videoUriString = if (isVideo) mediaUri.toString() else null,
                videoDurationSeconds = if (isVideo) videoDurationSeconds.coerceIn(1, 30) else 0,
                mediaType = mediaType,
                song = cleanSong,
                authorLikesVisibility = user.privacy.likesVisibility
            )
            _uiState.update { state ->
                state.copy(
                    posts = listOf(newPost) + state.posts,
                    isUploadingPost = false,
                    uploadPostError = null,
                    snackbarMessage = if (isVideo) "Video posted!" else "Photo posted!"
                )
            }
            persistAllToCache()
            return Result.success(Unit)
        }

        val ensureProfile = remote.fetchOwnProfile().getOrNull()
        if (ensureProfile == null) {
            remote.upsertProfile(user)
        }

        val uploadResult: Result<String> = if (isVideo) {
            val savedVideo = copyPickedVideoToInternal(mediaUri)
            if (savedVideo == null) {
                val msg = "Could not prepare video for upload (max 50 MB). Try a shorter or smaller clip."
                _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg) }
                return Result.failure(IllegalStateException(msg))
            }
            val videoFile = File(savedVideo.path)
            val res = remote.uploadMediaFileToBucket("videos", videoFile, savedVideo.contentType)
            withContext(Dispatchers.IO) { runCatching { videoFile.delete() } }
            res
        } else {
            val savedImage = copyPickedImageToInternal(mediaUri, prefix = "post", maxDimension = 1440)
            if (savedImage == null) {
                val msg = "Could not prepare photo for upload. Try selecting another image."
                _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg) }
                return Result.failure(IllegalStateException(msg))
            }
            val bytes = withContext(Dispatchers.IO) { runCatching { File(savedImage.path).readBytes() }.getOrNull() }
            if (bytes == null || bytes.isEmpty()) {
                val msg = "Selected photo file could not be read."
                _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg) }
                return Result.failure(IllegalStateException(msg))
            }
            remote.uploadMediaToBucket("posts", bytes, savedImage.contentType)
        }

        val publicMediaUrl = uploadResult.getOrElse { err ->
            val msg = err.message?.takeIf { it.isNotBlank() }
                ?: if (isVideo) "Video upload failed. Please check your connection and try again."
                else "Photo upload failed. Please check your connection and try again."
            _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
            return Result.failure(IllegalStateException(msg))
        }

        val insertResult = remote.insertPost(
            content = cleanCaption,
            topic = topic?.takeIf { it != "All" },
            parentPostId = null,
            mediaUrl = publicMediaUrl,
            mediaType = mediaType,
            song = cleanSong
        )

        return insertResult.fold(
            onSuccess = {
                _uiState.update {
                    it.copy(
                        isUploadingPost = false,
                        uploadPostError = null,
                        snackbarMessage = if (isVideo) "Video posted!" else "Photo posted!"
                    )
                }
                syncFromRemote()
                Result.success(Unit)
            },
            onFailure = { err ->
                val msg = err.message?.takeIf { it.isNotBlank() }
                    ?: "Uploaded media, but could not save your post. Please try again."
                _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
                Result.failure(IllegalStateException(msg))
            }
        )
    }

    fun publishMediaPost(
        description: String,
        topic: String?,
        editedPhotos: List<EditedPhotoItem>,
        videoUri: Uri?,
        videoDurationSeconds: Int,
        settings: VideoPostSettings
    ): Boolean {
        val user = _uiState.value.currentUser ?: run {
            requireAuth("Sign in or create an account before posting on Flex.")
            return false
        }
        if (editedPhotos.size > 10) {
            showSnackbar("You can attach up to 10 photos per post.")
            return false
        }
        if (videoUri != null && videoDurationSeconds > 30) {
            showSnackbar("Videos must be 30 seconds or shorter.")
            return false
        }
        val cleanDesc = description.trim()
        if (cleanDesc.isEmpty() && editedPhotos.isEmpty() && videoUri == null) {
            showSnackbar("Add a description, photo, or 30-second video to post.")
            return false
        }
        val firstPhoto = editedPhotos.firstOrNull()?.uriString
        if (!ServiceConfig.isSupabaseConfigured) {
            val postId = "p_${UUID.randomUUID().toString().take(8)}"
            val newPost = FlexPost(
                id = postId,
                authorId = user.id,
                authorName = user.displayName,
                authorHandle = user.handle,
                authorAvatarRes = user.avatarRes,
                authorAvatarUriString = user.avatarUriString,
                authorInitials = user.avatarInitials,
                authorColorIndex = user.avatarColorIndex,
                authorVerified = user.isVerified,
                content = cleanDesc,
                timestampLabel = "now",
                createdAtMillis = System.currentTimeMillis(),
                topic = topic?.takeIf { it != "All" },
                mediaUriString = firstPhoto,
                mediaUriStrings = editedPhotos.map { it.uriString },
                editedPhotos = editedPhotos,
                videoUriString = videoUri?.toString(),
                videoDurationSeconds = if (videoUri != null) videoDurationSeconds.coerceIn(1, 30) else 0,
                mediaType = if (videoUri != null) "video" else if (firstPhoto != null) "image" else null,
                authorLikesVisibility = user.privacy.likesVisibility,
                postPrivacy = settings.privacy,
                allowCollaboration = settings.allowCollaboration,
                collaboratorHandle = settings.collaboratorHandle.trim().removePrefix("@").ifBlank { null },
                allowAds = settings.allowAds,
                paidPartnership = settings.paidPartnershipDisclosure
            )
            _uiState.update { state ->
                state.copy(
                    posts = listOf(newPost) + state.posts,
                    snackbarMessage = if (videoUri != null) "Video post published!" else "Media post published!"
                )
            }
            persistAllToCache()
            return true
        }

        val targetUri = videoUri ?: firstPhoto?.let { Uri.parse(it) }
        if (targetUri != null) {
            viewModelScope.launch {
                val res = uploadAndPublishMediaPost(
                    mediaUri = targetUri,
                    isVideo = videoUri != null,
                    caption = cleanDesc,
                    song = "",
                    topic = topic,
                    videoDurationSeconds = videoDurationSeconds
                )
                res.onFailure { err ->
                    showSnackbar(err.message ?: "Upload failed. Please try again.")
                }
            }
        } else {
            viewModelScope.launch {
                _uiState.update { it.copy(isUploadingPost = true, uploadPostError = null) }
                remote.insertPost(cleanDesc, topic?.takeIf { it != "All" }, null).fold(
                    onSuccess = {
                        _uiState.update { it.copy(isUploadingPost = false, snackbarMessage = "Posted to Flex!") }
                        syncFromRemote()
                    },
                    onFailure = { err ->
                        val msg = FlexRemoteClient.sanitizeUserMessage(err.message, "Could not publish your post.")
                        _uiState.update { it.copy(isUploadingPost = false, uploadPostError = msg, snackbarMessage = msg) }
                    }
                )
            }
        }
        return true
    }

    fun updateSocialLink(platform: SocialPlatform, value: String) {
        val current = _uiState.value.currentUser ?: return
        val clean = value.trim()
        val nextLinks = current.socialLinks.toMutableMap()
        if (clean.isBlank()) nextLinks.remove(platform) else nextLinks[platform] = clean
        val updated = current.copy(socialLinks = nextLinks)
        applyUserUpdate(updated)
        if (ServiceConfig.isSupabaseConfigured && remote.session != null) {
            viewModelScope.launch {
                remote.saveSocialLinks(nextLinks).fold(
                    onSuccess = {
                        showSnackbar(if (clean.isBlank()) "${platform.label} link removed" else "${platform.label} link saved")
                    },
                    onFailure = { err ->
                        showSnackbar(
                            FlexRemoteClient.sanitizeUserMessage(
                                err.message,
                                "Saved locally, but could not sync ${platform.label} link to your account."
                            )
                        )
                    }
                )
            }
        } else {
            showSnackbar(if (clean.isBlank()) "${platform.label} link removed" else "${platform.label} link saved")
        }
    }

    fun openStoryViewer(authorId: String) {
        val authorStories = _uiState.value.storiesForAuthor(authorId)
        if (authorStories.isEmpty()) return
        _uiState.update { it.copy(activeStoryViewerAuthorId = authorId) }
    }

    fun closeStoryViewer() {
        _uiState.update { it.copy(activeStoryViewerAuthorId = null) }
    }

    fun markStoryViewed(storyId: String) {
        _uiState.update { it.copy(viewedStoryIds = it.viewedStoryIds + storyId) }
    }

    fun addStory(caption: String, mediaUri: Uri?, backgroundColorIndex: Int = 0): Boolean {
        val user = _uiState.value.currentUser ?: run {
            requireAuth("Sign in to share a story on Flex.")
            return false
        }
        val cleanCaption = caption.trim()
        if (cleanCaption.isEmpty() && mediaUri == null) return false

        if (!ServiceConfig.isSupabaseConfigured) {
            val newStory = StoryItem(
                id = "st_${UUID.randomUUID().toString().take(8)}",
                authorId = user.id,
                authorName = user.displayName,
                authorHandle = user.handle,
                authorInitials = user.avatarInitials,
                authorColorIndex = user.avatarColorIndex,
                authorAvatarRes = user.avatarRes,
                authorAvatarUriString = user.avatarUriString,
                caption = cleanCaption,
                backgroundColorIndex = backgroundColorIndex,
                mediaUriString = mediaUri?.toString(),
                timestampLabel = "now",
                createdAtMillis = System.currentTimeMillis()
            )
            _uiState.update { state ->
                state.copy(
                    stories = listOf(newStory) + state.stories,
                    snackbarMessage = "Story shared!"
                )
            }
            persistAllToCache()
            return true
        }

        viewModelScope.launch {
            showSnackbar("Uploading story...")
            var uploadedStoryUrl: String? = null
            if (mediaUri != null) {
                val saved = copyPickedImageToInternal(mediaUri, prefix = "story", maxDimension = 1280)
                if (saved == null) {
                    showSnackbar("Could not prepare story photo. Please try another image.")
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) { runCatching { File(saved.path).readBytes() }.getOrNull() }
                if (bytes == null || bytes.isEmpty()) {
                    showSnackbar("Could not read story photo. Please try again.")
                    return@launch
                }
                val uploadRes = remote.uploadMediaToBucket("stories", bytes, saved.contentType)
                if (uploadRes.isFailure) {
                    showSnackbar(
                        uploadRes.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                            ?: "Could not upload story photo. Please try again."
                    )
                    return@launch
                }
                uploadedStoryUrl = uploadRes.getOrNull()
                if (uploadedStoryUrl.isNullOrBlank()) {
                    showSnackbar("Could not upload story photo. Please try again.")
                    return@launch
                }
            }
            remote.insertStory(cleanCaption, uploadedStoryUrl, backgroundColorIndex).fold(
                onSuccess = {
                    showSnackbar("Story shared!")
                    syncFromRemote()
                },
                onFailure = { err ->
                    showSnackbar(
                        err.message?.takeIf { it.isNotBlank() }
                            ?: "Could not save story. Please try again."
                    )
                }
            )
        }
        return true
    }

    fun addReply(parentPost: FlexPost, replyText: String) {
        val user = _uiState.value.currentUser ?: run {
            requireAuth("Sign in to reply to this thread.")
            return
        }
        val clean = replyText.trim()
        if (clean.isEmpty()) return
        val localReplyId = "r_${UUID.randomUUID().toString().take(8)}"
        val reply = FlexPost(
            id = localReplyId,
            authorId = user.id,
            authorName = user.displayName,
            authorHandle = user.handle,
            authorAvatarRes = user.avatarRes,
            authorAvatarUriString = user.avatarUriString,
            authorInitials = user.avatarInitials,
            authorColorIndex = user.avatarColorIndex,
            authorVerified = user.isVerified,
            parentPostId = parentPost.id,
            content = clean,
            timestampLabel = "now",
            createdAtMillis = System.currentTimeMillis(),
            topic = parentPost.topic,
            authorLikesVisibility = user.privacy.likesVisibility
        )
        _uiState.update { state ->
            state.copy(
                posts = state.posts + reply,
                activityItems = listOf(
                    ActivityItem(
                        id = "a_${UUID.randomUUID().toString().take(6)}",
                        type = ActivityType.REPLY,
                        actorName = user.displayName,
                        actorHandle = user.handle,
                        actorColorIndex = user.avatarColorIndex,
                        actorInitials = user.avatarInitials,
                        postPreview = clean,
                        timestampLabel = "now",
                        isUnread = false
                    )
                ) + state.activityItems,
                snackbarMessage = "Reply posted"
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(parentPost.id)) {
                val createdId = remote.insertPost(clean, parentPost.topic, parentPost.id).getOrNull()
                if (!createdId.isNullOrBlank()) {
                    _uiState.update { state ->
                        state.copy(
                            posts = state.posts.map { p -> if (p.id == localReplyId) p.copy(id = createdId) else p }
                        )
                    }
                    persistAllToCache()
                }
            }
        }
    }

    fun deletePost(post: FlexPost) {
        if (_uiState.value.currentUser?.id != post.authorId) return
        _uiState.update { state ->
            state.copy(
                posts = state.posts.filterNot { it.id == post.id || it.parentPostId == post.id },
                snackbarMessage = "Post deleted"
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(post.id)) {
                remote.deletePost(post.id)
            }
        }
    }

    fun openQuoteComposer(post: FlexPost) {
        if (!requireAuth("Sign in to quote posts.")) return
        _uiState.update { it.copy(quoteTargetPost = post) }
    }

    fun clearQuoteTarget() {
        _uiState.update { it.copy(quoteTargetPost = null) }
    }

    fun postLinkFor(post: FlexPost): String {
        val safeId = Uri.encode(post.id)
        return "com.aistudio.flexsocial.qxvktr://post/$safeId"
    }

    fun copyPostLink(post: FlexPost) {
        val context = getApplication<Application>()
        val link = postLinkFor(post)
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Flex post link", link))
        showSnackbar("Post link copied")
    }

    fun sharePost(post: FlexPost) {
        val context = getApplication<Application>()
        val link = postLinkFor(post)
        val body = buildString {
            append("${post.authorName} (@${post.authorHandle}) on Flex")
            if (post.content.isNotBlank()) {
                append(":\n\n${post.content}")
            }
            append("\n\n$link")
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Post by @${post.authorHandle} on Flex")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(sendIntent, "Share Flex post").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    // -------------------------------------------------------------------------
    // Follow, Block Once, and Reports
    // -------------------------------------------------------------------------

    fun toggleFollow(targetUserId: String) {
        if (!requireAuth("Sign in to follow creators.")) return
        if (targetUserId == _uiState.value.currentUser?.id) return
        val wasFollowing = targetUserId in _uiState.value.followingUserIds
        val nowFollowing = !wasFollowing
        val delta = if (nowFollowing) 1 else -1
        _uiState.update { state ->
            val next = if (nowFollowing) state.followingUserIds + targetUserId else state.followingUserIds - targetUserId
            state.copy(
                followingUserIds = next,
                currentUser = state.currentUser?.copy(followingCount = next.size),
                profiles = state.profiles.map { p ->
                    when (p.id) {
                        targetUserId -> p.copy(followersCount = (p.followersCount + delta).coerceAtLeast(0))
                        state.currentUser?.id -> p.copy(followingCount = next.size)
                        else -> p
                    }
                },
                snackbarMessage = if (nowFollowing) "Following account" else "Unfollowed account"
            )
        }
        persistAllToCache()
        if (ServiceConfig.isSupabaseConfigured && isUuid(targetUserId)) {
            viewModelScope.launch {
                remote.toggleFollow(targetUserId, nowFollowing).fold(
                    onSuccess = {
                        remote.fetchFollowEdges().onSuccess { edges ->
                            _uiState.update { state ->
                                val cu = state.currentUser
                                state.copy(
                                    followingUserIds = edges.myFollowingIds,
                                    followerUserIds = edges.myFollowerIds,
                                    currentUser = cu?.copy(
                                        followersCount = edges.followersCountByUser[cu.id] ?: 0,
                                        followingCount = edges.followingCountByUser[cu.id] ?: 0
                                    ),
                                    profiles = state.profiles.map { p ->
                                        p.copy(
                                            followersCount = edges.followersCountByUser[p.id] ?: 0,
                                            followingCount = edges.followingCountByUser[p.id] ?: 0
                                        )
                                    }
                                )
                            }
                            persistAllToCache()
                        }
                    },
                    onFailure = { err ->
                        val revertedDelta = -delta
                        _uiState.update { state ->
                            val reverted = if (wasFollowing) state.followingUserIds + targetUserId else state.followingUserIds - targetUserId
                            state.copy(
                                followingUserIds = reverted,
                                currentUser = state.currentUser?.copy(followingCount = reverted.size),
                                profiles = state.profiles.map { p ->
                                    when (p.id) {
                                        targetUserId -> p.copy(followersCount = (p.followersCount + revertedDelta).coerceAtLeast(0))
                                        state.currentUser?.id -> p.copy(followingCount = reverted.size)
                                        else -> p
                                    }
                                },
                                snackbarMessage = FlexRemoteClient.sanitizeUserMessage(
                                    err.message,
                                    "Could not update follow status. Please try again."
                                )
                            )
                        }
                        persistAllToCache()
                    }
                )
            }
        }
    }

    fun blockUser(userId: String, handle: String, displayName: String, reason: String? = null) {
        if (!requireAuth("Sign in to manage your block list.")) return
        if (userId == _uiState.value.currentUser?.id) {
            showSnackbar("You cannot block your own account.")
            return
        }
        if (_uiState.value.blockedUsers.any { it.userId == userId }) {
            showSnackbar("@$handle is already in your block list.")
            return
        }
        val entry = BlockedUserEntry(
            userId = userId,
            handle = handle,
            displayName = displayName,
            blockedAtLabel = currentDateLabel(),
            reason = reason
        )
        _uiState.update { state ->
            state.copy(
                blockedUsers = listOf(entry) + state.blockedUsers,
                followingUserIds = state.followingUserIds - userId,
                snackbarMessage = "Blocked @$handle. Their posts are now hidden."
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(userId)) {
                remote.upsertBlock(userId, reason)
            }
        }
    }

    fun unblockUser(userId: String) {
        val removed = _uiState.value.blockedUsers.find { it.userId == userId } ?: return
        _uiState.update { state ->
            state.copy(
                blockedUsers = state.blockedUsers.filterNot { it.userId == userId },
                snackbarMessage = "Unblocked @${removed.handle}"
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(userId)) {
                remote.deleteBlock(userId)
            }
        }
    }

    fun openReportSheet(post: FlexPost) {
        if (!requireAuth("Sign in to submit a report.")) return
        _uiState.update { it.copy(reportTargetPost = post) }
    }

    fun dismissReportSheet() {
        _uiState.update { it.copy(reportTargetPost = null) }
    }

    fun submitReport(post: FlexPost, reason: ReportReason, details: String) {
        if (!requireAuth("Sign in to submit a report.")) return
        if (_uiState.value.reports.any { it.targetPostId == post.id }) {
            _uiState.update {
                it.copy(
                    reportTargetPost = null,
                    snackbarMessage = "You already reported this post."
                )
            }
            return
        }
        val report = ReportEntry(
            id = "rep_${UUID.randomUUID().toString().take(8)}",
            targetPostId = post.id,
            targetUserId = post.authorId,
            targetHandle = post.authorHandle,
            targetPreview = post.content.take(90),
            reason = reason,
            details = details.trim(),
            status = ReportStatus.RECEIVED,
            createdAtLabel = currentDateLabel()
        )
        _uiState.update { state ->
            state.copy(
                reports = listOf(report) + state.reports,
                reportTargetPost = null,
                snackbarMessage = "Report received for @${post.authorHandle}. View it in Settings → My reports."
            )
        }
        persistAllToCache()
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured && isUuid(post.authorId)) {
                remote.insertReport(post.authorId, post.id.takeIf(::isUuid), reason.label, details.trim())
            }
        }
    }

    // -------------------------------------------------------------------------
    // Settings, Privacy, Appearance & Email Updates
    // -------------------------------------------------------------------------

    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch { prefsStore.setAppearanceMode(mode) }
    }

    fun setCompactDensity(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setCompactDensity(enabled) }
    }

    fun setAutoPlayMedia(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoPlayMedia(enabled) }
    }

    fun setMailchimpOptIn(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setMailchimpOptedIn(enabled)
            val user = _uiState.value.currentUser
            if (user?.email != null && ServiceConfig.isMailchimpConfigured) {
                remote.syncEmailUpdatesPreference(user.email, user.displayName, enabled)
            }
            showSnackbar(
                if (enabled) "Subscribed to Flex email updates"
                else "Unsubscribed from Flex email updates"
            )
        }
    }

    fun updateFollowingVisibility(scope: VisibilityScope) {
        updatePrivacy { it.copy(followingVisibility = scope) }
    }

    fun updateFollowersVisibility(scope: VisibilityScope) {
        updatePrivacy { it.copy(followersVisibility = scope) }
    }

    fun updateLikesVisibility(scope: VisibilityScope) {
        updatePrivacy { it.copy(likesVisibility = scope) }
    }

    fun updateReplyVisibility(scope: ReplyScope) {
        updatePrivacy { it.copy(replyVisibility = scope) }
    }

    fun setPrivateProfile(enabled: Boolean) {
        updatePrivacy { it.copy(isPrivateProfile = enabled) }
    }

    /**
     * Updates a single profile field from its dedicated EditProfileFieldScreen page.
     * Returns a validation error message if invalid, or null if saved.
     */
    fun updateProfileField(field: EditProfileField, value: String): String? {
        val current = _uiState.value.currentUser ?: return "Please sign in first."
        val updated = when (field) {
            EditProfileField.NAME -> {
                val clean = value.trim()
                if (clean.length < 2) return "Name must be at least 2 characters."
                val initials = clean.split(" ")
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                    .take(2)
                    .joinToString("")
                    .ifBlank { current.avatarInitials }
                current.copy(displayName = clean, avatarInitials = initials)
            }
            EditProfileField.USERNAME -> {
                val clean = value.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
                if (clean.length < 3) return "Username must be at least 3 letters, numbers, or underscores."
                val taken = takenHandlesExcluding(current.id)
                if (clean != current.handle.lowercase() && clean in taken) {
                    val suggestions = generateUsernameSuggestions(clean, taken, maxSuggestions = 3)
                    return if (suggestions.isNotEmpty()) {
                        "@$clean is already taken. Try ${suggestions.joinToString(", ") { "@$it" }}."
                    } else {
                        "@$clean is already taken. Please choose another username."
                    }
                }
                current.copy(handle = clean)
            }
            EditProfileField.BIO -> {
                val clean = value.trim()
                if (countWords(clean) > MAX_BIO_WORDS) {
                    return "Bio cannot exceed $MAX_BIO_WORDS words."
                }
                current.copy(bio = clean)
            }
            EditProfileField.EMAIL -> {
                val clean = value.trim()
                if (clean.isNotBlank() && !Patterns.EMAIL_ADDRESS.matcher(clean).matches()) {
                    return "Please enter a valid email address."
                }
                current.copy(email = clean.ifBlank { null })
            }
            EditProfileField.WEBSITE -> {
                current.copy(website = value.trim().ifBlank { null })
            }
        }
        applyUserUpdate(updated)
        showSnackbar("${field.title} updated")

        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.upsertProfile(updated)
                if (field == EditProfileField.EMAIL && updated.email != current.email) {
                    remote.updateAccountContact(email = updated.email, phoneE164 = null)
                }
            }
        }
        return null
    }

    fun updateProfileDetails(
        displayName: String,
        handle: String,
        bio: String,
        website: String,
        email: String,
        phone: String
    ) {
        val current = _uiState.value.currentUser ?: return
        val cleanName = displayName.trim().ifBlank { current.displayName }
        val cleanHandle = handle.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
            .ifBlank { current.handle }
        val cleanBio = bio.trim()
        if (countWords(cleanBio) > MAX_BIO_WORDS) {
            showSnackbar("Bio cannot exceed $MAX_BIO_WORDS words.")
            return
        }
        val cleanEmail = email.trim().ifBlank { null }
        val cleanPhoneRaw = phone.trim().replace(" ", "").replace("-", "")
        val cleanPhone = if (cleanPhoneRaw.isBlank()) null
        else if (cleanPhoneRaw.startsWith("+")) cleanPhoneRaw else "+$cleanPhoneRaw"

        if (cleanEmail != null && !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            showSnackbar("Please enter a valid email address.")
            return
        }
        if (cleanPhone != null && !Regex("^\\+[1-9]\\d{7,14}$").matches(cleanPhone)) {
            showSnackbar("Enter phone number with country code (e.g. +14155550123).")
            return
        }

        val phoneChanged = cleanPhone != current.phoneE164
        val updatedUser = current.copy(
            displayName = cleanName,
            handle = cleanHandle,
            bio = cleanBio,
            website = website.trim().ifBlank { null },
            email = cleanEmail,
            phoneE164 = cleanPhone,
            phoneVerified = if (phoneChanged) false else current.phoneVerified
        )
        applyUserUpdate(updatedUser)
        showSnackbar("Profile updated")
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.upsertProfile(updatedUser)
                if (cleanEmail != current.email || phoneChanged) {
                    remote.updateAccountContact(
                        email = if (cleanEmail != current.email) cleanEmail else null,
                        phoneE164 = if (phoneChanged) cleanPhone else null
                    )
                }
            }
        }
    }

    private data class SavedMediaFile(val path: String, val contentType: String)

    fun updateProfileAvatar(uri: Uri?) {
        val current = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            if (uri == null) {
                prefsStore.setProfileAvatarUri(null)
                savedAvatarUri = null
                val updated = current.copy(avatarUriString = null)
                applyUserUpdate(updated)
                showSnackbar("Profile picture removed")
                if (ServiceConfig.isSupabaseConfigured) remote.upsertProfile(updated)
                return@launch
            }
            val saved = copyPickedImageToInternal(uri, prefix = "avatar", maxDimension = 640)
            if (saved == null) {
                showSnackbar("Could not open that photo. Please try another image.")
                return@launch
            }
            val fileUri = Uri.fromFile(File(saved.path)).toString()
            prefsStore.setProfileAvatarUri(fileUri)
            savedAvatarUri = fileUri
            val localUpdated = current.copy(avatarUriString = fileUri)
            applyUserUpdate(localUpdated)
            showSnackbar("Profile picture updated")

            if (ServiceConfig.isSupabaseConfigured) {
                val bytes = withContext(Dispatchers.IO) { runCatching { File(saved.path).readBytes() }.getOrNull() }
                if (bytes != null) {
                    remote.uploadProfileImage("avatars", bytes, saved.contentType).onSuccess { remoteUrl ->
                        val remoteUpdated = (_uiState.value.currentUser ?: localUpdated).copy(avatarUriString = remoteUrl)
                        applyUserUpdate(remoteUpdated)
                        remote.upsertProfile(remoteUpdated)
                    }
                }
            }
        }
    }

    fun updateProfileBanner(uri: Uri?) {
        val current = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            if (uri == null) {
                prefsStore.setProfileBannerUri(null)
                savedBannerUri = null
                val updated = current.copy(bannerUriString = null)
                applyUserUpdate(updated)
                showSnackbar("Profile background removed")
                if (ServiceConfig.isSupabaseConfigured) remote.upsertProfile(updated)
                return@launch
            }
            val saved = copyPickedImageToInternal(uri, prefix = "banner", maxDimension = 1440)
            if (saved == null) {
                showSnackbar("Could not open that photo. Please try another image.")
                return@launch
            }
            val fileUri = Uri.fromFile(File(saved.path)).toString()
            prefsStore.setProfileBannerUri(fileUri)
            savedBannerUri = fileUri
            val localUpdated = current.copy(bannerUriString = fileUri)
            applyUserUpdate(localUpdated)
            showSnackbar("Profile background updated")

            if (ServiceConfig.isSupabaseConfigured) {
                val bytes = withContext(Dispatchers.IO) { runCatching { File(saved.path).readBytes() }.getOrNull() }
                if (bytes != null) {
                    remote.uploadProfileImage("banners", bytes, saved.contentType).onSuccess { remoteUrl ->
                        val remoteUpdated = (_uiState.value.currentUser ?: localUpdated).copy(bannerUriString = remoteUrl)
                        applyUserUpdate(remoteUpdated)
                        remote.upsertProfile(remoteUpdated)
                    }
                }
            }
        }
    }

    /**
     * Multi-stage image copy/decode pipeline for Android Photo Picker URIs:
     * 1) ImageDecoder on API 28+ (handles HEIC, HEIF, WebP, EXIF rotation, cloud URIs)
     * 2) BitmapFactory with safe downsampling
     * 3) Raw stream byte copy fallback so unusual gallery formats never fail
     */
    private suspend fun copyPickedImageToInternal(
        uri: Uri,
        prefix: String,
        maxDimension: Int
    ): SavedMediaFile? = withContext(Dispatchers.IO) {
        val context = getApplication<Application>()
        val resolver = context.contentResolver
        val dir = File(context.filesDir, "profile_media").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("${prefix}_") }?.forEach { it.delete() }

        // Stage 1: ImageDecoder (API 28+)
        val bitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = maxOf(w, h)
                    if (longest > maxDimension && longest > 0) {
                        val ratio = maxDimension.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(1),
                            (h * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        } else null

        // Stage 2: BitmapFactory fallback
        val decoded = bitmap ?: runCatching {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest > 0) {
                while (longest / sample > maxDimension * 2) sample *= 2
            }
            val raw = BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return@runCatching null
            if (maxOf(raw.width, raw.height) > maxDimension) {
                val ratio = maxDimension.toFloat() / maxOf(raw.width, raw.height).toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * ratio).toInt().coerceAtLeast(1),
                    (raw.height * ratio).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== raw) raw.recycle() }
            } else raw
        }.getOrNull()

        if (decoded != null) {
            return@withContext runCatching {
                val dest = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
                val outBytes = ByteArrayOutputStream().use { bos ->
                    decoded.compress(Bitmap.CompressFormat.JPEG, 86, bos)
                    bos.toByteArray()
                }
                decoded.recycle()
                FileOutputStream(dest).use { it.write(outBytes) }
                SavedMediaFile(dest.absolutePath, "image/jpeg")
            }.getOrNull()
        }

        // Stage 3: Raw copy fallback for unusual URIs/codecs
        runCatching {
            val rawMime = resolver.getType(uri).orEmpty()
            val (ext, contentType) = when {
                rawMime.contains("png") -> "png" to "image/png"
                rawMime.contains("webp") -> "webp" to "image/webp"
                else -> "jpg" to "image/jpeg"
            }
            val dest = File(dir, "${prefix}_${System.currentTimeMillis()}.$ext")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            if (dest.length() == 0L) null else SavedMediaFile(dest.absolutePath, contentType)
        }.getOrNull()
    }

    private suspend fun copyPickedVideoToInternal(uri: Uri): SavedMediaFile? = withContext(Dispatchers.IO) {
        val context = getApplication<Application>()
        val resolver = context.contentResolver
        val dir = File(context.filesDir, "video_uploads").apply { mkdirs() }
        val rawMime = resolver.getType(uri)?.takeIf { it.startsWith("video/", ignoreCase = true) } ?: "video/mp4"
        val ext = when {
            rawMime.contains("quicktime", ignoreCase = true) -> "mov"
            rawMime.contains("webm", ignoreCase = true) -> "webm"
            rawMime.contains("3gpp", ignoreCase = true) -> "3gp"
            rawMime.contains("matroska", ignoreCase = true) -> "mkv"
            else -> "mp4"
        }
        val maxBytes = 50L * 1024L * 1024L
        val dest = File(dir, "video_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
        runCatching {
            var total = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) {
                            dest.delete()
                            return@runCatching null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@runCatching null
            if (total == 0L) {
                dest.delete()
                null
            } else {
                SavedMediaFile(dest.absolutePath, rawMime)
            }
        }.onFailure { dest.delete() }.getOrNull()
    }

    fun removeVerificationStatus() {
        val current = _uiState.value.currentUser ?: return
        val updatedUser = current.copy(isVerified = false, phoneVerified = false)
        applyUserUpdate(updatedUser)
        showSnackbar("Verification status removed")
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.upsertProfile(updatedUser)
            }
        }
    }

    fun markAllActivityRead() {
        _uiState.update { state ->
            state.copy(activityItems = state.activityItems.map { it.copy(isUnread = false) })
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun updatePrivacy(transform: (PrivacySettings) -> PrivacySettings) {
        val base = _uiState.value.currentUser?.privacy ?: PrivacySettings()
        val updated = transform(base)
        viewModelScope.launch {
            prefsStore.updatePrivacy(updated)
            val user = _uiState.value.currentUser
            if (user != null) {
                val updatedUser = user.copy(privacy = updated)
                applyUserUpdate(updatedUser)
                _uiState.update { state ->
                    state.copy(
                        posts = state.posts.map { post ->
                            if (post.authorId == user.id) {
                                post.copy(authorLikesVisibility = updated.likesVisibility)
                            } else post
                        },
                        snackbarMessage = "Privacy preference saved"
                    )
                }
                if (ServiceConfig.isSupabaseConfigured) {
                    remote.upsertProfile(updatedUser)
                }
            } else {
                showSnackbar("Privacy preference saved")
            }
        }
    }

    private fun currentDateLabel(): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
}
