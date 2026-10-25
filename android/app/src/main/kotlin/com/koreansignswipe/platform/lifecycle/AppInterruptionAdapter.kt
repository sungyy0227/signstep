package com.koreansignswipe.platform.lifecycle

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.koreansignswipe.domain.application.StopKorean
import com.koreansignswipe.domain.model.StopReason
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Leaving the screen (home key, recent apps, screen lock) stops the clip, and nothing restarts on return
 * (AUD-10, UI-10). Focus loss and unplugged headphones are stopped by the player itself (AUD-11).
 * Learning is untouched: it is already saved per command.
 */
class AppInterruptionAdapter @Inject constructor(private val stop: StopKorean) : DefaultLifecycleObserver {
    override fun onStop(owner: LifecycleOwner) {
        owner.lifecycleScope.launch { stop(StopReason.BACKGROUND) }
    }
}
