package com.koreansignswipe.data.mission
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
class MissionCatalogContractTest {
    private val project=File(requireNotNull(System.getProperty("androidProjectRoot")))
    // The shop taxonomy left with Phase 23; missions keep their own fixed category IDs (used for their icons).
    @Test fun everyMissionCarriesAKnownCategory()=runBlocking {
        val root=File(project,"data/src/main/assets")
        val categories=setOf("RESTAURANT","CAFE","BAKERY","PHARMACY","CONVENIENCE_STORE","BUTCHER","HANBOK_RENTAL")
        val missions=MissionCatalogAdapter { File(root,it).readText() }.read("en")
        assertEquals(5,missions.size)
        assertTrue(missions.all { categories.contains(it.targetCategoryId) })
    }
}
