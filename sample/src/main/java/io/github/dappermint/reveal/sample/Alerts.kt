package io.github.dappermint.reveal.sample

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.dappermint.reveal.sdk.Reveal

/** Optional system binding. With monitoring off, no notifications are inspected or retained. */
class Alerts : NotificationListenerService() {
    private val hi by lazy { Hi.get(this) }

    override fun onListenerConnected() = hi.listenerChanged(this)
    override fun onListenerDisconnected() {
        if (hi.listener == this) hi.listenerChanged(null)
    }

    override fun onDestroy() {
        if (hi.listener == this) hi.listenerChanged(null)
        super.onDestroy()
    }

    fun quiet(enabled: Boolean): Boolean = runCatching {
        requestListenerHints(if (enabled) HINT_HOST_DISABLE_EFFECTS else 0)
    }.isSuccess

    fun loadCurrent() {
        runCatching { activeNotifications }.getOrNull()?.forEach { route(it, currentRanking, true) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) =
        route(sbn, rankingMap, false)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = hi.removed(sbn.key)

    private fun route(sbn: StatusBarNotification, ranks: RankingMap, replay: Boolean) {
        if (!hi.running || sbn.packageName == packageName || sbn.packageName == Reveal.HOST) return
        val notice = try {
            val n = sbn.notification
            val rank = Ranking()
            val ranked = ranks.getRanking(sbn.key, rank)
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
                (ranked && rank.importance == NotificationManager.IMPORTANCE_NONE)) {
                hi.removed(sbn.key)
                return
            }
            val e = n.extras
            val call = if (Build.VERSION.SDK_INT >= 34 && e.containsKey(Notification.EXTRA_CALL_TYPE)) {
                e.getInt(Notification.EXTRA_CALL_TYPE) == Notification.CallStyle.CALL_TYPE_INCOMING
            } else n.category == Notification.CATEGORY_CALL && n.fullScreenIntent != null
            val max = e.getInt(Notification.EXTRA_PROGRESS_MAX)
            val progress = if (max > 0 && !e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
                (100L * e.getInt(Notification.EXTRA_PROGRESS) / max).coerceIn(0, 100).toInt() else null
            val title = if (call || n.category == Notification.CATEGORY_MESSAGE)
                e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()?.take(64).orEmpty() else ""
            val conversation = when {
                !n.shortcutId.isNullOrBlank() -> "chat:" + n.shortcutId
                title.isNotBlank() -> "person:$title"
                else -> ""
            }
            val source = Source(sbn.packageName, n.channelId?.let { "channel:$it" }.orEmpty(), conversation, title)
            val stamp = if (n.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0) 0L
                else n.`when`.takeIf { it > 0 } ?: sbn.postTime
            Notice(sbn.key, source, stamp, call, sbn.isOngoing, progress,
                !ranked || rank.importance >= NotificationManager.IMPORTANCE_DEFAULT)
        } catch (_: RuntimeException) {
            // Another app can supply malformed extras. Drop its previous output as well.
            hi.removed(sbn.key)
            return
        }
        hi.posted(notice, replay)
    }
}
