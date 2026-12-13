package io.github.dappermint.reveal.sample

import android.app.Notification
import android.app.NotificationManager
import android.app.Person
import android.content.Context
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
            val progress = notificationProgress(this, n)
            val callerName = if (call && Build.VERSION.SDK_INT >= 33)
                e.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)?.name else null
            val title = if (call || n.category == Notification.CATEGORY_MESSAGE ||
                n.category == Notification.CATEGORY_MISSED_CALL)
                (callerName ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim()?.take(64).orEmpty() else ""
            val conversation = when {
                !n.shortcutId.isNullOrBlank() -> "chat:" + n.shortcutId
                title.isNotBlank() -> "person:$title"
                else -> ""
            }
            val channel = if (ranked) rank.channel?.name?.toString()?.take(64).orEmpty() else ""
            val source = Source(sbn.packageName, n.channelId?.let { "channel:$it" }.orEmpty(),
                conversation, title, channel, incoming = call)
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

/** Only use numeric progress supplied by the publisher. No ETA or notification text parsing. */
internal fun notificationProgress(context: Context, n: Notification): Int? {
    fun percent(value: Int, max: Int): Int? =
        if (max <= 0 || value < 0) null else (value * 100L / max).coerceAtMost(100).toInt()

    val extras = n.extras
    if (extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) return null
    if (Build.VERSION.SDK_INT >= 36 &&
        extras.getString(Notification.EXTRA_TEMPLATE) == Notification.ProgressStyle::class.java.name) {
        val style = runCatching {
            Notification.Builder.recoverBuilder(context, n).style as? Notification.ProgressStyle
        }.getOrNull()
        if (style != null) {
            if (style.isProgressIndeterminate) return null
            return percent(style.progress, style.progressMax)
        }
    }
    return percent(extras.getInt(Notification.EXTRA_PROGRESS, -1), extras.getInt(Notification.EXTRA_PROGRESS_MAX))
}
