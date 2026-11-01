package com.koreansignswipe.data.interpret

import com.koreansignswipe.domain.model.ContentLanguage
import com.koreansignswipe.domain.model.ShopLabel
import com.koreansignswipe.domain.model.ShopLabelResult
import com.koreansignswipe.domain.port.ShopTaxonomyPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Bundled words for the server's shop taxonomy. English is the complete pack; a requested-language item that is
 * missing or unusable is shown whole in English (fallback = true), never mixed. A pack for another taxonomy
 * version is ignored, so a result is shown only when app and server agree on every ID.
 */
class ShopTaxonomyAdapter(private val readText: (String) -> String) : ShopTaxonomyPort {
    private data class Pack(val categories: JSONObject, val descriptions: JSONObject)

    private fun pack(tag: String, version: String?): Pack? =
        runCatching {
                val json = JSONObject(readText("interpret/$tag.json"))
                if (version != null && json.getString("taxonomyVersion") != version) return null
                Pack(json.getJSONObject("categories"), json.getJSONObject("descriptions"))
            }
            .getOrNull()

    private fun english(): Pack? =
        runCatching { JSONObject(readText("interpret/en.json")).getString("taxonomyVersion") }
            .getOrNull()
            ?.takeIf { it == VERSION }
            ?.let { pack("en", VERSION) }

    override suspend fun version(): String? = withContext(Dispatchers.IO) { english()?.let { VERSION } }

    override suspend fun label(locale: String, categoryId: String, descriptionId: String): ShopLabelResult =
        withContext(Dispatchers.IO) {
            val en = english() ?: return@withContext ShopLabelResult.Unknown
            fun found(pack: Pack?): ShopLabel? {
                val category = pack?.categories?.optJSONObject(categoryId)?.optString("name").orEmpty()
                val item = pack?.descriptions?.optJSONObject(descriptionId)
                val title = item?.optString("title").orEmpty()
                val text = item?.optString("text").orEmpty()
                return if (category.isNotBlank() && title.isNotBlank() && text.isNotBlank() && item?.optString("category") == categoryId)
                    ShopLabel(category, title, text, false)
                else null
            }
            val english = found(en) ?: return@withContext ShopLabelResult.Unknown
            if (ContentLanguage.packTag(locale) == "en") return@withContext ShopLabelResult.Found(english)
            ShopLabelResult.Found(found(pack(ContentLanguage.packTag(locale), VERSION)) ?: english.copy(fallback = true))
        }

    override suspend fun categoryNames(locale: String): List<String> =
        withContext(Dispatchers.IO) {
            val en = english() ?: return@withContext emptyList()
            val localized = if (ContentLanguage.packTag(locale) != "en") pack(ContentLanguage.packTag(locale), VERSION) else en
            en.categories.keys().asSequence().toList().map { id ->
                localized?.categories?.optJSONObject(id)?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: en.categories.getJSONObject(id).getString("name")
            }
        }

    companion object {
        /** The taxonomy this build was written for; it travels with every request (IN-05). */
        const val VERSION = "shop-taxonomy-v1"
    }
}
