package com.koreansignswipe.domain.policy
import com.koreansignswipe.domain.model.MissionDeck
import kotlin.random.Random
class MissionDeckPolicy(private val random:Random=Random.Default) {
 private fun reconcile(d:MissionDeck?, ids:List<String>,version:String,now:Long):MissionDeck {
  val valid=ids.distinct()
  if(d==null)return MissionDeck(version,valid.shuffled(random),0,null,"draw",now)
  val prefix=d.order.take(d.cursor.coerceIn(0,d.order.size)).filter{it in valid}.distinct()
  val remaining=d.order.drop(d.cursor.coerceIn(0,d.order.size)).filter{it in valid && it !in prefix}.distinct()
  val added=valid.filterNot{it in prefix || it in remaining}
  val rest=if(added.isEmpty())remaining else (remaining+added).shuffled(random)
  return d.copy(catalogVersion=version,order=prefix+rest,cursor=prefix.size,currentMissionId=d.currentMissionId?.takeIf{it in valid})
 }
 private fun advance(d:MissionDeck,ids:List<String>,now:Long):MissionDeck {
  if(ids.isEmpty())return d.copy(order=emptyList(),cursor=0,currentMissionId=null,updatedAt=now)
  var order=d.order;var cursor=d.cursor
  while(cursor<order.size && order[cursor]==d.currentMissionId && ids.distinct().size>1)cursor++
  if(cursor>=order.size){
   order=ids.distinct().shuffled(random);cursor=0
   if(order.size>1 && order.first()==d.currentMissionId)order=order.drop(1)+order.first()
  }
  return d.copy(order=order,cursor=cursor+1,currentMissionId=order[cursor],source="draw",updatedAt=now)
 }
 fun draw(d:MissionDeck?,ids:List<String>,version:String,now:Long)=advance(reconcile(d,ids,version,now),ids,now)
 fun restore(d:MissionDeck?,ids:List<String>,version:String,now:Long):MissionDeck {
  val normalized=reconcile(d,ids,version,now)
  return if(normalized.currentMissionId==null)advance(normalized,ids,now) else normalized
 }
 fun pick(d:MissionDeck?,ids:List<String>,version:String,id:String,now:Long):MissionDeck {
  require(id in ids);return reconcile(d,ids,version,now).copy(currentMissionId=id,source="pick",updatedAt=now)
 }
}
