package com.codering.pickup.transport

import android.content.Context
import android.util.Log
import com.codering.pickup.protocol.CodeProtocol
import com.xiaomi.xms.wearable.Wearable
import com.xiaomi.xms.wearable.auth.Permission
import com.xiaomi.xms.wearable.message.OnMessageReceivedListener
import com.xiaomi.xms.wearable.node.Node
import com.xiaomi.xms.wearable.node.NodeApi

/**
 * 小米官方穿戴互传 SDK（xms-wearable 1.4）的薄封装。
 *
 * 手机端不碰蓝牙协议：消息经"小米运动健康"的后台服务送到手环上的同名快应用。
 * 因此手机端和手环端必须同包名、同签名证书。
 */
class WearTransport(context: Context) {

    private companion object {
        const val TAG = "CodeRingTransport"
    }

    private val appContext = context.applicationContext
    private val nodeApi: NodeApi = Wearable.getNodeApi(appContext)
    private val messageApi = Wearable.getMessageApi(appContext)
    private val authApi = Wearable.getAuthApi(appContext)

    @Volatile
    var nodeId: String? = null
        private set

    @Volatile
    private var listeningNodeId: String? = null

    /** 手环发来的原始 JSON。 */
    @Volatile
    var onInbound: ((String) -> Unit)? = null

    /** 链路/权限等状态文案，给 UI 显示。 */
    @Volatile
    var onStatus: ((String) -> Unit)? = null

    private val listener = OnMessageReceivedListener { _, payload ->
        val text = try {
            String(payload, Charsets.UTF_8)
        } catch (t: Throwable) {
            return@OnMessageReceivedListener
        }
        onInbound?.invoke(text)
    }

    fun refreshNode(onResult: (String?) -> Unit = {}) {
        try {
            nodeApi.connectedNodesCompat()
                .addOnSuccessListener { nodes ->
                    val first = nodes?.firstOrNull()
                    nodeId = first?.id
                    if (first?.id.isNullOrBlank()) {
                        onStatus?.invoke("未找到已连接的手环（请先在小米运动健康里连上手环）")
                    } else {
                        val name = first?.name ?: ""
                        onStatus?.invoke("已连接：${name.ifBlank { "小米手环" }}")
                    }
                    onResult(nodeId)
                }
                .addOnFailureListener { error ->
                    nodeId = null
                    onStatus?.invoke("读取手环节点失败：${error.javaClass.simpleName}")
                    onResult(null)
                }
        } catch (t: Throwable) {
            nodeId = null
            onStatus?.invoke("读取手环节点异常：${t.javaClass.simpleName}")
            onResult(null)
        }
    }

    /** SDK 的 List<Node> 在 Kotlin 里会被推断成带平台类型的 List，这里统一一下。 */
    private fun NodeApi.connectedNodesCompat() = getConnectedNodes()

    fun ensureListening() {
        val target = nodeId ?: return
        if (listeningNodeId == target) return
        val previous = listeningNodeId
        listeningNodeId = target
        try {
            if (previous != null && previous != target) {
                messageApi.removeListener(previous)
            }
            messageApi.addListener(target, listener)
        } catch (t: Throwable) {
            listeningNodeId = previous
            Log.w(TAG, "addListener failed: ${t.message}")
        }
    }

    fun stopListening() {
        val target = listeningNodeId ?: return
        listeningNodeId = null
        try {
            messageApi.removeListener(target)
        } catch (t: Throwable) {
            Log.w(TAG, "removeListener failed: ${t.message}")
        }
    }

    fun checkPermission(onResult: (Boolean) -> Unit) {
        val target = nodeId
        if (target.isNullOrBlank()) {
            onResult(false)
            return
        }
        try {
            authApi.checkPermission(target, Permission.DEVICE_MANAGER)
                .addOnSuccessListener { granted -> onResult(granted == true) }
                .addOnFailureListener { onResult(false) }
        } catch (t: Throwable) {
            onResult(false)
        }
    }

    fun requestPermission(onResult: (Boolean) -> Unit) {
        val target = nodeId
        if (target.isNullOrBlank()) {
            onResult(false)
            return
        }
        try {
            authApi.requestPermission(target, Permission.DEVICE_MANAGER)
                .addOnSuccessListener {
                    onStatus?.invoke("手环权限已授权")
                    onResult(true)
                }
                .addOnFailureListener { error ->
                    onStatus?.invoke("手环权限申请失败：${error.javaClass.simpleName}")
                    onResult(false)
                }
        } catch (t: Throwable) {
            onStatus?.invoke("手环权限申请异常：${t.javaClass.simpleName}")
            onResult(false)
        }
    }

    fun send(text: String, onResult: (Boolean) -> Unit = {}) {
        val target = nodeId
        if (target.isNullOrBlank()) {
            onResult(false)
            return
        }
        try {
            messageApi.sendMessage(target, text.toByteArray(Charsets.UTF_8))
                .addOnSuccessListener { onResult(true) }
                .addOnFailureListener { error ->
                    Log.w(TAG, "sendMessage failed: ${error.message}")
                    onStatus?.invoke("发送失败：${error.javaClass.simpleName}")
                    onResult(false)
                }
        } catch (t: Throwable) {
            onStatus?.invoke("发送异常：${t.javaClass.simpleName}")
            onResult(false)
        }
    }

    fun sendAck(refId: String?) {
        send(CodeProtocol.ack(refId, System.currentTimeMillis()))
    }

    fun launchBand(onResult: (Boolean) -> Unit = {}) {
        val target = nodeId
        if (target.isNullOrBlank()) {
            onResult(false)
            return
        }
        try {
            nodeApi.launchWearApp(target, appContext.packageName)
                .addOnSuccessListener { onResult(true) }
                .addOnFailureListener { error ->
                    onStatus?.invoke("拉起手环失败：${error.javaClass.simpleName}")
                    onResult(false)
                }
        } catch (t: Throwable) {
            onStatus?.invoke("拉起手环异常：${t.javaClass.simpleName}")
            onResult(false)
        }
    }
}
