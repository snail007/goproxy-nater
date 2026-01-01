package com.goproxyauth.nater.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

import snail007.goproxy.sdk.Sdk
import snail007.goproxy.sdk.LoggerWriter

/**
 * 代理服务管理类
 * 负责HTTP代理的启动、停止、测试
 */
class ProxyService private constructor(private val context: Context) {

    companion object {
        // 单例 - 需要Context初始化
        fun getInstance(context: Context): ProxyService = ProxyService(context)

        // 服务ID
        private const val SERVICE_ID = "nater_http_proxy"

        // 测试URL列表
        private val TEST_URLS = listOf(
            "https://www.baidu.com",
            "https://www.taobao.com",
            "https://www.cloudflare.com"
        )

        // 测试超时
        private const val TEST_TIMEOUT = 10000

        private const val TAG = "ProxyService"
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    // 代理状态
    enum class ProxyState {
        STOPPED, STARTING, RUNNING, ERROR
    }
    
    // 代理状态变更监听
    private val stateListeners = CopyOnWriteArrayList<(ProxyState, String?) -> Unit>()

    // 当前状态
    private val _state = MutableStateFlow(ProxyState.STOPPED)
    val state: kotlinx.coroutines.flow.StateFlow<ProxyState> = _state

    // 状态消息
    private val _stateMessage = MutableStateFlow<String?>(null)
    val stateMessage: kotlinx.coroutines.flow.StateFlow<String?> = _stateMessage
    
    // 当前配置参数
    private var currentArgs: String = ""
    private var currentAuthCode: String = ""
    
    init {
        // 初始化日志
        ProxyLogger.init()
    }

    /**
     * 添加状态监听器
     */
    fun addStateListener(listener: (ProxyState, String?) -> Unit) {
        stateListeners.add(listener)
    }
    
    /**
     * 移除状态监听器
     */
    fun removeStateListener(listener: (ProxyState, String?) -> Unit) {
        stateListeners.remove(listener)
    }
    
    /**
     * 通知状态变更
     */
    private fun notifyStateChanged(state: ProxyState, message: String? = null) {
        _state.value = state
        _stateMessage.value = message
        stateListeners.forEach { it(state, message) }
    }

    /**
     * SDK日志写入器 - 使用 ProxyLogger 的共享单例实例
     * SDK 内部日志处理是单例的，所有使用 SDK 的服务必须使用同一个 LoggerWriter 实例
     */
    private val sdkLoggerWriter: LoggerWriter
        get() = ProxyLogger.sharedLoggerWriter

    /**
     * 启动HTTP代理
     */
    fun start(authCode: String, proxyArgs: String): Boolean {
        // 如果已在运行且参数相同，则不重复启动
        if (_state.value == ProxyState.RUNNING && currentArgs == proxyArgs && currentAuthCode == authCode) {
            ProxyLogger.i(TAG, "代理已在运行，跳过启动")
            return true
        }

        // 先停止现有代理
        stop()

        // 检查是否在模拟器上
        if (isEmulator()) {
            val emulatorWarning = "检测到Android模拟器，部分设备可能存在网络限制，请在真机上测试"
            ProxyLogger.w(TAG, emulatorWarning)
        }

        // 设置授权码
        Sdk.setAuthCode(authCode)

        // 构建启动参数
        currentArgs = proxyArgs
        currentAuthCode = authCode

        notifyStateChanged(ProxyState.STARTING, "正在启动代理...")
        ProxyLogger.i(TAG, "========================================")
        ProxyLogger.i(TAG, "启动HTTP代理")
        ProxyLogger.i(TAG, "参数: $proxyArgs")
        ProxyLogger.i(TAG, "========================================")

        // 使用startWithLog启动，接收SDK日志
        val error = Sdk.startWithLog(SERVICE_ID, proxyArgs, sdkLoggerWriter)

        if (error.isNullOrEmpty()) {
            notifyStateChanged(ProxyState.RUNNING, "代理运行中")
            ProxyLogger.i(TAG, "HTTP代理启动成功")
            // 启动前台服务保持后台运行
            ProxyForegroundService.startService(context)
            return true
        } else {
            // 检查是否是模拟器权限问题
            if (error.contains("socket: operation not permitted", ignoreCase = true) && isEmulator()) {
                val emulatorMsg = "模拟器网络限制，建议在真机上测试"
                notifyStateChanged(ProxyState.ERROR, emulatorMsg)
                ProxyLogger.e(TAG, "HTTP代理启动失败: $emulatorMsg")
            } else {
                notifyStateChanged(ProxyState.ERROR, "启动失败: $error")
                ProxyLogger.e(TAG, "HTTP代理启动失败: $error")
            }
            return false
        }
    }
    
    /**
     * 停止HTTP代理
     */
    fun stop() {
        if (_state.value == ProxyState.STOPPED) {
            return
        }

        ProxyLogger.i(TAG, "停止HTTP代理")
        Sdk.stop(SERVICE_ID)
        // 停止前台服务
        ProxyForegroundService.stopService(context)
        notifyStateChanged(ProxyState.STOPPED, "已停止")
    }
    
    /**
     * 重启代理
     */
    suspend fun restart(authCode: String, proxyArgs: String): Boolean {
        stop()
        // 等待更长时间确保 SDK 完全停止
        delay(1000)
        return start(authCode, proxyArgs)
    }
    
    /**
     * 测试代理连通性
     */
    suspend fun testConnection(host: String = "127.0.0.1", port: Int): TestResult {
        return withContext(Dispatchers.IO) {
            ProxyLogger.i(TAG, "测试代理连通性: $host:$port")

            var socket: java.net.Socket? = null
            try {
                socket = java.net.Socket(host, port)
                socket.soTimeout = TEST_TIMEOUT

                val outputStream = socket.getOutputStream()
                val inputStream = socket.getInputStream()
                val reader = BufferedReader(InputStreamReader(inputStream))

                // 发送 HTTP GET 请求
                val request = "GET http://www.baidu.com/ HTTP/1.1\r\n" +
                        "Host: www.baidu.com\r\n" +
                        "Connection: close\r\n" +
                        "\r\n"
                outputStream.write(request.toByteArray())
                outputStream.flush()

                // 读取响应
                val firstLine = reader.readLine() ?: ""
                ProxyLogger.d(TAG, "收到响应: $firstLine")

                if (firstLine.contains("200")) {
                    val parts = firstLine.split(" ")
                    val statusCode = parts.getOrNull(1) ?: "200"
                    val statusMessage = parts.getOrNull(2) ?: "OK"

                    return@withContext TestResult(
                        success = true,
                        url = "www.baidu.com",
                        message = "HTTP $statusCode $statusMessage"
                    )
                } else {
                    return@withContext TestResult(
                        success = false,
                        message = "测试失败: $firstLine"
                    )
                }
            } catch (e: java.net.SocketTimeoutException) {
                ProxyLogger.e(TAG, "读取超时: ${e.message}")
                return@withContext TestResult(
                    success = false,
                    message = "读取超时，请检查代理是否启动"
                )
            } catch (e: Exception) {
                ProxyLogger.w(TAG, "测试失败: ${e.javaClass.simpleName}: ${e.message}")
                if (e.message?.contains("connection refused") == true || e.message?.contains("ECONNREFUSED") == true) {
                    ProxyLogger.e(TAG, "连接被拒绝: 请检查代理是否已启动")
                    return@withContext TestResult(
                        success = false,
                        message = "连接被拒绝，请检查代理是否已启动"
                    )
                }
                return@withContext TestResult(
                    success = false,
                    message = "测试失败: ${e.message}"
                )
            } finally {
                socket?.close()
            }
        }
    }
    
    /**
     * 测试代理（带认证）
     */
    suspend fun testWithAuth(host: String = "127.0.0.1", port: Int, username: String, password: String): TestResult {
        return withContext(Dispatchers.IO) {
            ProxyLogger.i(TAG, "测试代理连通性(带认证): $host:$port, 用户名: $username")

            // 生成 Base64 认证信息
            val authInfo = "$username:$password"
            val authHeader = java.util.Base64.getEncoder().encodeToString(authInfo.toByteArray())

            // 直接使用 Socket 发送原始 HTTP 请求
            var socket: java.net.Socket? = null
            try {
                socket = java.net.Socket(host, port)
                socket.soTimeout = TEST_TIMEOUT

                val outputStream = socket.getOutputStream()
                val inputStream = socket.getInputStream()
                val reader = BufferedReader(InputStreamReader(inputStream))

                // 发送 HTTP GET 请求（测试 HTTP 代理认证）
                val request = "GET http://www.baidu.com/ HTTP/1.1\r\n" +
                        "Host: www.baidu.com\r\n" +
                        "Proxy-Authorization: Basic $authHeader\r\n" +
                        "Connection: close\r\n" +
                        "\r\n"
                outputStream.write(request.toByteArray())
                outputStream.flush()

                // 读取响应
                val firstLine = reader.readLine() ?: ""
                ProxyLogger.d(TAG, "收到响应: $firstLine")

                if (firstLine.contains("200")) {
                    // 读取状态码
                    val parts = firstLine.split(" ")
                    val statusCode = parts.getOrNull(1) ?: "200"
                    val statusMessage = parts.getOrNull(2) ?: "OK"

                    return@withContext TestResult(
                        success = true,
                        url = "www.baidu.com",
                        message = "HTTP $statusCode $statusMessage"
                    )
                } else if (firstLine.contains("407")) {
                    ProxyLogger.e(TAG, "认证失败: 服务器返回 407 Proxy Authentication Required")
                    return@withContext TestResult(
                        success = false,
                        message = "认证失败: 用户名或密码错误"
                    )
                } else if (firstLine.isNotEmpty()) {
                    // 其他错误
                    return@withContext TestResult(
                        success = false,
                        message = "测试失败: $firstLine"
                    )
                }
            } catch (e: java.net.SocketTimeoutException) {
                ProxyLogger.e(TAG, "读取超时: ${e.message}")
                return@withContext TestResult(
                    success = false,
                    message = "读取超时，请检查代理是否启动"
                )
            } catch (e: Exception) {
                ProxyLogger.w(TAG, "测试失败: ${e.javaClass.simpleName}: ${e.message}")
                if (e.message?.contains("connection refused") == true || e.message?.contains("ECONNREFUSED") == true) {
                    ProxyLogger.e(TAG, "连接被拒绝: 请检查代理是否已启动")
                    return@withContext TestResult(
                        success = false,
                        message = "连接被拒绝，请检查代理是否已启动"
                    )
                }
                return@withContext TestResult(
                    success = false,
                    message = "测试失败: ${e.message}"
                )
            } finally {
                socket?.close()
            }

            ProxyLogger.e(TAG, "认证测试失败")
            return@withContext TestResult(
                success = false,
                message = "认证测试失败"
            )
        }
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
     * 获取当前代理地址
     */
    fun getProxyAddress(port: Int): String {
        return "http://127.0.0.1:$port"
    }

    /**
     * 检测是否运行在Android模拟器上
     */
    private fun isEmulator(): Boolean {
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )

        // 模拟器的ANDROID_ID通常为 "9774d56d682e549c"
        if (androidId == "9774d56d682e549c") {
            return true
        }

        // 检查设备属性
        val model = android.os.Build.MODEL ?: ""
        val manufacturer = android.os.Build.MANUFACTURER ?: ""
        val device = android.os.Build.DEVICE ?: ""

        // 常见模拟器特征
        val emulatorKeywords = listOf("emulator", "genymotion", "blueStacks", "nox", "mumu", "ldplayer")
        val combined = "$manufacturer $model $device".lowercase()

        return emulatorKeywords.any { combined.contains(it) }
    }

    /**
     * 请求忽略电池优化（省电白名单）
     * 必须在代理启动前调用，否则可能被系统杀死
     * @return true=已开启或跳转成功, false=需要用户手动设置
     */
    fun requestIgnoreBatteryOptimization(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                if (powerManager.isIgnoringBatteryOptimizations(context.packageName)) {
                    ProxyLogger.d(TAG, "已在省电白名单中")
                    return true
                }

                ProxyLogger.w(TAG, "未在省电白名单中，尝试请求...")

                // 方式1：直接跳转到应用省电设置（部分设备支持）
                try {
                    val intent1 = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent1)
                    return true
                } catch (e1: Exception) {
                    ProxyLogger.d(TAG, "方式1失败: ${e1.message}")
                }

                // 方式2：跳转到电源使用详情页面
                try {
                    val intent2 = Intent().apply {
                        component = android.content.ComponentName(
                            "com.android.settings",
                            "com.android.settings.Settings\$AppPowerUsageActivity"
                        )
                        putExtra("pkg", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent2)
                    return true
                } catch (e2: Exception) {
                    ProxyLogger.d(TAG, "方式2失败: ${e2.message}")
                }

                // 方式3：跳转到应用详情页面（通用方式）
                try {
                    val intent3 = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent3)
                    return true
                } catch (e3: Exception) {
                    ProxyLogger.d(TAG, "方式3失败: ${e3.message}")
                }

                // 方式4：小米/Redmi 特殊跳转
                try {
                    val intent4 = Intent().apply {
                        component = android.content.ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.permissions.PermissionsEditorActivity"
                        )
                        putExtra("extra_pkgname", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent4)
                    return true
                } catch (e4: Exception) {
                    ProxyLogger.d(TAG, "方式4(MIUI)失败: ${e4.message}")
                }

                // 方式5：OPPO/Realme 特殊跳转
                try {
                    val intent5 = Intent().apply {
                        component = android.content.ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.permission.apppermission.AppPermissionActivity"
                        )
                        putExtra("pkgName", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent5)
                    return true
                } catch (e5: Exception) {
                    ProxyLogger.d(TAG, "方式5(OPPO)失败: ${e5.message}")
                }

                // 方式6：vivo 特殊跳转
                try {
                    val intent6 = Intent().apply {
                        component = android.content.ComponentName(
                            "com.vivo.permissionmanager",
                            "com.vivo.permissionmanager.activity.SoftPermissionDetailActivity"
                        )
                        putExtra("packagename", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent6)
                    return true
                } catch (e6: Exception) {
                    ProxyLogger.d(TAG, "方式6(vivo)失败: ${e6.message}")
                }

                // 方式7：华为/荣耀 特殊跳转
                try {
                    val intent7 = Intent().apply {
                        component = android.content.ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.addviewkernel.AddViewKernelActivity"
                        )
                        putExtra("pkg", context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent7)
                    return true
                } catch (e7: Exception) {
                    ProxyLogger.d(TAG, "方式7(Huawei)失败: ${e7.message}")
                }

                // 所有方式都失败
                ProxyLogger.e(TAG, "无法跳转到省电白名单设置页面")
                false
            } else {
                ProxyLogger.d(TAG, "Android 6.0 以下无需省电白名单")
                true
            }
        } catch (e: Exception) {
            ProxyLogger.e(TAG, "请求省电白名单失败: ${e.message}")
            false
        }
    }

    /**
     * 检查是否在省电白名单中
     */
    fun isIgnoringBatteryOptimizations(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                powerManager.isIgnoringBatteryOptimizations(context.packageName)
            } else {
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 测试结果
     */
    data class TestResult(
        val success: Boolean,
        val url: String? = null,
        val message: String
    )

    /**
     * 授权状态
     */
    enum class AuthState {
        NONE,       // 未开始授权
        CHECKING,   // 正在检查授权
        VALID,      // 授权有效
        INVALID     // 授权失败
    }

    /**
     * 获取授权状态
     */
    fun getAuthState(): AuthState {
        val error = Sdk.getAuthError()
        val expiredAt = Sdk.getAuthExpiredAt()

        return when {
            error.isNullOrEmpty() && expiredAt > 0 -> AuthState.VALID
            error.isNullOrEmpty() -> AuthState.CHECKING
            else -> AuthState.INVALID
        }
    }

    /**
     * 获取授权失败原因
     */
    fun getAuthErrorMessage(): String? {
        return Sdk.getAuthError()
    }

    /**
     * 获取授权过期时间戳（Unix时间戳，秒）
     */
    fun getAuthExpiredAt(): Long {
        return Sdk.getAuthExpiredAt()
    }

    /**
     * 格式化授权过期时间
     */
    fun formatAuthExpiredTime(): String {
        val expiredAt = Sdk.getAuthExpiredAt()
        if (expiredAt <= 0) {
            return "未授权"
        }
        return try {
            val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date(expiredAt * 1000))
            date
        } catch (e: Exception) {
            "未知"
        }
    }

    /**
     * 获取授权剩余时间
     */
    fun getAuthRemainingTime(): String {
        val expiredAt = Sdk.getAuthExpiredAt()
        if (expiredAt <= 0) {
            return "未授权"
        }
        val remaining = expiredAt - (System.currentTimeMillis() / 1000)
        return when {
            remaining <= 0 -> "已过期"
            remaining < 60 -> "${remaining}秒"
            remaining < 3600 -> "${remaining / 60}分钟"
            remaining < 86400 -> "${remaining / 3600}小时"
            else -> "${remaining / 86400}天"
        }
    }
}
