package com.campushangout.android.push

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a tapped notification should take the user. */
sealed interface DeepLink {
    data class OpenChat(val roomId: Long) : DeepLink
    data object OpenKnocks : DeepLink
}

/**
 * Holds the destination of a tapped notification until the main screen can show it (the user may first
 * see the splash, or the login screen if signed out).
 */
class DeepLinks {
    private val _pending = MutableStateFlow<DeepLink?>(null)
    val pending: StateFlow<DeepLink?> = _pending.asStateFlow()

    private val _knocksTab = MutableStateFlow(false)

    /** The Friends screen should switch to its Knocks tab (a Knock notification was tapped). */
    val knocksTab: StateFlow<Boolean> = _knocksTab.asStateFlow()

    fun requestKnocksTab() {
        _knocksTab.value = true
    }

    fun knocksTabShown() {
        _knocksTab.value = false
    }

    fun handle(intent: Intent?) {
        val link = readFrom(intent) ?: return
        _pending.value = link
        intent?.removeExtra(EXTRA_ROOM_ID)
        intent?.removeExtra(EXTRA_OPEN)
    }

    fun consume(link: DeepLink) {
        _pending.compareAndSet(link, null)
    }

    companion object {
        private const val EXTRA_ROOM_ID = "com.campushangout.android.extra.ROOM_ID"
        private const val EXTRA_OPEN = "com.campushangout.android.extra.OPEN"
        private const val OPEN_CHAT = "chat"
        private const val OPEN_KNOCKS = "knocks"

        fun writeTo(intent: Intent, link: DeepLink) {
            when (link) {
                is DeepLink.OpenChat -> intent.putExtra(EXTRA_OPEN, OPEN_CHAT).putExtra(EXTRA_ROOM_ID, link.roomId)
                DeepLink.OpenKnocks -> intent.putExtra(EXTRA_OPEN, OPEN_KNOCKS)
            }
        }

        private fun readFrom(intent: Intent?): DeepLink? = when (intent?.getStringExtra(EXTRA_OPEN)) {
            OPEN_CHAT -> intent.getLongExtra(EXTRA_ROOM_ID, -1L).takeIf { it > 0 }?.let { DeepLink.OpenChat(it) }
            OPEN_KNOCKS -> DeepLink.OpenKnocks
            else -> null
        }
    }
}
