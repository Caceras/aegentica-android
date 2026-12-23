package com.caceras.surfacelab

import android.os.Handler
import android.os.Looper

/**
 * Android sends assist text and the screenshot separately, sometimes after a quick tap or
 * a short utterance. Wait only for callbacks actually requested by this invocation. Never
 * replay a question when a later screen arrives, or keep the microphone open while waiting.
 */
internal class AssistantCapture {
    private val main = Handler(Looper.getMainLooper())
    private var unsubscribe: (() -> Unit)? = null
    val waiting get() = unsubscribe != null

    fun await(owner: Int, ready: () -> Unit) {
        cancel()
        fun release() {
            cancel()
            if (owner == ScreenContexts.invocation) ready()
        }
        unsubscribe = ScreenContexts.listen {
            if (owner != ScreenContexts.invocation || !ScreenContexts.pending) release()
        }
        main.postDelayed({ release() }, 1200)
    }

    fun cancel() {
        main.removeCallbacksAndMessages(null)
        unsubscribe?.invoke()
        unsubscribe = null
    }
}
