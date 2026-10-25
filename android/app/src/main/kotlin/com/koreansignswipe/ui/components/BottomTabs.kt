package com.koreansignswipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.koreansignswipe.R
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

enum class AppTab { LEARN, RECORDS, SETTINGS }

/** `.nav`: Learn · My words · Settings with an icon over each label; the current tab is not clickable. */
@Composable
fun BottomTabs(active: AppTab, onSelect: (AppTab) -> Unit) {
    val colors = SignSwipeTheme.colors
    val description = stringResource(R.string.tabs_description)
    Column(Modifier.fillMaxWidth().background(colors.bg).semantics { contentDescription = description }) {
        HorizontalDivider(color = colors.line, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().height(SignSwipeSizes.tabBar)) {
            Tab(SignIcons.home, stringResource(R.string.tab_learn), active == AppTab.LEARN) { onSelect(AppTab.LEARN) }
            Tab(SignIcons.book, stringResource(R.string.tab_records), active == AppTab.RECORDS) { onSelect(AppTab.RECORDS) }
            Tab(SignIcons.settings, stringResource(R.string.tab_settings), active == AppTab.SETTINGS) { onSelect(AppTab.SETTINGS) }
        }
    }
}

@Composable
private fun RowScope.Tab(icon: ImageVector, text: String, active: Boolean, onClick: () -> Unit) {
    val colors = SignSwipeTheme.colors
    val tint = if (active) colors.accentTab else colors.faint
    Column(
        Modifier.weight(1f).fillMaxSize().clickable(enabled = !active, role = Role.Tab, onClick = onClick).semantics { selected = active },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, color = tint)
    }
}
