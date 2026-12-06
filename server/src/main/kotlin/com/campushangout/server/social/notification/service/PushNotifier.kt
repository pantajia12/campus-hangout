package com.campushangout.server.social.notification.service

import com.campushangout.server.social.chat.socket.ChatSocketHub
import com.campushangout.server.social.notification.repository.DeviceTokenRepository
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Pushes to people who do not have the app open (no live socket). Runs after the commit, off the
 * request thread, so a slow FCM never delays sending a message and a rolled-back message is never pushed.
 */
@Component
class PushNotifier(
    private val tokens: DeviceTokenRepository,
    private val sender: PushSender,
    private val hub: ChatSocketHub,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val executor: ExecutorService = Executors.newFixedThreadPool(THREADS) { runnable ->
        Thread(runnable, "push").apply { isDaemon = true }
    }

    fun notifyAfterCommit(userIds: Collection<Long>, message: PushMessage) {
        if (!sender.enabled || userIds.isEmpty()) return
        val targets = userIds.toSet()
        val job = { executor.execute { deliver(targets, message) } }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCommit() = job()
            })
        } else {
            job()
        }
    }

    private fun deliver(userIds: Set<Long>, message: PushMessage) {
        runCatching {
            val offline = userIds.filterNot(hub::isOnline)
            if (offline.isEmpty()) return
            val deviceTokens = tokens.findAllByUserIdIn(offline).map { it.token }
            if (deviceTokens.isEmpty()) return
            val invalid = sender.send(deviceTokens, message)
            if (invalid.isNotEmpty()) tokens.deleteAllByTokenIn(invalid)
        }.onFailure { log.warn("Push failed: {}", it.message) }
    }

    @PreDestroy
    fun stop() {
        executor.shutdown()
    }

    private companion object {
        const val THREADS = 2
    }
}
