package com.example.data.preferences

import android.content.Context
import com.example.data.model.EffectType
import com.example.data.model.PostEffectSettings
import com.example.data.model.UserMonetizationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persists user-scoped Earn toggles, first-payment confirmations, and post-level
 * effect overrides locally so UX stays consistent across restarts and offline periods.
 * Never stores authoritative wallet balances (balances always come from the server).
 */
class EffectsLocalStore(context: Context) {
    private val dir = File(context.filesDir, "flex_effects_prefs").apply { mkdirs() }

    private fun settingsFile(userId: String): File {
        val safe = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "earn_$safe.json")
    }

    private fun postOverridesFile(userId: String): File {
        val safe = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "post_fx_$safe.json")
    }

    suspend fun saveSettings(userId: String, settings: UserMonetizationSettings) = withContext(Dispatchers.IO) {
        runCatching {
            val obj = JSONObject()
                .put("isEnabled", settings.isEnabled)
                .put("birthDateIso", settings.birthDateIso ?: JSONObject.NULL)
                .put("termsAccepted", settings.termsAccepted)
                .put("termsVersion", settings.termsVersion)
                .put("enabledEffects", JSONArray(settings.enabledEffects.map { it.dbKey }))
                .put("dailySpendLimitCents", settings.dailySpendLimitCents)
                .put("confirmedEffects", JSONArray(settings.confirmedEffects.map { it.dbKey }))
            writeAtomically(settingsFile(userId), obj.toString())
        }
    }

    suspend fun loadSettings(userId: String): UserMonetizationSettings = withContext(Dispatchers.IO) {
        runCatching {
            val file = settingsFile(userId)
            if (!file.exists()) return@runCatching UserMonetizationSettings()
            val obj = JSONObject(file.readText())
            UserMonetizationSettings(
                isEnabled = obj.optBoolean("isEnabled", false),
                birthDateIso = obj.optString("birthDateIso").takeIf { it.isNotBlank() && it != "null" },
                termsAccepted = obj.optBoolean("termsAccepted", false),
                termsVersion = obj.optString("termsVersion", "v1"),
                enabledEffects = parseEffectsSet(obj.optJSONArray("enabledEffects")),
                dailySpendLimitCents = obj.optLong("dailySpendLimitCents", 2500L),
                confirmedEffects = parseEffectsSet(obj.optJSONArray("confirmedEffects"))
            )
        }.getOrDefault(UserMonetizationSettings())
    }

    suspend fun savePostOverrides(userId: String, overrides: Map<String, PostEffectSettings>) = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()
            overrides.forEach { (postId, value) ->
                root.put(
                    postId,
                    JSONObject()
                        .put("curlyAccepted", value.curlyAccepted)
                        .put("blockedEffects", JSONArray(value.blockedEffects.map { it.dbKey }))
                )
            }
            writeAtomically(postOverridesFile(userId), root.toString())
        }
    }

    suspend fun loadPostOverrides(userId: String): Map<String, PostEffectSettings> = withContext(Dispatchers.IO) {
        runCatching {
            val file = postOverridesFile(userId)
            if (!file.exists()) return@runCatching emptyMap()
            val root = JSONObject(file.readText())
            buildMap {
                root.keys().forEach { postId ->
                    val o = root.optJSONObject(postId) ?: return@forEach
                    put(
                        postId,
                        PostEffectSettings(
                            postId = postId,
                            curlyAccepted = o.optBoolean("curlyAccepted", false),
                            blockedEffects = parseEffectsSet(o.optJSONArray("blockedEffects"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun parseEffectsSet(arr: JSONArray?): Set<EffectType> {
        if (arr == null) return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                EffectType.fromDbKey(arr.optString(i))?.let { add(it) }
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
}
