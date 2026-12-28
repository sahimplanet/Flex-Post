package com.example.data.ai

import com.example.data.model.CustomFeedTab
import kotlinx.coroutines.delay

/**
 * Contract for generating custom topic feed tabs from a natural-language user prompt.
 * Live cloud AI generation can plug into this interface once the cloud project link is resolved.
 */
data class GeneratedTabResult(
    val tab: CustomFeedTab,
    val summary: String,
    val isLocalFallback: Boolean
)

interface AiTopicTabRepository {
    val isLiveAiAvailable: Boolean
    suspend fun generateTopicTab(topicPrompt: String): GeneratedTabResult
}

/**
 * Local topic-matching fallback used while live cloud AI provisioning is unavailable
 * (duplicate OAuth client conflict prevents automatic cloud config generation).
 */
class PlaceholderTopicTabRepository : AiTopicTabRepository {
    override val isLiveAiAvailable: Boolean = false

    private val curatedSynonyms: Map<String, List<String>> = mapOf(
        "sports" to listOf("sports", "football", "soccer", "basketball", "fitness", "match", "athlete"),
        "music" to listOf("music", "song", "album", "concert", "studio", "beat", "vinyl"),
        "tech" to listOf("tech", "android", "kotlin", "compose", "coding", "software", "app", "ai"),
        "design" to listOf("design", "ui", "ux", "typography", "layout", "sketch", "studio"),
        "photography" to listOf("photo", "camera", "portrait", "bluehour", "frame", "lens", "architecture"),
        "architecture" to listOf("architecture", "building", "pavilion", "interior", "geometry", "urban"),
        "food" to listOf("food", "recipe", "cooking", "chef", "cafe", "coffee", "baking"),
        "travel" to listOf("travel", "trip", "city", "tokyo", "lisbon", "zurich", "explore"),
        "gaming" to listOf("gaming", "game", "esports", "indie", "console", "pc"),
        "culture" to listOf("culture", "community", "creators", "story", "art", "editorial"),
        "film" to listOf("film", "movie", "cinema", "director", "video", "short")
    )

    override suspend fun generateTopicTab(topicPrompt: String): GeneratedTabResult {
        delay(280L)
        val cleaned = topicPrompt.trim().removePrefix("#").replace(Regex("\\s+"), " ")
        val words = cleaned.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()

        val label = if (words.isNotEmpty()) {
            val picked = words.take(2).joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
            picked.take(18)
        } else {
            cleaned.take(18).replaceFirstChar { it.uppercase() }
        }

        val slug = label.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "topic" }
        val expanded = buildSet {
            add(cleaned.lowercase())
            addAll(words)
            words.forEach { w ->
                curatedSynonyms.entries.firstOrNull { (k, vals) -> w == k || w in vals }?.value?.let { addAll(it) }
            }
        }.filter { it.length >= 2 }.take(8)

        val tab = CustomFeedTab(
            id = "tab_ai_$slug",
            label = label,
            topicFilter = label,
            keywords = expanded,
            isBuiltIn = false,
            isSparkle = true,
            isAiGenerated = true
        )

        return GeneratedTabResult(
            tab = tab,
            summary = "Matching posts with: ${expanded.take(4).joinToString(", ") { "#$it" }}",
            isLocalFallback = true
        )
    }

    private val stopWords = setOf(
        "the", "and", "for", "with", "about", "that", "this", "from", "into",
        "want", "make", "create", "feed", "tab", "posts", "show", "like", "my", "all"
    )
}
