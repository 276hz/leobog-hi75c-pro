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
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var usbManager: UsbManager
    private var receiverRegistered = false

    private val permissionAction = "dev.community.hi75cpro.USB_PERMISSION"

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
                showStatus("USB permission response did not include a device.")
            } else if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                readDeviceIdentity(device)
            } else {
                showStatus("USB permission was denied. Allow access and try again.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(USB_SERVICE) as UsbManager

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
        }
        val title = TextView(this).apply {
            text = "LEOBOG Hi75C Pro"
            textSize = 25f
        }
        status = TextView(this).apply {
            textSize = 16f
            setPadding(0, 18, 0, 12)
        }
        details = TextView(this).apply {
            textSize = 14f
            setPadding(0, 12, 0, 16)
        }
        val connect = Button(this).apply {
            text = "CONNECT & READ DEVICE INFO"
            setOnClickListener { scanAndConnect() }
        }
        val scan = Button(this).apply {
            text = "RESCAN USB"
            setOnClickListener { scanAndConnect() }
        }
        val safety = TextView(this).apply {
            text = "Read-only diagnostic stage. No keymap, RGB, macro, reset or firmware commands are sent yet."
            textSize = 13f
            setPadding(0, 20, 0, 0)
        }
        root.addView(title)
        root.addView(status)
        root.addView(connect)
        root.addView(scan)
        root.addView(details)
        root.addView(safety)
        setContentView(ScrollView(this).apply { addView(root) })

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

    private fun scanAndConnect() {
        val device = usbManager.deviceList.values.firstOrNull {
            it.vendorId == 0x258A && it.productId == 0x010C
        }
        if (device == null) {
            showStatus("Hi75C Pro not found. Set the keyboard to wired mode and reconnect the OTG cable.")
            details.text = "Expected USB ID: 258A:010C"
            return
        }

        showStatus("Hi75C Pro detected (258A:010C). Requesting USB access…")
        details.text = "USB interfaces: ${device.interfaceCount}\nProduct: ${device.productName ?: "Unknown"}"
        if (usbManager.hasPermission(device)) {
            readDeviceIdentity(device)
        } else {
            val intent = PendingIntent.getBroadcast(
                this,
                0,
                Intent(permissionAction).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            usbManager.requestPermission(device, intent)
        }
    }

    private fun readDeviceIdentity(device: UsbDevice) {
        showStatus("USB access granted. Reading the keyboard's model identity…")
        Thread {
            var connection: UsbDeviceConnection? = null
            try {
                connection = usbManager.openDevice(device)
                    ?: error("Android could not open the USB device.")
                val vendorInterface: UsbInterface = (0 until device.interfaceCount)
                    .map { device.getInterface(it) }
                    .firstOrNull { it.id == 1 && it.interfaceClass == 3 }
                    ?: error("The expected composite HID interface (1) was not found.")

                if (!connection.claimInterface(vendorInterface, true)) {
                    error("Could not claim HID interface 1. Close other keyboard-control apps and retry.")
                }

                // BY Tech identity query: Feature report 0x06, command 0x82, parameter 0x01.
                // This is a read request only; it does not alter keyboard settings.
                val reportId = 0x06
                val report = ByteArray(520)
                report[0] = reportId.toByte()
                report[1] = 0x82.toByte()
                report[2] = 0x01
                report[4] = 0x01
                report[6] = 0x06
                val setResult = connection.controlTransfer(
                    0x21, 0x09, 0x0300 or reportId, vendorInterface.id,
                    report, report.size, 1500
                )
                if (setResult < 0) error("Identity request failed (SET_FEATURE: $setResult).")

                Thread.sleep(40)
                val reply = ByteArray(520)
                reply[0] = reportId.toByte()
                val getResult = connection.controlTransfer(
                    0xA1, 0x01, 0x0300 or reportId, vendorInterface.id,
                    reply, reply.size, 1500
                )
                if (getResult < 14) error("Keyboard returned an incomplete identity response ($getResult bytes).")

                val identity = reply.copyOfRange(8, 14).joinToString(" ") {
                    "%02X".format(Locale.ROOT, it.toInt() and 0xFF)
                }
                val command = reply[1].toInt() and 0xFF
                if (command != 0x82) error("Unexpected response command 0x${command.toString(16)}.")
                val modelId = reply[13].toInt() and 0xFF
                if (modelId != 0xA3) {
                    error("Unrecognised model ID 0x${modelId.toString(16).uppercase(Locale.ROOT)}. No configuration commands will be enabled.")
                }
                val modelName = "LEOBOG Hi75C Pro"

                runOnUiThread {
                    showStatus("LEOBOG Hi75C Pro confirmed. USB connection is ready.")
                    details.text = "Recognised model: $modelName\nModel ID: 0xA3\nIdentity: $identity\nUSB ID: 258A:010C\nHID interface: ${vendorInterface.id}\nFeature report: 0x06 (520 bytes)\n\nModel identification succeeded. Configuration pages are being implemented; no setting writes are enabled in this build."
                }
            } catch (e: Exception) {
                runOnUiThread {
                    showStatus("Device detected, but identity read failed.")
                    details.text = (e.message ?: e.javaClass.simpleName) +
                        "\n\nKeep the keyboard in wired mode, reconnect OTG, then scan again."
                }
            } finally {
                try { connection?.releaseInterface(device.getInterface(1)) } catch (_: Exception) {}
                connection?.close()
            }
        }.start()
    }

    private fun showStatus(message: String) {
        status.text = message
    }
}
