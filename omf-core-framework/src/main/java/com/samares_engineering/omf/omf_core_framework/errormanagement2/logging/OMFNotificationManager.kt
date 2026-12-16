package com.samares_engineering.omf.omf_core_framework.errormanagement2.logging

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.ui.notification.Notification
import com.nomagic.magicdraw.ui.notification.NotificationManager
import com.nomagic.magicdraw.ui.notification.config.NotificationViewConfig
import com.samares_engineering.omf.omf_core_framework.errormanagement2.exceptions.CoreException2
import javax.swing.Timer

class OMFNotificationManager(
    var maxNotificationsPerMinute: Int,
) {
    companion object {
        /** Notifications kept while the MagicDraw window does not exist yet. */
        const val MAX_PENDING = 20
        private const val REPLAY_POLL_MS = 1000
        private const val REPLAY_GIVE_UP_MS = 10 * 60 * 1000L

        @Volatile // Prevent multiple instances in a multi-threaded environment
        private var instance: OMFNotificationManager? = null

        @JvmStatic
        fun getInstance() =
            instance ?: throw CoreException2("OMFNotificationManager has not been initialized.")

        @JvmStatic
        fun init(maxNotificationsPerMinute: Int) {
            if (instance != null) {
                throw CoreException2("OMFNotificationManager has already been initialized.")
            }
            instance = synchronized(this) { // Prevent multiple instances in a multi-threaded environment
                OMFNotificationManager(maxNotificationsPerMinute)
            }
        }
    }

    private val timestampsOfLatestNotifications: MutableList<Long> = mutableListOf()

    /**
     * Whether MagicDraw can show a notification now. `NotificationManager` needs the main frame's windows
     * manager, which is `null` while MagicDraw starts: a notification raised then (a warning logged by a menu
     * `StateAction`'s `checkState`, or by a plugin's init) throws an NPE that stops MagicDraw's start-up.
     * Replaceable, for tests only.
     */
    @Volatile
    var isUiReady: () -> Boolean = { Application.getInstance().mainFrame?.windowsManager != null }

    /** Notifications raised before the UI was ready, shown once it is (at most [MAX_PENDING]). */
    private val pending = ArrayDeque<Pair<Notification, () -> Unit>>()
    private var droppedWhilePending = 0
    private var replayTimer: Timer? = null

    /** How many notifications raised before the UI is ready are kept for later; the rest only reach the system console. */
    val pendingCount: Int
        get() = synchronized(pending) { pending.size }

    fun showNotification(notification: Notification) {
        showNotification(notification) {
            NotificationManager.getInstance().showNotification(notification)
        }
    }
    

    fun showNotification(notification: Notification, notifConfig: NotificationViewConfig) {
        showNotification(notification) {
            NotificationManager.getInstance().showNotification(notification, notifConfig)
        }
    }

    private fun showNotification(notification: Notification, showNotificationAction: () -> Unit) {
        if (!isUiReady()) {
            keepForLater(notification, showNotificationAction)
            return
        }
        replayPending()
        showThrottled(notification, showNotificationAction)
    }

    /**
     * Before the UI is ready: the system console now, the Notification Window later. Never raises the
     * notification, never writes to the UI console (neither exists yet).
     */
    private fun keepForLater(notification: Notification, showNotificationAction: () -> Unit) {
        SysoutColorPrinter.warn("[OMF] (notification raised before the MagicDraw window exists, shown once it does) " + notification.text)
        synchronized(pending) {
            if (pending.size < MAX_PENDING) pending.addLast(notification to showNotificationAction)
            else droppedWhilePending++
            if (replayTimer == null) {
                // A Swing timer: it fires on the EDT, where MagicDraw builds its main frame and shows notifications.
                // A MagicDraw run without a main frame (batch mode) never gets one: give up after a while, the
                // notifications are already on the system console.
                val giveUpAt = System.currentTimeMillis() + REPLAY_GIVE_UP_MS
                replayTimer = Timer(REPLAY_POLL_MS) {
                    when {
                        isUiReady() -> replayPending()
                        System.currentTimeMillis() > giveUpAt -> discardPending()
                    }
                }.also { it.start() }
            }
        }
    }

    /**
     * Shows the notifications kept while the UI was not ready. Called by the replay timer once it is, and before
     * any new notification, so that they keep their order.
     */
    fun replayPending() {
        val toShow: List<Pair<Notification, () -> Unit>>
        val dropped: Int
        synchronized(pending) {
            replayTimer?.stop()
            replayTimer = null
            toShow = pending.toList()
            pending.clear()
            dropped = droppedWhilePending
            droppedWhilePending = 0
        }
        toShow.forEach { (notification, show) -> showThrottled(notification, show) }
        if (dropped > 0) {
            SysoutColorPrinter.warn("[OMF] $dropped more notifications raised before the MagicDraw window existed were only written to the system console.")
        }
    }

    private fun discardPending() {
        synchronized(pending) {
            replayTimer?.stop()
            replayTimer = null
            pending.clear()
            droppedWhilePending = 0
        }
    }

    private fun showThrottled(notification: Notification, showNotificationAction: () -> Unit) {
        val currentTime = System.currentTimeMillis()

        // Purge timestamps older than 1 minute
        timestampsOfLatestNotifications.removeIf { it < currentTime - 60000 }

        if (timestampsOfLatestNotifications.size < maxNotificationsPerMinute) {
            // Log the timestamp of the notification
            timestampsOfLatestNotifications.add(currentTime)

            // Show notification in MagicDraw
            showNotificationAction()
        } else {
            notification.text?.let {
                OMFLogger2.toUI().warning(it)
                OMFLogger2.toSystem().warning(it)
            }
        }
    }

    /**
     * Use this method to clear the notification cooldown if you want to make sure that the next notification is shown.
     */
    fun clearNotificationCooldown() {
        timestampsOfLatestNotifications.clear()
    }
}