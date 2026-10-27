package com.koreansignswipe.data.mission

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
                    if (locale.startsWith("ja"))
                        runCatching {
                                JSONObject(readText("missions/ja.json")).takeIf {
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
                        )
                    }
                    .also {
                        require(
                            it.size == 5 &&
                                it.map { m -> m.id }.toSet() ==
                                    setOf("cafe", "bakery", "bbq", "pharmacy", "hanbok-rental")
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
