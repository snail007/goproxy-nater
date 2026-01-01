package com.goproxyauth.nater

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goproxyauth.nater.data.SettingsRepository
import com.goproxyauth.nater.ui.theme.NaterTheme
import kotlinx.coroutines.delay

class SplashActivity : ComponentActivity() {

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // 当 activity 已经存在时，直接设置 intent
        setIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 检查是否任务中已有这个应用的 Activity
        // 如果有，直接跳转到它而不是显示启动页
        if (isAppActivityInTask()) {
            navigateToMainActivity()
            return
        }

        // 加载设置
        val settingsRepository = SettingsRepository(this)
        settingsRepository.loadSettings()

        // 设置SDK的DNS（解决SDK授权验证的DNS解析问题）
        setSdkDns(settingsRepository.licDns)

        // 获取版本信息
        val apkVersion = getApkVersion()
        val sdkVersion = getSdkVersion()

        setContent {
            NaterTheme(darkTheme = true) {
                SplashScreen(
                    apkVersion = apkVersion,
                    sdkVersion = sdkVersion,
                    onSplashFinished = {
                        navigateToMainActivity()
                    }
                )
            }
        }
    }

    /**
     * 检查当前任务中是否已有这个应用的 Activity
     */
    private fun isAppActivityInTask(): Boolean {
        val am = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        val taskInfo = am.appTasks.firstOrNull()
        // 检查任务中是否已有这个应用的 Activity
        val baseActivity = taskInfo?.taskInfo?.baseActivity
        val topActivity = taskInfo?.taskInfo?.topActivity

        // 检查基础 Activity 是否是这个应用的
        val baseIsAppActivity = baseActivity?.packageName == packageName
        // 检查顶部 Activity 是否是这个应用的
        val topIsAppActivity = topActivity?.packageName == packageName

        return baseIsAppActivity || topIsAppActivity
    }

    /**
     * 跳转到 MainActivity 并关闭启动页
     */
    private fun navigateToMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startActivity(intent)
        finish()
    }
    
    private fun getApkVersion(): String {
        return try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        } catch (e: Exception) {
            "1.0.0"
        }
    }
    
    private fun getSdkVersion(): String {
        return try {
            snail007.goproxy.sdk.Sdk.version()
        } catch (e: Exception) {
            "Unknown"
        }
    }

    /**
     * 设置SDK的DNS
     * 解决SDK授权验证的DNS解析问题
     */
    private fun setSdkDns(dns: String) {
        try {
            // 使用SDK的新API设置DNS
            snail007.goproxy.sdk.Sdk.setLicDns(dns)
            android.util.Log.i("SplashActivity", "SDK DNS已设置为: $dns")
        } catch (e: Exception) {
            android.util.Log.w("SplashActivity", "设置SDK DNS失败: ${e.message}")
        }
    }
}

@Composable
fun SplashScreen(
    apkVersion: String,
    sdkVersion: String,
    onSplashFinished: () -> Unit
) {
    var startAnimation by remember { mutableStateOf(false) }
    val alphaAnim = animateFloatAsState(
        targetValue = if (startAnimation) 1f else 0f,
        animationSpec = tween(durationMillis = 1000)
    )

    LaunchedEffect(key1 = true) {
        startAnimation = true
        delay(2000)
        onSplashFinished()
    }

    // 科技感背景：深蓝渐变
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF001D36), // 深邃蓝黑
                        Color(0xFF003258), // 中蓝
                        Color(0xFF001D36)  // 深邃蓝黑
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.alpha(alphaAnim.value)
        ) {
            // 图标 - 使用App图标
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = "Logo",
                modifier = Modifier.size(120.dp)
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // 应用名称
            Text(
                text = "Nater",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 36.sp
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // 副标题
            Text(
                text = "内网穿透 · 移动代理",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFB0C6FF),
                letterSpacing = 2.sp
            )
        }
        
        // 底部版本信息
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                text = "Version $apkVersion",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "SDK: $sdkVersion",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}
