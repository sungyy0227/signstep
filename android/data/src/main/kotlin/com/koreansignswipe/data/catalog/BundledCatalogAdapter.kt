package com.koreansignswipe.data.catalog

import com.koreansignswipe.domain.model.AssetId
import com.koreansignswipe.domain.model.AudioAssetRef
import com.koreansignswipe.domain.model.AudioAvailability
import com.koreansignswipe.domain.model.Card
import com.koreansignswipe.domain.model.CardId
import com.koreansignswipe.domain.model.Catalog
import com.koreansignswipe.domain.model.CatalogFailure
import com.koreansignswipe.domain.model.CatalogResult
import com.koreansignswipe.domain.model.Category
import com.koreansignswipe.domain.model.CategoryId
import com.koreansignswipe.domain.model.CategoryLabel
import com.koreansignswipe.domain.model.EditorialStatus
import com.koreansignswipe.domain.model.ExplanationResult
import com.koreansignswipe.domain.model.LabelsResult
import com.koreansignswipe.domain.model.LearnerLocale
import com.koreansignswipe.domain.model.LocalizedExplanation
import com.koreansignswipe.domain.model.LocalizedLabels
import com.koreansignswipe.domain.model.LocationId
import com.koreansignswipe.domain.model.ReviewMetadata
import com.koreansignswipe.domain.model.SceneSource
import com.koreansignswipe.domain.model.VoiceId
import com.koreansignswipe.domain.port.CatalogPort
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Opens a bundled asset by relative path, or returns null when it does not exist. */
fun interface AssetSource {
    fun open(path: String): InputStream?
}

/**
 * Reads `catalog/cards.json`, `catalog/languages.json` and `explanations/<tag>.json`. Assets are
 * immutable, so each parsed file is cached for the process. Damage is reported, never replaced by
 * an empty catalog; a broken item falls back to English as a whole item, never field by field.
 */
class BundledCatalogAdapter(
    private val assets: AssetSource,
    private val ioDispatcher: CoroutineDispatcher,
) : CatalogPort {
    private val catalog: CatalogResult by lazy(::loadCatalog)
    private val languages: Languages? by lazy(::loadLanguages)
    private val packs = HashMap<String, Pack?>()

    override suspend fun readCards(): CatalogResult = withContext(ioDispatcher) { catalog }

    override suspend fun readExplanation(cardId: CardId, locale: LearnerLocale): ExplanationResult = withContext(ioDispatcher) {
        val cards = (catalog as? CatalogResult.Loaded)?.catalog?.cards
            ?: return@withContext ExplanationResult.Unavailable(locale, (catalog as CatalogResult.Unavailable).reason)
        val card = cards.firstOrNull { it.id == cardId } ?: return@withContext ExplanationResult.Unavailable(locale, CatalogFailure.MISSING)
        val candidates = candidatePacks(locale) ?: return@withContext ExplanationResult.Unavailable(locale, CatalogFailure.MALFORMED)
        candidates.firstNotNullOfOrNull { pack -> pack.explanations[cardId]?.takeIf { it.sourceMeaningRevision == card.meaningRevision } }
            ?.let { ExplanationResult.Found(locale, it, isFallback = it.languageTag.language != locale.language) }
            ?: ExplanationResult.Unavailable(locale, CatalogFailure.INVALID)
    }

    override suspend fun readLabels(locale: LearnerLocale): LabelsResult = withContext(ioDispatcher) {
        val loaded = (catalog as? CatalogResult.Loaded)?.catalog
            ?: return@withContext LabelsResult.Unavailable(locale, (catalog as CatalogResult.Unavailable).reason)
        val candidates = candidatePacks(locale) ?: return@withContext LabelsResult.Unavailable(locale, CatalogFailure.MALFORMED)
        candidates.map { it.labels }
            .firstOrNull { labels ->
                labels.categories.keys.containsAll(loaded.categories.map { it.id }) &&
                    labels.locations.keys.containsAll(loaded.cards.map { it.locationId })
            }
            ?.let { LabelsResult.Found(locale, it, isFallback = it.languageTag.language != locale.language) }
            ?: LabelsResult.Unavailable(locale, CatalogFailure.INVALID)
    }

    /** Presence only; Phase 11 adds format/hash checks (Invalid) together with the 40 bundled clips. */
    override suspend fun availableAudio(voiceId: VoiceId, cardId: CardId): AudioAvailability = withContext(ioDispatcher) {
        val known = (catalog as? CatalogResult.Loaded)?.catalog?.cards?.any { it.id == cardId } == true
        val path = when (voiceId) {
            VoiceId.TYPECAST -> "audio/typecast/${cardId.value}.mp3"
            VoiceId.GEMINI -> "audio/gemini/${cardId.value}.wav"
            else -> null
        }
        if (!known || path == null || !exists(path)) AudioAvailability.Missing
        else AudioAvailability.Available(AudioAssetRef(voiceId, cardId, AssetId("${voiceId.value}/${cardId.value}")))
    }

    /** Requested language pack first (when bundled), then the fallback pack. Null when the manifest is unreadable. */
    private fun candidatePacks(locale: LearnerLocale): List<Pack>? {
        val manifest = languages ?: return null
        return listOf(locale.language, manifest.fallback).distinct()
            .mapNotNull { tag -> manifest.packs[tag]?.let { path -> pack(tag, path) } }
    }

    private fun pack(tag: String, path: String): Pack? = synchronized(packs) {
        packs.getOrPut(tag) { readJson(path)?.let { parsePack(tag, it) } }
    }

    private fun loadCatalog(): CatalogResult {
        val text = readText(CARDS) ?: return CatalogResult.Unavailable(CatalogFailure.MISSING)
        val parsed = try {
            val root = JSONObject(text)
            val categories = root.getJSONArray("categories").objects().map {
                Category(CategoryId(it.getString("id")), AssetId(it.getString("photo")))
            }
            val scenes = root.getJSONObject("scenes")
            val cards = root.getJSONArray("cards").objects().map {
                Card(CardId(it.getString("id")), CategoryId(it.getString("category")), it.getString("korean"),
                    AssetId(it.getString("photo")), LocationId(it.getString("location")), it.getInt("meaningRevision"))
            }
            val scenePaths = cards.associate { it.photoAssetId to scenes.optJSONObject(it.photoAssetId.value)?.optString("path") }
            // Every scene says where it comes from; a missing note is a damaged catalog, not a blank "About this scene".
            val sources = cards.associate { card ->
                val scene = scenes.getJSONObject(card.photoAssetId.value)
                card.photoAssetId to SceneSource(scene.getBoolean("fictional"), scene.getString("modification"))
            }
            Parsed(categories, cards, scenePaths, sources)
        } catch (_: JSONException) {
            return CatalogResult.Unavailable(CatalogFailure.MALFORMED)
        }
        val (categories, cards, scenePaths, sources) = parsed
        val valid = categories.isNotEmpty() && cards.isNotEmpty() &&
            categories.map { it.id }.toSet().size == categories.size &&
            cards.map { it.id }.toSet().size == cards.size &&
            cards.all { card -> card.koreanText.isNotBlank() && categories.any { it.id == card.categoryId } } &&
            scenePaths.values.all { path -> !path.isNullOrBlank() && exists(path) } &&
            sources.values.all { it.modification.isNotBlank() }
        return if (valid) CatalogResult.Loaded(Catalog(categories, cards, sources)) else CatalogResult.Unavailable(CatalogFailure.INVALID)
    }

    private data class Parsed(
        val categories: List<Category>,
        val cards: List<Card>,
        val scenePaths: Map<AssetId, String?>,
        val sources: Map<AssetId, SceneSource>,
    )

    private fun loadLanguages(): Languages? = readJson(LANGUAGES)?.let { root ->
        try {
            Languages(root.getString("fallback"),
                root.getJSONArray("languages").objects().associate { it.getString("tag") to it.getString("pack") })
        } catch (_: JSONException) {
            null
        }
    }

    /** Items with a blank meaning/context or an unknown review status are dropped, so they cannot ship half-filled. */
    private fun parsePack(tag: String, root: JSONObject): Pack? = try {
        val language = LearnerLocale(root.getString("languageTag"))
        val revision = root.getInt("revision")
        val cards = root.getJSONObject("cards")
        val explanations = cards.keys().asSequence().mapNotNull { id ->
            val item = cards.getJSONObject(id)
            val review = item.getJSONObject("review")
            val status = EditorialStatus.entries.firstOrNull { it.name.equals(review.getString("status"), ignoreCase = true) }
            val meaning = item.optString("meaning")
            val context = item.optString("context")
            if (status == null || meaning.isBlank() || context.isBlank()) null
            else CardId(id) to LocalizedExplanation(CardId(id), language, meaning, context, revision,
                item.getInt("sourceMeaningRevision"),
                ReviewMetadata(status, review.nullableString("reviewerId"), review.nullableString("reviewedAt")))
        }.toMap()
        val categories = root.getJSONObject("categories").let { labels ->
            labels.keys().asSequence().associate { id ->
                CategoryId(id) to labels.getJSONObject(id).let { CategoryLabel(it.getString("name"), it.getString("hint")) }
            }
        }
        val locations = root.getJSONObject("locations").let { labels ->
            labels.keys().asSequence().associate { id -> LocationId(id) to labels.getString(id) }
        }
        if (language.language != tag) null else Pack(explanations, LocalizedLabels(language, categories, locations))
    } catch (_: JSONException) {
        null
    }

    private fun readJson(path: String): JSONObject? = readText(path)?.let {
        try {
            JSONObject(it)
        } catch (_: JSONException) {
            null
        }
    }

    private fun readText(path: String): String? = assets.open(path)?.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun exists(path: String): Boolean = assets.open(path)?.use { true } ?: false

    private fun org.json.JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

    private fun JSONObject.nullableString(name: String): String? = if (isNull(name)) null else getString(name)

    private class Languages(val fallback: String, val packs: Map<String, String>)

    private class Pack(val explanations: Map<CardId, LocalizedExplanation>, val labels: LocalizedLabels)

    private companion object {
        const val CARDS = "catalog/cards.json"
        const val LANGUAGES = "catalog/languages.json"
    }
}
