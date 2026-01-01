package com.goproxyauth.nater.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 应用设置数据管理
 */
class SettingsRepository(context: Context) {

    companion object {
        private const val PREFS_NAME = "nater_settings"
        private const val KEY_AUTH_CODE = "auth_code"
        private const val KEY_LIC_DNS = "lic_dns"
        const val DEFAULT_LIC_DNS = "8.8.8.8:53"

        // 自启动默认开启
        const val DEFAULT_CONNECTION_AUTOSTART = true
        const val DEFAULT_PROXY_AUTOSTART = true
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 授权码
     */
    var authCode by mutableStateOf("")
        private set

    /**
     * 授权验证DNS
     */
    var licDns by mutableStateOf(prefs.getString(KEY_LIC_DNS, DEFAULT_LIC_DNS) ?: DEFAULT_LIC_DNS)
        private set

    /**
     * 内网穿透自启动（默认开启）
     */
    var connectionAutostart by mutableStateOf(prefs.getBoolean("connection_autostart", DEFAULT_CONNECTION_AUTOSTART))
        private set

    /**
     * HTTP代理自启动（默认开启）
     */
    var proxyAutostart by mutableStateOf(prefs.getBoolean("proxy_autostart", DEFAULT_PROXY_AUTOSTART))
        private set

    /**
     * 加载设置
     */
    fun loadSettings() {
        authCode = prefs.getString(KEY_AUTH_CODE, "") ?: ""
        licDns = prefs.getString(KEY_LIC_DNS, DEFAULT_LIC_DNS) ?: DEFAULT_LIC_DNS
        connectionAutostart = prefs.getBoolean("connection_autostart", DEFAULT_CONNECTION_AUTOSTART)
        proxyAutostart = prefs.getBoolean("proxy_autostart", DEFAULT_PROXY_AUTOSTART)
    }

    /**
     * 保存授权码
     */
    fun saveAuthCode(code: String) {
        prefs.edit().putString(KEY_AUTH_CODE, code).apply()
        authCode = code
    }

    /**
     * 保存授权验证DNS
     */
    fun saveLicDns(dns: String) {
        licDns = dns
        prefs.edit().putString(KEY_LIC_DNS, dns).apply()
    }

    /**
     * 清除授权码
     */
    fun clearAuthCode() {
        prefs.edit().remove(KEY_AUTH_CODE).apply()
        authCode = ""
    }

    /**
     * 保存内网穿透自启动设置
     */
    fun saveConnectionAutostart(enabled: Boolean) {
        connectionAutostart = enabled
        prefs.edit().putBoolean("connection_autostart", enabled).apply()
    }

    /**
     * 保存HTTP代理自启动设置
     */
    fun saveProxyAutostart(enabled: Boolean) {
        proxyAutostart = enabled
        prefs.edit().putBoolean("proxy_autostart", enabled).apply()
    }

    /**
     * 检查是否已设置授权码
     */
    fun hasAuthCode(): Boolean = authCode.isNotBlank()

    /**
     * 验证授权码是否匹配
     */
    fun verifyAuthCode(code: String): Boolean = authCode == code
}
