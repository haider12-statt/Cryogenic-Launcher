package com.russoviller.cryogenic.gameclip

import android.media.MediaFormat

/** Same-process handoff from the projection service to the active recorder. */
internal object GameClipAudioBridge {
    interface Sink {
        fun onAudioFormat(format: MediaFormat)
        fun onAudioSample(bytes: ByteArray, presentationTimeUs: Long, flags: Int)
        fun onAudioFailure(failure: Throwable)
    }

    @Volatile var sink: Sink? = null
}
