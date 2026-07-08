package top.lzdogbro.writerobot2.writebot

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.util.Log
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import top.lzdogbro.writerobot2.model.GradedItem
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * 写字机 GRBL 控制器。
 * 命令-应答模式，使用同步 I/O，避免后台 reader 竞争。
 */
object WriteRobotController {

    enum class ConnectionType { BLUETOOTH, USB }
    enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

    var connectionType: ConnectionType = ConnectionType.BLUETOOTH
        private set
    var connectionState: ConnectionState = ConnectionState.DISCONNECTED
        private set
    val isConnected: Boolean get() = connectionState == ConnectionState.CONNECTED
    var firmwareInfo: String = ""
        private set
    var onStatusChanged: ((Boolean) -> Unit)? = null

    /** 实时日志缓冲区，供 UI 展示 */
    val logLines = mutableListOf<String>()
    val maxLogLines = 200
    private var logFile: java.io.File? = null

    /** 初始化日志文件（在 Application 或 Activity 中调用一次） */
    fun setupLogFile(context: Context) {
        logFile = java.io.File(context.getExternalFilesDir(null), "writerobot.log")
        // 清空旧日志
        logFile?.writeText("")
        log("I", "日志文件: ${logFile?.absolutePath}")
    }

    private fun log(level: String, msg: String) {
        Log.println(Log.DEBUG, TAG, msg)
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        val line = "$ts $level $msg"
        synchronized(logLines) {
            logLines.add(line)
            while (logLines.size > maxLogLines) logLines.removeAt(0)
        }
        // 追加到文件
        try {
            logFile?.appendText(line + "\n")
        } catch (_: Exception) {}
    }

    private var btSocket: BluetoothSocket? = null
    private var usbPort: UsbSerialPort? = null
    private val writeLock = Object()

    private const val TAG = "WriteRobot"
    private const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
    private const val BAUD_RATE = 115200
    private const val READ_TIMEOUT = 3000L
    private const val LONG_TIMEOUT = 30000L

    // ══════════════════════════════════════════════
    // 连接
    // ══════════════════════════════════════════════

    private var connectLock = false

    fun connectBluetooth(address: String): Result<String> {
        if (isConnected) disconnect()
        if (connectLock) return Result.failure(IOException("正在连接中"))
        connectLock = true
        return try {
            connectionType = ConnectionType.BLUETOOTH
            connectionState = ConnectionState.CONNECTING
            onStatusChanged?.invoke(false)

            val adapter = BluetoothAdapter.getDefaultAdapter()
                ?: return Result.failure(IOException("设备不支持蓝牙"))
            val device = adapter.getRemoteDevice(address)
            val uuid = UUID.fromString(SPP_UUID)
            btSocket = device.createRfcommSocketToServiceRecord(uuid)
            adapter.cancelDiscovery()
            btSocket!!.connect()

            connectionState = ConnectionState.CONNECTED
            onStatusChanged?.invoke(true)
            log("D", "蓝牙已连接 $address")

            Thread.sleep(1500)
            firmwareInfo = queryFirmware().getOrDefault("")
            log("D", "固件: $firmwareInfo")
            Result.success("蓝牙已连接 ($address)")
        } catch (e: Exception) {
            log("E", "蓝牙连接失败: ${e.message}")
            cleanup()
            connectionState = ConnectionState.DISCONNECTED
            onStatusChanged?.invoke(false)
            Result.failure(e)
        } finally {
            connectLock = false
        }
    }

    fun connectUsb(context: Context, device: UsbDevice): Result<String> {
        if (isConnected) disconnect()
        if (connectLock) return Result.failure(IOException("正在连接中"))
        connectLock = true
        return try {
            connectionType = ConnectionType.USB
            connectionState = ConnectionState.CONNECTING
            onStatusChanged?.invoke(false)

            val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
            val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            val driver = drivers.firstOrNull { it.device == device }
                ?: return Result.failure(IOException("未找到 USB 串口驱动"))

            val connection = usbManager.openDevice(device)
                ?: return Result.failure(IOException("无法打开 USB 设备"))

            val port = driver.ports.firstOrNull()
                ?: return Result.failure(IOException("USB 设备无串口"))
            port.open(connection)
            port.setParameters(BAUD_RATE, UsbSerialPort.DATABITS_8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            port.dtr = false
            port.rts = false
            log("D", "DTR/RTS 已设为 false/false")

            usbPort = port
            connectionState = ConnectionState.CONNECTED
            onStatusChanged?.invoke(true)
            log("D", "USB 已连接 ${device.productName ?: "CH340"} (VID:${Integer.toHexString(device.vendorId)} PID:${Integer.toHexString(device.productId)})")

            // 排空启动信息
            drainStartup(port, 1500L)
            firmwareInfo = queryFirmware().getOrDefault("")
            log("D", "固件: $firmwareInfo")
            Result.success("USB 已连接 (${device.productName ?: "CH340"})")
        } catch (e: Exception) {
            log("E", "USB 连接失败: ${e.message}")
            cleanup()
            connectionState = ConnectionState.DISCONNECTED
            onStatusChanged?.invoke(false)
            Result.failure(e)
        } finally {
            connectLock = false
        }
    }

    fun disconnect(): Result<String> {
        return try {
            cleanup()
            connectionState = ConnectionState.DISCONNECTED
            onStatusChanged?.invoke(false)
            firmwareInfo = ""
            log("D", "已断开")
            Result.success("已断开")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun cleanup() {
        try { btSocket?.close() } catch (_: Exception) {}
        try { usbPort?.close() } catch (_: Exception) {}
        btSocket = null
        usbPort = null
    }

    /** 排空 GRBL 启动时的欢迎信息 */
    private fun drainStartup(port: UsbSerialPort, waitMs: Long) {
        val buf = ByteArray(256)
        val deadline = System.currentTimeMillis() + waitMs
        var totalBytes = 0
        while (System.currentTimeMillis() < deadline) {
            val n = port.read(buf, 100)
            if (n > 0) {
                totalBytes += n
                val text = String(buf, 0, n).trim()
                for (line in text.lines()) {
                    if (line.isNotBlank()) log("D", "启动信息: $line")
                }
            } else {
                Thread.sleep(20)
            }
        }
        if (totalBytes == 0) {
            log("W", "排空启动信息: 未收到任何数据 (${waitMs}ms)")
        } else {
            log("D", "排空启动信息: 共 $totalBytes 字节")
        }
    }

    // ══════════════════════════════════════════════
    // 同步读写
    // ══════════════════════════════════════════════

    /** 写入原始字节 */
    private fun writeRaw(data: ByteArray) {
        synchronized(writeLock) {
            when {
                btSocket != null -> {
                    btSocket!!.outputStream.write(data)
                    btSocket!!.outputStream.flush()
                }
                usbPort != null -> {
                    usbPort!!.write(data, 500)
                }
            }
        }
    }

    /** 同步读取一行（以 \n 结尾），返回 null 表示超时 */
    private fun readLine(timeoutMs: Long): String? {
        val buf = ByteArray(1)
        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs

        when {
            btSocket != null -> {
                val inp = btSocket!!.inputStream
                while (System.currentTimeMillis() < deadline) {
                    if (inp.available() > 0) {
                        val b = inp.read()
                        if (b < 0) return null
                        val ch = b.toChar()
                        if (ch == '\n' || ch == '\r') {
                            if (sb.isNotEmpty()) return sb.toString()
                        } else {
                            sb.append(ch)
                        }
                    } else {
                        Thread.sleep(5)
                    }
                }
            }
            usbPort != null -> {
                while (System.currentTimeMillis() < deadline) {
                    val n = usbPort!!.read(buf, 100)
                    if (n > 0) {
                        val ch = buf[0].toInt().toChar()
                        if (ch == '\n' || ch == '\r') {
                            if (sb.isNotEmpty()) return sb.toString()
                        } else {
                            sb.append(ch)
                        }
                    } else {
                        Thread.sleep(2)
                    }
                }
            }
        }
        return if (sb.isNotEmpty()) sb.toString() else null
    }

    /**
     * 发送命令，等待 "ok" 或 "error:N" 响应。
     * 对查询类命令（? $I $G），收集所有非 ok/error 行作为数据返回。
     */
    fun sendCommand(cmd: String, timeoutMs: Long = READ_TIMEOUT): Result<String> {
        if (!isConnected) return Result.failure(IOException("未连接"))

        return try {
            val line = cmd.trim() + "\n"
            log("D", ">>> $cmd")
            writeRaw(line.toByteArray())

            val dataLines = mutableListOf<String>()
            val deadline = System.currentTimeMillis() + timeoutMs

            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break

                // 每次 readLine 取剩余时间（最多 1s）避免超长等待
                val rl = readLine(minOf(remaining, 1000L))
                    ?: continue  // 单次超时，继续循环直到总超时

                log("D", "<<< $rl")

                when {
                    rl == "ok" -> {
                        val result = if (dataLines.isEmpty()) "ok"
                        else dataLines.joinToString("\n")
                        return Result.success(result)
                    }
                    rl.startsWith("error:") -> {
                        return Result.failure(IOException("GRBL $rl"))
                    }
                    rl.startsWith("ALARM:") -> {
                        return Result.failure(IOException("GRBL $rl"))
                    }
                    rl.isNotEmpty() && !rl.startsWith("[") -> {
                        dataLines.add(rl)
                    }
                    rl.startsWith("[") -> {
                        dataLines.add(rl)
                    }
                }
            }

            // 超时但没收到 ok/error
            if (dataLines.isNotEmpty()) {
                log("W", "部分响应 (无 ok): $cmd -> ${dataLines.joinToString("\\n")}")
                Result.success(dataLines.joinToString("\n"))
            } else {
                log("E", "sendCommand 无响应: $cmd (超时 ${timeoutMs}ms)")
                Result.failure(IOException("无响应 (超时 ${timeoutMs}ms)"))
            }
        } catch (e: Exception) {
            log("E", "sendCommand 异常: $cmd - ${e.message}")
            Result.failure(e)
        }
    }

    // ══════════════════════════════════════════════
    // GRBL 命令
    // ══════════════════════════════════════════════

    fun queryStatus(): Result<String> = sendCommand("?", timeoutMs = 1500)
    fun queryFirmware(): Result<String> = sendCommand("\$I", timeoutMs = 2000)
    fun queryMode(): Result<String> = sendCommand("\$G", timeoutMs = 500)
    fun unlock(): Result<String> = sendCommand("\$X")
    fun home(): Result<String> = sendCommand("\$H", timeoutMs = LONG_TIMEOUT)

    fun moveTo(xMm: Float, yMm: Float, feedRate: Float = 5000f): Result<String> {
        return sendCommand("G1 X${"%.1f".format(xMm)} Y${"%.1f".format(yMm)} F${feedRate.toInt()}")
    }

    // ══════════════════════════════════════════════
    // 写出批改标记
    // ══════════════════════════════════════════════

    fun writeMarks(
        items: List<GradedItem>,
        paperWidthMm: Float = 210f,
        paperHeightMm: Float = 297f,
    ): Result<String> {
        if (!isConnected) return Result.failure(IllegalStateException("写字机未连接"))

        val marks = items.filter { it.markPosition.size >= 4 }
        if (marks.isEmpty()) return Result.failure(IllegalStateException("没有可标记的题目"))

        // 初始化
        sendCommand("G90")
        sendCommand("G21")
        val unlockResult = sendCommand("\$X")
        if (unlockResult.isFailure) {
            return Result.failure(IOException("解锁失败: ${unlockResult.exceptionOrNull()?.message}"))
        }

        val results = mutableListOf<String>()
        val penF = 500  // 落笔书写进给速度 mm/min
        val penDelay = "G4 P0.15" // 提落笔稳定延时

        for ((i, item) in marks.withIndex()) {
            val mp = item.markPosition
            // 距离左上角行程 ×0.6（以A4纸边缘为界）
            val cx = (mp[0] + mp[2] / 2f) * 0.6f
            val cy = (mp[1] + mp[3] / 2f) * 0.6f
            val s = mp[2] * 0.25f  // 标记缩小
            val sym = if (item.isCorrect) "✓" else "✗"

            if (item.isCorrect) {
                // 美观勾号 ✓：短上挑 + 长斜下，起笔在左中，转锋后向右下扫出
                val sx = cx - 0.45f * s
                val sy = cy - 0.05f * s
                sendCommand("G0 X${"%.1f".format(sx)} Y${"%.1f".format(sy)}")
                sendCommand("G1 Z5 F1000")
                sendCommand(penDelay)
                sendCommand("G1 X${"%.1f".format(cx - 0.05f * s)} Y${"%.1f".format(cy + 0.4f * s)} F$penF")
                sendCommand("G1 X${"%.1f".format(cx + 0.55f * s)} Y${"%.1f".format(cy - 0.45f * s)} F$penF")
            } else {
                // 叉号 ✗：两笔交叉
                val sx = cx - s
                val sy = cy - s
                sendCommand("G0 X${"%.1f".format(sx)} Y${"%.1f".format(sy)}")
                sendCommand("G1 Z5 F1000")
                sendCommand(penDelay)
                sendCommand("G1 X${"%.1f".format(cx + s)} Y${"%.1f".format(cy + s)} F$penF")
                sendCommand("G0 Z0")
                sendCommand(penDelay)
                sendCommand("G0 X${"%.1f".format(cx - s)} Y${"%.1f".format(cy + s)}")
                sendCommand("G1 Z5 F1000")
                sendCommand(penDelay)
                sendCommand("G1 X${"%.1f".format(cx + s)} Y${"%.1f".format(cy - s)} F$penF")
            }
            // 抬笔 + 稳定
            sendCommand("G0 Z0")
            sendCommand(penDelay)
            results.add("${i + 1}. $sym ${item.text.take(20)}")
        }

        sendCommand("G0 X0 Y0")
        return Result.success("写入完成 ${marks.size} 个标记:\n${results.joinToString("\n")}")
    }
}
