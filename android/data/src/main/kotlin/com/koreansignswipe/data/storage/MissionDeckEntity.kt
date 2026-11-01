package com.koreansignswipe.data.storage
import androidx.room.*
@Entity(tableName="mission_deck")
data class MissionDeckEntity(@PrimaryKey val id:Int=1,val catalogVersion:String,val orderJson:String,val cursor:Int,val currentMissionId:String?,val source:String,val updatedAt:Long)
@Dao interface MissionDeckDao {
 @Query("SELECT * FROM mission_deck WHERE id=1") suspend fun read():MissionDeckEntity?
 @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun write(row:MissionDeckEntity)
 @Query("DELETE FROM mission_deck") suspend fun clear()
}
