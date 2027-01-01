package dev.community.hi75cpro

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var usbManager: UsbManager
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var body: LinearLayout
    private var receiverRegistered = false
    private val permissionAction = "dev.community.hi75cpro.USB_PERMISSION"
    private val logFile by lazy { File(filesDir, "hi75cpro.log") }
    private val logLock = Any()

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != permissionAction) return
            val device = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            if (device == null) {
                log("ERROR", "USB permission response did not include a device")
                showStatus("USB permission response did not include a device.")
            } else if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                log("USB", "User granted USB access")
                readDeviceIdentity(device)
            } else {
                log("WARN", "User denied USB access")
                showStatus("USB permission was denied. Allow access and try again.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(USB_SERVICE) as UsbManager
        log("APP", "Application started")
        renderHome()

        val filter = IntentFilter(permissionAction)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(permissionReceiver, filter)
        }
        receiverRegistered = true
        scanAndConnect()
    }

    override fun onDestroy() {
        if (receiverRegistered) unregisterReceiver(permissionReceiver)
        super.onDestroy()
    }

    private fun baseLayout(titleText: String): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 22)
        }
        root.addView(TextView(this).apply {
            text = titleText
            textSize = 24f
        })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Home", "Keymap", "RGB", "Macro", "Settings", "Profiles", "Device", "Logs").forEach { page ->
            nav.addView(Button(this).apply {
                text = page
                textSize = 10f
                setPadding(3, 2, 3, 2)
                setOnClickListener { openPage(page) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(nav)
        return root
    }

    private fun renderHome() {
        val root = baseLayout("LEOBOG Hi75C Pro")
        status = TextView(this).apply { textSize = 16f; setPadding(0, 18, 0, 10) }
        details = TextView(this).apply { textSize = 14f; setPadding(0, 10, 0, 12) }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "CONNECT / READ DEVICE INFO"
            setOnClickListener { scanAndConnect() }
        })
        root.addView(details)
        root.addView(TextView(this).apply {
            text = "Universal workspace: keymap, RGB, macros, settings, profiles and diagnostics. Features are enabled only after their exact Hi75C Pro protocol is verified."
            textSize = 13f
        })
        setContentView(ScrollView(this).apply { addView(root) })
        showStatus("Ready to scan USB.")
        details.text = "Expected USB ID: 258A:010C"
    }

    private fun openPage(page: String) {
        if (page == "Home") { renderHome(); return }
        if (page == "Logs") { renderLogs(); return }
        val root = baseLayout(page)
        val text = when (page) {
            "Keymap" -> "Key remapping and Fn layers\nStatus: protocol/layout mapping not verified."
            "RGB" -> "Lighting effects, brightness, speed and per-key colours\nStatus: Hi75C Pro LED map and effect table not verified."
            "Macro" -> "Create, edit, assign and manage macros\nStatus: macro storage format not verified."
            "Settings" -> "Polling rate, debounce, sleep and other device options\nStatus: supported settings and safe write/read-back not verified."
            "Profiles" -> "Profile management\nLocal profile storage and export/import will be available here. Onboard profile switching is not verified."
            "Device" -> "Device diagnostics\nModel: LEOBOG Hi75C Pro (identity 03 00 00 00 00 A3)\nUSB: 258A:010C\nTransport: USB HID Feature Report 0x06\nFirmware version: not yet queried."
            else -> "Not available."
        }
        root.addView(TextView(this).apply {
            this.text = text
            textSize = 16f
            setPadding(0, 24, 0, 18)
        })
        root.addView(TextView(this).apply {
            this.text = "This section is part of the universal app shell. Controls will become active after the matching Hi75C Pro command, data format and read-back behaviour have been verified on hardware. No unverified writes are sent."
            textSize = 13f
        })
        setContentView(ScrollView(this).apply { addView(root) })
        log("UI", "Opened $page page")
    }

    private fun renderLogs() {
        val root = baseLayout("Diagnostic Logs")
        root.addView(TextView(this).apply {
            text = "Persistent local log · USB discovery · permission · protocol requests/replies · errors"
            textSize = 13f
            setPadding(0, 12, 0, 12)
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "REFRESH"
            setOnClickListener { renderLogs() }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this).apply {
            text = "SHARE / EXPORT"
            setOnClickListener { shareLogs() }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(Button(this).apply {
            text = "CLEAR"
            setOnClickListener {
                synchronized(logLock) { logFile.writeText("") }
                log("APP", "Log cleared by user")
                renderLogs()
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(actions)
        val content = synchronized(logLock) {
            if (logFile.exists()) logFile.readText() else "No logs yet."
        }
        root.addView(TextView(this).apply {
            text = content
            textSize = 12f
            setTextIsSelectable(true)
            setPadding(0, 16, 0, 20)
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun shareLogs() {
        val content = synchronized(logLock) {
            if (logFile.exists()) logFile.readText() else "No logs yet."
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "LEOBOG Hi75C Pro diagnostic log")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        startActivity(Intent.createChooser(intent, "Export diagnostic log"))
        log("APP", "User exported diagnostic log")
    }

    private fun log(level: String, message: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())
        synchronized(logLock) {
            logFile.appendText("$stamp [$level] $message\n")
        }
    }

    private fun scanAndConnect() {
        log("USB", "Scanning for VID:PID 258A:010C")
        val device = usbManager.deviceList.values.firstOrNull {
            it.vendorId == 0x258A && it.productId == 0x010C
        }
        if (device == null) {
            showStatus("Hi75C Pro not found. Set wired mode and reconnect OTG.")
            details.text = "Expected USB ID: 258A:010C"
            log("WARN", "No matching USB device found")
            return
        }
        log("USB", "Found 258A:010C; interfaces=${device.interfaceCount}; product=${device.productName ?: "Unknown"}")
        showStatus("Hi75C Pro detected (258A:010C). Requesting USB access…")
        details.text = "USB interfaces: ${device.interfaceCount}\nProduct: ${device.productName ?: "Unknown"}"
        if (usbManager.hasPermission(device)) {
            log("USB", "USB permission already granted")
            readDeviceIdentity(device)
        } else {
            log("USB", "Requesting Android USB permission")
            val intent = PendingIntent.getBroadcast(
                this, 0, Intent(permissionAction).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            usbManager.requestPermission(device, intent)
        }
    }

    private fun readDeviceIdentity(device: UsbDevice) {
        showStatus("USB access granted. Reading model identity…")
        Thread {
            var connection: UsbDeviceConnection? = null
            var claimed: UsbInterface? = null
            try {
                connection = usbManager.openDevice(device) ?: error("Android could not open USB device")
                val vendorInterface = (0 until device.interfaceCount)
                    .map { device.getInterface(it) }
                    .firstOrNull { it.id == 1 && it.interfaceClass == 3 }
                    ?: error("Expected composite HID interface 1 not found")
                if (!connection.claimInterface(vendorInterface, true)) {
                    error("Could not claim HID interface 1")
                }
                claimed = vendorInterface
                log("USB", "Claimed HID interface 1")
                val reportId = 0x06
                val report = ByteArray(520)
                report[0] = reportId.toByte()
                report[1] = 0x82.toByte()
                report[2] = 0x01
                report[4] = 0x01
                report[6] = 0x06
                log("HID TX", "GET identity request: report=0x06 command=0x82 parameter=0x01 length=520")
                val setResult = connection.controlTransfer(
                    0x21, 0x09, 0x0300 or reportId, vendorInterface.id,
                    report, report.size, 1500
                )
                if (setResult < 0) error("Identity SET_FEATURE failed: $setResult")
                log("HID TX", "SET_FEATURE completed: $setResult bytes")
                Thread.sleep(40)
                val reply = ByteArray(520)
                reply[0] = reportId.toByte()
                val getResult = connection.controlTransfer(
                    0xA1, 0x01, 0x0300 or reportId, vendorInterface.id,
                    reply, reply.size, 1500
                )
                if (getResult < 14) error("Identity GET_FEATURE returned only $getResult bytes")
                val identity = reply.copyOfRange(8, 14).joinToString(" ") {
                    "%02X".format(Locale.ROOT, it.toInt() and 0xFF)
                }
                log("HID RX", "Identity response: $identity ($getResult bytes)")
                val command = reply[1].toInt() and 0xFF
                if (command != 0x82) error("Unexpected response command 0x${command.toString(16)}")
                val modelId = reply[13].toInt() and 0xFF
                if (modelId != 0xA3) error("Unrecognised model ID 0x${modelId.toString(16)}")
                log("DEVICE", "Confirmed LEOBOG Hi75C Pro model ID 0xA3")
                runOnUiThread {
                    showStatus("LEOBOG Hi75C Pro confirmed. USB connection is ready.")
                    details.text = "Recognised model: LEOBOG Hi75C Pro\nModel ID: 0xA3\nIdentity: $identity\nUSB ID: 258A:010C\nHID interface: ${vendorInterface.id}\nFeature report: 0x06 (520 bytes)\n\nUniversal app shell ready. Configuration commands remain gated pending verification."
                }
            } catch (e: Exception) {
                log("ERROR", e.message ?: e.javaClass.simpleName)
                runOnUiThread {
                    showStatus("Device detected, but identity read failed.")
                    details.text = (e.message ?: e.javaClass.simpleName) +
                        "\n\nReconnect OTG and scan again. Open Logs for diagnostic details."
                }
            } finally {
                try { claimed?.let { connection?.releaseInterface(it) } } catch (_: Exception) {}
                connection?.close()
                log("USB", "USB connection closed")
            }
        }.start()
    }

    private fun showStatus(message: String) {
        if (::status.isInitialized) status.text = message
    }
}
