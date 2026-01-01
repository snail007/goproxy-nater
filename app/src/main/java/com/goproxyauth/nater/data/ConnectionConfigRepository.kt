package com.goproxyauth.nater.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/**
 * 连接配置数据持久化管理
 */
class ConnectionConfigRepository(context: Context) {

    companion object {
        private const val PREFS_NAME = "nater_connection_config"
        private const val KEY_SERVER = "connection_server"
        private const val KEY_PORT = "connection_port"
        private const val KEY_TRANSPORT_TYPE = "connection_transport_type"
        private const val KEY_ENCRYPTION_METHOD = "connection_encryption_method"
        private const val KEY_PASSWORD = "connection_password"
        private const val KEY_KEY = "connection_key"

        const val DEFAULT_PORT = 33080
        const val DEFAULT_KEY = "default"
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * 服务器地址
     */
    var server by mutableStateOf(prefs.getString(KEY_SERVER, "") ?: "")
        private set

    /**
     * 服务器端口
     */
    var port by mutableStateOf(prefs.getInt(KEY_PORT, DEFAULT_PORT))
        private set

    /**
     * 传输类型
     */
    var transportType by mutableStateOf(
        TransportType.fromValue(prefs.getString(KEY_TRANSPORT_TYPE, TransportType.WS.value) ?: TransportType.WS.value)
    )
        private set

    /**
     * 加密方法
     */
    var encryptionMethod by mutableStateOf(
        prefs.getString(KEY_ENCRYPTION_METHOD, EncryptionMethods.getDefaultMethod(TransportType.WS))
            ?: EncryptionMethods.getDefaultMethod(TransportType.WS)
    )
        private set

    /**
     * 传输密码
     */
    var password by mutableStateOf(prefs.getString(KEY_PASSWORD, "") ?: "")
        private set

    /**
     * Key
     */
    var key by mutableStateOf(prefs.getString(KEY_KEY, DEFAULT_KEY) ?: DEFAULT_KEY)
        private set

    /**
     * 加载配置
     */
    fun loadConfig() {
        server = prefs.getString(KEY_SERVER, "") ?: ""
        port = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        transportType = TransportType.fromValue(
            prefs.getString(KEY_TRANSPORT_TYPE, TransportType.WS.value) ?: TransportType.WS.value
        )
        encryptionMethod = prefs.getString(KEY_ENCRYPTION_METHOD,
            EncryptionMethods.getDefaultMethod(transportType)
        ) ?: EncryptionMethods.getDefaultMethod(transportType)
        password = prefs.getString(KEY_PASSWORD, "") ?: ""
        key = prefs.getString(KEY_KEY, DEFAULT_KEY) ?: DEFAULT_KEY
    }

    /**
     * 保存服务器地址
     */
    fun saveServer(value: String) {
        server = value
        prefs.edit().putString(KEY_SERVER, value).apply()
    }

    /**
     * 保存端口
     */
    fun savePort(value: Int) {
        port = value
        prefs.edit().putInt(KEY_PORT, value).apply()
    }

    /**
     * 保存传输类型
     */
    fun saveTransportType(type: TransportType) {
        transportType = type
        prefs.edit().putString(KEY_TRANSPORT_TYPE, type.value).apply()

        // 切换传输类型时，更新默认加密方法
        val defaultMethod = EncryptionMethods.getDefaultMethod(type)
        encryptionMethod = defaultMethod
        prefs.edit().putString(KEY_ENCRYPTION_METHOD, defaultMethod).apply()
    }

    /**
     * 保存加密方法
     */
    fun saveEncryptionMethod(method: String) {
        encryptionMethod = method
        prefs.edit().putString(KEY_ENCRYPTION_METHOD, method).apply()
    }

    /**
     * 保存密码
     */
    fun savePassword(value: String) {
        password = value
        prefs.edit().putString(KEY_PASSWORD, value).apply()
    }

    /**
     * 保存 Key
     */
    fun saveKey(value: String) {
        key = value
        prefs.edit().putString(KEY_KEY, value).apply()
    }

    /**
     * 保存完整配置
     */
    fun saveConfig(
        server: String,
        port: Int,
        transportType: TransportType,
        encryptionMethod: String,
        password: String,
        key: String
    ) {
        this.server = server
        this.port = port
        this.transportType = transportType
        this.encryptionMethod = encryptionMethod
        this.password = password
        this.key = key

        prefs.edit().apply {
            putString(KEY_SERVER, server)
            putInt(KEY_PORT, port)
            putString(KEY_TRANSPORT_TYPE, transportType.value)
            putString(KEY_ENCRYPTION_METHOD, encryptionMethod)
            putString(KEY_PASSWORD, password)
            putString(KEY_KEY, key)
            apply()
        }
    }

    /**
     * 获取当前配置
     */
    fun getConfig(): ConnectionConfig {
        return ConnectionConfig(
            server = server,
            port = port,
            transportType = transportType,
            encryptionMethod = encryptionMethod,
            password = password,
            key = key
        )
    }

    /**
     * 获取 SDK 启动参数
     */
    fun getClientArgs(): String {
        val passwordArg = when (transportType) {
            TransportType.WS -> "--ws-password \"$password\""
            TransportType.TCPS -> "--tcps-password \"$password\""
        }

        val methodArg = when (transportType) {
            TransportType.WS -> "--ws-method $encryptionMethod"
            TransportType.TCPS -> "--tcps-method $encryptionMethod"
        }

        return "client -i 30000 -P \"$server:$port\" -T ${transportType.value} $methodArg $passwordArg --k \"$key\""
    }

    /**
     * 检查配置是否有效
     */
    fun isConfigValid(): Boolean {
        return server.isNotBlank() &&
               port in 1..65535 &&
               password.isNotBlank() &&
               key.isNotBlank()
    }

    /**
     * 清除配置
     */
    fun clear() {
        server = ""
        port = DEFAULT_PORT
        transportType = TransportType.WS
        encryptionMethod = EncryptionMethods.getDefaultMethod(TransportType.WS)
        password = ""
        key = DEFAULT_KEY

        prefs.edit().clear().apply()
    }
}
