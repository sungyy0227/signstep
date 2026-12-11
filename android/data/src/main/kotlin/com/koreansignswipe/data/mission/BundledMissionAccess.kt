package com.koreansignswipe.data.mission

import com.koreansignswipe.domain.port.MissionAccessPort

/**
 * The presenter's demo build ships its own short-lived token (from git-ignored `local.properties`), so the demo has no
 * access setup step. A reset still clears what [saved] keeps; the build's token stays. Blank means no build token.
 */
class BundledMissionAccess(token: String, private val saved: MissionAccessPort) : MissionAccessPort {
    private val token = token.trim()
    override val bundled = this.token.isNotEmpty()

    override suspend fun read(): String = if (bundled) token else saved.read()

    override suspend fun write(token: String) {
        if (!bundled) saved.write(token)
    }

    override suspend fun clear() = saved.clear()
}
