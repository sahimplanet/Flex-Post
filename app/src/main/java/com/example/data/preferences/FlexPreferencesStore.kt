package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppPreferences
import com.example.data.model.AppearanceMode
import com.example.data.model.PrivacySettings
import com.example.data.model.ReplyScope
import com.example.data.model.VisibilityScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.flexDataStore: DataStore<Preferences> by preferencesDataStore(name = "flex_prefs")

class FlexPreferencesStore(private val context: Context) {
    private object Keys {
        val appearanceMode = stringPreferencesKey("appearance_mode")
        val compactDensity = booleanPreferencesKey("compact_density")
        val autoPlayMedia = booleanPreferencesKey("auto_play_media")
        val mailchimpOptedIn = booleanPreferencesKey("mailchimp_opted_in")
        val followingVisibility = stringPreferencesKey("following_visibility")
        val followersVisibility = stringPreferencesKey("followers_visibility")
        val likesVisibility = stringPreferencesKey("likes_visibility")
        val replyVisibility = stringPreferencesKey("reply_visibility")
        val isPrivateProfile = booleanPreferencesKey("is_private_profile")
        val profileAvatarUri = stringPreferencesKey("profile_avatar_uri")
        val profileBannerUri = stringPreferencesKey("profile_banner_uri")
    }

    val preferencesFlow: Flow<AppPreferences> = context.flexDataStore.data.map { prefs ->
        val modeName = prefs[Keys.appearanceMode] ?: AppearanceMode.SYSTEM.name
        AppPreferences(
            appearanceMode = runCatching { AppearanceMode.valueOf(modeName) }.getOrDefault(AppearanceMode.SYSTEM),
            compactDensity = prefs[Keys.compactDensity] ?: false,
            autoPlayMedia = prefs[Keys.autoPlayMedia] ?: true,
            mailchimpOptedIn = prefs[Keys.mailchimpOptedIn] ?: false
        )
    }

    val privacyFlow: Flow<PrivacySettings> = context.flexDataStore.data.map { prefs ->
        PrivacySettings(
            followingVisibility = enumOrDefault(prefs[Keys.followingVisibility], VisibilityScope.EVERYONE),
            followersVisibility = enumOrDefault(prefs[Keys.followersVisibility], VisibilityScope.EVERYONE),
            likesVisibility = enumOrDefault(prefs[Keys.likesVisibility], VisibilityScope.EVERYONE),
            replyVisibility = enumOrDefault(prefs[Keys.replyVisibility], ReplyScope.EVERYONE),
            isPrivateProfile = prefs[Keys.isPrivateProfile] ?: false
        )
    }

    val profileMediaFlow: Flow<Pair<String?, String?>> = context.flexDataStore.data.map { prefs ->
        val avatar = prefs[Keys.profileAvatarUri]?.takeIf { it.isNotBlank() }
        val banner = prefs[Keys.profileBannerUri]?.takeIf { it.isNotBlank() }
        avatar to banner
    }

    suspend fun setProfileAvatarUri(uri: String?) {
        context.flexDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.profileAvatarUri)
            else prefs[Keys.profileAvatarUri] = uri
        }
    }

    suspend fun setProfileBannerUri(uri: String?) {
        context.flexDataStore.edit { prefs ->
            if (uri.isNullOrBlank()) prefs.remove(Keys.profileBannerUri)
            else prefs[Keys.profileBannerUri] = uri
        }
    }

    suspend fun setAppearanceMode(mode: AppearanceMode) {
        context.flexDataStore.edit { it[Keys.appearanceMode] = mode.name }
    }

    suspend fun setCompactDensity(enabled: Boolean) {
        context.flexDataStore.edit { it[Keys.compactDensity] = enabled }
    }

    suspend fun setAutoPlayMedia(enabled: Boolean) {
        context.flexDataStore.edit { it[Keys.autoPlayMedia] = enabled }
    }

    suspend fun setMailchimpOptedIn(enabled: Boolean) {
        context.flexDataStore.edit { it[Keys.mailchimpOptedIn] = enabled }
    }

    suspend fun updatePrivacy(settings: PrivacySettings) {
        context.flexDataStore.edit { prefs ->
            prefs[Keys.followingVisibility] = settings.followingVisibility.name
            prefs[Keys.followersVisibility] = settings.followersVisibility.name
            prefs[Keys.likesVisibility] = settings.likesVisibility.name
            prefs[Keys.replyVisibility] = settings.replyVisibility.name
            prefs[Keys.isPrivateProfile] = settings.isPrivateProfile
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        if (raw == null) default else runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
}
