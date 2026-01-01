package com.goproxyauth.nater.service

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import snail007.goproxy.sdk.Sdk

/**
 * 授权服务 - 集中管理授权流程
 *
 * 流程：
 * 1. 设置授权码 Sdk.setAuthCode()
 * 2. 启动 http -p 127.0.0.1:0 触发授权
 * 3. 等待2秒后关闭触发服务
 * 4. 轮询检查授权状态（Sdk.getAuthError 和 Sdk.getAuthExpiredAt）
 * 5. 每5秒检查一次，SDK内部也会每15秒自动重试
 */
class AuthService private constructor(private val context: Context) {

    companion object {
        private const val TAG = "AuthService"

        // 触发服务ID
        private const val TRIGGER_SERVICE_ID = "auth_trigger"

        // 检查授权状态间隔（毫秒）
        private const val CHECK_INTERVAL_MS = 5000L

        fun getInstance(context: Context): AuthService = AuthService(context.applicationContext)
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    /**
     * 授权状态
     */
    enum class AuthStatus {
        IDLE,           // 空闲
        CHECKING,       // 检查中
        SUCCESS,        // 授权成功
        FAILED          // 授权失败
    }

    // 状态
    private val _status = MutableStateFlow(AuthStatus.IDLE)
    val status: StateFlow<AuthStatus> = _status

    // 状态消息
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    // 过期时间
    private val _expiredAt = MutableStateFlow(0L)
    val expiredAt: StateFlow<Long> = _expiredAt

    // 错误信息
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage

    // 是否已完成授权（成功或失败都算完成）
    private val _isCompleted = MutableStateFlow(false)
    val isCompleted: StateFlow<Boolean> = _isCompleted

    // 启动Job
    private var authJob: Job? = null

    /**
     * 开始授权流程（阻塞等待授权成功）
     * @param authCode 授权码
     * @return true=授权成功, false=授权失败
     */
    suspend fun authorize(authCode: String): Boolean {
        // 取消之前的Job
        authJob?.cancel()
        authJob = scope.launch {
            doAuthenticate(authCode)
        }

        // 等待授权完成
        _isCompleted.first { it }
        return _status.value == AuthStatus.SUCCESS
    }

    /**
     * 执行授权流程
     */
    private suspend fun doAuthenticate(authCode: String) {
        Log.i(TAG, "开始授权流程")

        // 重置状态
        _status.value = AuthStatus.CHECKING
        _statusMessage.value = "正在检查授权..."
        _isCompleted.value = false
        _errorMessage.value = null
        _expiredAt.value = 0

        // 设置授权码
        Sdk.setAuthCode(authCode)
        Log.i(TAG, "授权码已设置")

        // 启动触发服务
        Log.i(TAG, "启动触发服务 http -p 127.0.0.1:0")
        val triggerArgs = "http -p 127.0.0.1:0"
        val error = Sdk.start(TRIGGER_SERVICE_ID, triggerArgs)

        if (!error.isNullOrEmpty()) {
            Log.e(TAG, "触发服务启动失败: $error")
            _statusMessage.value = "启动触发服务失败: $error"
        } else {
            Log.i(TAG, "触发服务已启动")
        }

        // 等待2秒让SDK处理
        delay(2000)

        // 关闭触发服务
        Sdk.stop(TRIGGER_SERVICE_ID)
        Log.i(TAG, "触发服务已关闭")

        // 轮询等待授权结果
        waitForAuthResult()
    }

    /**
     * 轮询等待授权结果
     * SDK会自动每15秒重试授权，这里持续等待直到授权成功
     */
    private suspend fun waitForAuthResult() {
        Log.i(TAG, "等待授权结果...")

        while (true) {
            delay(CHECK_INTERVAL_MS)

            // 检查授权状态
            val authError = Sdk.getAuthError()
            val expiredAt = Sdk.getAuthExpiredAt()

            Log.d(TAG, "授权检查: error=$authError, expiredAt=$expiredAt")

            if (expiredAt > 0) {
                // 授权成功
                _status.value = AuthStatus.SUCCESS
                _statusMessage.value = "授权成功"
                _expiredAt.value = expiredAt
                _errorMessage.value = null
                _isCompleted.value = true
                Log.i(TAG, "授权成功，过期时间: $expiredAt")
                break
            } else if (!authError.isNullOrEmpty()) {
                // 授权失败，继续等待SDK重试
                _status.value = AuthStatus.CHECKING
                _statusMessage.value = "授权检查中..."
                _errorMessage.value = authError
                Log.i(TAG, "授权失败: $authError，等待重试")
            } else {
                // 还在检查中
                _status.value = AuthStatus.CHECKING
                _statusMessage.value = "授权检查中..."
                Log.i(TAG, "授权检查中...")
            }
        }

        Log.i(TAG, "授权流程完成: $_status")
    }

    /**
     * 重置授权状态（用于重新授权）
     */
    fun reset() {
        authJob?.cancel()
        _status.value = AuthStatus.IDLE
        _statusMessage.value = null
        _isCompleted.value = false
        _errorMessage.value = null
        _expiredAt.value = 0
    }

    /**
     * 清理资源
     */
    fun destroy() {
        authJob?.cancel()
        scope.cancel()
    }

    /**
     * 获取授权状态描述
     */
    fun getAuthStatusDescription(): String {
        return when (_status.value) {
            AuthStatus.IDLE -> "未开始"
            AuthStatus.CHECKING -> "检查中"
            AuthStatus.SUCCESS -> "授权有效"
            AuthStatus.FAILED -> "授权失败"
        }
    }

    /**
     * 格式化过期时间
     */
    fun formatExpiredTime(): String {
        val exp = _expiredAt.value
        if (exp <= 0) return "-"

        return try {
            val date = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss", java.util.Locale.getDefault())
            date.format(java.util.Date(exp * 1000))
        } catch (e: Exception) {
            "-"
        }
    }

    /**
     * 获取剩余时间描述
     */
    fun getRemainingTime(): String {
        val exp = _expiredAt.value
        if (exp <= 0) return "-"

        val remaining = exp * 1000 - System.currentTimeMillis()
        if (remaining <= 0) return "已过期"

        val days = remaining / (1000 * 60 * 60 * 24)
        val hours = (remaining % (1000 * 60 * 60 * 24)) / (1000 * 60 * 60)

        return if (days > 0) "${days}天${hours}小时" else "${hours}小时"
    }
}
