package com.goproxyauth.nater.service

import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList
import snail007.goproxy.sdk.LoggerWriter

/**
 * 单例日志对象
 * 接管goproxy SDK的日志输出
 *
 * SDK 内部日志处理是单例的，每次调用 start 方法都会设置日志回调到单例上
 * 只有最后一次 start 的日志回调起作用，因此日志回调对象必须是全局单例
 * 所有使用 SDK 的服务都必须使用这里提供的共享 LoggerWriter 实例
 */
object ProxyLogger {

    private const val TAG = "GoProxy"

    // 日志缓存
    private val logCache = CopyOnWriteArrayList<LogEntry>()
    private const val MAX_CACHE_SIZE = 1000

    // 日志级别
    enum class Level {
        DEBUG, INFO, WARNING, ERROR
    }

    // 日志条目
    data class LogEntry(
        val timestamp: Long = System.currentTimeMillis(),
        val level: Level,
        val tag: String,
        val message: String
    )

    // 日志监听器
    private val listeners = CopyOnWriteArrayList<(LogEntry) -> Unit>()

    // SDK日志开关
    var sdkLoggingEnabled = true
        private set

    /**
     * 共享的 SDK LoggerWriter 实例（单例）
     * 所有使用 SDK 的服务都必须使用此实例，以确保日志回调被正确设置
     */
    val sharedLoggerWriter: LoggerWriter = LoggerWriter { logMessage ->
        val trimmed = logMessage.trim()
        if (trimmed.isNotEmpty()) {
            when {
                trimmed.contains("ERROR", ignoreCase = true) || trimmed.contains("fail", ignoreCase = true) -> {
                    Log.e(TAG, "[SDK] $trimmed")
                    log("ERROR", "SDK", trimmed)
                }
                trimmed.contains("WARN", ignoreCase = true) -> {
                    Log.w(TAG, "[SDK] $trimmed")
                    log("WARNING", "SDK", trimmed)
                }
                else -> {
                    Log.d(TAG, "[SDK] $trimmed")
                    log("DEBUG", "SDK", trimmed)
                }
            }
        }
    }

    /**
     * 初始化SDK日志接管
     */
    fun init() {
        sdkLoggingEnabled = true
        Log.i(TAG, "=== GoProxy SDK 日志已接管 ===")
    }

    /**
     * 关闭SDK日志接管
     */
    fun shutdown() {
        sdkLoggingEnabled = false
    }

    /**
     * SDK调用此方法输出日志（由外部 LoggerWriter 调用）
     */
    fun log(level: String, tag: String, message: String) {
        val logLevel = when (level.uppercase()) {
            "DEBUG", "D" -> Level.DEBUG
            "INFO", "I" -> Level.INFO
            "WARNING", "W", "WARN" -> Level.WARNING
            "ERROR", "E" -> Level.ERROR
            else -> Level.DEBUG
        }

        val entry = LogEntry(
            level = logLevel,
            tag = tag,
            message = message
        )

        // 添加到缓存
        addToCache(entry)

        // 通知监听器
        notifyListeners(entry)

        // 输出到Logcat
        val androidLevel = when (logLevel) {
            Level.DEBUG -> Log.DEBUG
            Level.INFO -> Log.INFO
            Level.WARNING -> Log.WARN
            Level.ERROR -> Log.ERROR
        }
        Log.println(androidLevel, "$TAG[$tag]", message)
    }
    
    /**
     * 添加日志（供内部使用）
     */
    fun d(tag: String, message: String) {
        log("DEBUG", tag, message)
    }
    
    fun i(tag: String, message: String) {
        log("INFO", tag, message)
    }
    
    fun w(tag: String, message: String) {
        log("WARNING", tag, message)
    }
    
    fun e(tag: String, message: String) {
        log("ERROR", tag, message)
    }
    
    /**
     * 添加日志到缓存
     */
    private fun addToCache(entry: LogEntry) {
        logCache.add(entry)
        // 保持缓存大小限制
        while (logCache.size > MAX_CACHE_SIZE) {
            logCache.removeAt(0)
        }
    }
    
    /**
     * 通知监听器
     */
    private fun notifyListeners(entry: LogEntry) {
        listeners.forEach { it(entry) }
    }
    
    /**
     * 添加日志监听器
     */
    fun addListener(listener: (LogEntry) -> Unit) {
        listeners.add(listener)
    }
    
    /**
     * 移除日志监听器
     */
    fun removeListener(listener: (LogEntry) -> Unit) {
        listeners.remove(listener)
    }
    
    /**
     * 获取所有日志
     */
    fun getAllLogs(): List<LogEntry> = logCache.toList()
    
    /**
     * 获取最近N条日志
     */
    fun getRecentLogs(count: Int): List<LogEntry> {
        return logCache.takeLast(count)
    }
    
    /**
     * 按级别获取日志
     */
    fun getLogsByLevel(level: Level): List<LogEntry> {
        return logCache.filter { it.level == level }
    }
    
    /**
     * 清除日志缓存
     */
    fun clearLogs() {
        logCache.clear()
    }
    
    /**
     * 获取日志数量
     */
    fun logCount(): Int = logCache.size
}
