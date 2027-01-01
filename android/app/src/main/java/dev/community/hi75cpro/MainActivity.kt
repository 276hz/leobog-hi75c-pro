package dev.community.hi75cpro

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var usbManager: UsbManager
    private lateinit var status: TextView
    private lateinit var details: TextView
    private var receiverRegistered = false
    private val permissionAction = "dev.community.hi75cpro.USB_PERMISSION"
    private val logFile by lazy { File(filesDir, "hi75cpro.log") }
    private val profileFile by lazy { File(filesDir, "profiles.json") }
    private val logLock = Any()
    private val profileLock = Any()
    private var profile = JSONObject()
    private var activeProfile = "Default"
    private val keys = listOf(
        "Esc","F1","F2","F3","F4","F5","F6","F7","F8","F9","F10","F11","F12",
        "`","1","2","3","4","5","6","7","8","9","0","-","=","Backspace",
        "Tab","Q","W","E","R","T","Y","U","I","O","P","[","]","\\",
        "Caps","A","S","D","F","G","H","J","K","L",";","'","Enter",
        "Shift","Z","X","C","V","B","N","M",",",".","/","Shift",
        "Ctrl","Win","Alt","Space","Alt","Fn","Menu","Ctrl","Left","Down","Up","Right"
    )

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != permissionAction) return
            val device = if (Build.VERSION.SDK_INT >= 33)
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else {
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
                showStatus("USB permission denied. Allow access and try again.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbManager = getSystemService(USB_SERVICE) as UsbManager
        loadProfiles()
        log("APP", "Application started")
        renderHome()
        val filter = IntentFilter(permissionAction)
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else {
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

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun column(title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        addView(TextView(this@MainActivity).apply { text = title; textSize = 25f })
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun base(title: String): LinearLayout {
        val root = column(title)
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Home", "Keys", "RGB", "Macros", "Settings", "Profiles", "Device", "Logs").forEach {
            val name = it
            nav.addView(Button(this).apply {
                text = name
                textSize = 10f
                setPadding(dp(1), dp(2), dp(1), dp(2))
                setOnClickListener { openPage(name) }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(nav)
        return root
    }

    private fun show(root: LinearLayout) {
        setContentView(ScrollView(this).apply { isFillViewport = true; addView(root) })
    }

    private fun renderHome() {
        val root = base("LEOBOG Hi75C Pro")
        status = TextView(this).apply { textSize = 16f; setPadding(0, dp(18), 0, dp(10)) }
        details = TextView(this).apply { textSize = 14f; setPadding(0, dp(10), 0, dp(12)) }
        root.addView(status)
        root.addView(button("CONNECT / READ DEVICE INFO") { scanAndConnect() })
        root.addView(details)
        root.addView(TextView(this).apply {
            text = "Local workspace: key assignments, lighting drafts, macros and profiles. Device writes are locked until the Hi75C Pro-specific data layout is verified."
            textSize = 13f
            setPadding(0, dp(12), 0, dp(8))
        })
        show(root)
        showStatus("Ready to scan USB.")
        details.text = "Expected USB ID: 258A:010C\nActive local profile: $activeProfile"
    }

    private fun openPage(page: String) {
        when (page) {
            "Home" -> renderHome()
            "Keys" -> renderKeys()
            "RGB" -> renderRgb()
            "Macros" -> renderMacros()
            "Settings" -> renderSettings()
            "Profiles" -> renderProfiles()
            "Device" -> renderDevice()
            "Logs" -> renderLogs()
        }
        log("UI", "Opened $page page")
    }

    private fun renderKeys() {
        val root = base("Keymap editor")
        root.addView(TextView(this).apply {
            text = "Local keymap draft · profile: $activeProfile\nTap a key to assign a label. This editor does not write to the keyboard yet."
            textSize = 13f
            setPadding(0, dp(12), 0, dp(12))
        })
        val map = profile.optJSONObject("keymap") ?: JSONObject().also { profile.put("keymap", it) }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        keys.chunked(7).forEach { rowKeys ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            rowKeys.forEach { key ->
                val assigned = map.optString(key, key)
                row.addView(Button(this).apply {
                    text = assigned
                    textSize = 9f
                    setPadding(0, dp(3), 0, dp(3))
                    setOnClickListener { editKey(key, map) }
                }, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    setMargins(dp(1), dp(1), dp(1), dp(1))
                })
            }
            grid.addView(row)
        }
        root.addView(grid)
        root.addView(button("RESET LOCAL KEYMAP") {
            profile.put("keymap", JSONObject()); saveProfiles(); renderKeys()
        })
        root.addView(button("SAVE PROFILE") { saveProfiles(); toast("Keymap draft saved locally.") })
        show(root)
    }

    private fun editKey(key: String, map: JSONObject) {
        val input = EditText(this).apply {
            setSingleLine()
            setText(map.optString(key, key))
            hint = "New key action"
        }
        AlertDialog.Builder(this).setTitle("Assign $key").setView(input)
            .setPositiveButton("SAVE") { _, _ ->
                map.put(key, input.text.toString().trim().ifEmpty { key })
                saveProfiles(); renderKeys()
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun renderRgb() {
        val root = base("Lighting studio")
        val rgb = profile.optJSONObject("rgb") ?: JSONObject().also { profile.put("rgb", it) }
        val effectNames = listOf("Off", "Fixed on", "Breathing", "Rainbow", "Flash away",
            "Raindrops", "Rainbow wheel", "Ripples shining", "Stars twinkle", "Shadow disappear",
            "Retro snake", "Neon stream", "Reaction", "Sine wave", "Side scan",
            "Rotating windmill", "Colorful waterfall", "Blossoming", "Per-key custom")
        root.addView(TextView(this).apply {
            text = "These are editable local settings. They are not sent to the device."
            textSize = 13f
            setPadding(0, dp(12), 0, dp(12))
        })
        root.addView(button("EFFECT: " + rgb.optString("effect", "Rainbow")) {
            AlertDialog.Builder(this).setTitle("Lighting effect")
                .setItems(effectNames.toTypedArray()) { _, which ->
                    rgb.put("effect", effectNames[which]); saveProfiles(); renderRgb()
                }.show()
        })
        root.addView(button("COLOUR: " + rgb.optString("color", "#4DA3FF")) {
            val colors = arrayOf("Red #FF0000", "Green #00FF00", "Blue #0000FF",
                "Yellow #FFFF00", "Magenta #FF00FF", "Cyan #00FFFF", "White #FFFFFF")
            AlertDialog.Builder(this).setTitle("Choose colour").setItems(colors) { _, i ->
                rgb.put("color", colors[i].substringAfter(" ")); saveProfiles(); renderRgb()
            }.show()
        })
        addNumberEditor(root, "Brightness", rgb, "brightness", 0, 9)
        addNumberEditor(root, "Speed", rgb, "speed", 1, 4)
        root.addView(button("SAVE LIGHTING DRAFT") { saveProfiles(); toast("Lighting draft saved.") })
        show(root)
    }

    private fun addNumberEditor(root: LinearLayout, label: String, obj: JSONObject, field: String, min: Int, max: Int) {
        root.addView(button("$label: ${obj.optInt(field, min)} (tap to change)") {
            val values = (min..max).map { it.toString() }.toTypedArray()
            AlertDialog.Builder(this).setTitle(label).setItems(values) { _, i ->
                obj.put(field, min + i); saveProfiles(); openPage("RGB")
            }.show()
        })
    }

    private fun renderMacros() {
        val root = base("Macro studio")
        val macros = profile.optJSONArray("macros") ?: JSONArray().also { profile.put("macros", it) }
        root.addView(TextView(this).apply {
            text = "Create and store macro drafts in the selected local profile. Device upload is not enabled."
            textSize = 13f
            setPadding(0, dp(12), 0, dp(12))
        })
        root.addView(button("＋ CREATE MACRO") {
            val name = EditText(this).apply { hint = "Macro name" }
            val sequence = EditText(this).apply { hint = "Sequence, e.g. CTRL+C, WAIT 100, CTRL+V" }
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(name); addView(sequence) }
            AlertDialog.Builder(this).setTitle("New macro").setView(box)
                .setPositiveButton("SAVE") { _, _ ->
                    if (name.text.isNotBlank() && sequence.text.isNotBlank()) {
                        macros.put(JSONObject().put("name", name.text.toString())
                            .put("sequence", sequence.text.toString()))
                        saveProfiles(); renderMacros()
                    }
                }.setNegativeButton("CANCEL", null).show()
        })
        for (i in 0 until macros.length()) {
            val m = macros.optJSONObject(i) ?: continue
            root.addView(button("${i + 1}. ${m.optString("name")}\n${m.optString("sequence")}") {
                AlertDialog.Builder(this).setTitle(m.optString("name"))
                    .setMessage(m.optString("sequence"))
                    .setPositiveButton("DELETE") { _, _ -> macros.remove(i); saveProfiles(); renderMacros() }
                    .setNegativeButton("CLOSE", null).show()
            })
        }
        show(root)
    }

    private fun renderSettings() {
        val root = base("Settings")
        val settings = profile.optJSONObject("settings") ?: JSONObject().also { profile.put("settings", it) }
        root.addView(TextView(this).apply {
            text = "Local profile preferences only. Polling rate, debounce and sleep cannot be changed on the keyboard by this version."
            textSize = 13f
            setPadding(0, dp(12), 0, dp(12))
        })
        listOf("Operating mode" to arrayOf("Windows", "macOS", "Android", "iOS"),
            "Sleep preference" to arrayOf("Never", "1 min", "2 min", "5 min", "10 min", "15 min"),
            "Debounce preference" to arrayOf("Level 1 (fast)", "Level 2", "Level 3", "Level 4", "Level 5 (stable)")).forEach { (label, choices) ->
            root.addView(button("$label: ${settings.optString(label, choices[0])}") {
                AlertDialog.Builder(this).setTitle(label).setItems(choices) { _, which ->
                    settings.put(label, choices[which]); saveProfiles(); renderSettings()
                }.show()
            })
        }
        root.addView(button("SAVE SETTINGS") { saveProfiles(); toast("Settings saved locally.") })
        show(root)
    }

    private fun renderProfiles() {
        val root = base("Profiles")
        val all = profile.optJSONObject("profiles") ?: JSONObject().also {
            it.put("Default", JSONObject().put("keymap", JSONObject()).put("rgb", JSONObject()))
            profile.put("profiles", it)
        }
        root.addView(TextView(this).apply {
            text = "Active: $activeProfile\nProfiles are stored on this phone."
            textSize = 14f; setPadding(0, dp(12), 0, dp(12))
        })
        all.keys().forEach { name ->
            root.addView(button(if (name == activeProfile) "✓ $name" else name) {
                activeProfile = name
                val selected = all.optJSONObject(name) ?: JSONObject()
                profile.put("keymap", selected.optJSONObject("keymap") ?: JSONObject())
                profile.put("rgb", selected.optJSONObject("rgb") ?: JSONObject())
                profile.put("macros", selected.optJSONArray("macros") ?: JSONArray())
                profile.put("settings", selected.optJSONObject("settings") ?: JSONObject())
                saveProfiles(); renderProfiles()
            })
        }
        root.addView(button("＋ NEW PROFILE") {
            val input = EditText(this).apply { hint = "Profile name" }
            AlertDialog.Builder(this).setTitle("New profile").setView(input)
                .setPositiveButton("CREATE") { _, _ ->
                    val name = input.text.toString().trim()
                    if (name.isNotEmpty() && !all.has(name)) {
                        all.put(name, JSONObject().put("keymap", JSONObject()).put("rgb", JSONObject())
                            .put("macros", JSONArray()).put("settings", JSONObject()))
                        activeProfile = name
                        loadSelectedProfile(name)
                        saveProfiles()
                        renderProfiles()
                    }
                }.setNegativeButton("CANCEL", null).show()
        })
        root.addView(button("IMPORT PROFILE JSON") { importProfile() })
        root.addView(button("EXPORT PROFILE JSON") { exportProfile() })
        root.addView(button("SHARE DIAGNOSTIC LOG") { shareLogs() })
        show(root)
    }

    private fun importProfile() {
        val input = EditText(this).apply {
            hint = "Paste exported profile JSON here"
            minLines = 5
            gravity = android.view.Gravity.TOP
        }
        AlertDialog.Builder(this).setTitle("Import profile").setView(input)
            .setPositiveButton("IMPORT") { _, _ ->
                try {
                    val wrapper = JSONObject(input.text.toString())
                    val name = wrapper.optString("name", "Imported")
                    val data = wrapper.optJSONObject("data") ?: error("Missing profile data")
                    val all = profile.optJSONObject("profiles") ?: JSONObject().also { profile.put("profiles", it) }
                    var target = name
                    var suffix = 2
                    while (all.has(target)) { target = "$name ($suffix)"; suffix++ }
                    all.put(target, JSONObject()
                        .put("keymap", data.optJSONObject("keymap") ?: JSONObject())
                        .put("rgb", data.optJSONObject("rgb") ?: JSONObject())
                        .put("macros", data.optJSONArray("macros") ?: JSONArray())
                        .put("settings", data.optJSONObject("settings") ?: JSONObject()))
                    activeProfile = target
                    loadSelectedProfile(target)
                    saveProfiles()
                    toast("Imported $target")
                    renderProfiles()
                } catch (e: Exception) {
                    toast("Invalid profile JSON: ${e.message ?: "parse error"}")
                }
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun loadSelectedProfile(name: String) {
        val all = profile.optJSONObject("profiles") ?: return
        val selected = all.optJSONObject(name) ?: return
        profile.put("keymap", selected.optJSONObject("keymap") ?: JSONObject())
        profile.put("rgb", selected.optJSONObject("rgb") ?: JSONObject())
        profile.put("macros", selected.optJSONArray("macros") ?: JSONArray())
        profile.put("settings", selected.optJSONObject("settings") ?: JSONObject())
    }

    private fun exportProfile() {
        val data = JSONObject().put("name", activeProfile)
            .put("data", JSONObject().put("keymap", profile.optJSONObject("keymap") ?: JSONObject())
                .put("rgb", profile.optJSONObject("rgb") ?: JSONObject())
                .put("macros", profile.optJSONArray("macros") ?: JSONArray())
                .put("settings", profile.optJSONObject("settings") ?: JSONObject()))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Hi75C Pro profile - $activeProfile")
            putExtra(Intent.EXTRA_TEXT, data.toString(2))
        }
        startActivity(Intent.createChooser(send, "Export profile"))
        log("PROFILE", "Exported profile $activeProfile")
    }

    private fun renderDevice() {
        val root = base("Device diagnostics")
        root.addView(TextView(this).apply {
            text = "Model: LEOBOG Hi75C Pro\nUSB: 258A:010C\nIdentity: 03 00 00 00 00 A3\nTransport: USB HID Feature Report 0x06 (520 bytes)\nConfiguration protocol: BY Tech family; model-specific layout not yet verified.\nFirmware flashing: intentionally unavailable."
            textSize = 14f; setPadding(0, dp(18), 0, dp(18))
        })
        root.addView(button("SCAN / READ IDENTITY") { scanAndConnect() })
        root.addView(button("READ BY TECH SETTINGS PAGE (SAFE READ)") { readByTechPage(0x84, 128, "settings") })
        root.addView(button("READ BY TECH KEY MATRIX (SAFE READ)") { readByTechPage(0x83, 512, "key matrix") })
        root.addView(button("OPEN LOGS") { renderLogs() })
        show(root)
    }

    /**
     * BY Tech command framing, read-only. The Hi75C Pro is on this protocol family, but its
     * settings layout is not assumed. A read request is SET_FEATURE followed by GET_FEATURE.
     */
    private fun readByTechPage(command: Int, length: Int, label: String) {
        Thread {
            var connection: UsbDeviceConnection? = null
            var claimed: UsbInterface? = null
            try {
                val device = usbManager.deviceList.values.firstOrNull {
                    it.vendorId == 0x258A && it.productId == 0x010C
                } ?: error("Hi75C Pro USB device not found")
                if (!usbManager.hasPermission(device)) error("USB permission missing; scan from Home first")
                connection = usbManager.openDevice(device) ?: error("Could not open USB device")
                val iface = (0 until device.interfaceCount).map { device.getInterface(it) }
                    .firstOrNull { it.id == 1 && it.interfaceClass == 3 }
                    ?: error("BY Tech HID interface 1 not found")
                if (!connection.claimInterface(iface, true)) error("Could not claim HID interface")
                claimed = iface
                val endpointInfo = (0 until iface.endpointCount).map { n ->
                    val ep = iface.getEndpoint(n)
                    "ep=$"+"n addr=0x%02X dir=%s type=%d maxPacket=%d".format(
                        Locale.ROOT, ep.address, if (ep.direction == UsbConstants.USB_DIR_IN) "IN" else "OUT",
                        ep.type, ep.maxPacketSize
                    )
                }.joinToString("; ").ifBlank { "no endpoints" }
                log("USB", "BY Tech interface id=$"+"{iface.id} class=$"+"{iface.interfaceClass} subclass=$"+"{iface.interfaceSubclass} protocol=$"+"{iface.interfaceProtocol} endpoints=$"+"{iface.endpointCount}: $"+"endpointInfo")
                val request = ByteArray(520)
                // HID report byte 0 is the report ID. BY Tech's 7-byte command header starts at byte 1:
                // command, parameter, package count, package index, payload length LE (2 bytes).
                request[0] = 0x06
                request[1] = command.toByte()
                request[2] = 0
                request[3] = 1
                request[4] = 0
                request[5] = (length and 0xff).toByte()
                request[6] = ((length shr 8) and 0xff).toByte()
                log("HID TX", "BY Tech read $label: report=0x06 cmd=0x${command.toString(16)} parameter=0 packages=1 index=0 bytes=$length")
                val sent = connection.controlTransfer(0x21, 0x09, 0x0306, iface.id, request, request.size, 2000)
                log("HID TX", "BY Tech SET_FEATURE returned $sent bytes")
                if (sent < 0) error("BY Tech read request failed: $sent")
                // Keep the vendor protocol's transfer pacing explicit and capture the exact reply.
                Thread.sleep(40)
                val response = ByteArray(520)
                response[0] = 0x06
                val got = connection.controlTransfer(0xA1, 0x01, 0x0306, iface.id, response, response.size, 2000)
                val rawReply = response.take(got.coerceAtLeast(0).coerceAtMost(24))
                    .joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 255) }
                log("HID RX", "BY Tech $label raw reply: got=$got bytes; data=$rawReply")
                if (got < 7 + length) error("Short BY Tech reply: $got bytes; raw=$rawReply")
                if ((response[1].toInt() and 255) != command) error("BY Tech reply command mismatch: raw=$rawReply")
                val data = response.copyOfRange(7, 7 + length)
                val marker = command == 0x84 && data.size == 128 &&
                    (data[126].toInt() and 255) == 0x5A && (data[127].toInt() and 255) == 0xA5
                val summary = data.take(32).joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 255) }
                log("HID RX", "BY Tech $label read: $got bytes; first bytes=$summary; marker=$marker")
                runOnUiThread {
                    AlertDialog.Builder(this).setTitle("BY Tech $label")
                        .setMessage("Read succeeded.\nLength: $length bytes\n5A A5 end marker: $marker\n\nFirst bytes:\n$summary\n\nThis is a read-only diagnostic; no device data was changed.")
                        .setPositiveButton("OK", null).show()
                }
            } catch (e: Exception) {
                log("ERROR", "BY Tech $label read failed: ${e.message}")
                runOnUiThread { toast("$label read failed: ${e.message}") }
            } finally {
                try { claimed?.let { connection?.releaseInterface(it) } } catch (_: Exception) {}
                connection?.close()
            }
        }.start()
    }

    private fun renderLogs() {
        val root = base("Diagnostic Logs")
        root.addView(TextView(this).apply {
            text = "Persistent local log · USB discovery · permission · protocol requests/replies · errors"
            textSize = 13f; setPadding(0, dp(12), 0, dp(12))
        })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(button("REFRESH") { renderLogs() }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(button("SHARE") { shareLogs() }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(button("CLEAR") {
            synchronized(logLock) { logFile.writeText("") }
            log("APP", "Log cleared by user"); renderLogs()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(actions)
        val content = synchronized(logLock) { if (logFile.exists()) logFile.readText() else "No logs yet." }
        root.addView(TextView(this).apply {
            text = content; textSize = 12f; setTextIsSelectable(true); setPadding(0, dp(16), 0, dp(20))
        })
        show(root)
    }

    private fun shareLogs() {
        val content = synchronized(logLock) { if (logFile.exists()) logFile.readText() else "No logs yet." }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "LEOBOG Hi75C Pro diagnostic log")
            putExtra(Intent.EXTRA_TEXT, content)
        }
        startActivity(Intent.createChooser(intent, "Export diagnostic log"))
        log("APP", "User exported diagnostic log")
    }

    private fun loadProfiles() {
        synchronized(profileLock) {
            profile = try { if (profileFile.exists()) JSONObject(profileFile.readText()) else JSONObject() }
                catch (_: Exception) { JSONObject() }
            if (!profile.has("profiles")) profile.put("profiles", JSONObject().put("Default", JSONObject()))
            activeProfile = profile.optString("active", "Default")
            val all = profile.optJSONObject("profiles")!!
            if (!all.has(activeProfile)) all.put(activeProfile, JSONObject())
            val selected = all.optJSONObject(activeProfile) ?: JSONObject()
            profile.put("keymap", selected.optJSONObject("keymap") ?: JSONObject())
            profile.put("rgb", selected.optJSONObject("rgb") ?: JSONObject())
            profile.put("macros", selected.optJSONArray("macros") ?: JSONArray())
            profile.put("settings", selected.optJSONObject("settings") ?: JSONObject())
        }
    }

    private fun saveProfiles() {
        synchronized(profileLock) {
            val all = profile.optJSONObject("profiles") ?: JSONObject().also { profile.put("profiles", it) }
            all.put(activeProfile, JSONObject().put("keymap", profile.optJSONObject("keymap") ?: JSONObject())
                .put("rgb", profile.optJSONObject("rgb") ?: JSONObject())
                .put("macros", profile.optJSONArray("macros") ?: JSONArray())
                .put("settings", profile.optJSONObject("settings") ?: JSONObject()))
            profile.put("active", activeProfile)
            profileFile.writeText(profile.toString(2))
        }
        log("PROFILE", "Saved local profile $activeProfile")
    }

    private fun scanAndConnect() {
        log("USB", "Scanning for VID:PID 258A:010C")
        val device = usbManager.deviceList.values.firstOrNull { it.vendorId == 0x258A && it.productId == 0x010C }
        if (device == null) {
            showStatus("Hi75C Pro not found. Set wired mode and reconnect OTG.")
            if (::details.isInitialized) details.text = "Expected USB ID: 258A:010C"
            log("WARN", "No matching USB device found"); return
        }
        log("USB", "Found 258A:010C; interfaces=${device.interfaceCount}; product=${device.productName ?: "Unknown"}")
        showStatus("Hi75C Pro detected. Requesting USB access…")
        if (::details.isInitialized) details.text = "USB interfaces: ${device.interfaceCount}\nProduct: ${device.productName ?: "Unknown"}"
        if (usbManager.hasPermission(device)) readDeviceIdentity(device)
        else {
            val intent = PendingIntent.getBroadcast(this, 0,
                Intent(permissionAction).setPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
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
                val iface = (0 until device.interfaceCount).map { device.getInterface(it) }
                    .firstOrNull { it.id == 1 && it.interfaceClass == 3 }
                    ?: error("Expected composite HID interface 1 not found")
                if (!connection.claimInterface(iface, true)) error("Could not claim HID interface 1")
                claimed = iface
                val report = ByteArray(520)
                report[0] = 0x06; report[1] = 0x82.toByte(); report[2] = 0x01
                report[4] = 0x01; report[6] = 0x06
                log("HID TX", "GET_INFO request: report=0x06 command=0x82 parameter=0x01")
                val sent = connection.controlTransfer(0x21, 0x09, 0x0306, iface.id, report, report.size, 1500)
                if (sent < 0) error("Identity SET_FEATURE failed: $sent")
                Thread.sleep(40)
                val reply = ByteArray(520); reply[0] = 0x06
                val received = connection.controlTransfer(0xA1, 0x01, 0x0306, iface.id, reply, reply.size, 1500)
                if (received < 14) error("Identity GET_FEATURE returned only $received bytes")
                val identityBytes = reply.copyOfRange(8, 14)
                val identity = identityBytes.joinToString(" ") { "%02X".format(Locale.ROOT, it.toInt() and 255) }
                log("HID RX", "Identity response: $identity ($received bytes)")
                if ((reply[1].toInt() and 255) != 0x82) error("Unexpected response command")
                if ((reply[13].toInt() and 255) != 0xA3) error("Unrecognised model ID")
                log("DEVICE", "Confirmed LEOBOG Hi75C Pro model ID 0xA3")
                runOnUiThread {
                    showStatus("LEOBOG Hi75C Pro confirmed. USB connection is ready.")
                    if (::details.isInitialized) details.text =
                        "Recognised model: LEOBOG Hi75C Pro\nModel ID: 0xA3\nIdentity: $identity\nUSB ID: 258A:010C\nHID interface: ${iface.id}\nFeature report: 0x06 (520 bytes)\n\nLocal editors are available; unverified device writes remain locked."
                }
            } catch (e: Exception) {
                log("ERROR", e.message ?: e.javaClass.simpleName)
                runOnUiThread {
                    showStatus("Device detected, but identity read failed.")
                    if (::details.isInitialized) details.text = (e.message ?: e.javaClass.simpleName) +
                        "\nReconnect OTG and scan again. Open Logs for diagnostics."
                }
            } finally {
                try { claimed?.let { connection?.releaseInterface(it) } } catch (_: Exception) {}
                connection?.close()
                log("USB", "USB connection closed")
            }
        }.start()
    }

    private fun showStatus(message: String) { if (::status.isInitialized) status.text = message }

    private fun log(level: String, message: String) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date())
        synchronized(logLock) { logFile.appendText("$stamp [$level] $message\n") }
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
    }
}
