package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityItem
import com.example.data.model.ActivityType
import com.example.data.model.AppearanceMode
import com.example.data.model.AuthPromptState
import com.example.data.model.AuthProvider
import com.example.data.model.AuthSheetTab
import com.example.data.model.BlockedUserEntry
import com.example.data.model.FeedTab
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.model.PollData
import com.example.data.model.PrivacySettings
import com.example.data.model.QuotedPost
import com.example.data.model.ReplyScope
import com.example.data.model.ReportEntry
import com.example.data.model.ReportReason
import com.example.data.model.ReportStatus
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityScope
import com.example.data.preferences.FlexPreferencesStore
import com.example.data.remote.FlexRemoteClient
import com.example.data.remote.ServiceConfig
import com.example.data.repository.FlexStarterData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class FlexViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsStore = FlexPreferencesStore(application)
    private val remote = FlexRemoteClient()

    private val _uiState = MutableStateFlow(
        FlexUiState(
            profiles = FlexStarterData.profiles,
            posts = FlexStarterData.posts,
            followingUserIds = setOf("u_maya", "u_devon"),
            activityItems = FlexStarterData.activityItems,
            trendingTopics = FlexStarterData.trendingTopics,
            isSupabaseConfigured = ServiceConfig.isSupabaseConfigured,
            isTwilioConfigured = ServiceConfig.isTwilioConfigured,
            isMailchimpConfigured = ServiceConfig.isMailchimpConfigured
        )
    )
    val uiState: StateFlow<FlexUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            prefsStore.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            prefsStore.privacyFlow.collect { privacy ->
                _uiState.update { state ->
                    state.copy(
                        currentUser = state.currentUser?.copy(privacy = privacy)
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Auth Gate & Providers (Google, Email, Phone via Twilio)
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
        _uiState.update { it.copy(authPrompt = AuthPromptState(isVisible = false)) }
    }

    fun clearAuthFeedback() {
        _uiState.update {
            it.copy(authPrompt = it.authPrompt.copy(errorMessage = null, statusMessage = null))
        }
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
                remote.signInWithEmail(cleanEmail, password).fold(
                    onSuccess = { session ->
                        completeSignIn(
                            userId = session.userId,
                            displayName = cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() },
                            handle = cleanEmail.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_]"), ""),
                            email = session.email ?: cleanEmail,
                            phoneE164 = null,
                            phoneVerified = false,
                            provider = AuthProvider.EMAIL
                        )
                    },
                    onFailure = { setAuthError(it.message ?: "Unable to sign in.") }
                )
            } else {
                val baseName = cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
                val handle = cleanEmail.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "flexuser" }
                completeSignIn(
                    userId = "local_${handle}",
                    displayName = baseName,
                    handle = handle,
                    email = cleanEmail,
                    phoneE164 = null,
                    phoneVerified = false,
                    provider = AuthProvider.EMAIL
                )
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
            if (ServiceConfig.isSupabaseConfigured) {
                remote.signUpWithEmail(cleanEmail, password, cleanName).fold(
                    onSuccess = { session ->
                        completeSignIn(
                            userId = session.userId,
                            displayName = cleanName,
                            handle = cleanHandle,
                            email = session.email ?: cleanEmail,
                            phoneE164 = null,
                            phoneVerified = false,
                            provider = AuthProvider.EMAIL
                        )
                    },
                    onFailure = { setAuthError(it.message ?: "Could not create account.") }
                )
            } else {
                completeSignIn(
                    userId = "local_${cleanHandle}",
                    displayName = cleanName,
                    handle = cleanHandle,
                    email = cleanEmail,
                    phoneE164 = null,
                    phoneVerified = false,
                    provider = AuthProvider.EMAIL
                )
            }
        }
    }

    fun signInWithGoogleToken(idToken: String?, fallbackName: String = "Flex Creator", fallbackEmail: String = "creator@flex.app") {
        viewModelScope.launch {
            setAuthLoading(true)
            if (ServiceConfig.isSupabaseConfigured && !idToken.isNullOrBlank()) {
                remote.signInWithGoogleIdToken(idToken).fold(
                    onSuccess = { session ->
                        val name = session.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() } ?: fallbackName
                        val handle = name.lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "flexgoogle" }
                        completeSignIn(
                            userId = session.userId,
                            displayName = name,
                            handle = handle,
                            email = session.email,
                            phoneE164 = null,
                            phoneVerified = false,
                            provider = AuthProvider.GOOGLE
                        )
                    },
                    onFailure = { setAuthError(it.message ?: "Google sign in failed.") }
                )
            } else {
                val handle = fallbackEmail.substringBefore("@").lowercase().replace(Regex("[^a-z0-9_]"), "").ifBlank { "flexgoogle" }
                completeSignIn(
                    userId = "local_google_$handle",
                    displayName = fallbackName,
                    handle = handle,
                    email = fallbackEmail,
                    phoneE164 = null,
                    phoneVerified = false,
                    provider = AuthProvider.GOOGLE
                )
            }
        }
    }

    fun sendTwilioCode(phoneInput: String) {
        val cleaned = phoneInput.trim().replace(" ", "").replace("-", "")
        val e164 = if (cleaned.startsWith("+")) cleaned else "+$cleaned"
        if (!Regex("^\\+[1-9]\\d{7,14}$").matches(e164)) {
            setAuthError("Enter a valid phone number with country code (e.g. +14155550123).")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            if (ServiceConfig.isTwilioConfigured) {
                remote.sendTwilioOtp(e164).fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(
                                authPrompt = it.authPrompt.copy(
                                    isLoading = false,
                                    pendingOtpPhone = e164,
                                    otpSent = true,
                                    errorMessage = null,
                                    statusMessage = "6-digit Twilio verification code sent to $e164."
                                )
                            )
                        }
                    },
                    onFailure = { setAuthError(it.message ?: "Unable to send SMS code.") }
                )
            } else {
                _uiState.update {
                    it.copy(
                        authPrompt = it.authPrompt.copy(
                            isLoading = false,
                            pendingOtpPhone = e164,
                            otpSent = true,
                            errorMessage = null,
                            statusMessage = "Preview mode: enter any 6-digit code to verify (connect Twilio Edge Function in Secrets for live SMS)."
                        )
                    )
                }
            }
        }
    }

    fun verifyTwilioCode(codeInput: String) {
        val phone = _uiState.value.authPrompt.pendingOtpPhone ?: return
        val code = codeInput.trim()
        if (!Regex("^\\d{6}$").matches(code)) {
            setAuthError("Enter the 6-digit verification code.")
            return
        }
        viewModelScope.launch {
            setAuthLoading(true)
            val approved = if (ServiceConfig.isTwilioConfigured) {
                remote.checkTwilioOtp(phone, code).getOrDefault(false)
            } else {
                true
            }
            if (!approved) {
                setAuthError("Invalid or expired verification code. Please try again.")
                return@launch
            }
            val existing = _uiState.value.currentUser
            if (existing != null) {
                _uiState.update {
                    it.copy(
                        currentUser = existing.copy(phoneVerified = true, phoneE164 = phone),
                        authPrompt = AuthPromptState(isVisible = false),
                        snackbarMessage = "Phone number verified with Twilio"
                    )
                }
            } else {
                val suffix = phone.takeLast(4)
                completeSignIn(
                    userId = "local_phone_$suffix",
                    displayName = "Flex Member",
                    handle = "flex_$suffix",
                    email = null,
                    phoneE164 = phone,
                    phoneVerified = true,
                    provider = AuthProvider.PHONE_TWILIO
                )
            }
        }
    }

    fun resetPhoneStep() {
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

    fun signOut() {
        remote.signOut()
        _uiState.update {
            it.copy(
                currentUser = null,
                snackbarMessage = "Signed out of Flex"
            )
        }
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
        val initials = displayName.split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifBlank { "FX" }
        val profile = UserProfile(
            id = userId,
            handle = handle,
            displayName = displayName,
            bio = "New on Flex. Sharing ideas, threads, and moments.",
            avatarInitials = initials,
            avatarColorIndex = 0,
            isVerified = phoneVerified,
            phoneVerified = phoneVerified,
            phoneE164 = phoneE164,
            email = email,
            followersCount = 0,
            followingCount = _uiState.value.followingUserIds.size,
            authProvider = provider
        )
        _uiState.update { state ->
            state.copy(
                currentUser = profile,
                profiles = if (state.profiles.any { it.id == userId }) state.profiles else listOf(profile) + state.profiles,
                authPrompt = AuthPromptState(isVisible = false),
                snackbarMessage = "Welcome to Flex, $displayName"
            )
        }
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
        _uiState.update { it.copy(selectedFeedTab = tab) }
    }

    fun selectTopicFilter(topic: String) {
        _uiState.update { it.copy(selectedTopicFilter = topic) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    /**
     * Strict rule requested by user:
     * Every account can like a post AT MOST ONCE (even on their own post).
     * Tapping again toggles your single like off (0 <-> 1).
     */
    fun toggleLike(post: FlexPost) {
        if (!requireAuth("Sign in to like posts on Flex.")) return
        val currentlyLiked = _uiState.value.likedPostIds.contains(post.id)
        val nextLiked = !currentlyLiked
        _uiState.update { state ->
            val updatedLikes = if (nextLiked) state.likedPostIds + post.id else state.likedPostIds - post.id
            val updatedActivity = if (nextLiked && post.authorId != state.currentUser?.id) {
                state.activityItems
            } else {
                state.activityItems
            }
            state.copy(
                likedPostIds = updatedLikes,
                activityItems = updatedActivity
            )
        }
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.toggleLike(post.id, nextLiked)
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
                } else {
                    post
                }
            }
            state.copy(posts = updatedPosts)
        }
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

        _uiState.update { state ->
            state.copy(
                posts = newPosts + state.posts,
                quoteTargetPost = null,
                snackbarMessage = if (cleanParts.size > 1) "Thread (${cleanParts.size} parts) posted!" else "Posted to Flex!"
            )
        }
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                newPosts.forEach { p -> remote.insertPost(p.content, p.topic, p.parentPostId) }
            }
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
        val reply = FlexPost(
            id = "r_${UUID.randomUUID().toString().take(8)}",
            authorId = user.id,
            authorName = user.displayName,
            authorHandle = user.handle,
            authorAvatarRes = user.avatarRes,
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
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.insertPost(clean, parentPost.topic, parentPost.id)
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
    }

    fun openQuoteComposer(post: FlexPost) {
        if (!requireAuth("Sign in to quote posts.")) return
        _uiState.update { it.copy(quoteTargetPost = post) }
    }

    fun clearQuoteTarget() {
        _uiState.update { it.copy(quoteTargetPost = null) }
    }

    fun sharePost(post: FlexPost) {
        val context = getApplication<Application>()
        val shareText = "${post.authorName} (@${post.authorHandle}) on Flex:\n\n${post.content}"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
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
        _uiState.update { state ->
            val already = targetUserId in state.followingUserIds
            val next = if (already) state.followingUserIds - targetUserId else state.followingUserIds + targetUserId
            state.copy(
                followingUserIds = next,
                currentUser = state.currentUser?.copy(followingCount = next.size),
                snackbarMessage = if (already) "Unfollowed account" else "Following account"
            )
        }
    }

    /**
     * Strict rule requested by user:
     * A user can be blocked only ONCE (duplicate blocks prevented).
     */
    fun blockUser(userId: String, handle: String, displayName: String, reason: String? = null) {
        if (!requireAuth("Sign in to manage your block list.")) return
        if (userId == _uiState.value.currentUser?.id) {
            showSnackbar("You cannot block your own account.")
            return
        }
        val alreadyBlocked = _uiState.value.blockedUsers.any { it.userId == userId }
        if (alreadyBlocked) {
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
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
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
        val duplicate = _uiState.value.reports.any { it.targetPostId == post.id }
        if (duplicate) {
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
        viewModelScope.launch {
            if (ServiceConfig.isSupabaseConfigured) {
                remote.insertReport(post.authorId, post.id, reason.label, details.trim())
            }
        }
    }

    // -------------------------------------------------------------------------
    // Settings, Privacy, Appearance & Mailchimp
    // -------------------------------------------------------------------------

    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch {
            prefsStore.setAppearanceMode(mode)
        }
    }

    fun setCompactDensity(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setCompactDensity(enabled)
        }
    }

    fun setAutoPlayMedia(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAutoPlayMedia(enabled)
        }
    }

    fun setMailchimpOptIn(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setMailchimpOptedIn(enabled)
            val user = _uiState.value.currentUser
            if (user?.email != null && ServiceConfig.isMailchimpConfigured) {
                remote.syncMailchimpPreference(user.email, user.displayName, enabled)
            }
            showSnackbar(
                if (enabled) "Subscribed to Flex email updates (Mailchimp)"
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

    fun updateProfileDetails(displayName: String, bio: String, website: String) {
        val current = _uiState.value.currentUser ?: return
        val cleanName = displayName.trim().ifBlank { current.displayName }
        _uiState.update { state ->
            val updatedUser = current.copy(
                displayName = cleanName,
                bio = bio.trim(),
                website = website.trim().ifBlank { null }
            )
            state.copy(
                currentUser = updatedUser,
                profiles = state.profiles.map { if (it.id == current.id) updatedUser else it },
                posts = state.posts.map { if (it.authorId == current.id) it.copy(authorName = cleanName) else it },
                snackbarMessage = "Profile updated"
            )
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
            _uiState.update { state ->
                val user = state.currentUser
                state.copy(
                    currentUser = user?.copy(privacy = updated),
                    posts = if (user != null) {
                        state.posts.map { post ->
                            if (post.authorId == user.id) {
                                post.copy(authorLikesVisibility = updated.likesVisibility)
                            } else {
                                post
                            }
                        }
                    } else {
                        state.posts
                    },
                    snackbarMessage = "Privacy preference saved"
                )
            }
        }
    }

    private fun currentDateLabel(): String =
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date())
}
