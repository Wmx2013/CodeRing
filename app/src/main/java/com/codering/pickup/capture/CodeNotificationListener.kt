package com.codering.pickup.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.codering.pickup.data.CodeStore
import com.codering.pickup.model.CodeItem
import com.codering.pickup.sync.SyncCore

/**
 * 读所有应用的通知文字（只在本地解析，不外传、不记录），
 * 认出取件码/取餐码就存下来并同步到手环。
 */
class CodeNotificationListener : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        SyncCore.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val sbn = sbn ?: return
        if (sbn.packageName == packageName) return
        val store = CodeStore(this)
        if (!store.enabled) return

        val text = collectText(sbn.notification) ?: return
        val parsed = CodeParser.parse(text) ?: return

        val added = store.add(
            CodeItem(
                code = parsed.code,
                source = parsed.source,
                kind = parsed.kind,
                atMs = System.currentTimeMillis(),
            )
        )
        if (added) {
            SyncCore.init(this)
            SyncCore.push()
        }
    }

    /** 只取通知里肉眼能看到的文字，不碰 RemoteViews、不读图片。 */
    private fun collectText(notification: Notification): String? {
        val extras = notification.extras ?: return null
        val parts = mutableListOf<String>()
        (extras.getCharSequence(Notification.EXTRA_TITLE))?.let { parts.add(it.toString()) }
        (extras.getCharSequence(Notification.EXTRA_TEXT))?.let { parts.add(it.toString()) }
        (extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.let { parts.add(it.toString()) }
        (extras.getCharSequence(Notification.EXTRA_SUB_TEXT))?.let { parts.add(it.toString()) }
        extras.getStringArray(Notification.EXTRA_TEXT_LINES)?.let { parts.add(it.joinToString(" ")) }
        if (parts.isEmpty()) return null
        return parts.joinToString(" ")
    }
}
