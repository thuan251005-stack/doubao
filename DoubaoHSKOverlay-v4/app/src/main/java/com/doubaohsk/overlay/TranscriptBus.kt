package com.doubaohsk.overlay

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class TranscriptEvent(
    val text: String,
    val isUser: Boolean = false
)

object TranscriptBus {
    private val _events = MutableSharedFlow<TranscriptEvent>(extraBufferCapacity = 32)
    val events = _events.asSharedFlow()

    fun emitChineseText(text: String, isUser: Boolean = false) {
        _events.tryEmit(TranscriptEvent(text = text, isUser = isUser))
    }
}
