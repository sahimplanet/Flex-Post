package com.example.data.repository

import com.example.R
import com.example.data.model.ActivityItem
import com.example.data.model.ActivityType
import com.example.data.model.FlexPost
import com.example.data.model.FriendActivityItem
import com.example.data.model.FriendActivityType
import com.example.data.model.PollData
import com.example.data.model.PrivacySettings
import com.example.data.model.QuotedPost
import com.example.data.model.SocialPlatform
import com.example.data.model.StoryItem
import com.example.data.model.TrendingTopic
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityScope

object FlexStarterData {
    val topics = listOf("All", "Art", "Design", "Tech", "Culture", "Architecture", "Creators")

    val starterConversations = listOf(
        com.example.data.model.Conversation(
            id = "c_maya",
            peerId = "u_maya",
            peerName = "Maya Lin",
            peerHandle = "mayalin",
            peerInitials = "ML",
            peerColorIndex = 0,
            peerVerified = true,
            unreadCount = 1,
            isActive = true,
            lastActiveLabel = "Active",
            messages = listOf(
                com.example.data.model.DirectMessage(
                    id = "m_1",
                    senderId = "u_maya",
                    text = "Hey! Love how clean your Flex feed looks today.",
                    timestampLabel = "14m",
                    isFromMe = false
                ),
                com.example.data.model.DirectMessage(
                    id = "m_2",
                    senderId = "me",
                    text = "Thanks Maya! Testing the new cyan accent and custom topic tabs.",
                    timestampLabel = "12m",
                    isFromMe = true
                ),
                com.example.data.model.DirectMessage(
                    id = "m_3",
                    senderId = "u_maya",
                    text = "Can't wait to share some studio sketches there!",
                    timestampLabel = "9m",
                    isFromMe = false
                )
            )
        ),
        com.example.data.model.Conversation(
            id = "c_devon",
            peerId = "u_devon",
            peerName = "Devon Brooks",
            peerHandle = "devonbuilds",
            peerInitials = "DB",
            peerColorIndex = 1,
            peerVerified = true,
            unreadCount = 0,
            isActive = true,
            lastActiveLabel = "Active",
            messages = listOf(
                com.example.data.model.DirectMessage(
                    id = "m_4",
                    senderId = "u_devon",
                    text = "Phone verification makes signing in super fast.",
                    timestampLabel = "2h",
                    isFromMe = false
                )
            )
        )
    )

    val profiles = listOf(
        UserProfile(
            id = "u_maya",
            handle = "mayalin",
            displayName = "Maya Lin",
            bio = "Product designer & typography nerd. Sharing daily studio notes and calm software ideas.",
            avatarRes = R.drawable.img_avatar_creator_1798365023141,
            avatarInitials = "ML",
            avatarColorIndex = 0,
            isVerified = true,
            phoneVerified = true,
            website = "mayalin.studio",
            followersCount = 14820,
            followingCount = 412,
            privacy = PrivacySettings(
                followingVisibility = VisibilityScope.EVERYONE,
                followersVisibility = VisibilityScope.EVERYONE,
                likesVisibility = VisibilityScope.EVERYONE
            ),
            socialLinks = mapOf(
                SocialPlatform.INSTAGRAM to "@mayalin.studio",
                SocialPlatform.X_TWITTER to "@mayalin",
                SocialPlatform.YOUTUBE to "@mayalindesign"
            ),
            isActive = true,
            lastActiveLabel = "Active"
        ),
        UserProfile(
            id = "u_devon",
            handle = "devonbuilds",
            displayName = "Devon Brooks",
            bio = "Shipping Android & Kotlin tools in public. Obsessed with crisp motion and clean APIs.",
            avatarInitials = "DB",
            avatarColorIndex = 1,
            isVerified = true,
            followersCount = 9340,
            followingCount = 285,
            privacy = PrivacySettings(
                followingVisibility = VisibilityScope.FOLLOWERS,
                followersVisibility = VisibilityScope.EVERYONE,
                likesVisibility = VisibilityScope.EVERYONE
            ),
            socialLinks = mapOf(
                SocialPlatform.GITHUB to "devonbuilds",
                SocialPlatform.X_TWITTER to "@devonbuilds",
                SocialPlatform.LINKEDIN to "devonbrooks"
            ),
            isActive = true,
            lastActiveLabel = "Active"
        ),
        UserProfile(
            id = "u_sora",
            handle = "soraframe",
            displayName = "Sora Takahashi",
            bio = "Architectural photographer chasing blue hour geometry across Tokyo, Zurich, and Lisbon.",
            avatarInitials = "ST",
            avatarColorIndex = 2,
            isVerified = false,
            followersCount = 6120,
            followingCount = 194,
            privacy = PrivacySettings(
                followingVisibility = VisibilityScope.ONLY_ME,
                followersVisibility = VisibilityScope.EVERYONE,
                likesVisibility = VisibilityScope.EVERYONE
            ),
            socialLinks = mapOf(
                SocialPlatform.INSTAGRAM to "@soraframe"
            ),
            isActive = false,
            lastActiveLabel = "2h ago"
        ),
        UserProfile(
            id = "u_elena",
            handle = "elenacooks",
            displayName = "Elena Morales",
            bio = "Editorial writer & creative strategist. Building thoughtful community newsletters.",
            avatarInitials = "EM",
            avatarColorIndex = 3,
            isVerified = true,
            followersCount = 4580,
            followingCount = 530,
            privacy = PrivacySettings(
                followingVisibility = VisibilityScope.EVERYONE,
                followersVisibility = VisibilityScope.FOLLOWERS,
                likesVisibility = VisibilityScope.FOLLOWERS
            ),
            socialLinks = mapOf(
                SocialPlatform.TIKTOK to "@elenacooks",
                SocialPlatform.YOUTUBE to "@elenamorales"
            ),
            isActive = false,
            lastActiveLabel = "45m ago"
        )
    )

    val starterStories: List<StoryItem>
        get() {
            val now = System.currentTimeMillis()
            return listOf(
                StoryItem(
                    id = "st_maya_1",
                    authorId = "u_maya",
                    authorName = "Maya Lin",
                    authorHandle = "mayalin",
                    authorInitials = "ML",
                    authorColorIndex = 0,
                    authorAvatarRes = R.drawable.img_avatar_creator_1798365023141,
                    caption = "Morning coffee & sketching new feed motion curves in the studio.",
                    backgroundColorIndex = 0,
                    timestampLabel = "24m",
                    createdAtMillis = now - 24 * 60_000L
                ),
                StoryItem(
                    id = "st_maya_2",
                    authorId = "u_maya",
                    authorName = "Maya Lin",
                    authorHandle = "mayalin",
                    authorInitials = "ML",
                    authorColorIndex = 0,
                    authorAvatarRes = R.drawable.img_avatar_creator_1798365023141,
                    caption = "Golden hour hit the desk just right today.",
                    backgroundColorIndex = 1,
                    timestampLabel = "12m",
                    createdAtMillis = now - 12 * 60_000L
                ),
                StoryItem(
                    id = "st_devon_1",
                    authorId = "u_devon",
                    authorName = "Devon Brooks",
                    authorHandle = "devonbuilds",
                    authorInitials = "DB",
                    authorColorIndex = 1,
                    caption = "Testing 30-second video clips with crisp photo overlays on Flex!",
                    backgroundColorIndex = 2,
                    timestampLabel = "1h",
                    createdAtMillis = now - 60 * 60_000L
                )
            )
        }

    // Strictly scoped to Friends tab: comments, stories, and video reposts only (never watch/like history).
    val starterFriendActivities: List<FriendActivityItem>
        get() = listOf(
            FriendActivityItem(
                id = "fa_1",
                friendId = "u_maya",
                friendName = "Maya Lin",
                friendHandle = "mayalin",
                friendInitials = "ML",
                friendColorIndex = 0,
                friendAvatarRes = R.drawable.img_avatar_creator_1798365023141,
                type = FriendActivityType.STORY,
                previewText = "Morning coffee & sketching new feed motion curves in the studio.",
                timestampLabel = "12m",
                targetStoryId = "st_maya_1"
            ),
            FriendActivityItem(
                id = "fa_2",
                friendId = "u_devon",
                friendName = "Devon Brooks",
                friendHandle = "devonbuilds",
                friendInitials = "DB",
                friendColorIndex = 1,
                type = FriendActivityType.COMMENT,
                previewText = "Hairline dividers + generous vertical rhythm beats nested shadows every single time.",
                timestampLabel = "9m",
                targetPostId = "p_1"
            ),
            FriendActivityItem(
                id = "fa_3",
                friendId = "u_devon",
                friendName = "Devon Brooks",
                friendHandle = "devonbuilds",
                friendInitials = "DB",
                friendColorIndex = 1,
                type = FriendActivityType.VIDEO_REPOST,
                previewText = "Blue hour reflection outside the contemporary pavilion (0:24 clip).",
                timestampLabel = "32m",
                targetPostId = "p_3"
            )
        )

    val posts: List<FlexPost>
        get() {
            val now = System.currentTimeMillis()
            return listOf(
                FlexPost(
                    id = "p_1",
                    authorId = "u_maya",
                    authorName = "Maya Lin",
                    authorHandle = "mayalin",
                    authorAvatarRes = R.drawable.img_avatar_creator_1798365023141,
                    authorInitials = "ML",
                    authorColorIndex = 0,
                    authorVerified = true,
                    content = "Golden hour hit the desk just right while sketching our next mobile feed layout. Removing heavy card borders and letting typography breathe immediately cut visual noise in half. #Design",
                    timestampLabel = "18m",
                    createdAtMillis = now - 18 * 60_000L,
                    topic = "Design",
                    mediaResId = R.drawable.img_post_workspace_1798365022668,
                    baseLikesCount = 142,
                    baseRepostsCount = 24,
                    baseRepliesCount = 2,
                    threadPosition = 1,
                    threadTotal = 2
                ),
                FlexPost(
                    id = "p_1_reply_1",
                    authorId = "u_maya",
                    authorName = "Maya Lin",
                    authorHandle = "mayalin",
                    authorAvatarRes = R.drawable.img_avatar_creator_1798365023141,
                    authorInitials = "ML",
                    authorColorIndex = 0,
                    authorVerified = true,
                    parentPostId = "p_1",
                    content = "Thread 2/2: Pairing Space Grotesk for the wordmark and Plus Jakarta Sans for body copy keeps short replies super readable on both light and obsidian themes.",
                    timestampLabel = "16m",
                    createdAtMillis = now - 16 * 60_000L,
                    topic = "Design",
                    baseLikesCount = 58,
                    baseRepostsCount = 6,
                    baseRepliesCount = 0,
                    threadPosition = 2,
                    threadTotal = 2
                ),
                FlexPost(
                    id = "p_1_reply_2",
                    authorId = "u_devon",
                    authorName = "Devon Brooks",
                    authorHandle = "devonbuilds",
                    authorInitials = "DB",
                    authorColorIndex = 1,
                    authorVerified = true,
                    parentPostId = "p_1",
                    content = "Hairline dividers + generous vertical rhythm beats nested shadows every single time. Cleanest feed I've seen this week.",
                    timestampLabel = "9m",
                    createdAtMillis = now - 9 * 60_000L,
                    topic = "Design",
                    baseLikesCount = 19,
                    baseRepostsCount = 2,
                    baseRepliesCount = 0
                ),
                FlexPost(
                    id = "p_2",
                    authorId = "u_devon",
                    authorName = "Devon Brooks",
                    authorHandle = "devonbuilds",
                    authorInitials = "DB",
                    authorColorIndex = 1,
                    authorVerified = true,
                    content = "Hot take for social apps in 2026: every account should get strictly one like per post — even on your own thread. No inflated numbers, just real signal. Quick poll:",
                    timestampLabel = "1h",
                    createdAtMillis = now - 60 * 60_000L,
                    topic = "Tech",
                    poll = PollData(
                        question = "What matters most in a modern social feed?",
                        options = listOf(
                            "Chronological Following tab",
                            "Strict privacy & hide-likes controls",
                            "Clean multi-part threads"
                        ),
                        voteCounts = listOf(64, 91, 48)
                    ),
                    baseLikesCount = 87,
                    baseRepostsCount = 15,
                    baseRepliesCount = 1
                ),
                FlexPost(
                    id = "p_2_reply_1",
                    authorId = "u_elena",
                    authorName = "Elena Morales",
                    authorHandle = "elenacooks",
                    authorInitials = "EM",
                    authorColorIndex = 3,
                    authorVerified = true,
                    parentPostId = "p_2",
                    content = "Controlling who sees my following list and likes count is honestly non-negotiable now. So refreshing to see it right in Settings.",
                    timestampLabel = "41m",
                    createdAtMillis = now - 41 * 60_000L,
                    topic = "Tech",
                    baseLikesCount = 31,
                    baseRepostsCount = 4,
                    baseRepliesCount = 0
                ),
                FlexPost(
                    id = "p_3",
                    authorId = "u_sora",
                    authorName = "Sora Takahashi",
                    authorHandle = "soraframe",
                    authorInitials = "ST",
                    authorColorIndex = 2,
                    authorVerified = false,
                    content = "Blue hour reflection outside the contemporary pavilion. Warm amber interior lighting against a cobalt sky never fails. #Architecture",
                    timestampLabel = "3h",
                    createdAtMillis = now - 3 * 3600_000L,
                    topic = "Architecture",
                    mediaResId = R.drawable.img_post_architecture_1798365022645,
                    videoDurationSeconds = 24,
                    repostedByFriendId = "u_devon",
                    repostedByFriendName = "Devon Brooks",
                    baseLikesCount = 318,
                    baseRepostsCount = 67,
                    baseRepliesCount = 0
                ),
                FlexPost(
                    id = "p_4",
                    authorId = "u_elena",
                    authorName = "Elena Morales",
                    authorHandle = "elenacooks",
                    authorInitials = "EM",
                    authorColorIndex = 3,
                    authorVerified = true,
                    content = "Adding my voice to this — small, high-trust communities feel ten times more rewarding than chasing viral feeds. #Culture #Creators",
                    timestampLabel = "5h",
                    createdAtMillis = now - 5 * 3600_000L,
                    topic = "Culture",
                    quotedPost = QuotedPost(
                        id = "p_2",
                        authorName = "Devon Brooks",
                        authorHandle = "devonbuilds",
                        authorVerified = true,
                        content = "Every account should get strictly one like per post — even on your own thread. No inflated numbers, just real signal.",
                        timestampLabel = "1h"
                    ),
                    baseLikesCount = 54,
                    baseRepostsCount = 11,
                    baseRepliesCount = 0,
                    authorLikesVisibility = VisibilityScope.FOLLOWERS
                )
            )
        }

    val activityItems = listOf(
        ActivityItem(
            id = "a_1",
            type = ActivityType.LIKE,
            actorName = "Maya Lin",
            actorHandle = "mayalin",
            actorColorIndex = 0,
            actorInitials = "ML",
            postPreview = "Welcome to Flex — your calm new space for crisp threads.",
            timestampLabel = "12m",
            isUnread = true
        ),
        ActivityItem(
            id = "a_2",
            type = ActivityType.REPLY,
            actorName = "Devon Brooks",
            actorHandle = "devonbuilds",
            actorColorIndex = 1,
            actorInitials = "DB",
            postPreview = "Loving the dark mode contrast and privacy options!",
            timestampLabel = "44m",
            isUnread = true
        ),
        ActivityItem(
            id = "a_3",
            type = ActivityType.REPOST,
            actorName = "Sora Takahashi",
            actorHandle = "soraframe",
            actorColorIndex = 2,
            actorInitials = "ST",
            postPreview = "Blue hour reflection outside the contemporary pavilion.",
            timestampLabel = "2h",
            isUnread = false
        ),
        ActivityItem(
            id = "a_4",
            type = ActivityType.FOLLOW,
            actorName = "Elena Morales",
            actorHandle = "elenacooks",
            actorColorIndex = 3,
            actorInitials = "EM",
            postPreview = null,
            timestampLabel = "5h",
            isUnread = false
        )
    )

    val trendingTopics = listOf(
        TrendingTopic("#DesignSystems", "Design", "12.4K posts"),
        TrendingTopic("#FlexCommunity", "Creators", "8.9K posts"),
        TrendingTopic("#BlueHour", "Architecture", "5.2K posts"),
        TrendingTopic("#KotlinCompose", "Tech", "18.1K posts"),
        TrendingTopic("#PrivacyFirst", "Culture", "9.6K posts")
    )
}
