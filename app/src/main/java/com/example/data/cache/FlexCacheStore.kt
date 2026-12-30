package com.example.data.cache

import android.content.Context
import com.example.data.model.AuthProvider
import com.example.data.model.BlockedUserEntry
import com.example.data.model.CustomFeedTab
import com.example.data.model.EditedPhotoItem
import com.example.data.model.FlexPost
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
import com.example.data.model.VisibilityScope
import com.example.data.remote.SupabaseSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight, atomic JSON disk cache for offline-first resilience.
 * Persists session, profiles (keyed by userId so logout/login restores photos,
 * bio, username, and phone), authored/fetched posts, likes, reposts, bookmarks,
 * follows, blocks, and reports.
 */
class FlexCacheStore(context: Context) {
    private val cacheDir = File(context.filesDir, "flex_cache").apply { mkdirs() }
    private val sessionFile = File(cacheDir, "session.json")
    private val profilesFile = File(cacheDir, "profiles.json")
    private val postsFile = File(cacheDir, "posts.json")
    private val engagementFile = File(cacheDir, "engagement.json")
    private val customTabsFile = File(cacheDir, "custom_tabs.json")
    private val storiesFile = File(cacheDir, "stories.json")

    data class CachedEngagement(
        val likedPostIds: Set<String> = emptySet(),
        val repostedPostIds: Set<String> = emptySet(),
        val bookmarkedPostIds: Set<String> = emptySet(),
        val followingUserIds: Set<String> = emptySet(),
        val blockedUsers: List<BlockedUserEntry> = emptyList(),
        val reports: List<ReportEntry> = emptyList()
    )

    suspend fun saveSession(session: SupabaseSession?) = withContext(Dispatchers.IO) {
        runCatching {
            if (session == null) {
                sessionFile.delete()
                return@runCatching
            }
            val obj = JSONObject()
                .put("accessToken", session.accessToken)
                .put("userId", session.userId)
                .put("email", session.email ?: JSONObject.NULL)
                .put("displayName", session.displayName ?: JSONObject.NULL)
                .put("phone", session.phone ?: JSONObject.NULL)
                .put("phoneVerified", session.phoneVerified)
                .put("provider", session.provider ?: JSONObject.NULL)
            writeAtomically(sessionFile, obj.toString())
        }
    }

    suspend fun loadSession(): SupabaseSession? = withContext(Dispatchers.IO) {
        runCatching {
            if (!sessionFile.exists()) return@runCatching null
            val obj = JSONObject(sessionFile.readText())
            val token = obj.optString("accessToken")
            val userId = obj.optString("userId")
            if (token.isBlank() || userId.isBlank()) return@runCatching null
            SupabaseSession(
                accessToken = token,
                userId = userId,
                email = obj.optString("email").takeIf { it.isNotBlank() && it != "null" },
                displayName = obj.optString("displayName").takeIf { it.isNotBlank() && it != "null" },
                phone = obj.optString("phone").takeIf { it.isNotBlank() && it != "null" },
                phoneVerified = obj.optBoolean("phoneVerified", false),
                provider = obj.optString("provider").takeIf { it.isNotBlank() && it != "null" }
            )
        }.getOrNull()
    }

    suspend fun saveProfiles(profiles: List<UserProfile>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            profiles.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("handle", p.handle)
                        .put("displayName", p.displayName)
                        .put("bio", p.bio)
                        .put("avatarUriString", p.avatarUriString ?: JSONObject.NULL)
                        .put("bannerUriString", p.bannerUriString ?: JSONObject.NULL)
                        .put("avatarInitials", p.avatarInitials)
                        .put("avatarColorIndex", p.avatarColorIndex)
                        .put("isVerified", p.isVerified)
                        .put("phoneVerified", p.phoneVerified)
                        .put("phoneE164", p.phoneE164 ?: JSONObject.NULL)
                        .put("email", p.email ?: JSONObject.NULL)
                        .put("website", p.website ?: JSONObject.NULL)
                        .put("followersCount", p.followersCount)
                        .put("followingCount", p.followingCount)
                        .put("authProvider", p.authProvider.name)
                        .put("followingVisibility", p.privacy.followingVisibility.name)
                        .put("followersVisibility", p.privacy.followersVisibility.name)
                        .put("likesVisibility", p.privacy.likesVisibility.name)
                        .put("replyVisibility", p.privacy.replyVisibility.name)
                        .put("isPrivateProfile", p.privacy.isPrivateProfile)
                        .put("socialLinks", JSONObject().apply {
                            p.socialLinks.forEach { (k, v) -> if (v.isNotBlank()) put(k.name, v) }
                        })
                )
            }
            writeAtomically(profilesFile, arr.toString())
        }
    }

    suspend fun loadProfiles(): List<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!profilesFile.exists()) return@runCatching emptyList()
            val arr = JSONArray(profilesFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        UserProfile(
                            id = id,
                            handle = o.optString("handle", "flex"),
                            displayName = o.optString("displayName", "Flex Member"),
                            bio = o.optString("bio", ""),
                            avatarUriString = o.optString("avatarUriString").takeIf { it.isNotBlank() && it != "null" },
                            bannerUriString = o.optString("bannerUriString").takeIf { it.isNotBlank() && it != "null" },
                            avatarInitials = o.optString("avatarInitials", "FX"),
                            avatarColorIndex = o.optInt("avatarColorIndex", 0),
                            isVerified = o.optBoolean("isVerified", false),
                            phoneVerified = o.optBoolean("phoneVerified", false),
                            phoneE164 = o.optString("phoneE164").takeIf { it.isNotBlank() && it != "null" },
                            email = o.optString("email").takeIf { it.isNotBlank() && it != "null" },
                            website = o.optString("website").takeIf { it.isNotBlank() && it != "null" },
                            followersCount = o.optInt("followersCount", 0),
                            followingCount = o.optInt("followingCount", 0),
                            privacy = PrivacySettings(
                                followingVisibility = enumOrDefault(o.optString("followingVisibility"), VisibilityScope.EVERYONE),
                                followersVisibility = enumOrDefault(o.optString("followersVisibility"), VisibilityScope.EVERYONE),
                                likesVisibility = enumOrDefault(o.optString("likesVisibility"), VisibilityScope.EVERYONE),
                                replyVisibility = enumOrDefault(o.optString("replyVisibility"), ReplyScope.EVERYONE),
                                isPrivateProfile = o.optBoolean("isPrivateProfile", false)
                            ),
                            authProvider = enumOrDefault(o.optString("authProvider"), AuthProvider.EMAIL),
                            socialLinks = buildMap {
                                val sObj = o.optJSONObject("socialLinks")
                                if (sObj != null) {
                                    SocialPlatform.entries.forEach { platform ->
                                        val v = sObj.optString(platform.name)
                                        if (v.isNotBlank() && v != "null") put(platform, v)
                                    }
                                }
                            }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePosts(posts: List<FlexPost>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            posts.take(300).forEach { p ->
                val obj = JSONObject()
                    .put("id", p.id)
                    .put("authorId", p.authorId)
                    .put("authorName", p.authorName)
                    .put("authorHandle", p.authorHandle)
                    .put("authorAvatarUriString", p.authorAvatarUriString ?: JSONObject.NULL)
                    .put("authorInitials", p.authorInitials)
                    .put("authorColorIndex", p.authorColorIndex)
                    .put("authorVerified", p.authorVerified)
                    .put("parentPostId", p.parentPostId ?: JSONObject.NULL)
                    .put("content", p.content)
                    .put("timestampLabel", p.timestampLabel)
                    .put("createdAtMillis", p.createdAtMillis)
                    .put("topic", p.topic ?: JSONObject.NULL)
                    .put("mediaUriString", p.mediaUriString ?: JSONObject.NULL)
                    .put("mediaUriStrings", JSONArray(p.mediaUriStrings))
                    .put("videoUriString", p.videoUriString ?: JSONObject.NULL)
                    .put("videoDurationSeconds", p.videoDurationSeconds)
                    .put("mediaType", p.mediaType ?: JSONObject.NULL)
                    .put("song", p.song ?: JSONObject.NULL)
                    .put("baseLikesCount", p.baseLikesCount)
                    .put("baseRepostsCount", p.baseRepostsCount)
                    .put("baseRepliesCount", p.baseRepliesCount)
                    .put("threadPosition", p.threadPosition ?: JSONObject.NULL)
                    .put("threadTotal", p.threadTotal ?: JSONObject.NULL)
                    .put("authorLikesVisibility", p.authorLikesVisibility.name)
                    .put("postPrivacy", p.postPrivacy.name)
                    .put("allowCollaboration", p.allowCollaboration)
                    .put("collaboratorHandle", p.collaboratorHandle ?: JSONObject.NULL)
                    .put("allowAds", p.allowAds)
                    .put("paidPartnership", p.paidPartnership)
                    .put("repostedByFriendId", p.repostedByFriendId ?: JSONObject.NULL)
                    .put("repostedByFriendName", p.repostedByFriendName ?: JSONObject.NULL)
                if (p.editedPhotos.isNotEmpty()) {
                    val editedArr = JSONArray()
                    p.editedPhotos.forEach { ep ->
                        editedArr.put(
                            JSONObject()
                                .put("id", ep.id)
                                .put("uriString", ep.uriString)
                                .put("filterName", ep.filterName)
                                .put("overlayText", ep.overlayText)
                                .put("textColorIndex", ep.textColorIndex)
                                .put("stickers", JSONArray(ep.stickers))
                                .put("gifBadge", ep.gifBadge ?: JSONObject.NULL)
                                .put("rotationDegrees", ep.rotationDegrees)
                        )
                    }
                    obj.put("editedPhotos", editedArr)
                }
                p.quotedPost?.let { q ->
                    obj.put(
                        "quotedPost",
                        JSONObject()
                            .put("id", q.id)
                            .put("authorName", q.authorName)
                            .put("authorHandle", q.authorHandle)
                            .put("authorVerified", q.authorVerified)
                            .put("content", q.content)
                            .put("timestampLabel", q.timestampLabel)
                    )
                }
                p.poll?.let { poll ->
                    obj.put(
                        "poll",
                        JSONObject()
                            .put("question", poll.question)
                            .put("options", JSONArray(poll.options))
                            .put("voteCounts", JSONArray(poll.voteCounts))
                            .put("userVotedIndex", poll.userVotedIndex ?: JSONObject.NULL)
                    )
                }
                arr.put(obj)
            }
            writeAtomically(postsFile, arr.toString())
        }
    }

    suspend fun loadPosts(): List<FlexPost> = withContext(Dispatchers.IO) {
        runCatching {
            if (!postsFile.exists()) return@runCatching emptyList()
            val arr = JSONArray(postsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    val quoted = o.optJSONObject("quotedPost")?.let { q ->
                        QuotedPost(
                            id = q.optString("id"),
                            authorName = q.optString("authorName"),
                            authorHandle = q.optString("authorHandle"),
                            authorVerified = q.optBoolean("authorVerified", false),
                            content = q.optString("content"),
                            timestampLabel = q.optString("timestampLabel", "")
                        )
                    }
                    val poll = o.optJSONObject("poll")?.let { pl ->
                        val optsArr = pl.optJSONArray("options") ?: JSONArray()
                        val votesArr = pl.optJSONArray("voteCounts") ?: JSONArray()
                        PollData(
                            question = pl.optString("question"),
                            options = List(optsArr.length()) { idx -> optsArr.optString(idx) },
                            voteCounts = List(votesArr.length()) { idx -> votesArr.optInt(idx, 0) },
                            userVotedIndex = if (pl.isNull("userVotedIndex")) null else pl.optInt("userVotedIndex")
                        )
                    }
                    add(
                        FlexPost(
                            id = id,
                            authorId = o.optString("authorId"),
                            authorName = o.optString("authorName"),
                            authorHandle = o.optString("authorHandle"),
                            authorAvatarUriString = o.optString("authorAvatarUriString").takeIf { it.isNotBlank() && it != "null" },
                            authorInitials = o.optString("authorInitials", "FX"),
                            authorColorIndex = o.optInt("authorColorIndex", 0),
                            authorVerified = o.optBoolean("authorVerified", false),
                            parentPostId = o.optString("parentPostId").takeIf { it.isNotBlank() && it != "null" },
                            content = o.optString("content"),
                            timestampLabel = o.optString("timestampLabel", ""),
                            createdAtMillis = o.optLong("createdAtMillis", 0L),
                            topic = o.optString("topic").takeIf { it.isNotBlank() && it != "null" },
                            mediaUriString = o.optString("mediaUriString").takeIf { it.isNotBlank() && it != "null" },
                            mediaUriStrings = readStringList(o.optJSONArray("mediaUriStrings")),
                            editedPhotos = readEditedPhotos(o.optJSONArray("editedPhotos")),
                            videoUriString = o.optString("videoUriString").takeIf { it.isNotBlank() && it != "null" },
                            videoDurationSeconds = o.optInt("videoDurationSeconds", 0),
                            mediaType = o.optString("mediaType").takeIf { it.isNotBlank() && it != "null" },
                            song = o.optString("song").takeIf { it.isNotBlank() && it != "null" },
                            quotedPost = quoted,
                            poll = poll,
                            baseLikesCount = o.optInt("baseLikesCount", 0),
                            baseRepostsCount = o.optInt("baseRepostsCount", 0),
                            baseRepliesCount = o.optInt("baseRepliesCount", 0),
                            threadPosition = if (o.isNull("threadPosition")) null else o.optInt("threadPosition"),
                            threadTotal = if (o.isNull("threadTotal")) null else o.optInt("threadTotal"),
                            authorLikesVisibility = enumOrDefault(o.optString("authorLikesVisibility"), VisibilityScope.EVERYONE),
                            postPrivacy = enumOrDefault(o.optString("postPrivacy"), VisibilityScope.EVERYONE),
                            allowCollaboration = o.optBoolean("allowCollaboration", false),
                            collaboratorHandle = o.optString("collaboratorHandle").takeIf { it.isNotBlank() && it != "null" },
                            allowAds = o.optBoolean("allowAds", false),
                            paidPartnership = o.optBoolean("paidPartnership", false),
                            repostedByFriendId = o.optString("repostedByFriendId").takeIf { it.isNotBlank() && it != "null" },
                            repostedByFriendName = o.optString("repostedByFriendName").takeIf { it.isNotBlank() && it != "null" }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveEngagement(
        userId: String?,
        likedPostIds: Set<String>,
        repostedPostIds: Set<String>,
        bookmarkedPostIds: Set<String>,
        followingUserIds: Set<String>,
        blockedUsers: List<BlockedUserEntry>,
        reports: List<ReportEntry>
    ) = withContext(Dispatchers.IO) {
        runCatching {
            val file = engagementFileFor(userId)
            val blocksArr = JSONArray().apply {
                blockedUsers.forEach { b ->
                    put(
                        JSONObject()
                            .put("userId", b.userId)
                            .put("handle", b.handle)
                            .put("displayName", b.displayName)
                            .put("blockedAtLabel", b.blockedAtLabel)
                            .put("reason", b.reason ?: JSONObject.NULL)
                    )
                }
            }
            val reportsArr = JSONArray().apply {
                reports.forEach { r ->
                    put(
                        JSONObject()
                            .put("id", r.id)
                            .put("targetPostId", r.targetPostId ?: JSONObject.NULL)
                            .put("targetUserId", r.targetUserId)
                            .put("targetHandle", r.targetHandle)
                            .put("targetPreview", r.targetPreview)
                            .put("reason", r.reason.name)
                            .put("details", r.details)
                            .put("status", r.status.name)
                            .put("createdAtLabel", r.createdAtLabel)
                    )
                }
            }
            val obj = JSONObject()
                .put("likedPostIds", JSONArray(likedPostIds.toList()))
                .put("repostedPostIds", JSONArray(repostedPostIds.toList()))
                .put("bookmarkedPostIds", JSONArray(bookmarkedPostIds.toList()))
                .put("followingUserIds", JSONArray(followingUserIds.toList()))
                .put("blockedUsers", blocksArr)
                .put("reports", reportsArr)
            writeAtomically(file, obj.toString())
        }
    }

    suspend fun loadEngagement(userId: String?): CachedEngagement = withContext(Dispatchers.IO) {
        runCatching {
            val file = engagementFileFor(userId)
            if (!file.exists()) return@runCatching CachedEngagement()
            val obj = JSONObject(file.readText())
            val blocksArr = obj.optJSONArray("blockedUsers") ?: JSONArray()
            val reportsArr = obj.optJSONArray("reports") ?: JSONArray()
            CachedEngagement(
                likedPostIds = readStringSet(obj.optJSONArray("likedPostIds")),
                repostedPostIds = readStringSet(obj.optJSONArray("repostedPostIds")),
                bookmarkedPostIds = readStringSet(obj.optJSONArray("bookmarkedPostIds")),
                followingUserIds = readStringSet(obj.optJSONArray("followingUserIds")),
                blockedUsers = buildList {
                    for (i in 0 until blocksArr.length()) {
                        val b = blocksArr.optJSONObject(i) ?: continue
                        add(
                            BlockedUserEntry(
                                userId = b.optString("userId"),
                                handle = b.optString("handle"),
                                displayName = b.optString("displayName"),
                                blockedAtLabel = b.optString("blockedAtLabel"),
                                reason = b.optString("reason").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    }
                },
                reports = buildList {
                    for (i in 0 until reportsArr.length()) {
                        val r = reportsArr.optJSONObject(i) ?: continue
                        add(
                            ReportEntry(
                                id = r.optString("id"),
                                targetPostId = r.optString("targetPostId").takeIf { it.isNotBlank() && it != "null" },
                                targetUserId = r.optString("targetUserId"),
                                targetHandle = r.optString("targetHandle"),
                                targetPreview = r.optString("targetPreview"),
                                reason = enumOrDefault(r.optString("reason"), ReportReason.SPAM),
                                details = r.optString("details"),
                                status = enumOrDefault(r.optString("status"), ReportStatus.RECEIVED),
                                createdAtLabel = r.optString("createdAtLabel")
                            )
                        )
                    }
                }
            )
        }.getOrDefault(CachedEngagement())
    }

    private fun engagementFileFor(userId: String?): File {
        if (userId.isNullOrBlank()) return engagementFile
        val safe = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(cacheDir, "engagement_$safe.json")
    }

    private fun readStringSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }

    suspend fun saveCustomTabs(tabs: List<CustomFeedTab>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            tabs.filterNot { it.isBuiltIn }.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("label", t.label)
                        .put("topicFilter", t.topicFilter ?: JSONObject.NULL)
                        .put("keywords", JSONArray(t.keywords))
                        .put("isSparkle", t.isSparkle)
                        .put("isAiGenerated", t.isAiGenerated)
                )
            }
            writeAtomically(customTabsFile, arr.toString())
        }
    }

    suspend fun loadCustomTabs(): List<CustomFeedTab> = withContext(Dispatchers.IO) {
        runCatching {
            if (!customTabsFile.exists()) return@runCatching emptyList()
            val arr = JSONArray(customTabsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val label = o.optString("label")
                    if (id.isBlank() || label.isBlank()) continue
                    add(
                        CustomFeedTab(
                            id = id,
                            label = label,
                            topicFilter = o.optString("topicFilter").takeIf { it.isNotBlank() && it != "null" },
                            keywords = readStringList(o.optJSONArray("keywords")),
                            isBuiltIn = false,
                            isSparkle = o.optBoolean("isSparkle", true),
                            isAiGenerated = o.optBoolean("isAiGenerated", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveStories(stories: List<StoryItem>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            stories.take(60).forEach { s ->
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("authorId", s.authorId)
                        .put("authorName", s.authorName)
                        .put("authorHandle", s.authorHandle)
                        .put("authorInitials", s.authorInitials)
                        .put("authorColorIndex", s.authorColorIndex)
                        .put("authorAvatarUriString", s.authorAvatarUriString ?: JSONObject.NULL)
                        .put("caption", s.caption)
                        .put("backgroundColorIndex", s.backgroundColorIndex)
                        .put("mediaUriString", s.mediaUriString ?: JSONObject.NULL)
                        .put("timestampLabel", s.timestampLabel)
                        .put("createdAtMillis", s.createdAtMillis)
                )
            }
            writeAtomically(storiesFile, arr.toString())
        }
    }

    suspend fun loadStories(): List<StoryItem> = withContext(Dispatchers.IO) {
        runCatching {
            if (!storiesFile.exists()) return@runCatching emptyList()
            val arr = JSONArray(storiesFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        StoryItem(
                            id = id,
                            authorId = o.optString("authorId"),
                            authorName = o.optString("authorName"),
                            authorHandle = o.optString("authorHandle"),
                            authorInitials = o.optString("authorInitials", "FX"),
                            authorColorIndex = o.optInt("authorColorIndex", 0),
                            authorAvatarUriString = o.optString("authorAvatarUriString").takeIf { it.isNotBlank() && it != "null" },
                            caption = o.optString("caption"),
                            backgroundColorIndex = o.optInt("backgroundColorIndex", 0),
                            mediaUriString = o.optString("mediaUriString").takeIf { it.isNotBlank() && it != "null" },
                            timestampLabel = o.optString("timestampLabel", "now"),
                            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank() && s != "null") add(s)
            }
        }
    }

    private fun readEditedPhotos(arr: JSONArray?): List<EditedPhotoItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uri = o.optString("uriString")
                if (uri.isBlank()) continue
                add(
                    EditedPhotoItem(
                        id = o.optString("id", "ep_$i"),
                        uriString = uri,
                        filterName = o.optString("filterName", "Original"),
                        overlayText = o.optString("overlayText", ""),
                        textColorIndex = o.optInt("textColorIndex", 0),
                        stickers = readStringList(o.optJSONArray("stickers")),
                        gifBadge = o.optString("gifBadge").takeIf { it.isNotBlank() && it != "null" },
                        rotationDegrees = o.optInt("rotationDegrees", 0)
                    )
                )
            }
        }
    }

    private fun writeAtomically(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        if (raw.isNullOrBlank()) default else runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
}
