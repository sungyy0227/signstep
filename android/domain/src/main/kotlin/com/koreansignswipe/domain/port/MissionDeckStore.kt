package com.koreansignswipe.domain.port
import com.koreansignswipe.domain.model.MissionDeck
interface MissionDeckStore { suspend fun read():MissionDeck?; suspend fun write(deck:MissionDeck); suspend fun clear() }
class MemoryMissionDeckStore:MissionDeckStore { private var deck:MissionDeck?=null;override suspend fun read()=deck;override suspend fun write(deck:MissionDeck){this.deck=deck};override suspend fun clear(){deck=null} }
