package com.koreansignswipe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.AppBar
import com.koreansignswipe.ui.components.IconAction
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import com.koreansignswipe.ui.theme.cardShadow

/** SC-08 entry with "How swiping works" only. Voice, reset and language rows are Phases 10, 12 and 16. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onHowSwipingWorks: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val shapes = SignSwipeTheme.shapes
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(R.string.settings_title), leading = { IconAction(SignIcons.back, stringResource(R.string.go_back), onBack) })
        Column(Modifier.padding(horizontal = SignSwipeSizes.screenPadding, vertical = 4.dp)
            .cardShadow(shapes.card, colors, 8.dp).clip(shapes.card).background(colors.surface).padding(horizontal = 18.dp, vertical = 2.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onHowSwipingWorks),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.how_swiping_works), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    color = colors.ink, modifier = Modifier.weight(1f))
                Icon(SignIcons.arrow, contentDescription = null, tint = colors.muted, modifier = Modifier.size(16.dp))
            }
        }
    }
}
