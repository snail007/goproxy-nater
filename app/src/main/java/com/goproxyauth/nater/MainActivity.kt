package com.goproxyauth.nater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goproxyauth.nater.data.ProxyConfigRepository
import com.goproxyauth.nater.data.SettingsRepository
import com.goproxyauth.nater.data.ConnectionConfigRepository
import com.goproxyauth.nater.data.ConnectionConfig
import com.goproxyauth.nater.data.TransportType
import com.goproxyauth.nater.data.EncryptionMethods
import com.goproxyauth.nater.service.ProxyLogger
import com.goproxyauth.nater.service.ProxyService
import com.goproxyauth.nater.service.ConnectionService
import com.goproxyauth.nater.service.AuthService
import com.goproxyauth.nater.ui.theme.NaterTheme
import snail007.goproxy.sdk.Sdk
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        setContent {
            NaterTheme {
                NaterApp()
            }
        }
    }

    /**
     * 拦截返回键，让应用最小化而不是销毁
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NaterApp() {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    
    // 初始化数据仓库
    val settingsRepository = remember { SettingsRepository(context) }
    val proxyConfigRepository = remember { ProxyConfigRepository(context) }
    val connectionConfigRepository = remember { ConnectionConfigRepository(context) }
    val proxyService = remember { ProxyService.getInstance(context) }
    val connectionService = remember { ConnectionService.getInstance(context) }
    val authService = remember { AuthService.getInstance(context) }

    // 监听代理状态
    val proxyState by proxyService.state.collectAsState()
    val proxyStateMessage by proxyService.stateMessage.collectAsState()

    // 监听连接状态
    val connectionState by connectionService.state.collectAsState()
    val connectionStateMessage by connectionService.stateMessage.collectAsState()

    // 监听授权状态
    val authStatus by authService.status.collectAsState()
    val authStatusMessage by authService.statusMessage.collectAsState()
    val authError by authService.errorMessage.collectAsState()

    // 授权是否成功（用于控制是否显示完整状态页面）
    val isAuthSuccess = authStatus == AuthService.AuthStatus.SUCCESS

    // 加载设置
    LaunchedEffect(Unit) {
        settingsRepository.loadSettings()
        proxyConfigRepository.loadConfig()
        connectionConfigRepository.loadConfig()

        // 阻塞授权流程
        if (settingsRepository.hasAuthCode()) {
            val success = authService.authorize(settingsRepository.authCode)
            if (success) {
                // 授权成功，启动服务
                // 内网穿透自启动
                if (settingsRepository.connectionAutostart) {
                    val args = connectionConfigRepository.getClientArgs()
                    connectionService.start(settingsRepository.authCode, args)
                }

                // HTTP代理自启动
                if (settingsRepository.proxyAutostart) {
                    val args = proxyConfigRepository.getProxyArgs()
                    proxyService.start(settingsRepository.authCode, args)
                }
            }
        }
    }

    // Tab状态: 0=连接配置, 1=代理配置, 2=状态, 3=设置
    var selectedTab by remember { mutableStateOf(0) }
    
    // Snackbar状态
    val snackbarHostState = remember { SnackbarHostState() }
    var needAuthCodeMessage by remember { mutableStateOf(false) }
    
    // 页面导航状态
    var showAbout by remember { mutableStateOf(false) }

    // 是否跳过确认对话框（用于程序化停止，如清除授权码时）
    var suppressConfirmDialog by remember { mutableStateOf(false) }
    
    // 返回键处理
    BackHandler(enabled = showAbout) {
        showAbout = false
    }
    
    // 显示授权码提示
    LaunchedEffect(needAuthCodeMessage) {
        if (needAuthCodeMessage) {
            snackbarHostState.showSnackbar(
                message = "请先在设置页面配置授权码",
                duration = SnackbarDuration.Short
            )
            needAuthCodeMessage = false
        }
    }
    
    // 代理状态变更时提示用户
    LaunchedEffect(proxyState, proxyStateMessage) {
        if (proxyState == ProxyService.ProxyState.ERROR && proxyStateMessage != null) {
            snackbarHostState.showSnackbar(
                message = proxyStateMessage!!,
                duration = SnackbarDuration.Short
            )
        }
    }

    // 计算当前显示的页面标识
    val currentScreen = if (showAbout) "About" else "Home"
    
    Crossfade(
        targetState = currentScreen,
        label = "ScreenTransition"
    ) { screen ->
        when (screen) {
            "About" -> {
                AboutScreen(
                    onBack = { showAbout = false }
                )
            }
            "Home" -> {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = false, // 禁用滑动触发，只能点击图标打开
                    drawerContent = {
                        // 半屏抽屉 + 遮罩层，点击遮罩关闭
                        Box {
                            // 遮罩层 - 点击关闭
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.3f))
                                    .navigationBarsPadding()
                                    .systemBarsPadding()
                                    .clickable { scope.launch { drawerState.close() } }
                            )
                            // 抽屉内容
                            ModalDrawerSheet(
                                modifier = Modifier.width(240.dp)
                            ) {
                                DrawerContent(
                                    onAboutClick = {
                                        showAbout = true
                                        scope.launch { drawerState.close() }
                                    },
                                    onCloseDrawer = {
                                        scope.launch { drawerState.close() }
                                    }
                                )
                            }
                        }
                    }
                ) {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                title = {
                                    Text(when (selectedTab) {
                                        0 -> "状态"
                                        1 -> "穿透配置"
                                        2 -> "代理配置"
                                        3 -> "设置"
                                        else -> ""
                                    })
                                },
                                navigationIcon = {
                                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                        Icon(Icons.Filled.Menu, contentDescription = "菜单")
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    icon = { Icon(Icons.Filled.Insights, contentDescription = "状态") },
                                    label = { Text("状态") },
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Filled.Settings, contentDescription = "穿透配置") },
                                    label = { Text("穿透配置") },
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Filled.Shield, contentDescription = "代理配置") },
                                    label = { Text("代理配置") },
                                    selected = selectedTab == 2,
                                    onClick = {
                                        if (settingsRepository.hasAuthCode()) {
                                            selectedTab = 2
                                        } else {
                                            needAuthCodeMessage = true
                                        }
                                    }
                                )
                                NavigationBarItem(
                                    icon = { Icon(Icons.Filled.Settings, contentDescription = "设置") },
                                    label = { Text("设置") },
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 }
                                )
                            }
                        }
                    ) { paddingValues ->
                        Box(modifier = Modifier.padding(paddingValues)) {
                            Crossfade(
                                targetState = selectedTab,
                                label = "TabTransition"
                            ) { tab ->
                                when (tab) {
                                    0 -> StatusScreen(
                                        proxyService = proxyService,
                                        proxyConfigRepository = proxyConfigRepository,
                                        connectionService = connectionService,
                                        connectionConfigRepository = connectionConfigRepository,
                                        authService = authService,
                                        hasAuthCode = settingsRepository.hasAuthCode(),
                                        isAuthSuccess = isAuthSuccess
                                    )
                                    1 -> ConnectionConfigScreen(
                                        connectionConfigRepository = connectionConfigRepository,
                                        connectionService = connectionService,
                                        hasAuthCode = settingsRepository.hasAuthCode(),
                                        authCode = settingsRepository.authCode,
                                        connectionState = connectionState,
                                        connectionStateMessage = connectionStateMessage,
                                        authService = authService,
                                        isAuthSuccess = isAuthSuccess
                                    )
                                    2 -> ProxyConfigScreen(
                                        proxyConfigRepository = proxyConfigRepository,
                                        proxyService = proxyService,
                                        hasAuthCode = settingsRepository.hasAuthCode(),
                                        authCode = settingsRepository.authCode,
                                        proxyState = proxyState,
                                        onProxyStarted = {
                                            // 代理启动后，尝试设置授权码并启动
                                            if (settingsRepository.hasAuthCode()) {
                                                val args = proxyConfigRepository.getProxyArgs()
                                                proxyService.start(settingsRepository.authCode, args)
                                            }
                                        },
                                        authService = authService,
                                        isAuthSuccess = isAuthSuccess
                                    )
                                    3 -> SettingsScreen(
                                        settingsRepository = settingsRepository,
                                        proxyService = proxyService,
                                        onAboutClick = { showAbout = true },
                                        onAuthCodeChanged = { newCode ->
                                            // 授权码变化时，提示用户重启应用以重新授权
                                            if (newCode.isNotBlank()) {
                                                // 提示用户需要重启应用
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        message = "授权码已更改，请重启应用以重新授权",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                }
                                            } else {
                                                // 清除授权码时停止所有服务，跳过确认对话框
                                                suppressConfirmDialog = true
                                                connectionService.stop()
                                                proxyService.stop()
                                                suppressConfirmDialog = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DrawerContent(
    onAboutClick: () -> Unit,
    onCloseDrawer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // 抽屉头部
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp)
        ) {
            Column {
                Text(
                    text = "Nater",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "内网穿透客户端",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        HorizontalDivider()
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // 关于菜单项
        NavigationDrawerItem(
            icon = { Icon(Icons.Filled.Info, contentDescription = "关于") },
            label = { Text("关于") },
            selected = false,
            onClick = onAboutClick
        )
        
        Spacer(modifier = Modifier.weight(1f))
        
        // 底部版权信息
        Text(
            text = "© 2025 Snail007",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

// 确认对话框
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确认",
    dismissText: String = "取消",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissText)
            }
        }
    )
}

// Tab页面 - 连接配置
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionConfigScreen(
    connectionConfigRepository: ConnectionConfigRepository,
    connectionService: ConnectionService,
    hasAuthCode: Boolean,
    authCode: String,
    connectionState: ConnectionService.ConnectionState,
    connectionStateMessage: String?,
    authService: AuthService,
    isAuthSuccess: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 本地状态 - 从 Repository 初始化
    var server by remember(connectionConfigRepository.server) {
        mutableStateOf(connectionConfigRepository.server)
    }
    var port by remember(connectionConfigRepository.port) {
        mutableStateOf(connectionConfigRepository.port.toString())
    }
    var transportType by remember(connectionConfigRepository.transportType) {
        mutableStateOf(connectionConfigRepository.transportType)
    }
    var encryptionMethod by remember(connectionConfigRepository.encryptionMethod) {
        mutableStateOf(connectionConfigRepository.encryptionMethod)
    }
    var password by remember(connectionConfigRepository.password) {
        mutableStateOf(connectionConfigRepository.password)
    }
    var key by remember(connectionConfigRepository.key) {
        mutableStateOf(connectionConfigRepository.key)
    }
    var showPassword by remember { mutableStateOf(false) }
    var transportExpanded by remember { mutableStateOf(false) }

    // 测试状态
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<ConnectionService.TestResult?>(null) }

    // 确认对话框状态
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var showStopProxyConfirm by remember { mutableStateOf(false) }

    // 是否跳过确认对话框（用于程序化停止，如切换认证时）
    var suppressConfirmDialog by remember { mutableStateOf(false) }

    // 端口验证
    val isPortValid = port.toIntOrNull()?.let { it in 1..65535 } ?: false

    // 配置验证
    val isConfigValid = server.isNotBlank() && isPortValid &&
            password.isNotBlank() && key.isNotBlank()

    // 获取当前传输类型的加密方法列表
    val availableMethods = EncryptionMethods.getMethods(transportType)

    // 授权状态
    val authStatus by authService.status.collectAsState()
    val authStatusMessage by authService.statusMessage.collectAsState()
    val authError by authService.errorMessage.collectAsState()

    if (!hasAuthCode) {
        LockedScreen(message = "请先在设置页面配置授权码")
    } else if (!isAuthSuccess) {
        // 等待授权成功界面
        WaitingForAuthScreen(
            authStatus = authStatus,
            authStatusMessage = authStatusMessage,
            authError = authError
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // 连接状态卡片
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when (connectionState) {
                        ConnectionService.ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer
                        ConnectionService.ConnectionState.CONNECTING -> MaterialTheme.colorScheme.tertiaryContainer
                        ConnectionService.ConnectionState.ERROR -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (connectionState) {
                            ConnectionService.ConnectionState.CONNECTED -> Icons.Filled.CheckCircle
                            ConnectionService.ConnectionState.CONNECTING -> Icons.Filled.HourglassEmpty
                            ConnectionService.ConnectionState.ERROR -> Icons.Filled.Error
                            ConnectionService.ConnectionState.DISCONNECTED -> Icons.Filled.LinkOff
                        },
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when (connectionState) {
                                ConnectionService.ConnectionState.CONNECTED -> "已连接"
                                ConnectionService.ConnectionState.CONNECTING -> "连接中..."
                                ConnectionService.ConnectionState.ERROR -> "连接失败"
                                ConnectionService.ConnectionState.DISCONNECTED -> "未连接"
                            }
                        )
                        connectionStateMessage?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 服务器地址
            Text(
                text = "服务器地址",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                label = { Text("服务器IP或域名") },
                placeholder = { Text("例如: bridge.example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                isError = server.isBlank()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 端口
            Text(
                text = "端口",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = port,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
                            port = newValue
                        }
                    },
                    label = { Text("端口号") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    isError = port.isNotEmpty() && !isPortValid,
                    supportingText = {
                        if (port.isNotEmpty() && !isPortValid) {
                            Text("端口号必须在1-65535之间")
                        }
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                // 测试连接按钮
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            isTesting = true
                            testResult = null
                            val result = connectionService.testTcpConnection(
                                host = server,
                                port = port.toIntOrNull() ?: 0
                            )
                            testResult = result
                            isTesting = false
                            Toast.makeText(
                                context,
                                if (result.success) "TCP端口可达" else "连接失败: ${result.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    enabled = server.isNotBlank() && isPortValid && !isTesting,
                    modifier = Modifier.heightIn(min = 56.dp)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("测试")
                    }
                }
            }

            // 测试结果
            testResult?.let { result ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (result.success) Icons.Filled.CheckCircle else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (result.success) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (result.success) "TCP端口可达" else "连接失败: ${result.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (result.success) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 启动/停止按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 启动按钮
                Button(
                    onClick = {
                        // 保存配置
                        connectionConfigRepository.saveConfig(
                            server = server,
                            port = port.toIntOrNull() ?: 33080,
                            transportType = transportType,
                            encryptionMethod = encryptionMethod,
                            password = password,
                            key = key
                        )

                        // 启动连接
                        val args = connectionConfigRepository.getClientArgs()
                        connectionService.start(authCode, args)
                        Toast.makeText(context, "正在连接...", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = isConfigValid && connectionState != ConnectionService.ConnectionState.CONNECTED &&
                            connectionState != ConnectionService.ConnectionState.CONNECTING
                ) {
                    Text("启动连接")
                }

                // 停止按钮
                OutlinedButton(
                    onClick = {
                        if (suppressConfirmDialog) {
                            connectionService.stop()
                            Toast.makeText(context, "已断开连接", Toast.LENGTH_SHORT).show()
                        } else {
                            showDisconnectConfirm = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = connectionState == ConnectionService.ConnectionState.CONNECTED ||
                            connectionState == ConnectionService.ConnectionState.CONNECTING
                ) {
                    Text("断开连接")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 传输配置（标题行）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "传输配置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { transportExpanded = !transportExpanded }) {
                    Text(if (transportExpanded) "收起" else "展开")
                    Icon(
                        imageVector = if (transportExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 折叠内容
            if (transportExpanded) {
                Spacer(modifier = Modifier.height(16.dp))

                // 传输方式（下行框）
                var transportDropdownExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = transportDropdownExpanded,
                    onExpandedChange = { transportDropdownExpanded = !transportDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = transportType.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("传输方式") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = transportDropdownExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(
                        expanded = transportDropdownExpanded,
                        onDismissRequest = { transportDropdownExpanded = false }
                    ) {
                        TransportType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.displayName) },
                                onClick = {
                                    transportType = type
                                    encryptionMethod = EncryptionMethods.getDefaultMethod(type)
                                    connectionConfigRepository.saveTransportType(type)
                                    transportDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // 加密方法（下行框）
                var methodExpanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(
                    expanded = methodExpanded,
                    onExpandedChange = { methodExpanded = !methodExpanded }
                ) {
                    OutlinedTextField(
                        value = encryptionMethod,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("加密方法") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable, true)
                    )
                    ExposedDropdownMenu(
                        expanded = methodExpanded,
                        onDismissRequest = { methodExpanded = false }
                    ) {
                        availableMethods.forEach { method ->
                            DropdownMenuItem(
                                text = { Text(method) },
                                onClick = {
                                    encryptionMethod = method
                                    connectionConfigRepository.saveEncryptionMethod(method)
                                    methodExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // 传输密码和客户端标识（如果传输配置展开则显示）
            if (transportExpanded) {
                Spacer(modifier = Modifier.height(16.dp))

                // 传输密码（带眼睛图标）
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("传输密码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    isError = password.isBlank(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Key
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("客户端标识(Key)") },
                    placeholder = { Text("用于server选择client") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    isError = key.isBlank()
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // 断开连接确认对话框
        if (showDisconnectConfirm) {
            ConfirmDialog(
                title = "确认断开",
                message = "确定要断开连接吗？",
                onConfirm = {
                    connectionService.stop()
                    Toast.makeText(context, "已断开连接", Toast.LENGTH_SHORT).show()
                    showDisconnectConfirm = false
                },
                onDismiss = { showDisconnectConfirm = false }
            )
        }
    }
}

// Tab页面 - 代理配置
@Composable
fun ProxyConfigScreen(
    proxyConfigRepository: ProxyConfigRepository,
    proxyService: ProxyService,
    hasAuthCode: Boolean,
    authCode: String,
    proxyState: ProxyService.ProxyState,
    onProxyStarted: () -> Unit,
    authService: AuthService,
    isAuthSuccess: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 本地状态
    var port by remember { mutableStateOf(proxyConfigRepository.port.toString()) }
    var authEnabled by remember { mutableStateOf(proxyConfigRepository.authEnabled) }
    var username by remember { mutableStateOf(proxyConfigRepository.username) }
    var password by remember { mutableStateOf(proxyConfigRepository.password) }
    var showPassword by remember { mutableStateOf(false) }
    var authExpanded by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var pendingAuthEnabled by remember { mutableStateOf(false) } // 用于切换认证状态
    var testResult by remember { mutableStateOf<ProxyService.TestResult?>(null) }

    // 确认对话框状态
    var showStopProxyConfirm by remember { mutableStateOf(false) }
    var suppressConfirmDialog by remember { mutableStateOf(false) }

    // 端口验证
    val isPortValid = port.toIntOrNull()?.let { it in 1..65535 } ?: false

    // 授权状态
    val authStatus by authService.status.collectAsState()
    val authStatusMessage by authService.statusMessage.collectAsState()
    val authError by authService.errorMessage.collectAsState()

    if (!hasAuthCode) {
        LockedScreen(message = "请先在设置页面配置授权码")
    } else if (!isAuthSuccess) {
        // 等待授权成功界面
        WaitingForAuthScreen(
            authStatus = authStatus,
            authStatusMessage = authStatusMessage,
            authError = authError
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // 代理状态
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when (proxyState) {
                        ProxyService.ProxyState.RUNNING -> MaterialTheme.colorScheme.primaryContainer
                        ProxyService.ProxyState.ERROR -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (proxyState) {
                            ProxyService.ProxyState.RUNNING -> Icons.Filled.CheckCircle
                            ProxyService.ProxyState.ERROR -> Icons.Filled.Error
                            ProxyService.ProxyState.STARTING -> Icons.Filled.HourglassEmpty
                            else -> Icons.Filled.Stop
                        },
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = when (proxyState) {
                            ProxyService.ProxyState.RUNNING -> "运行中 (127.0.0.1:$port)"
                            ProxyService.ProxyState.ERROR -> "错误"
                            ProxyService.ProxyState.STARTING -> "启动中..."
                            else -> "已停止"
                        }
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))

            // 监听端口
            Text(
                text = "监听端口",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = port,
                    onValueChange = { newValue ->
                        if (newValue.isEmpty() || newValue.all { it.isDigit() }) {
                            port = newValue
                        }
                    },
                    label = { Text("端口号") },
                    placeholder = { Text("1-65535") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    isError = port.isNotEmpty() && !isPortValid,
                    supportingText = {
                        if (port.isNotEmpty() && !isPortValid) {
                            Text("端口号必须在1-65535之间")
                        }
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                // 测试按钮
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            isTesting = true
                            testResult = null

                            // 先保存配置
                            proxyConfigRepository.savePort(port.toIntOrNull() ?: proxyConfigRepository.port)
                            proxyConfigRepository.saveAuthSettings(authEnabled, username, password)

                            val result = if (authEnabled && username.isNotBlank() && password.isNotBlank()) {
                                proxyService.testWithAuth(
                                    port = port.toIntOrNull() ?: proxyConfigRepository.port,
                                    username = username,
                                    password = password
                                )
                            } else {
                                proxyService.testConnection(port = port.toIntOrNull() ?: proxyConfigRepository.port)
                            }

                            testResult = result
                            isTesting = false

                            if (result.success) {
                                Toast.makeText(context, "测试成功", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "测试失败: ${result.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = isPortValid && !isTesting,
                    modifier = Modifier.heightIn(min = 56.dp)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("测试")
                    }
                }
            }

            // 测试结果
            testResult?.let { result ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (result.success) Icons.Filled.CheckCircle else Icons.Filled.Error,
                        contentDescription = null,
                        tint = if (result.success) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (result.success) "测试成功: ${result.message}" else "测试失败: ${result.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (result.success) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 启动/停止按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 启动代理按钮
                Button(
                    onClick = {
                        // 保存配置
                        proxyConfigRepository.savePort(port.toIntOrNull() ?: 8080)
                        proxyConfigRepository.saveAuthSettings(authEnabled, username, password)

                        // 启动代理
                        val args = proxyConfigRepository.getProxyArgs()
                        proxyService.start(
                            authCode = authCode,
                            proxyArgs = args
                        )

                        Toast.makeText(context, "代理已启动", Toast.LENGTH_SHORT).show()
                        onProxyStarted()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = isPortValid && (!authEnabled || (username.isNotBlank() && password.isNotBlank())) &&
                            proxyState != ProxyService.ProxyState.RUNNING && proxyState != ProxyService.ProxyState.STARTING
                ) {
                    Text("启动代理")
                }

                // 停止代理按钮
                OutlinedButton(
                    onClick = {
                        if (suppressConfirmDialog) {
                            proxyService.stop()
                            Toast.makeText(context, "代理已停止", Toast.LENGTH_SHORT).show()
                        } else {
                            showStopProxyConfirm = true
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = proxyState == ProxyService.ProxyState.RUNNING
                ) {
                    Text("停止代理")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 代理认证配置（可折叠）
            // 标题行：代理认证 + 展开/收起
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "代理认证",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { authExpanded = !authExpanded }) {
                    Text(if (authExpanded) "收起" else "展开")
                    Icon(
                        imageVector = if (authExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 折叠内容
            if (authExpanded) {
                Spacer(modifier = Modifier.height(16.dp))

                // 用户名
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    isError = authEnabled && username.isBlank()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // 密码（带眼睛图标）
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    isError = authEnabled && password.isBlank(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                            )
                        }
                    }
                )

                // 启用认证Switch
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "启用认证",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "启用后连接代理需要验证用户名密码",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = authEnabled,
                        onCheckedChange = { newValue ->
                            if (newValue) {
                                // 只有用户名密码都不为空才让启用
                                if (username.isNotBlank() && password.isNotBlank()) {
                                    if (authCode.isBlank()) {
                                        Toast.makeText(
                                            context,
                                            "请先配置授权码",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        return@Switch
                                    }
                                    // 保存配置
                                    proxyConfigRepository.saveAuthSettings(true, username, password)
                                    // 使用 restart 确保完全停止后再启动，跳过确认对话框
                                    scope.launch {
                                        suppressConfirmDialog = true
                                        val args = proxyConfigRepository.getProxyArgs()
                                        val success = proxyService.restart(authCode = authCode, proxyArgs = args)
                                        suppressConfirmDialog = false
                                        if (success) {
                                            authEnabled = true
                                            Toast.makeText(context, "认证已启用，代理已重启", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "代理启动失败", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    Toast.makeText(
                                        context,
                                        "请先填写用户名和密码",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } else {
                                authEnabled = false
                                // 保存配置
                                proxyConfigRepository.saveAuthSettings(false, username, password)
                                // 使用 restart 确保完全停止后再启动，跳过确认对话框
                                scope.launch {
                                    suppressConfirmDialog = true
                                    val args = proxyConfigRepository.getProxyArgs()
                                    proxyService.restart(authCode = authCode, proxyArgs = args)
                                    suppressConfirmDialog = false
                                    Toast.makeText(context, "认证已禁用，代理已重启", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }

        // 停止代理确认对话框
        if (showStopProxyConfirm) {
            ConfirmDialog(
                title = "确认停止",
                message = "确定要停止代理服务吗？",
                onConfirm = {
                    proxyService.stop()
                    Toast.makeText(context, "代理已停止", Toast.LENGTH_SHORT).show()
                    showStopProxyConfirm = false
                },
                onDismiss = { showStopProxyConfirm = false }
            )
        }
    }
}

// 等待授权成功页面
@Composable
fun WaitingForAuthScreen(
    authStatus: AuthService.AuthStatus,
    authStatusMessage: String?,
    authError: String?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = when (authStatus) {
                AuthService.AuthStatus.CHECKING -> Icons.Filled.HourglassEmpty
                AuthService.AuthStatus.SUCCESS -> Icons.Filled.CheckCircle
                else -> Icons.Filled.Error
            },
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = when (authStatus) {
                AuthService.AuthStatus.CHECKING -> MaterialTheme.colorScheme.tertiary
                AuthService.AuthStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.error
            }
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "等待授权成功才能使用此功能",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(16.dp))

        // 授权状态
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (authStatus) {
                    AuthService.AuthStatus.CHECKING -> MaterialTheme.colorScheme.tertiaryContainer
                    AuthService.AuthStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (authStatus) {
                            AuthService.AuthStatus.CHECKING -> Icons.Filled.HourglassEmpty
                            AuthService.AuthStatus.SUCCESS -> Icons.Filled.CheckCircle
                            else -> Icons.Filled.Error
                        },
                        contentDescription = null,
                        tint = when (authStatus) {
                            AuthService.AuthStatus.CHECKING -> MaterialTheme.colorScheme.tertiary
                            AuthService.AuthStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = authStatusMessage ?: "授权检查中...",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }

                // 显示错误信息
                if (authStatus == AuthService.AuthStatus.FAILED && !authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "错误: $authError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "SDK将在15秒后自动重试...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (authStatus == AuthService.AuthStatus.CHECKING) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "正在检查授权，请稍候...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// 锁定屏幕（未配置授权码时显示）
@Composable
fun LockedScreen(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "功能受限",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Tab页面 - 状态
@Composable
fun StatusScreen(
    proxyService: ProxyService,
    proxyConfigRepository: ProxyConfigRepository,
    connectionService: ConnectionService,
    connectionConfigRepository: ConnectionConfigRepository,
    authService: AuthService,
    hasAuthCode: Boolean,
    isAuthSuccess: Boolean
) {
    val context = LocalContext.current
    val proxyState by proxyService.state.collectAsState()
    val proxyStateMessage by proxyService.stateMessage.collectAsState()

    // 穿透连接状态
    val connectionState by connectionService.state.collectAsState()
    val connectionStateMessage by connectionService.stateMessage.collectAsState()

    // 授权状态
    val authStatus by authService.status.collectAsState()
    val authStatusMessage by authService.statusMessage.collectAsState()
    val authError by authService.errorMessage.collectAsState()

    // 过期时间
    val authExpiredAt by authService.expiredAt.collectAsState()

    // 日志列表状态
    var logs by remember { mutableStateOf<List<ProxyLogger.LogEntry>>(emptyList()) }
    val scrollState = rememberScrollState()

    // 日志数量变化时自动滚动到底部
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scrollState.animateScrollTo(Int.MAX_VALUE)
        }
    }

    // 定期更新日志
    LaunchedEffect(Unit) {
        while (true) {
            logs = ProxyLogger.getAllLogs()
            delay(1000)
        }
    }

    // 授权未成功时显示等待界面
    if (!hasAuthCode) {
        LockedScreen(message = "请先在设置页面配置授权码")
        return
    }

    if (!isAuthSuccess) {
        // 等待授权成功界面
        WaitingForAuthScreen(
            authStatus = authStatus,
            authStatusMessage = authStatusMessage,
            authError = authError
        )
        return
    }

    // 授权成功后的状态页面
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 授权状态卡片 - 授权成功后显示
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (authStatus) {
                    AuthService.AuthStatus.CHECKING -> MaterialTheme.colorScheme.tertiaryContainer
                    AuthService.AuthStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (authStatus) {
                            AuthService.AuthStatus.CHECKING -> Icons.Filled.HourglassEmpty
                            AuthService.AuthStatus.SUCCESS -> Icons.Filled.CheckCircle
                            else -> Icons.Filled.Error
                        },
                        contentDescription = null,
                        tint = when (authStatus) {
                            AuthService.AuthStatus.CHECKING -> MaterialTheme.colorScheme.tertiary
                            AuthService.AuthStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        }
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = when (authStatus) {
                            AuthService.AuthStatus.CHECKING -> "授权检查中..."
                            AuthService.AuthStatus.SUCCESS -> "授权有效"
                            AuthService.AuthStatus.FAILED -> "授权失败"
                            else -> "授权: 等待"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // 显示过期时间
                if (authStatus == AuthService.AuthStatus.SUCCESS && authExpiredAt > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        Text(
                            text = "过期时间: ${authService.formatExpiredTime()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = "剩余: ${authService.getRemainingTime()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 显示错误信息
                if (authStatus == AuthService.AuthStatus.FAILED && !authError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "错误: $authError",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 代理状态卡片
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = when (proxyState) {
                    ProxyService.ProxyState.RUNNING -> MaterialTheme.colorScheme.primaryContainer
                    ProxyService.ProxyState.ERROR -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
        ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (proxyState) {
                                ProxyService.ProxyState.RUNNING -> Icons.Filled.CheckCircle
                                ProxyService.ProxyState.ERROR -> Icons.Filled.Error
                                ProxyService.ProxyState.STARTING -> Icons.Filled.HourglassEmpty
                                else -> Icons.Filled.Stop
                            },
                            contentDescription = null,
                            tint = when (proxyState) {
                                ProxyService.ProxyState.RUNNING -> MaterialTheme.colorScheme.primary
                                ProxyService.ProxyState.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (proxyState) {
                                ProxyService.ProxyState.RUNNING -> "HTTP代理运行中"
                                ProxyService.ProxyState.ERROR -> "HTTP代理错误"
                                ProxyService.ProxyState.STARTING -> "HTTP代理启动中..."
                                else -> "HTTP代理未启动"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    proxyStateMessage?.let { message ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 穿透状态卡片
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = when (connectionState) {
                        ConnectionService.ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer
                        ConnectionService.ConnectionState.CONNECTING -> MaterialTheme.colorScheme.tertiaryContainer
                        ConnectionService.ConnectionState.ERROR -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = when (connectionState) {
                                ConnectionService.ConnectionState.CONNECTED -> Icons.Filled.CheckCircle
                                ConnectionService.ConnectionState.CONNECTING -> Icons.Filled.HourglassEmpty
                                ConnectionService.ConnectionState.ERROR -> Icons.Filled.Error
                                ConnectionService.ConnectionState.DISCONNECTED -> Icons.Filled.LinkOff
                            },
                            contentDescription = null,
                            tint = when (connectionState) {
                                ConnectionService.ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
                                ConnectionService.ConnectionState.CONNECTING -> MaterialTheme.colorScheme.tertiary
                                ConnectionService.ConnectionState.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = when (connectionState) {
                                ConnectionService.ConnectionState.CONNECTED -> "内网穿透已连接"
                                ConnectionService.ConnectionState.CONNECTING -> "内网穿透连接中..."
                                ConnectionService.ConnectionState.ERROR -> "内网穿透连接失败"
                                ConnectionService.ConnectionState.DISCONNECTED -> "内网穿透未连接"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    connectionStateMessage?.let { message ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 代理配置信息
            Text(
                text = "代理配置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            StatusRow("监听地址", "127.0.0.1")
            StatusRow("监听端口", proxyConfigRepository.port.toString())
            StatusRow("认证", if (proxyConfigRepository.authEnabled) "已启用" else "未启用")
            StatusRow("用户名", if (proxyConfigRepository.authEnabled) proxyConfigRepository.username else "-")

            // 穿透配置信息（连接成功后显示）
            if (connectionState == ConnectionService.ConnectionState.CONNECTED) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "穿透配置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))

                StatusRow("服务器", "${connectionConfigRepository.server}:${connectionConfigRepository.port}")
                StatusRow("传输方式", connectionConfigRepository.transportType.displayName)
                StatusRow("加密方法", connectionConfigRepository.encryptionMethod)
                StatusRow("客户端标识", connectionConfigRepository.key)
            }

        // 日志区域 - 在底部
        Column(modifier = Modifier.fillMaxWidth()) {
            // 日志标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "日志",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                // 复制日志按钮
                TextButton(
                    onClick = {
                        val logText = logs.joinToString("\n") { log ->
                            val levelColor = when (log.level) {
                                ProxyLogger.Level.ERROR -> "❌ "
                                ProxyLogger.Level.WARNING -> "⚠️ "
                                ProxyLogger.Level.DEBUG -> "🔍 "
                                else -> "✅ "
                            }
                            "$levelColor${log.message}"
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        val clip = android.content.ClipData.newPlainText("Nater日志", logText)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show()
                    },
                    enabled = logs.isNotEmpty()
                ) {
                    Text("复制日志")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            // 日志区域
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (logs.isEmpty()) {
                    Text(
                        text = "暂无日志",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                } else {
                    // 使用 Column 显示日志，自动滚动到底部
                    val logList = logs.takeLast(200)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(8.dp)
                    ) {
                        logList.forEach { logEntry ->
                            val levelColor = when (logEntry.level) {
                                ProxyLogger.Level.ERROR -> "❌ "
                                ProxyLogger.Level.WARNING -> "⚠️ "
                                ProxyLogger.Level.DEBUG -> "🔍 "
                                else -> "✅ "
                            }
                            Text(
                                text = "$levelColor${logEntry.message}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

// 状态行组件
@Composable
fun StatusRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

// Tab页面 - 设置
@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    proxyService: ProxyService,
    onAboutClick: () -> Unit,
    onAuthCodeChanged: (String) -> Unit
) {
    val context = LocalContext.current
    var authCode by remember { mutableStateOf(settingsRepository.authCode) }
    var licDns by remember { mutableStateOf(settingsRepository.licDns) }
    var showPassword by remember { mutableStateOf(false) }

    // 授权码变更确认对话框状态
    var showAuthCodeChangeConfirm by remember { mutableStateOf(false) }
    var pendingAuthCode by remember { mutableStateOf("") }

    // HTTP代理自启动确认对话框状态
    var showProxyAutostartConfirm by remember { mutableStateOf(false) }
    var pendingProxyAutostartValue by remember { mutableStateOf(false) }

    // 省电白名单设置失败对话框
    var showBatteryOptimizationDialog by remember { mutableStateOf(false) }

    // 自启动权限设置引导对话框
    var showAutoStartDialog by remember { mutableStateOf(false) }

    // 内网穿透自启动确认对话框状态
    var showConnectionAutostartConfirm by remember { mutableStateOf(false) }
    var pendingConnectionAutostartValue by remember { mutableStateOf(false) }

    // 省电白名单状态
    var isBatteryOptimizationEnabled by remember { mutableStateOf(proxyService.isIgnoringBatteryOptimizations()) }

    // 监听生命周期，返回前台时刷新状态
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryOptimizationEnabled = proxyService.isIgnoringBatteryOptimizations()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // 标题
        Text(
            text = "设置",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // 授权码设置
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "授权码",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "授权码是使用goproxy SDK的必需凭证，请从平台获取。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = authCode,
                    onValueChange = { authCode = it },
                    label = { Text("输入授权码") },
                    placeholder = { Text("请输入授权码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password
                    ),
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) {
                                        Icons.Filled.Visibility
                                    } else {
                                        Icons.Filled.VisibilityOff
                                    },
                                    contentDescription = if (showPassword) "隐藏" else "显示"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            // 只有当授权码非空时才需要清除
                            if (settingsRepository.hasAuthCode()) {
                                pendingAuthCode = ""
                                showAuthCodeChangeConfirm = true
                            } else {
                                Toast.makeText(context, "授权码已经是空的", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("清除")
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            // 只有当授权码发生变化时才提示
                            val currentSavedCode = settingsRepository.authCode
                            if (authCode != currentSavedCode) {
                                pendingAuthCode = authCode
                                showAuthCodeChangeConfirm = true
                            } else {
                                Toast.makeText(context, "授权码未变化", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = authCode.isNotBlank()
                    ) {
                        Text("保存")
                    }
                }
                
                // 授权码状态指示
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (settingsRepository.hasAuthCode()) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.Warning
                        },
                        contentDescription = null,
                        tint = if (settingsRepository.hasAuthCode()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (settingsRepository.hasAuthCode()) {
                            "已配置授权码"
                        } else {
                            "未配置授权码"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (settingsRepository.hasAuthCode()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 授权验证DNS设置
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "授权验证DNS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "用于SDK授权验证时的DNS解析，格式: IP:端口",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = licDns,
                    onValueChange = { licDns = it },
                    label = { Text("DNS服务器") },
                    placeholder = { Text("例如: 8.8.8.8:53") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            licDns = SettingsRepository.DEFAULT_LIC_DNS
                            settingsRepository.saveLicDns(SettingsRepository.DEFAULT_LIC_DNS)
                            Toast.makeText(context, "已重置为默认值", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("重置")
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            settingsRepository.saveLicDns(licDns)
                            Toast.makeText(context, "DNS已保存", Toast.LENGTH_SHORT).show()
                        },
                        enabled = licDns.isNotBlank()
                    ) {
                        Text("保存")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 自启动设置
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PowerSettingsNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "自启动设置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "应用启动时自动连接/启动代理",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 内网穿透自启动
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "内网穿透",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "启动内网穿透客户端",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settingsRepository.connectionAutostart,
                        onCheckedChange = { newValue ->
                            if (newValue) {
                                // 启用直接保存
                                settingsRepository.saveConnectionAutostart(true)
                            } else {
                                // 禁用需要确认
                                pendingConnectionAutostartValue = false
                                showConnectionAutostartConfirm = true
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // HTTP代理自启动
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HTTP代理",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "启动HTTP代理服务",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settingsRepository.proxyAutostart,
                        onCheckedChange = { newValue ->
                            if (newValue) {
                                // 启用直接保存
                                settingsRepository.saveProxyAutostart(true)
                            } else {
                                // 禁用需要确认
                                pendingProxyAutostartValue = false
                                showProxyAutostartConfirm = true
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 后台运行设置
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.DoNotDisturb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "后台运行设置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "为确保APP在后台和锁屏时持续运行，请开启以下权限",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(16.dp))

                // 省电白名单
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "省电白名单",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "防止系统后台限制APP运行",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isBatteryOptimizationEnabled) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "未开启，APP可能被系统杀死",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            isBatteryOptimizationEnabled = proxyService.isIgnoringBatteryOptimizations()
                            if (isBatteryOptimizationEnabled) {
                                Toast.makeText(context, "已在省电白名单中", Toast.LENGTH_SHORT).show()
                            } else {
                                // 尝试跳转，如果失败则显示对话框
                                val requested = proxyService.requestIgnoreBatteryOptimization()
                                if (!requested) {
                                    showBatteryOptimizationDialog = true
                                } else {
                                    // 跳转成功了，提示用户手动开启
                                    showBatteryOptimizationDialog = true
                                }
                            }
                        }
                    ) {
                        Text(if (isBatteryOptimizationEnabled) "已开启" else "去设置")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                HorizontalDivider()

                Spacer(modifier = Modifier.height(16.dp))

                // 自启动权限
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "自启动权限",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "允许APP开机自启动和后台运行",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "请确保在系统中设置了允许Nater自启动",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            // 显示引导对话框
                            showAutoStartDialog = true
                        }
                    ) {
                        Text("去设置")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 关于入口
        Card(
            modifier = Modifier.fillMaxWidth(),
            onClick = onAboutClick,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "关于",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "查看应用信息和SDK版本",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 授权码变更确认对话框
        if (showAuthCodeChangeConfirm) {
            val isClearing = pendingAuthCode.isEmpty()
            ConfirmDialog(
                title = if (isClearing) "确认清除" else "确认保存",
                message = "授权码变更后需要重启应用才能生效。",
                confirmText = "重启应用",
                onConfirm = {
                    if (isClearing) {
                        settingsRepository.clearAuthCode()
                    } else {
                        settingsRepository.saveAuthCode(pendingAuthCode)
                    }
                    onAuthCodeChanged(pendingAuthCode)
                    showAuthCodeChangeConfirm = false
                    // 重启应用
                    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    (context as? android.app.Activity)?.finishAffinity()
                },
                onDismiss = { showAuthCodeChangeConfirm = false }
            )
        }

        // 内网穿透自启动确认对话框
        if (showConnectionAutostartConfirm) {
            ConfirmDialog(
                title = "确认禁用",
                message = "如果禁止内网穿透服务自启动，APP启动时不会自动启动内网穿透服务，需要手动启动，可能影响外部使用，确定要禁止吗？",
                confirmText = "确认禁用",
                onConfirm = {
                    settingsRepository.saveConnectionAutostart(false)
                    showConnectionAutostartConfirm = false
                },
                onDismiss = { showConnectionAutostartConfirm = false }
            )
        }

        // HTTP代理自启动确认对话框
        if (showProxyAutostartConfirm) {
            ConfirmDialog(
                title = "确认禁用",
                message = "如果禁止HTTP代理服务自启动，APP启动时不会自动启动HTTP代理服务，需要手动启动，可能影响外部使用，确定要禁止吗？",
                confirmText = "确认禁用",
                onConfirm = {
                    settingsRepository.saveProxyAutostart(false)
                    showProxyAutostartConfirm = false
                },
                onDismiss = { showProxyAutostartConfirm = false }
            )
        }

        // 省电白名单设置引导对话框
        if (showBatteryOptimizationDialog) {
            AlertDialog(
                onDismissRequest = { showBatteryOptimizationDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.BatteryAlert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("请开启省电白名单") },
                text = {
                    Column {
                        Text("请在系统设置中开启省电白名单，以防止APP被系统杀死：")
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("操作步骤：")
                        Text("1. 打开手机\"系统设置\"")
                        Text("2. 找到\"电池\"或\"省电管理\"")
                        Text("3. 找到\"省电白名单\"或\"后台管理\"")
                        Text("4. 找到\"${context.packageName}\"或\"Nater\"")
                        Text("5. 开启\"不限制后台运行\"或\"允许后台运行\"")
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "开启后返回此页面，按钮将显示为\"已开启\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            showBatteryOptimizationDialog = false
                        }) {
                            Text("我已开启")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                showBatteryOptimizationDialog = false
                                // 尝试打开应用详情页面
                                try {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "请前往系统设置开启省电白名单", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("去设置")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBatteryOptimizationDialog = false }) {
                        Text("关闭")
                    }
                }
            )
        }

        // 自启动权限设置引导对话框
        if (showAutoStartDialog) {
            AlertDialog(
                onDismissRequest = { showAutoStartDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("请开启自启动权限") },
                text = {
                    Column {
                        Text("请在系统设置中开启自启动权限，以防止APP被系统杀死：")
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("操作步骤：")
                        Text("1. 打开手机\"系统设置\"")
                        Text("2. 找到\"应用设置\"或\"应用管理\"")
                        Text("3. 找到\"自启动管理\"或\"后台启动管理\"")
                        Text("4. 找到\"${context.packageName}\"或\"Nater\"")
                        Text("5. 开启\"允许自启动\"或\"允许后台运行\"")
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "开启后返回此页面，按钮将显示为\"已开启\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            showAutoStartDialog = false
                        }) {
                            Text("我已开启")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                showAutoStartDialog = false
                                // 跳转到自启动设置页面
                                try {
                                    val intent = Intent().apply {
                                        component = android.content.ComponentName(
                                            "com.android.settings",
                                            "com.android.settings.Settings\$AppPowerUsageActivity"
                                        )
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    // 如果找不到该页面，尝试打开应用设置
                                    try {
                                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.parse("package:${context.packageName}")
                                        }
                                        context.startActivity(intent)
                                    } catch (e2: Exception) {
                                        Toast.makeText(context, "请前往系统设置开启Nater自启动权限", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Text("去设置")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAutoStartDialog = false }) {
                        Text("关闭")
                    }
                }
            )
        }
    }
}
