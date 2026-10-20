package com.koreansignswipe.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DependencyRuleTest {
    private val root = File(requireNotNull(System.getProperty("androidProjectRoot")))

    @Test fun domainDoesNotDependOnAndroid() {
        val violations = sources("domain").flatMap { ArchitectureRules.domainViolations(it.readText()) }
        assertEquals(emptyList<String>(), violations)
        val runtime = File(root, "domain/build/reports/architecture/runtime-dependencies.txt").readLines()
        assertTrue("Resolved dependency report must not be empty", runtime.isNotEmpty())
        assertTrue("Domain runtime must contain only Kotlin, coroutines, and annotations: $runtime",
            runtime.all { it.startsWith("org.jetbrains.kotlin:kotlin-stdlib:") ||
                it.startsWith("org.jetbrains:annotations:") ||
                it.startsWith("org.jetbrains.kotlinx:kotlinx-coroutines-core") })
    }

    @Test fun uiDoesNotImportDataAdapters() {
        val violations = sources("app").filter {
            "/ui/" in it.invariantSeparatorsPath || it.name.endsWith("ViewModel.kt")
        }
            .flatMap { ArchitectureRules.uiViolations(it.readText()) }
        assertEquals(emptyList<String>(), violations)
    }

    @Test fun rejectsFrameworkImportsInDomain() {
        listOf("android.content.Context", "androidx.room.Entity", "dagger.Module",
            "org.json.JSONObject", "com.google.gson.Gson", "com.koreansignswipe.R").forEach { type ->
            assertTrue("Must reject $type", ArchitectureRules.domainViolations("import $type").isNotEmpty())
        }
    }

    @Test fun rejectsDataImportsAndFullyQualifiedUsageInUi() {
        listOf("import com.koreansignswipe.data.time.SystemClockAdapter as Clock",
            "val clock = com.koreansignswipe.data.time.SystemClockAdapter()").forEach { source ->
            assertTrue(source, ArchitectureRules.uiViolations(source).isNotEmpty())
        }
    }

    @Test fun permitsDomainPortsAndIgnoresCommentsAndStrings() {
        assertEquals(emptyList<String>(), ArchitectureRules.uiViolations(
            "import com.koreansignswipe.domain.port.EpochClock\n// com.koreansignswipe.data.time.Clock\nval text = \"com.koreansignswipe.data.Clock\""
        ))
    }

    @Test fun uiCannotBypassInjectedExternalEffects() {
        listOf("val now = System.currentTimeMillis()", "GlobalScope.launch { work() }",
            "val player = ExoPlayer.Builder(context)", "import androidx.room.Room").forEach { source ->
            assertTrue(source, ArchitectureRules.uiViolations(source).isNotEmpty())
        }
    }

    private fun sources(module: String) = File(root, "$module/src/main/kotlin").walkTopDown()
        .filter { it.isFile && it.extension == "kt" }.toList().also { assertTrue("$module source must exist", it.isNotEmpty()) }
}
