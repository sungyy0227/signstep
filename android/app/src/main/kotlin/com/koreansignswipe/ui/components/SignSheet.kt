package com.koreansignswipe.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.koreansignswipe.ui.theme.Hue
import com.koreansignswipe.ui.theme.SignSwipeTheme

/**
 * The app's own sheet for every question and notice (replaces the platform AlertDialog): the same white bottom sheet,
 * drag handle and scrim as the feature guides. [dismissible] false keeps it open while work is in flight.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun SignSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val colors = SignSwipeTheme.colors
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { dismissible })
    ModalBottomSheet(
        onDismissRequest = { if (dismissible) onDismiss() },
        sheetState = state,
        sheetMaxWidth = 500.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.bg,
        contentColor = colors.ink,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim,
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.border) },
    ) {
        Column(
            modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
                .verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 12.dp),
            content = content,
        )
    }
}

/** Small tinted icon and label over a large title, as in the AI scan sheet. */
@Composable
fun SheetHeader(icon: ImageVector, hue: Hue, label: String?, title: String) {
    val colors = SignSwipeTheme.colors
    if (label == null)
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(hue.soft), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = hue.ink, modifier = Modifier.size(24.dp))
        }
    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(hue.soft), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = hue.ink, modifier = Modifier.size(17.dp))
        }
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = hue.ink)
    }
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = colors.ink,
        modifier = Modifier.padding(top = 10.dp, bottom = 10.dp).semantics { heading() })
}

/** Low-emphasis full-width action under the main button. */
@Composable
fun SheetQuietAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                     color: androidx.compose.ui.graphics.Color = SignSwipeTheme.colors.accentInk) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

/** A yes/no question in a sheet: header, body, a main button and a quiet cancel. */
@Composable
fun ConfirmSheet(
    icon: ImageVector,
    hue: Hue,
    label: String?,
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    cancel: String,
    onCancel: () -> Unit,
    danger: Boolean = false,
    confirmTag: String? = null,
) {
    val colors = SignSwipeTheme.colors
    SignSheet(onDismiss = onCancel) {
        SheetHeader(icon, hue, label, title)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.text2, modifier = Modifier.padding(bottom = 22.dp))
        val tag = if (confirmTag != null) Modifier.testTag(confirmTag) else Modifier
        PillButton(confirm, onConfirm, modifier = tag, review = danger)
        SheetQuietAction(cancel, onCancel, color = colors.muted)
    }
}
