package com.koreansignswipe.data.mission
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class MissionCatalogContractTest {
    private val project=File(requireNotNull(System.getProperty("androidProjectRoot")))
    @Test fun everyMissionCarriesAnExistingTaxonomyCategory()=runBlocking {
        val root=File(project,"data/src/main/assets")
        val taxonomy=JSONObject(File(project,"../server/src/taxonomy.json").readText()).getJSONArray("categories")
        val categories=(0 until taxonomy.length()).map{taxonomy.getJSONObject(it).getString("id")}.toSet()
        val missions=MissionCatalogAdapter { File(root,it).readText() }.read("en")
        assertEquals(5,missions.size)
        assertTrue(missions.all { categories.contains(it.targetCategoryId) })
    }
}
