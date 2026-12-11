package com.koreansignswipe.domain.port

import com.koreansignswipe.domain.model.*

interface MissionJudgePort {
    suspend fun evaluate(
        missionId: String,
        missionVersion: String,
        attemptId: String,
        photo: ByteArray,
        token: String,
    ): MissionEvaluationResult
}

interface MissionCatalogPort {
    suspend fun read(locale: String): List<FieldMission>
}

interface MissionAccessPort {
    /** True when this build carries its own token: the screens then offer no way to enter or delete one. */
    val bundled: Boolean
        get() = false

    suspend fun read(): String

    suspend fun write(token: String)

    suspend fun clear()
}

interface MissionPhotoPort {
    suspend fun create(): String

    suspend fun normalize(key: String): ByteArray

    suspend fun read(key: String): ByteArray

    suspend fun delete(key: String)

    suspend fun prune()

    suspend fun clearAll() = prune()
}

interface MissionPrivacyPort {
    suspend fun clear()
}

object NoMissionPrivacy : MissionPrivacyPort {
    override suspend fun clear() {}
}
