package com.codering.pickup.sync

import android.content.Context
import com.codering.pickup.data.CodeStore
import com.codering.pickup.model.CodeItem
import com.codering.pickup.protocol.CodeProtocol
import com.codering.pickup.transport.WearTransport

/**
 * 手机端的同步大脑：拿节点 → 要权限 → 发全量码表。
 *
 * 只保留一条原则：手上没有真实结果就写"未同步"，不假装成功。
 */
object SyncCore {

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var transport: WearTransport? = null

    @Volatile
    var status: String = "未初始化"
        private set

    @Volatile
    var lastAckAt: Long = 0L
        private set

    @Volatile
    var permissionGranted: Boolean? = null
        private set

    fun transport(): WearTransport? = transport

    fun init(context: Context): WearTransport {
        val app = context.applicationContext
        synchronized(this) {
            val existing = transport
            if (existing != null) return existing
            val created = WearTransport(app)
            created.onStatus = { text -> status = text }
            created.onInbound = { text -> handleInbound(app, text) }
            appContext = app
            transport = created
            status = "正在读取手环…"
            created.refreshNode { id ->
                if (id != null) {
                    created.ensureListening()
                    created.checkPermission { granted ->
                        permissionGranted = granted
                        status = if (granted) "手环已就绪" else "等待手环授权"
                        if (granted) push()
                    }
                }
            }
            return created
        }
    }

    /** 有新码 / 手环要全量 / 用户点了"立即同步" 都走这里。 */
    fun push() {
        val ctx = appContext ?: return
        val t = transport ?: return
        val store = CodeStore(ctx)
        if (!store.enabled) {
            status = "同步已关闭"
            return
        }
        val items = store.items()
        val node = t.nodeId
        if (node.isNullOrBlank()) {
            t.refreshNode { id ->
                if (id != null) {
                    t.ensureListening()
                    ensurePermissionThenSend(t, items)
                } else {
                    status = "未找到手环，请先在小米运动健康里连接"
                }
            }
        } else {
            t.ensureListening()
            ensurePermissionThenSend(t, items)
        }
    }

    /** 手环端主动打开页面时，除了回 ack 之外再补一次最新状态。 */
    private fun ensurePermissionThenSend(t: WearTransport, items: List<CodeItem>) {
        t.checkPermission { granted ->
            permissionGranted = granted
            if (granted) {
                sendState(t, items)
            } else {
                t.requestPermission { ok ->
                    permissionGranted = ok
                    if (ok) sendState(t, items) else status = "手环未授权，无法同步"
                }
            }
        }
    }

    private fun sendState(t: WearTransport, items: List<CodeItem>) {
        val now = System.currentTimeMillis()
        val payload = CodeProtocol.state(items, "s-$now", now)
        t.send(payload) { ok ->
            status = if (ok) "已发送，等待手环回执" else "发送失败"
        }
    }

    private fun handleInbound(context: Context, text: String) {
        val store = CodeStore(context)
        when (val msg = CodeProtocol.decode(text)) {
            is CodeProtocol.Hello -> {
                transport?.sendAck(msg.id)
                push()
            }
            is CodeProtocol.Used -> {
                store.markUsed(msg.key)
                transport?.sendAck(msg.id)
                push()
            }
            is CodeProtocol.Del -> {
                store.remove(msg.key)
                transport?.sendAck(msg.id)
                push()
            }
            is CodeProtocol.Ack -> onAck()
            CodeProtocol.Unknown -> Unit
            else -> Unit
        }
    }

    fun launchBand() {
        transport?.launchBand()
    }

    /** 用户点「手环授权」时主动申请一次设备管理权限。 */
    fun requestPermission() {
        val t = transport ?: return
        if (t.nodeId.isNullOrBlank()) {
            t.refreshNode { id ->
                if (id != null) {
                    t.ensureListening()
                    t.requestPermission { granted ->
                        permissionGranted = granted
                        if (granted) push()
                    }
                } else {
                    status = "未找到手环，请先在小米运动健康里连接"
                }
            }
            return
        }
        t.requestPermission { granted ->
            permissionGranted = granted
            if (granted) push() else status = "手环未授权"
        }
    }

    fun onAck() {
        lastAckAt = System.currentTimeMillis()
        status = "手环已收到"
    }
}
