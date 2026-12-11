package com.koreansignswipe.mission

import com.koreansignswipe.ui.mission.splitMissionPrompt
import org.junit.Assert.assertEquals
import org.junit.Test

/** The mission card shows the situation large and the closing request on its own line, in every app language. */
class MissionPromptTest {
    @Test
    fun englishSplitsBeforeTheLastSentence() =
        assertEquals(
            "You want to wear traditional Korean clothing for a few hours and return it afterwards." to "Find a place that offers this.",
            splitMissionPrompt("You want to wear traditional Korean clothing for a few hours and return it afterwards. Find a place that offers this."),
        )

    @Test
    fun japaneseSplitsAfterTheFirstFullStop() =
        assertEquals(
            "いれたてのコーヒーを一杯飲みたいです。" to "注文できる場所を探しましょう。",
            splitMissionPrompt("いれたてのコーヒーを一杯飲みたいです。注文できる場所を探しましょう。"),
        )

    @Test
    fun chineseSplitsAtThePleaseClauseAndClosesTheSituation() {
        assertEquals("你想喝一杯现做咖啡。" to "请找到供应咖啡的地方。", splitMissionPrompt("你想喝一杯现做咖啡，请找到供应咖啡的地方。"))
        assertEquals("你想喝一杯現做咖啡。" to "請找到供應咖啡的地方。", splitMissionPrompt("你想喝一杯現做咖啡，請找到供應咖啡的地方。"))
    }

    @Test
    fun aSingleSentenceStaysWhole() =
        assertEquals("Find a pharmacy." to null, splitMissionPrompt("Find a pharmacy."))
}
