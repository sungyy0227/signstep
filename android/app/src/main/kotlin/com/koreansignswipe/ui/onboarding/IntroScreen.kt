package com.koreansignswipe.ui.onboarding

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.koreansignswipe.R
import com.koreansignswipe.ui.theme.Green
import com.koreansignswipe.ui.theme.Muted
import com.koreansignswipe.ui.theme.Paper

/** Phase 1 visual foundation. Navigation and persistence arrive in Phase 4. */
@Composable
fun IntroScreen() {
    Box(
        Modifier.fillMaxSize().background(Paper).testTag("intro-paper")
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 430.dp).fillMaxSize()) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            ) {
                Spacer(Modifier.height(22.dp))
                Box(
                    Modifier.size(42.dp).background(Green, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.brand_mark), color = Paper, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(23.dp))
                Text(stringResource(R.string.intro_kicker), color = Muted, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.intro_title), style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.intro_subtitle), color = Muted,
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(25.dp))
                FirstScene()
                Spacer(Modifier.height(27.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.swipe_left_hint), color = Color(0xFFC55B37),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.swipe_right_hint), color = Green,
                        style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.intro_hint), style = MaterialTheme.typography.bodySmall,
                    color = Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(24.dp))
            }
            Column(Modifier.padding(horizontal = 24.dp).padding(top = 10.dp, bottom = 14.dp)) {
                Button(
                    onClick = {}, enabled = false,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(15.dp),
                    colors = ButtonDefaults.buttonColors(
                        disabledContainerColor = Green.copy(alpha = 0.4f),
                        disabledContentColor = Color.White,
                    ),
                ) { Text(stringResource(R.string.intro_start)) }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.intro_footer), color = Muted, fontSize = 11.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FirstScene() {
    val assets = LocalContext.current.assets
    // One bundled first-screen photograph; the catalog/image-loading port is Phase 2.
    val bitmap = remember(assets) {
        assets.open("scenes/g01.jpg").use { stream ->
            requireNotNull(BitmapFactory.decodeStream(stream)) { "Bundled first scene is invalid" }.asImageBitmap()
        }
    }
    Box(Modifier.padding(horizontal = 9.dp).rotate(-4f)
        .background(Color(0xFFFFFEFA), RoundedCornerShape(4.dp)).padding(9.dp)) {
        Image(bitmap, stringResource(R.string.first_scene_description),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(165.dp).background(Color(0xFFE6E6DC)).testTag("first-scene"))
        Text(stringResource(R.string.practice_scene), fontSize = 9.sp, letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                .background(Color(0xFFFFFEFA), RoundedCornerShape(3.dp)).padding(horizontal = 7.dp, vertical = 5.dp))
    }
}
