package com.koreansignswipe.parity

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 15 acceptance checklist (`android/docs/html-parity-checklist.md`) against its sources: the
 * prototype's actions in `src/app.js`, the HTML-owned requirement ids of the plan's section 5 and the
 * test methods that serve as evidence. An empty or partial checklist cannot pass.
 */
class HtmlParityChecklistTest {
    private val root = File(requireNotNull(System.getProperty("androidProjectRoot")))
    private val checklist = File(root, "docs/html-parity-checklist.md").readLines()
    private val prototype = File(root, "../src/app.js").readText()
    private val parityTest = File(root, "app/src/androidTest/kotlin/com/koreansignswipe/parity/HtmlParityTest.kt").readText()

    private data class Row(val id: String, val evidence: List<String>, val result: String) {
        val passed get() = result == "Passed"
    }

    /** Table rows whose first cell is an id in backticks or a requirement id, with evidence and result last. */
    private val rows: List<Row> = checklist.filter { it.startsWith("| ") && !it.startsWith("| ---") }.mapNotNull { line ->
        val cells = line.trim().removePrefix("|").removeSuffix("|").split(" | ").map { it.trim() }
        val id = cells.first().removeSurrounding("`")
        if (cells.size < 4 || !(cells.first().startsWith("`") || ID.matches(id))) return@mapNotNull null
        Row(id, EVIDENCE.findAll(cells[cells.size - 2]).map { it.groupValues[1] }.toList(), cells.last())
    }
    private val byId = rows.associateBy { it.id }

    /** Every handler of `actions={…}`, the dialog buttons, the zoom buttons and the swipe callbacks. */
    private fun prototypeActions(): Set<String> {
        val block = prototype.substringAfter("const actions={").substringBefore("};actions[action]")
        val handlers = topLevelEntries(block).map { it.substringBefore(':').trim().removeSurrounding("'") }.toSet()
        val zoom = Regex("""action:'(zoom-[a-z]+)'""").findAll(prototype).map { it.groupValues[1] }.toSet()
        val gestures = setOf("swipe-known", "swipe-review", "hold-peek", "photo-tap") // onCommit, onPeek, onTap of SignSwipe.bind
        assertTrue("the prototype still opens dialogs with modal-n buttons", "'modal-'+i" in prototype)
        assertTrue("the prototype still binds the swipe callbacks", "onCommit:" in prototype && "onPeek:" in prototype && "onTap:" in prototype)
        // `meaning` is a leftover handler: no button of the current prototype carries data-action="meaning".
        assertTrue("meaning is never rendered", !Regex("""btn\([^)]*'meaning'""").containsMatchIn(prototype))
        return handlers - "meaning" + zoom + "modal" + gestures
    }

    /** `key:handler` entries of an object literal, split on commas outside brackets and strings. */
    private fun topLevelEntries(block: String): List<String> {
        val entries = mutableListOf<String>()
        var depth = 0
        var quote: Char? = null
        val current = StringBuilder()
        block.forEach { c ->
            when {
                quote != null -> if (c == quote) quote = null
                c == '\'' || c == '`' || c == '"' -> quote = c
                c in "({[" -> depth++
                c in ")}]" -> depth--
                c == ',' && depth == 0 -> { entries += current.toString(); current.clear(); return@forEach }
            }
            current.append(c)
        }
        entries += current.toString()
        return entries.filter { it.isNotBlank() }
    }

    private fun declaredSet(name: String): Set<String> =
        Regex("""val $name = setOf\(([^)]*)\)""").find(parityTest)!!.groupValues[1].let { body ->
            Regex("\"([a-z-]+)\"").findAll(body).map { it.groupValues[1] }.toSet()
        }

    @Test fun parityTestCoversEveryPrototypeAction() {
        val actions = prototypeActions()
        assertTrue("found the prototype actions", actions.size > 40)
        assertEquals(actions, declaredSet("PROTOTYPE_ACTIONS"))
        val journey = declaredSet("PROTOTYPE_ACTIONS") - declaredSet("FAULT_ACTIONS")
        journey.forEach { action ->
            assertTrue("HtmlParityTest reaches $action", Regex("""(act\("$action"\)|done \+= "$action")""").containsMatchIn(parityTest))
        }
    }

    @Test fun checklistNamesEveryActionAndRequirement() {
        val missing = (prototypeActions() + HTML_REQUIREMENTS).filter { it !in byId }
        assertTrue("checklist rows missing: $missing", missing.isEmpty())
    }

    @Test fun everyRowPassedWithEvidenceThatExists() {
        val tests = listOf("app/src/test", "app/src/androidTest", "data/src/test", "data/src/androidTest", "domain/src/test")
            .flatMap { File(root, it).walkTopDown().filter { file -> file.extension == "kt" }.toList() }
            .groupBy({ it.nameWithoutExtension }, { it.readText() }) // JVM and device tests may share a class name
            .mapValues { (_, sources) -> sources.joinToString(System.lineSeparator()) }
        assertTrue(rows.size >= HTML_REQUIREMENTS.size)
        assertTrue("every checklist row passed: ${rows.filterNot { it.passed }.map { it.id }}", rows.all { it.passed })
        rows.forEach { row ->
            assertTrue("${row.id} names its evidence", row.evidence.isNotEmpty())
            row.evidence.forEach { reference ->
                val (type, method) = reference.split('.')
                val source = tests[type] ?: error("${row.id}: no test class $type")
                assertTrue("${row.id}: $type has no test $method", Regex("""fun `?$method`?\(""").containsMatchIn(source))
            }
        }
    }

    private companion object {
        val ID = Regex("""(FR|SC|DG|ER|EM)-\d{2}""")
        val EVIDENCE = Regex("""`([A-Z][A-Za-z]+\.[a-z][A-Za-z0-9]+)`""")

        /** Section 5.1/5.2 of the plan that the HTML prototype owns: FR-01..23, its 9 screens, 4 dialogs, errors and empty states. */
        val HTML_REQUIREMENTS = (1..23).map { "FR-%02d".format(it) } + (1..9).map { "SC-%02d".format(it) } +
            (1..4).map { "DG-%02d".format(it) } + (1..10).map { "ER-%02d".format(it) } + (1..5).map { "EM-%02d".format(it) }
    }
}
