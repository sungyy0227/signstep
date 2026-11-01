package com.koreansignswipe.domain.model
data class MissionDeck(val catalogVersion:String,val order:List<String>,val cursor:Int,val currentMissionId:String?,val source:String,val updatedAt:Long)
