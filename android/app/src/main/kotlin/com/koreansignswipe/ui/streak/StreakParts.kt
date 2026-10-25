package com.koreansignswipe.ui.streak

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.domain.model.DayMark
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** `.flame`: soft orange fill with an orange outline (the prototype's streak icon). */
@Composable
fun Flame(size: Dp, strokeWidth: Float = 1.7f, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val vector = remember(colors.streak, colors.streakSoft, strokeWidth) {
        ImageVector.Builder("flame", 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = PathParser().parsePathString("M12 3c1 3 5 5.5 5 10a5 5 0 0 1-10 0c0-2.5 1.3-3.8 2.5-5 .2 1.8 1 3 2.5 3 0-3.2-1.2-5.5 0-8z").toNodes(),
            fill = SolidColor(colors.streakSoft), stroke = SolidColor(colors.streak), strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
    Image(rememberVectorPainter(vector), contentDescription = null, modifier = modifier.size(size))
}

/**
 * `.week`: Monday to Sunday. Studied days are filled with a check, today is outlined, days still ahead
 * are dashed. Read as one sentence by TalkBack.
 */
@Composable
fun WeekStrip(week: List<DayMark>, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val studied = week.count { it.studied }
    val description = stringResource(R.string.week_description, studied)
    val labels = stringResource(R.string.weekday_initials)
    Row(modifier.fillMaxWidth().semantics { contentDescription = description }, horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEachIndexed { index, day ->
            Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(labels[index].toString(), style = MaterialTheme.typography.labelSmall, color = colors.muted)
                val shape = SignSwipeTheme.shapes.round
                Box(
                    Modifier.size(SignSwipeSizes.dayDot).clip(shape)
                        .background(when {
                            day.studied -> colors.streakSoft
                            day.isToday -> colors.raised
                            day.isFuture -> Color.Transparent
                            else -> colors.back
                        })
                        .then(when {
                            day.isToday -> Modifier.border(2.dp, colors.streak, shape)
                            day.isFuture -> Modifier.border(1.5.dp, Color(0xFFC7CCD3), shape)
                            else -> Modifier
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (day.studied) Icon(SignIcons.checkBold, contentDescription = null, tint = Color(0xFFA8461A), modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/** `.cal-grid`: a Monday-first month; goal days dark orange, studied days soft orange, today outlined, future faint. */
@Composable
fun MonthCalendar(days: List<DayMark>, goal: Int, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    val labels = stringResource(R.string.weekday_initials)
    val lead = days.firstOrNull()?.date?.dayOfWeek?.value?.minus(1) ?: 0
    val cells: List<DayMark?> = List(lead) { null } + days
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            labels.forEach { Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = colors.muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { day?.let { CalendarDay(it, goal) } } }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CalendarDay(day: DayMark, goal: Int) {
    val colors = SignSwipeTheme.colors
    val shape = SignSwipeTheme.shapes.round
    val goalMet = day.count >= goal
    val description = if (day.studied) pluralStringResource(R.plurals.calendar_day, day.count, day.date.dayOfMonth, day.count)
        else day.date.dayOfMonth.toString()
    Box(
        Modifier.size(34.dp).clip(shape)
            .background(when {
                goalMet -> colors.streakStrong
                day.studied -> colors.streakSoft
                else -> Color.Transparent
            })
            .then(if (day.isToday) Modifier.border(2.dp, colors.ink, shape) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.bodySmall,
            fontWeight = if (day.studied) FontWeight.Bold else FontWeight.Normal,
            color = when {
                goalMet -> colors.raised
                day.studied -> Color(0xFF7A2F0E)
                day.isFuture -> Color(0xFFB8BEC6)
                else -> colors.text2
            })
    }
}

/** `.legend` under the calendar. */
@Composable
fun CalendarLegend(goal: Int) {
    val colors = SignSwipeTheme.colors
    Row(Modifier.padding(top = 12.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LegendItem(colors.streakStrong, null, stringResource(R.string.legend_goal, goal))
        LegendItem(colors.streakSoft, null, stringResource(R.string.legend_studied))
        LegendItem(null, colors.ink, stringResource(R.string.legend_today))
    }
}

@Composable
private fun LegendItem(fill: Color?, ring: Color?, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(9.dp).clip(SignSwipeTheme.shapes.round)
            .then(if (fill != null) Modifier.background(fill) else Modifier)
            .then(if (ring != null) Modifier.border(2.dp, ring, SignSwipeTheme.shapes.round) else Modifier))
        Text(label, style = MaterialTheme.typography.bodySmall, color = SignSwipeTheme.colors.text2)
    }
}

