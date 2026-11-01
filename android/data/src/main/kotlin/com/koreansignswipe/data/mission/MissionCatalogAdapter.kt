package com.koreansignswipe.data.mission

import com.koreansignswipe.domain.model.ContentLanguage
import com.koreansignswipe.domain.model.FieldMission
import com.koreansignswipe.domain.port.MissionCatalogPort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class MissionCatalogAdapter(private val readText: (String) -> String) : MissionCatalogPort {
    override suspend fun read(locale: String): List<FieldMission> =
        withContext(Dispatchers.IO) {
            try {
                val catalog = JSONObject(readText("missions/catalog.json"))
                val version = catalog.getString("version")
                if (version != "missions-v1") return@withContext emptyList()
                val en = JSONObject(readText("missions/en.json"))
                require(en.getString("version") == version)
                val localized =
                    if (ContentLanguage.packTag(locale) != "en")
                        runCatching {
                                JSONObject(readText("missions/${ContentLanguage.packTag(locale)}.json")).takeIf {
                                    it.optString("version") == version
                                }
                            }
                            .getOrNull()
                    else en
                val entries = catalog.getJSONArray("missions")
                (0 until entries.length())
                    .map { i ->
                        val entry = entries.getJSONObject(i)
                        val id = entry.getString("id")
                        fun valid(item: JSONObject?) =
                            item?.optString("prompt")?.isNotBlank() == true &&
                                item.optString("meaning").isNotBlank()
                        val chosen =
                            localized?.optJSONObject("missions")?.optJSONObject(id)?.takeIf(::valid)
                                ?: en.getJSONObject("missions").getJSONObject(id).also {
                                    require(valid(it))
                                }
                        FieldMission(
                            id,
                            version,
                            chosen.getString("prompt"),
                            entry.getString("korean"),
                            chosen.getString("meaning"),
                            entry.getString("targetCategoryId").also { require(it.isNotBlank()) },
                            entry.optString("group").takeIf { it.isNotBlank() },
                        )
                    }
                    .also {
                        require(
                            it.isNotEmpty() && it.map { m -> m.id }.toSet().size == it.size
                        )
                    }
            } catch (e: java.io.IOException) {
                emptyList()
            } catch (e: org.json.JSONException) {
                emptyList()
            } catch (e: IllegalArgumentException) {
                emptyList()
            }
        }
}
