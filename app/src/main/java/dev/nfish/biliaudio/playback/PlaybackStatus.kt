package dev.nfish.biliaudio.playback

import kotlinx.coroutines.flow.MutableStateFlow

/** Sequential favorites queue: BV ids in play order and the index being played (-1 = inactive). */
data class QueueState(val bvids: List<String> = emptyList(), val index: Int = -1) {
    val active: Boolean get() = index in bvids.indices
    val hasNext: Boolean get() = active && index < bvids.lastIndex
    val hasPrevious: Boolean get() = active && index > 0
}

/** Same-process transient status; the actual playback state belongs to MediaSession. */
object PlaybackStatus {
    val error = MutableStateFlow<String?>(null)
    val resolving = MutableStateFlow(false)
    val volume = MutableStateFlow(MusicVolume())
    val parts = MutableStateFlow(PartPlaybackState())
    val queue = MutableStateFlow(QueueState())
}
