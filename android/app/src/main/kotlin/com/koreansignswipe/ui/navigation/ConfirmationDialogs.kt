package com.koreansignswipe.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.TextAction
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** DG-03: Reset only after this explicit confirmation; Cancel or outside tap changes nothing (UND-10). */
@Composable
fun ResetDialog(busy: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val colors = SignSwipeTheme.colors
    Dialog(onDismissRequest = { if (!busy) onCancel() }) {
        Column(Modifier.width(340.dp).clip(SignSwipeTheme.shapes.card).background(colors.bg).padding(24.dp)) {
            Text(stringResource(R.string.reset_title), style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.reset_body), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DangerButton(stringResource(R.string.reset_confirm), enabled = !busy, onClick = onConfirm, modifier = Modifier.testTag("confirm-reset"))
                TextAction(stringResource(R.string.cancel), onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/** `.danger`: full-width red button. */
@Composable
fun DangerButton(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SignSwipeTheme.colors
    Box(
        modifier.fillMaxWidth().heightIn(min = SignSwipeSizes.primaryButton).clip(SignSwipeTheme.shapes.notice).background(colors.review)
            .alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = colors.raised) }
}
