package com.dgmltn.markit.data.export

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Hears from the system share sheet that a target was picked. The share sheet only calls back on a
 * pick, so a share sheet that is backed out of is never heard from.
 */
class ShareTargetChosenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        chosen.tryEmit(Unit)
    }

    internal companion object {
        private val chosen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** One emission per pick, to whoever collects while this process runs. */
        val targetsChosen: SharedFlow<Unit> = chosen.asSharedFlow()
    }
}
