package com.koreansignswipe.domain.policy

import com.koreansignswipe.domain.application.ExecuteLearningCommand
import com.koreansignswipe.domain.model.CommandEnvelope
import com.koreansignswipe.domain.model.CommandResult
import com.koreansignswipe.domain.model.LearningCommand
import com.koreansignswipe.domain.model.LearningStatus
import com.koreansignswipe.domain.model.ReviewScope
import com.koreansignswipe.domain.model.SessionId
import com.koreansignswipe.domain.model.SessionRequest
import com.koreansignswipe.domain.model.StoreFailure
import com.koreansignswipe.domain.model.UndoEffect
import com.koreansignswipe.domain.model.UndoToken
import com.koreansignswipe.domain.model.VersionedLearning
import com.koreansignswipe.fixtures.FixedClock
import com.koreansignswipe.fixtures.FixtureCards
import com.koreansignswipe.fixtures.FixtureCatalog
import com.koreansignswipe.fixtures.InMemoryLearningStore
import com.koreansignswipe.fixtures.SequenceIds
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * QLT-05: long seeded runs of every learning command, with store failures, lost responses, Retry, stale
 * Undo tokens and a clock that jumps days. After each step the saved learning must keep its invariants,
 * the revision must move only on a real write, and nothing but a write may change the state. A failing
 * seed is printed with its last steps; keep it in android/test-fixtures/failing-seeds.json as a regression.
 */
class GeneratedCommandSequenceTest {
    private val day = 86_400_000L

    /** What the runs actually did, so a generator that only produces rejections cannot pass silently. */
    private val seen = mutableMapOf<String, Int>()

    @Test fun generatedSeedsKeepInvariants() {
        (1..30).forEach { run(seed = it.toLong(), steps = 1_500) }
        println("generated outcomes: ${seen.toSortedMap()}")
        listOf("classify Applied", "acknowledge Applied", "undo Applied", "undo Rejected", "correct Applied", "skip Applied",
            "quiz Applied", "reset Applied", "retry AlreadyApplied", "retry Applied", "start Applied").forEach {
            assertTrue("never produced: $it (${seen.toSortedMap()})", (seen[it] ?: 0) > 0)
        }
    }

    @Test fun keptFailingSeedsStayFixed() {
        val file = File("../test-fixtures/failing-seeds.json")
        assertTrue("seed file ${file.absolutePath}", file.exists())
        val seeds = Regex("\"seed\"\\s*:\\s*(-?\\d+)").findAll(file.readText()).map { it.groupValues[1].toLong() }.toList()
        seeds.forEach { run(it, steps = 3_000) }
    }

    private fun run(seed: Long, steps: Int) = runBlocking {
        val random = Random(seed)
        val store = InMemoryLearningStore()
        val clock = FixedClock(1_000L)
        val executor = ExecuteLearningCommand(store, FixtureCatalog(), clock, SequenceIds("s$seed"))
        val catalogIds = FixtureCards.all.map { it.id }.toSet()
        val sessionsSeen = mutableSetOf<SessionId>()
        val log = ArrayDeque<String>()
        var token: UndoToken? = null
        var staleToken: UndoToken? = null
        var failed: CommandEnvelope? = null

        fun check(step: Int, before: VersionedLearning, commitsBefore: Int, result: CommandResult?) {
            val now = store.snapshot
            fun broken(why: String): Nothing = fail("seed $seed step $step: $why\n  last steps:\n    " + log.joinToString("\n    ")) as Nothing
            now.state.invariantViolations().takeIf { it.isNotEmpty() }?.let { broken("invariants $it") }
            if (now.revision != store.commits.toLong()) broken("revision ${now.revision} != writes ${store.commits}")
            val wrote = store.commits - commitsBefore
            if (wrote > 1) broken("one step wrote $wrote times")
            if (wrote == 0 && now != before) broken("state changed without a write")
            if (!catalogIds.containsAll(now.state.records.keys)) broken("record outside the catalog")
            val session = now.state.session
            if (session != null && session.id !in sessionsSeen) {
                if (before.state.session?.id == session.id) broken("session id appeared twice")
                sessionsSeen += session.id
            }
            if (result is CommandResult.Applied && result.current != now) broken("Applied reports a state that is not saved")
        }

        fun track(result: CommandResult) {
            when (result) {
                is CommandResult.Applied, is CommandResult.AlreadyApplied -> {
                    val envelope = if (result is CommandResult.Applied) result.envelope else (result as CommandResult.AlreadyApplied).envelope
                    val revision = if (result is CommandResult.Applied) result.current.revision else (result as CommandResult.AlreadyApplied).current.revision
                    failed = null
                    when (val effect = envelope.undoEffect) {
                        is UndoEffect.Issue -> { staleToken = token ?: staleToken; token = effect.token(envelope.commandId, revision) }
                        UndoEffect.Keep -> token = token?.copy(savedRevision = revision)
                        UndoEffect.Expire -> { staleToken = token ?: staleToken; token = null }
                    }
                }
                is CommandResult.Conflict -> { failed = null; token = null }
                is CommandResult.Failed -> failed = result.envelope
                else -> Unit
            }
        }

        repeat(steps) { step ->
            if (random.nextInt(10) == 0) clock.advanceBy(random.nextLong(0, 3 * day))
            when (random.nextInt(20)) {
                0 -> store.failNextCommit = StoreFailure.IO
                1 -> store.loseNextResponse = true
            }
            val before = store.snapshot
            val commitsBefore = store.commits
            val state = before.state
            val session = state.session
            val current = session?.currentCardId
            val anyCard = FixtureCards.all.random(random).id
            val pendingFailed = failed
            val (label, result) = when {
                pendingFailed != null && random.nextBoolean() -> "retry ${pendingFailed.change.command::class.simpleName}" to executor.retry(pendingFailed)
                else -> {
                    if (pendingFailed != null) failed = null // Cancel
                    when (random.nextInt(100)) {
                        in 0..11 -> {
                            val request = when (random.nextInt(4)) {
                                0 -> SessionRequest.Review(ReviewScope.All)
                                1 -> SessionRequest.Browse(FixtureCards.categories.random(random).id, 0)
                                else -> SessionRequest.NewInCategory(FixtureCards.categories.random(random).id)
                            }
                            "start $request" to executor.startSession(request, replaceActive = random.nextBoolean())
                        }
                        in 12..49 -> {
                            val card = if (random.nextInt(8) == 0) anyCard else current ?: anyCard
                            val status = if (random.nextBoolean()) LearningStatus.KNOWN else LearningStatus.REVIEW
                            "classify $card $status" to executor.execute(LearningCommand.Classify(session?.id ?: SessionId("none"), card, status))
                        }
                        in 50..64 -> {
                            val card = state.pendingAnswer ?: anyCard
                            "acknowledge $card" to executor.execute(LearningCommand.AcknowledgeAnswer(session?.id ?: SessionId("none"), card))
                        }
                        in 65..74 -> {
                            val used = if (random.nextInt(4) == 0) staleToken ?: token else token
                            if (used == null) "no undo" to null else "undo ${used.classifiedCardId} @${used.savedRevision}" to executor.execute(LearningCommand.Undo(used))
                        }
                        in 75..79 -> {
                            val used = token
                            if (used == null) "no correction" to null
                            else "correct ${used.classifiedCardId}" to executor.execute(LearningCommand.CorrectKnownToReview(used, used.classifiedCardId))
                        }
                        in 80..84 -> "skip ${current ?: anyCard}" to executor.execute(LearningCommand.SkipImage(session?.id ?: SessionId("none"), current ?: anyCard))
                        in 85..97 -> {
                            val chosen = if (random.nextBoolean()) anyCard else FixtureCards.all.random(random).id
                            "quiz $anyCard→$chosen" to executor.execute(LearningCommand.AnswerQuiz(anyCard, chosen, "item-$anyCard"))
                        }
                        else -> "reset" to executor.reset()
                    }
                }
            }
            seen.merge("${label.substringBefore(' ')} ${result?.let { it::class.simpleName }}", 1, Int::plus)
            log.addLast("#$step $label → ${result?.let { it::class.simpleName }} (rev ${before.revision}→${store.snapshot.revision})")
            if (log.size > 12) log.removeFirst()
            val restored = (result as? CommandResult.Applied)?.envelope?.change?.command
            val restoredFrom = (restored as? LearningCommand.Undo)?.token ?: (restored as? LearningCommand.CorrectKnownToReview)?.token
            if (restoredFrom != null && restoredFrom.savedRevision != before.revision) {
                fail("seed $seed step $step: a snapshot from revision ${restoredFrom.savedRevision} overwrote revision ${before.revision}")
            }
            result?.let(::track)
            check(step, before, commitsBefore, result)
        }
        assertEquals(store.commits.toLong(), store.snapshot.revision)
    }
}
