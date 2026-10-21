package com.koreansignswipe.flow

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule

/** Shared steps of the real-app journeys (fresh Room database per test). */
typealias AppRule<A> = AndroidComposeTestRule<ActivityScenarioRule<A>, A>

fun <A : ComponentActivity> AppRule<A>.waitForText(text: String) =
    waitUntil(10_000) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

fun <A : ComponentActivity> AppRule<A>.waitForDescription(description: String) =
    waitUntil(10_000) { onAllNodes(hasContentDescription(description)).fetchSemanticsNodes().isNotEmpty() }

fun <A : ComponentActivity> AppRule<A>.passOnboarding() {
    waitForText("Read the sign.\nSwipe your answer.")
    onNodeWithText("Start").performClick()
    waitForText("Pick a place to explore")
}

/** Shows [name] in the carousel and taps its Start. Controls can sit below the fold, as in the prototype. */
fun <A : ComponentActivity> AppRule<A>.startVisibleCategory(name: String) {
    waitForDescription("Show $name") // the carousel appears once the catalog has been read
    onNodeWithContentDescription("Show $name").performScrollTo().performClick()
    waitForDescription("Start $name")
    onNodeWithContentDescription("Start $name").performScrollTo().performClick()
}

/** Any node whose text or content description contains [fragment]. */
fun containsAnywhere(fragment: String) = SemanticsMatcher("text or description contains '$fragment'") { node ->
    val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        node.config.getOrNull(SemanticsProperties.EditableText)?.text.let { listOfNotNull(it) } +
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    texts.any { it.contains(fragment, ignoreCase = true) }
}
