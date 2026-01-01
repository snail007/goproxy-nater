package com.goproxyauth.nater.service

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

import snail007.goproxy.sdk.Sdk

/**
 * 连接服务管理类
 * 负责内网穿透客户端的启动、停止、测试
 */
class ConnectionService private constructor(private val context: Context) {

    companion object {
        // 单例
        fun getInstance(context: Context): ConnectionService = ConnectionService(context)

        // 服务ID
        private const val SERVICE_ID = "nater_connection_client"

        private const val TAG = "ConnectionService"
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * 连接状态
     */
    enum class ConnectionState {
        DISCONNECTED, CONNECTING, CONNECTED, ERROR
    }

    // 状态监听器
    private val stateListeners = CopyOnWriteArrayList<(ConnectionState, String?) -> Unit>()

    // 当前状态
    private val _state = MutableStateFlow(ConnectionState.DISCONNECTED)
    val state: StateFlow<ConnectionState> = _state

    // 状态消息
    private val _stateMessage = MutableStateFlow<String?>(null)
    val stateMessage: StateFlow<String?> = _stateMessage

    // 当前配置参数
    private var currentArgs: String = ""
    private var isStarted: Boolean = false

    init {
        ProxyLogger.init()
    }

    /**
     * 添加状态监听器
     */
    fun addStateListener(listener: (ConnectionState, String?) -> Unit) {
        stateListeners.add(listener)
    }

    /**
     * 移除状态监听器
     */
    fun removeStateListener(listener: (ConnectionState, String?) -> Unit) {
        stateListeners.remove(listener)
    }

    /**
     * 通知状态变更
     */
    private fun notifyStateChanged(state: ConnectionState, message: String? = null) {
        _state.value = state
        _stateMessage.value = message
        stateListeners.forEach { it(state, message) }
    }

    /**
     * SDK 日志写入器 - 使用 ProxyLogger 的共享单例实例
     * SDK 内部日志处理是单例的，所有使用 SDK 的服务必须使用同一个 LoggerWriter 实例
     */
    private val sdkLoggerWriter: snail007.goproxy.sdk.LoggerWriter
        get() = ProxyLogger.sharedLoggerWriter

    /**
     * TCP 连接测试
     */
    suspend fun testTcpConnection(host: String, port: Int, timeout: Int = 3000): TestResult {
        return withContext(Dispatchers.IO) {
            ProxyLogger.i(TAG, "测试 TCP 连接: $host:$port")

            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeout)
                    ProxyLogger.i(TAG, "TCP 连接成功: $host:$port")
                    TestResult(
                        success = true,
                        message = "连接成功"
                    )
                }
            } catch (e: Exception) {
                ProxyLogger.e(TAG, "TCP 连接失败: $host:$port - ${e.message}")
                TestResult(
                    success = false,
                    message = e.message ?: "连接失败"
                )
            }
        }
    }

    /**
     * 启动连接客户端
     */
    fun start(authCode: String, clientArgs: String): Boolean {
        // 如果已启动且参数相同，跳过
        if (isStarted && currentArgs == clientArgs) {
            ProxyLogger.i(TAG, "客户端已连接，跳过启动")
            return true
        }

        // 先停止现有连接
        stop()

        // 设置授权码
        Sdk.setAuthCode(authCode)

        currentArgs = clientArgs
        notifyStateChanged(ConnectionState.CONNECTING, "正在连接...")
        ProxyLogger.i(TAG, "========================================")
        ProxyLogger.i(TAG, "启动内网穿透客户端")
        ProxyLogger.i(TAG, "参数: $clientArgs")
        ProxyLogger.i(TAG, "========================================")

        // 使用 startWithLog 启动
        val error = Sdk.startWithLog(SERVICE_ID, clientArgs, sdkLoggerWriter)

        if (error.isNullOrEmpty()) {
            isStarted = true
            notifyStateChanged(ConnectionState.CONNECTED, "已连接")
            ProxyLogger.i(TAG, "客户端启动成功")
            return true
        } else {
            notifyStateChanged(ConnectionState.ERROR, "连接失败: $error")
            ProxyLogger.e(TAG, "客户端启动失败: $error")
            return false
        }
    }

    /**
     * 停止连接客户端
     */
    fun stop() {
        if (!isStarted) {
            return
        }

        ProxyLogger.i(TAG, "停止客户端")
        Sdk.stop(SERVICE_ID)
        isStarted = false
        notifyStateChanged(ConnectionState.DISCONNECTED, "已断开")
    }

    /**
     * 重启客户端
     */
    suspend fun restart(authCode: String, clientArgs: String): Boolean {
        stop()
        delay(500)
        return start(authCode, clientArgs)
    }

    /**
     * 清理资源
     */
    fun destroy() {
        stop()
        scope.cancel()
        ProxyLogger.shutdown()
    }

    /**
     * 获取当前状态
     */
    fun getConnectionState(): ConnectionState = _state.value

    /**
     * 测试结果
     */
    data class TestResult(
        val success: Boolean,
        val message: String
    )
}
