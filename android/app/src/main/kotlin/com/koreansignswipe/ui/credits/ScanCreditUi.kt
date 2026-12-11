package com.koreansignswipe.ui.credits
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.koreansignswipe.ui.theme.SignIcons
import com.koreansignswipe.ui.theme.SignSwipeSizes
import com.koreansignswipe.ui.theme.SignSwipeTheme
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koreansignswipe.R
import com.koreansignswipe.ui.components.PillButton
import com.koreansignswipe.ui.components.SheetHeader
import com.koreansignswipe.ui.components.SheetQuietAction
import com.koreansignswipe.ui.components.SignSheet
import com.koreansignswipe.ui.theme.Hue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
/** The app bar's remaining scans: a soft blue pill that keeps its whole label on one line and opens the details. */
@Composable fun ScanCreditChip(scan:ScanCredits,enabled:Boolean=true){
 val s by scan.state.collectAsStateWithLifecycle()
 val colors=SignSwipeTheme.colors
 LaunchedEffect(scan){scan.reenter()}
 Box(Modifier.heightIn(min=SignSwipeSizes.minTouch).clickable(enabled=enabled,role=Role.Button,onClick=scan::details).testTag("scan-credits")
   .alpha(if(enabled)1f else 0.4f),contentAlignment=Alignment.Center){
  Row(Modifier.clip(SignSwipeTheme.shapes.pill).background(colors.accentSoft).padding(horizontal=11.dp,vertical=6.dp),
   verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
   Icon(SignIcons.scan,null,tint=colors.accentInk,modifier=Modifier.size(14.dp))
   Text(stringResource(R.string.scan_count,s.balance?.takeIf{!s.stale}?.total?.toString()?:"…"),style=MaterialTheme.typography.labelMedium,
    fontWeight=FontWeight.SemiBold,color=colors.accentInk,maxLines=1,softWrap=false)
  }
 }
}
/** The AI scan sheets: balance (also when none are left), an optional demo countdown, and the +1 confirmation. */
@Composable fun ScanCreditDialogs(scan:ScanCredits,onResume:()->Unit){
 val s by scan.state.collectAsStateWithLifecycle()
 val colors=SignSwipeTheme.colors
 if(s.details || s.exhausted) SignSheet(onDismiss=scan::dismiss,dismissible=!s.busy,modifier=Modifier.testTag("scan-sheet")){
  val b=s.balance
  val left=b?.total
  SheetHeader(SignIcons.scan,colors.browseHue,stringResource(R.string.scan_details),
   if(s.exhausted || left==0)stringResource(R.string.scan_exhausted) else if(left!=null)pluralStringResource(R.plurals.scan_left,left,left) else stringResource(R.string.scan_details))
  if(b!=null) Row(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.surface).padding(16.dp),
   verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
   Column(Modifier.widthIn(min=64.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text(b.total.toString(),style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Bold,color=colors.ink)
    Text(stringResource(R.string.scan_left_unit),style=MaterialTheme.typography.labelSmall,color=colors.muted)
   }
   Box(Modifier.width(1.dp).height(64.dp).background(colors.border))
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(12.dp)){
    Column{
     SheetLine(stringResource(R.string.scan_free),"${b.dailyFreeRemaining} / ${b.dailyFreeLimit}")
     Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
      repeat(b.dailyFreeLimit.coerceIn(1,10)){ i-> Box(Modifier.weight(1f).height(6.dp).clip(SignSwipeTheme.shapes.pill).background(if(i<b.dailyFreeRemaining)colors.accent else colors.border)) }
     }
    }
    SheetLine(stringResource(R.string.scan_rewards),b.rewardCredits.toString())
   }
  }
  Row(Modifier.fillMaxWidth().padding(top=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
   Text(stringResource(R.string.scan_shared),style=MaterialTheme.typography.bodySmall,color=colors.muted)
   FeatureTag(stringResource(R.string.interpret_title),colors.interpretHue)
   FeatureTag(stringResource(R.string.mission_title),colors.missionHue)
  }
  if(b!=null) Row(Modifier.padding(top=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
   Icon(SignIcons.clock,null,tint=colors.text2,modifier=Modifier.size(16.dp))
   Text(stringResource(R.string.scan_reset,b.dailyFreeLimit),style=MaterialTheme.typography.bodySmall,color=colors.text2)
  }
  if(s.offline)Text(stringResource(R.string.scan_offline),style=MaterialTheme.typography.bodySmall,color=colors.errorInk,modifier=Modifier.padding(top=10.dp))
  else if(s.failed)Text(stringResource(R.string.scan_load_failed),style=MaterialTheme.typography.bodySmall,color=colors.errorInk,modifier=Modifier.padding(top=10.dp))
  Spacer(Modifier.height(20.dp))
  val demo=b?.demoAdsEnabled==true
  val out=s.exhausted || left==0
  if(demo && out){
   PillButton(stringResource(R.string.scan_watch),{scan.watch(onResume)},enabled=!s.busy,icon=SignIcons.play,modifier=Modifier.testTag("scan-watch"))
   SheetQuietAction(stringResource(R.string.scan_close),scan::dismiss,enabled=!s.busy,color=colors.muted)
  } else {
   PillButton(stringResource(R.string.scan_done),scan::dismiss,enabled=!s.busy)
   if(demo)PillButton(stringResource(R.string.scan_watch),{scan.watch(onResume)},enabled=!s.busy,icon=SignIcons.play,tonal=true,
    modifier=Modifier.padding(top=10.dp).testTag("scan-watch"))
  }
  if(demo)Text(stringResource(R.string.scan_demo_notice),style=MaterialTheme.typography.labelSmall,color=colors.faint,
   textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().padding(top=4.dp))
 }
 if(s.watching)SignSheet(onDismiss=scan::cancelAd,dismissible=!s.busy){
  SheetHeader(SignIcons.play,colors.browseHue,stringResource(R.string.scan_demo_title),stringResource(R.string.scan_wait,s.seconds))
  Text(stringResource(R.string.scan_demo_notice),style=MaterialTheme.typography.bodySmall,color=colors.faint)
  SheetQuietAction(stringResource(R.string.scan_cancel_ad),scan::cancelAd,enabled=!s.busy,color=colors.muted)
 }
 if(s.rewarded)SignSheet(onDismiss=scan::dismiss){
  Row(Modifier.fillMaxWidth().clip(SignSwipeTheme.shapes.notice).background(colors.accentSoft).padding(16.dp),
   verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
   Box(Modifier.size(44.dp).clip(SignSwipeTheme.shapes.round).background(colors.accent),contentAlignment=Alignment.Center){
    Icon(SignIcons.checkBold,null,tint=colors.raised,modifier=Modifier.size(22.dp))
   }
   Text(stringResource(R.string.scan_reward_received),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,color=colors.ink)
  }
  PillButton(stringResource(R.string.scan_done),scan::dismiss,modifier=Modifier.padding(top=18.dp))
 }
}
@Composable private fun SheetLine(label:String,value:String){
 val colors=SignSwipeTheme.colors
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
  Text(label,style=MaterialTheme.typography.bodyMedium,color=colors.text2)
  Text(value,style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold,color=colors.ink)
 }
}
@Composable private fun FeatureTag(text:String,hue:Hue){
 Text(text,style=MaterialTheme.typography.labelSmall,fontWeight=FontWeight.SemiBold,color=hue.ink,maxLines=1,
  modifier=Modifier.clip(SignSwipeTheme.shapes.pill).background(hue.soft).padding(horizontal=9.dp,vertical=4.dp))
}
