package dev.community.hi75cpro

import android.app.Activity
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val usbManager by lazy { getSystemService(USB_SERVICE) as UsbManager }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 28)
        }
        val title = TextView(this).apply {
            text = "LEOBOG Hi75C Pro"
            textSize = 26f
        }
        status = TextView(this).apply {
            textSize = 16f
            text = "Connect keyboard using USB-C OTG."
            setPadding(0, 24, 0, 24)
        }
        val scan = Button(this).apply {
            text = "Scan USB devices"
            setOnClickListener { scanDevices() }
        }
        val note = TextView(this).apply {
            text = "Safe mode: device discovery only. Configuration writes and firmware flashing remain disabled until the exact report protocol is verified."
            textSize = 13f
            setPadding(0, 28, 0, 0)
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(scan)
        layout.addView(note)
        setContentView(layout)
        scanDevices()
    }

    private fun scanDevices() {
        val devices: Collection<UsbDevice> = usbManager.deviceList.values
        val match = devices.firstOrNull { it.vendorId == 0x258A && it.productId == 0x010C }
        status.text = when {
            match != null -> "Hi75C Pro detected (258A:010C).\nUSB interface count: ${match.interfaceCount}\nTap scan after reconnecting to refresh."
            devices.isEmpty() -> "No USB device detected. Check OTG adapter, cable data support and keyboard wired mode."
            else -> "USB devices found: ${devices.size}, but no Hi75C Pro application-mode device (258A:010C).\nCheck wired mode; 2.4 GHz receiver may enumerate differently."
        }
    }
}
