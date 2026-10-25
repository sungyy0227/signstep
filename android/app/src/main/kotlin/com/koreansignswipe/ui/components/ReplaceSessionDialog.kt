package com.koreansignswipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.koreansignswipe.R
import com.koreansignswipe.ui.theme.SignSwipeTheme

/** DG-02: keep the active session, replace it (records stay), or cancel. */
@Composable
fun ReplaceSessionDialog(onContinue: () -> Unit, onStartNew: () -> Unit, onCancel: () -> Unit, busy: Boolean) {
    val colors = SignSwipeTheme.colors
    Dialog(onDismissRequest = { if (!busy) onCancel() }) {
        Column(
            Modifier.width(340.dp).clip(SignSwipeTheme.shapes.card).background(colors.bg).padding(24.dp),
        ) {
            Text(stringResource(R.string.replace_title), style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.replace_body), style = MaterialTheme.typography.bodyMedium, color = colors.text2)
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.replace_continue), onContinue, enabled = !busy)
                PillButton(stringResource(R.string.replace_new), onStartNew, enabled = !busy, secondary = true)
                TextAction(stringResource(R.string.cancel), onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
