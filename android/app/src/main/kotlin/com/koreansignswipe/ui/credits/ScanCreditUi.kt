package com.koreansignswipe.ui.credits
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
@Composable fun ScanCreditChip(scan:ScanCredits,enabled:Boolean=true){
 val s by scan.state.collectAsStateWithLifecycle()
 TextButton(onClick=scan::details,enabled=enabled,modifier=Modifier.testTag("scan-credits")){Text(stringResource(R.string.scan_count,s.balance?.total?.toString()?:"…"))}
}
@Composable fun ScanCreditDialogs(scan:ScanCredits,onResume:()->Unit){
 val s by scan.state.collectAsStateWithLifecycle()
 if(s.details || s.exhausted) AlertDialog(onDismissRequest=scan::dismiss,title={Text(stringResource(if(s.exhausted)R.string.scan_exhausted else R.string.scan_details))},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
  s.balance?.let{ b->Text(stringResource(R.string.scan_free,b.dailyFreeRemaining,b.dailyFreeLimit));Text(stringResource(R.string.scan_rewards,b.rewardCredits));Text(stringResource(R.string.scan_reset,DateTimeFormatter.ofPattern("MM-dd HH:mm",Locale.getDefault()).withZone(ZoneId.of("Asia/Seoul")).format(Instant.ofEpochMilli(b.resetsAt)))) }
  if(s.offline)Text(stringResource(R.string.scan_offline)+s.balance?.let{ " ("+DateTimeFormatter.ofPattern("MM-dd HH:mm",Locale.getDefault()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it.checkedAt))+")" }.orEmpty())
  if(s.failed)Text(stringResource(R.string.scan_load_failed))
  if(s.balance?.demoAdsEnabled==true)Text(stringResource(R.string.scan_demo_notice))
 }},confirmButton={if(s.balance?.demoAdsEnabled==true)TextButton(onClick={scan.watch(onResume)},enabled=!s.busy,modifier=Modifier.testTag("scan-watch")){Text(stringResource(R.string.scan_watch))}else TextButton(onClick=scan::dismiss){Text(stringResource(R.string.scan_close))}},dismissButton={TextButton(onClick=scan::dismiss){Text(stringResource(R.string.scan_close))}})
 if(s.watching)AlertDialog(onDismissRequest=scan::cancelAd,title={Text(stringResource(R.string.scan_demo_title))},text={Column{Text(stringResource(R.string.scan_demo_notice));Text(stringResource(R.string.scan_wait,s.seconds));if(s.busy)CircularProgressIndicator()}},confirmButton={},dismissButton={TextButton(onClick=scan::cancelAd,enabled=!s.busy){Text(stringResource(R.string.scan_cancel_ad))}})
 if(s.rewarded)AlertDialog(onDismissRequest=scan::dismiss,title={Text(stringResource(R.string.scan_reward_received))},confirmButton={TextButton(onClick=scan::dismiss){Text(stringResource(R.string.scan_close))}})
}
