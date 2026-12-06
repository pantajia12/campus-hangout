package com.campushangout.android.push

import com.campushangout.android.CampusHangoutApplication
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/** Receives pushes while the app is in the background or closed (the server skips phones that are online). */
class CampusMessagingService : FirebaseMessagingService() {

    private val container get() = (application as CampusHangoutApplication).container

    override fun onNewToken(token: String) {
        container.pushManager.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // That chat is on screen right now: the message is already visible.
        val roomId = data["roomId"]?.toLongOrNull()
        if (data["type"] == PushNotifications.TYPE_MESSAGE && roomId != null && roomId == container.chatRepository.openChat.value) {
            return
        }
        PushNotifications.show(this, data)
    }
}
