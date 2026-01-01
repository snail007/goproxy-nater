package com.goproxyauth.nater.data

/**
 * 连接配置数据模型
 * 用于内网穿透客户端连接配置
 */
data class ConnectionConfig(
    val server: String = "",
    val port: Int = 33080,
    val transportType: TransportType = TransportType.WS,
    val encryptionMethod: String = "aes-192-cfb",
    val password: String = "",
    val key: String = "default"
) {
    /**
     * 检查配置是否有效
     */
    fun isValid(): Boolean {
        return server.isNotBlank() &&
               port in 1..65535 &&
               password.isNotBlank() &&
               key.isNotBlank()
    }

    /**
     * 获取服务器地址字符串
     */
    fun getServerAddress(): String = "$server:$port"
}

/**
 * 传输类型
 */
enum class TransportType(val value: String, val displayName: String) {
    WS("ws", "WebSocket"),
    TCPS("tcps", "TCPS");

    companion object {
        fun fromValue(value: String): TransportType {
            return entries.find { it.value == value } ?: WS
        }
    }
}

/**
 * 加密方法映射
 */
object EncryptionMethods {
    /**
     * ws 传输支持的加密方法
     */
    val WS_METHODS = listOf(
        "aes-128-cfb",
        "aes-192-cfb",
        "aes-256-cfb",
        "aes-128-ctr",
        "aes-192-ctr",
        "aes-256-ctr",
        "bf-cfb",
        "rc4-md5",
        "rc4-md5-6",
        "chacha20",
        "chacha20-ietf",
        "des-cfb",
        "cast5-cfb"
    )

    /**
     * tcps 传输支持的加密方法
     */
    val TCPS_METHODS = listOf(
        "aes-128-cfb",
        "aes-192-cfb",
        "aes-256-cfb",
        "aes-128-ctr",
        "aes-192-ctr",
        "aes-256-ctr",
        "bf-cfb",
        "rc4-md5",
        "rc4-md5-6",
        "chacha20",
        "des-cfb",
        "cast5-cfb"
    )

    /**
     * 获取指定传输类型的加密方法列表
     */
    fun getMethods(transportType: TransportType): List<String> {
        return when (transportType) {
            TransportType.WS -> WS_METHODS
            TransportType.TCPS -> TCPS_METHODS
        }
    }

    /**
     * 获取默认加密方法
     */
    fun getDefaultMethod(transportType: TransportType): String {
        return when (transportType) {
            TransportType.WS -> "aes-192-cfb"
            TransportType.TCPS -> "aes-192-cfb"
        }
    }
}
