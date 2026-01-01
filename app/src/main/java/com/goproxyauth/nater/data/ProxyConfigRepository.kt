package com.goproxyauth.nater.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 代理配置数据管理
 */
class ProxyConfigRepository(context: Context) {

    companion object {
        private const val PREFS_NAME = "nater_proxy_config"
        private const val KEY_PORT = "proxy_port"
        private const val KEY_AUTH_ENABLED = "proxy_auth_enabled"
        private const val KEY_USERNAME = "proxy_username"
        private const val KEY_PASSWORD = "proxy_password"
        
        const val DEFAULT_PORT = 52531
        const val DEFAULT_BIND_IP = "127.0.0.1"
    }

    private val prefs: SharedPreferences = 
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 代理监听端口
     */
    var port by mutableStateOf(prefs.getInt(KEY_PORT, DEFAULT_PORT))
        private set

    /**
     * 是否启用认证
     */
    var authEnabled by mutableStateOf(prefs.getBoolean(KEY_AUTH_ENABLED, false))
        private set

    /**
     * 用户名
     */
    var username by mutableStateOf(prefs.getString(KEY_USERNAME, "") ?: "")
        private set

    /**
     * 密码
     */
    var password by mutableStateOf(prefs.getString(KEY_PASSWORD, "") ?: "")
        private set

    /**
     * 绑定IP（固定为127.0.0.1）
     */
    val bindIP: String = DEFAULT_BIND_IP

    /**
     * 加载配置
     */
    fun loadConfig() {
        port = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        authEnabled = prefs.getBoolean(KEY_AUTH_ENABLED, false)
        username = prefs.getString(KEY_USERNAME, "") ?: ""
        password = prefs.getString(KEY_PASSWORD, "") ?: ""
    }

    /**
     * 保存端口
     */
    fun savePort(newPort: Int) {
        port = newPort
        prefs.edit().putInt(KEY_PORT, newPort).apply()
    }

    /**
     * 保存认证设置
     */
    fun saveAuthSettings(enabled: Boolean, user: String, pwd: String) {
        authEnabled = enabled
        username = user
        password = pwd
        prefs.edit().apply {
            putBoolean(KEY_AUTH_ENABLED, enabled)
            putString(KEY_USERNAME, user)
            putString(KEY_PASSWORD, pwd)
            apply()
        }
    }

    /**
     * 清除认证信息
     */
    fun clearAuth() {
        authEnabled = false
        username = ""
        password = ""
        prefs.edit().apply {
            putBoolean(KEY_AUTH_ENABLED, false)
            remove(KEY_USERNAME)
            remove(KEY_PASSWORD)
            apply()
        }
    }

    /**
     * 获取认证参数字符串
     * 格式: -a username:password
     */
    fun getAuthArgs(): String {
        return if (authEnabled && username.isNotBlank() && password.isNotBlank()) {
            "-a $username:$password"
        } else {
            ""
        }
    }

    /**
     * 获取HTTP代理启动参数
     */
    fun getProxyArgs(): String {
        val authArgs = getAuthArgs()
        return "http --timeout=30000 -p 127.0.0.1:$port $authArgs".trim()
    }

    /**
     * 检查配置是否有效
     */
    fun isConfigValid(): Boolean {
        return port in 1..65535 && (!authEnabled || (username.isNotBlank() && password.isNotBlank()))
    }
}
