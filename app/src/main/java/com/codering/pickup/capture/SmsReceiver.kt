package com.codering.pickup.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.codering.pickup.data.CodeStore
import com.codering.pickup.model.CodeItem
import com.codering.pickup.sync.SyncCore

/** 取件码短信兜底：驿站/快递柜的短信往往比 App 通知更早到。 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val store = CodeStore(context)
        if (!store.enabled) return

        val messages = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (t: Throwable) {
            null
        } ?: return

        val body = messages.joinToString("") { it.displayMessageBody ?: "" }
        val parsed = CodeParser.parse(body) ?: return

        val added = store.add(
            CodeItem(
                code = parsed.code,
                source = parsed.source,
                kind = parsed.kind,
                atMs = System.currentTimeMillis(),
            )
        )
        if (added) {
            SyncCore.init(context)
            SyncCore.push()
        }
    }
}
