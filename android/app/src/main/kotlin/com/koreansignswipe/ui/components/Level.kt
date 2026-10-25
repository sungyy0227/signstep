package com.koreansignswipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.MemoryLevel
import com.koreansignswipe.domain.model.MemoryStage
import com.koreansignswipe.ui.theme.SignSwipeTheme

@Composable
fun stageName(stage: MemoryStage): String = stringResource(when (stage) {
    MemoryStage.LEARNING -> R.string.stage_learning
    MemoryStage.ALMOST_THERE -> R.string.stage_almost
    MemoryStage.MASTERED -> R.string.stage_mastered
})

/** `.chip-tag`: the stage name, red while to review (levels 1–2), green once known. */
@Composable
fun StageChip(stage: MemoryStage, known: Boolean, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    Text(stageName(stage), style = MaterialTheme.typography.labelSmall, color = if (known) colors.knownInk else colors.reviewInk,
        modifier = modifier.clip(SignSwipeTheme.shapes.tag).background(if (known) colors.knownSoft else colors.reviewSoft)
            .padding(horizontal = 9.dp, vertical = 3.dp))
}

/** `.level-dots`: five dots, the first [level] filled. */
@Composable
fun LevelDots(level: Int, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.level_of_five, level)
    Row(modifier.semantics { contentDescription = description }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        (1..MemoryLevel.MAX).forEach { i -> Dot(if (i <= level) colors.known else Color(0xFFDADDE2)) }
    }
}

@Composable
private fun Dot(color: Color) = Box(Modifier.size(7.dp).clip(SignSwipeTheme.shapes.round).background(color))
