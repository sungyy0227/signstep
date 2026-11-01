package com.koreansignswipe.data.mission
import com.koreansignswipe.data.storage.*
import com.koreansignswipe.domain.model.MissionDeck
import com.koreansignswipe.domain.port.MissionDeckStore
import org.json.JSONArray
class RoomMissionDeckStore(private val db:SignSwipeDatabase):MissionDeckStore {
 override suspend fun read():MissionDeck?=db.deckDao().read()?.let{r->
  val order=JSONArray(r.orderJson);MissionDeck(r.catalogVersion,(0 until order.length()).map{order.getString(it)},r.cursor,r.currentMissionId,r.source,r.updatedAt)
 }
 override suspend fun write(deck:MissionDeck){db.deckDao().write(MissionDeckEntity(catalogVersion=deck.catalogVersion,orderJson=JSONArray(deck.order).toString(),cursor=deck.cursor,currentMissionId=deck.currentMissionId,source=deck.source,updatedAt=deck.updatedAt))}
 override suspend fun clear()=db.deckDao().clear()
}
