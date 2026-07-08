package top.lzdogbro.writerobot2.ui.screen

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.lzdogbro.writerobot2.AppConfig
import top.lzdogbro.writerobot2.writebot.WriteRobotController
import top.lzdogbro.writerobot2.writebot.WriteRobotController.ConnectionType

/**
 * "配置" — 设置页面。
 *
 * 包含:
 * - OCR 服务配置（地址、API Key 等）
 * - 写字机连接（蓝牙串口 / USB 串口 CH340 二选一）
 */
@Composable
fun ProfileScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ── OCR 配置 ──
    var serverUrl by remember { mutableStateOf(AppConfig.serverUrl.value) }
    var apiKey by remember { mutableStateOf(AppConfig.apiKey.value) }
    var apiProvider by remember { mutableStateOf(AppConfig.apiProvider.value) }
    var subjectHint by remember { mutableStateOf(AppConfig.subjectHint.value) }
    var enableLatex by remember { mutableStateOf(AppConfig.enableLatex.value) }
    var paperWidth by remember { mutableStateOf(AppConfig.paperWidthMm.value.toString()) }
    var paperHeight by remember { mutableStateOf(AppConfig.paperHeightMm.value.toString()) }

    // ── 写字机连接 ──
    var connectionType by remember { mutableStateOf(WriteRobotController.connectionType) }
    var bluetoothAddress by remember { mutableStateOf(AppConfig.bluetoothAddress.value) }
    var isRobotConnected by remember { mutableStateOf(WriteRobotController.isConnected) }
    var isConnecting by remember { mutableStateOf(false) }
    var robotFirmware by remember { mutableStateOf(WriteRobotController.firmwareInfo) }

    // USB 设备列表
    var usbDevices by remember { mutableStateOf<List<UsbDeviceInfo>>(emptyList()) }
    var selectedUsbDevice by remember { mutableStateOf<UsbDevice?>(null) }

    // 监听写字机状态
    LaunchedEffect(Unit) {
        WriteRobotController.onStatusChanged = { connected ->
            isRobotConnected = connected
            isConnecting = false
            robotFirmware = WriteRobotController.firmwareInfo
        }
    }

    // USB 权限广播接收器
    val usbPermissionReceiver = remember {
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (ACTION_USB_PERMISSION == intent?.action) {
                    val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && device != null) {
                        scope.launch {
                            connectUsbDevice(context, device)
                        }
                    } else {
                        Toast.makeText(context, "USB 权限被拒绝", Toast.LENGTH_SHORT).show()
                        isConnecting = false
                    }
                }
            }
        }
    }

    // 注册 USB 权限广播 + 权限被拒绝时自动解除
    DisposableEffect(Unit) {
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        context.registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(usbPermissionReceiver) }
    }

    // 刷新 USB 设备列表
    fun refreshUsbDevices() {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val prober = UsbSerialProber.getDefaultProber()
        val drivers = prober.findAllDrivers(usbManager)
        usbDevices = drivers.map { driver ->
            val d = driver.device
            UsbDeviceInfo(
                device = d,
                name = d.productName ?: "USB Serial (${Integer.toHexString(d.vendorId)}:${Integer.toHexString(d.productId)})",
                vid = d.vendorId,
                pid = d.productId,
            )
        }
    }

    // 初始加载 USB 设备
    LaunchedEffect(connectionType) {
        if (connectionType == ConnectionType.USB) {
            withContext(Dispatchers.Main) { refreshUsbDevices() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("⚙️ 配置", style = MaterialTheme.typography.headlineMedium)

        Spacer(modifier = Modifier.height(16.dp))

        // ═══════════════════════════════════════════
        // OCR 服务配置
        // ═══════════════════════════════════════════
        Text("📡 OCR 服务", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = serverUrl,
            onValueChange = { serverUrl = it },
            label = { Text("服务地址") },
            placeholder = { Text("https://ocr.lzdogbro.top/") },
            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(modifier = Modifier.height(4.dp))

        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("API Key") },
            placeholder = { Text("sk-...") },
            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = apiProvider,
                onValueChange = { apiProvider = it },
                label = { Text("AI 提供商") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = subjectHint,
                onValueChange = { subjectHint = it },
                label = { Text("科目") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("公式识别", style = MaterialTheme.typography.labelSmall)
                Switch(checked = enableLatex, onCheckedChange = { enableLatex = it })
            }
            OutlinedTextField(
                value = paperWidth,
                onValueChange = { paperWidth = it },
                label = { Text("纸宽 mm") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                value = paperHeight,
                onValueChange = { paperHeight = it },
                label = { Text("纸高 mm") },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                AppConfig.serverUrl.value = serverUrl.trimEnd('/') + "/"
                AppConfig.apiKey.value = apiKey
                AppConfig.apiProvider.value = apiProvider.ifBlank { "deepseek" }
                AppConfig.subjectHint.value = subjectHint.ifBlank { "小学数学" }
                AppConfig.enableLatex.value = enableLatex
                AppConfig.paperWidthMm.value = paperWidth.toFloatOrNull() ?: 210f
                AppConfig.paperHeightMm.value = paperHeight.toFloatOrNull() ?: 297f
                Toast.makeText(context, "设置已保存", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("💾 保存设置")
        }

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // ═══════════════════════════════════════════
        // 写字机连接
        // ═══════════════════════════════════════════
        Text("🖊️ 写字机连接", style = MaterialTheme.typography.titleMedium)

        Spacer(modifier = Modifier.height(8.dp))

        // ── 连接方式切换 ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilterChip(
                selected = connectionType == ConnectionType.BLUETOOTH,
                onClick = {
                    if (!isRobotConnected) connectionType = ConnectionType.BLUETOOTH
                },
                label = { Text("蓝牙串口") },
                leadingIcon = { Icon(Icons.Default.Bluetooth, null, Modifier.size(18.dp)) },
            )
            FilterChip(
                selected = connectionType == ConnectionType.USB,
                onClick = {
                    if (!isRobotConnected) connectionType = ConnectionType.USB
                },
                label = { Text("USB 串口") },
                leadingIcon = { Icon(Icons.Default.Usb, null, Modifier.size(18.dp)) },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── 连接状态卡片 ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isRobotConnected)
                    MaterialTheme.colorScheme.tertiaryContainer
                else
                    MaterialTheme.colorScheme.surfaceVariant
            ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (isRobotConnected) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (isRobotConnected)
                        MaterialTheme.colorScheme.tertiary
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isRobotConnected) "已连接" else "未连接",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (isRobotConnected && robotFirmware.isNotEmpty()) {
                        Text(
                            text = robotFirmware.lines().firstOrNull()?.trim() ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                        )
                    }
                }
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── 蓝牙配置 ──
        if (connectionType == ConnectionType.BLUETOOTH) {
            OutlinedTextField(
                value = bluetoothAddress,
                onValueChange = { bluetoothAddress = it },
                label = { Text("蓝牙 MAC 地址") },
                placeholder = { Text("00:11:22:33:44:55") },
                leadingIcon = { Icon(Icons.Default.Bluetooth, null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                enabled = !isRobotConnected,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "设备名: BtWriter (70:4B:CA:22:49:5E)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── USB 配置 ──
        if (connectionType == ConnectionType.USB) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("USB 设备列表", style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = { refreshUsbDevices() }) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("刷新")
                }
            }

            if (usbDevices.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                ) {
                    Text(
                        text = "未检测到 USB 串口设备\n请插入 CH340 并点击刷新",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                for (info in usbDevices) {
                    val isSelected = selectedUsbDevice == info.device
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected)
                                MaterialTheme.colorScheme.primaryContainer
                            else
                                MaterialTheme.colorScheme.surfaceVariant
                        ),
                        onClick = { selectedUsbDevice = info.device },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Usb, null,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(info.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "VID:${Integer.toHexString(info.vid).uppercase()} PID:${Integer.toHexString(info.pid).uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, "已选中",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (selectedUsbDevice != null) {
                Text(
                    "已选择: ${selectedUsbDevice!!.productName ?: "USB设备"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── 连接/断开按钮 ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    when (connectionType) {
                        ConnectionType.BLUETOOTH -> {
                            scope.launch {
                                isConnecting = true
                                AppConfig.bluetoothAddress.value = bluetoothAddress
                                val result = withContext(Dispatchers.IO) {
                                    WriteRobotController.connectBluetooth(bluetoothAddress)
                                }
                                result.fold(
                                    onSuccess = { msg ->
                                        isRobotConnected = true
                                        robotFirmware = WriteRobotController.firmwareInfo
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    },
                                    onFailure = { e ->
                                        isRobotConnected = false
                                        Toast.makeText(context, "连接失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                    },
                                )
                                isConnecting = false
                            }
                        }
                        ConnectionType.USB -> {
                            val device = selectedUsbDevice
                            if (device == null) {
                                Toast.makeText(context, "请先选择 USB 设备", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            isConnecting = true
                            requestUsbPermission(context, device)
                        }
                    }
                },
                enabled = !isRobotConnected && !isConnecting &&
                    (connectionType == ConnectionType.BLUETOOTH || selectedUsbDevice != null),
                modifier = Modifier.weight(1f),
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("🔗 连接")
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        WriteRobotController.disconnect()
                        isRobotConnected = false
                        robotFirmware = ""
                        Toast.makeText(context, "已断开", Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = isRobotConnected,
                modifier = Modifier.weight(1f),
            ) {
                Text("断开")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── 调试按钮 ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            WriteRobotController.queryStatus()
                        }
                        result.fold(
                            onSuccess = { msg ->
                                Toast.makeText(context, "状态: $msg", Toast.LENGTH_LONG).show()
                            },
                            onFailure = { e ->
                                Toast.makeText(context, "查询失败: ${e.message}", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                },
                enabled = isRobotConnected,
                modifier = Modifier.weight(1f),
            ) {
                Text("📊 状态")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            WriteRobotController.home()
                        }
                        result.fold(
                            onSuccess = { msg ->
                                Toast.makeText(context, "归零: $msg", Toast.LENGTH_SHORT).show()
                            },
                            onFailure = { e ->
                                Toast.makeText(context, "归零失败: ${e.message}", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                },
                enabled = isRobotConnected,
                modifier = Modifier.weight(1f),
            ) {
                Text("🏠 回零")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        WriteRobotController.unlock()
                    }
                    result.fold(
                        onSuccess = { Toast.makeText(context, "已解锁", Toast.LENGTH_SHORT).show() },
                        onFailure = { e ->
                            Toast.makeText(context, "解锁失败: ${e.message}", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            },
            enabled = isRobotConnected,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("🔓 解锁 (\$X)")
        }

        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(modifier = Modifier.height(16.dp))

        // ═══════════════════════════════════════════
        // 说明
        // ═══════════════════════════════════════════
        Text("📋 使用说明", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            """
            1. 在「批阅」页拍照
            2. 裁剪 A4 纸张区域
            3. 点击「判题」上传到 OCR 服务
            4. 预览批改标记（✓/✗）
            5. 连接写字机后点击「写出」自动标记试卷

            写字机支持:
            • 蓝牙串口 (BLE SPP)
            • USB 串口 (CH340, CP2102, FT232)
            协议: GRBL 1.1, G21 毫米, G90 绝对坐标
            行程: X/Y 300mm, 精度 80 steps/mm
            """.trimIndent(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(32.dp))
    }
}

// ═══════════════════════════════════════════════════════
// 辅助类型和函数
// ═══════════════════════════════════════════════════════

private data class UsbDeviceInfo(
    val device: UsbDevice,
    val name: String,
    val vid: Int,
    val pid: Int,
)

private const val ACTION_USB_PERMISSION = "top.lzdogbro.writerobot2.USB_PERMISSION"

/** 请求 USB 权限 */
private fun requestUsbPermission(context: Context, device: UsbDevice) {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    val permissionIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(ACTION_USB_PERMISSION).apply { setPackage(context.packageName) },
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    usbManager.requestPermission(device, permissionIntent)
}

/** 连接 USB 设备（权限已获取后调用） */
private suspend fun connectUsbDevice(context: Context, device: UsbDevice) {
    withContext(Dispatchers.IO) {
        val result = WriteRobotController.connectUsb(context, device)
        withContext(Dispatchers.Main) {
            result.fold(
                onSuccess = { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                },
                onFailure = { e ->
                    Toast.makeText(context, "USB 连接失败: ${e.message}", Toast.LENGTH_LONG).show()
                },
            )
        }
    }
}
