package com.macrodeck.mobile

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/**
 * Minimal Bluetooth HID keyboard controller.
 * Device/manufacturer support varies: Android exposing API 28+ does not guarantee
 * that the vendor firmware exposes the HID Device profile.
 */
class HidController(private val context: Context, private val onStatus: (String) -> Unit) {
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private var hid: BluetoothHidDevice? = null
    private var connected: BluetoothDevice? = null
    @Volatile private var registered: Boolean = false
    private val executor = Executors.newSingleThreadExecutor()

    private val descriptor = byteArrayOf(
        0x05, 0x01,       // Usage Page (Generic Desktop)
        0x09, 0x06,       // Usage (Keyboard)
        0xA1.toByte(), 0x01, // Collection (Application)
        0x85.toByte(), 0x01, // Report ID 1
        0x05, 0x07,       // Usage Page (Key Codes)
        0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(),
        0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x08,
        0x81.toByte(), 0x02, // Input (Data, Variable, Absolute) modifiers
        0x95, 0x01, 0x75, 0x08, 0x81.toByte(), 0x01, // Reserved byte
        0x95, 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
        0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00, // 6 keys
        0xC0.toByte(),
        // Consumer Control collection (report ID 2): media keys
        0x05, 0x0C,             // Usage Page (Consumer)
        0x09, 0x01,             // Usage (Consumer Control)
        0xA1.toByte(), 0x01,    // Collection (Application)
        0x85.toByte(), 0x02,    // Report ID 2
        0x15, 0x00,             // Logical Minimum 0
        0x26, 0xFF.toByte(), 0x03, // Logical Maximum 1023
        0x19, 0x00,             // Usage Minimum 0
        0x2A.toByte(), 0xFF.toByte(), 0x03, // Usage Maximum 1023
        0x75, 0x10,             // Report Size 16
        0x95, 0x01,             // Report Count 1
        0x81.toByte(), 0x00,    // Input (Data, Array, Absolute)
        0xC0.toByte()
    )

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hid = proxy as BluetoothHidDevice
            registerApp()
        }
        override fun onServiceDisconnected(profile: Int) {
            hid = null
            connected = null
            registered = false
            onStatus("Perfil HID desconectado")
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registeredNow: Boolean) {
            registered = registeredNow
            onStatus(if (registeredNow) "Teclado listo. Empareja desde Windows y pulsa Conectar otra vez." else "Registro HID no disponible")
        }
        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connected = device
                onStatus("Conectado a Windows")
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                connected = null
                onStatus("Desconectado")
            }
        }
    }

    fun hasBluetooth(): Boolean = adapter != null
    fun isRegistered(): Boolean = registered

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (Build.VERSION.SDK_INT < 28) {
            onStatus("Se requiere Android 9 o posterior para HID")
            return false
        }
        if (adapter == null) {
            onStatus("Este teléfono no tiene Bluetooth")
            return false
        }
        if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            onStatus("Falta permiso Bluetooth")
            return false
        }
        if (!adapter.isEnabled) {
            onStatus("Activa Bluetooth en los ajustes del teléfono")
            return false
        }
        if (hid != null && registered) return connectPairedHost()
        val ok = adapter.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)
        onStatus(if (ok) "Comprobando compatibilidad HID…" else "El firmware no expone el perfil HID")
        return ok
    }

    @SuppressLint("MissingPermission")
    fun connectPairedHost(): Boolean {
        val service = hid ?: run { onStatus("Primero registra el teclado Bluetooth"); return false }
        if (!registered) { onStatus("El teclado todavía no está registrado"); return false }
        val devices = try { adapter?.bondedDevices?.toList().orEmpty() } catch (_: SecurityException) { emptyList() }
        if (devices.isEmpty()) {
            onStatus("Primero empareja MacroDeck desde Windows 11; después pulsa Conectar")
            return false
        }
        val device = devices.last()
        val started = service.connect(device)
        onStatus(if (started) "Conectando con ${device.name ?: "Windows"}…" else "No se pudo iniciar la conexión con el dispositivo emparejado")
        return started
    }

    @SuppressLint("MissingPermission")
    private fun registerApp() {
        val service = hid ?: return
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "MacroDeck Keyboard", "MacroDeck Bluetooth Keyboard", "MacroDeck", BluetoothHidDevice.SUBCLASS1_KEYBOARD, descriptor
        )
        val registered = service.registerApp(sdp, null, null, executor, callback)
        onStatus(if (registered) "Solicitando registro HID…" else "No se pudo registrar el teclado HID")
    }

    @SuppressLint("MissingPermission")
    fun sendKey(modifier: Int, keyCode: Int) {
        if (keyCode == 0) return
        val service = hid ?: run { onStatus("Bluetooth HID no está listo"); return }
        val device = connected ?: run { onStatus("Conecta primero con Windows"); return }
        val down = byteArrayOf(modifier.toByte(), 0, keyCode.toByte(), 0, 0, 0, 0, 0)
        val up = ByteArray(8)
        service.sendReport(device, 1, down)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (hid === service && connected == device) service.sendReport(device, 1, up)
        }, 70)
    }

    /** Sends Consumer Page usages: Play/Pause, mute, volume and track controls. */
    @SuppressLint("MissingPermission")
    fun sendMedia(usage: Int) {
        val service = hid ?: run { onStatus("Bluetooth HID no está listo"); return }
        val device = connected ?: run { onStatus("Conecta primero con Windows"); return }
        val down = byteArrayOf((usage and 0xFF).toByte(), ((usage shr 8) and 0xFF).toByte())
        val up = byteArrayOf(0, 0)
        service.sendReport(device, 2, down)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (hid === service && connected == device) service.sendReport(device, 2, up)
        }, 70)
    }

    /** Sequential keyboard macros. Each step is released before the next one. */
    fun sendSequence(steps: List<Triple<Int, Int, Long>>) {
        if (steps.isEmpty()) return
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var elapsed = 0L
        steps.forEach { (modifier, key, pauseAfter) ->
            handler.postDelayed({ sendKey(modifier, key) }, elapsed)
            elapsed += 100L + pauseAfter.coerceIn(0L, 3000L)
        }
    }

    @SuppressLint("MissingPermission")
    fun close() {
        try { hid?.unregisterApp() } catch (_: Exception) { }
        try { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid) } catch (_: Exception) { }
        hid = null
        registered = false
        executor.shutdown()
    }

    companion object {
        const val MOD_CTRL = 0x01
        const val MOD_SHIFT = 0x02
        const val MOD_ALT = 0x04
        const val MOD_META = 0x08
        const val KEY_N = 0x11
        const val KEY_C = 0x06
        const val KEY_V = 0x19
        const val KEY_SPACE = 0x2C
        const val KEY_F = 0x09
        const val KEY_D = 0x07
        const val KEY_ESC = 0x29
        const val KEY_TAB = 0x2B
        const val KEY_F4 = 0x3D
        const val KEY_L = 0x0F
        const val KEY_T = 0x17
        const val KEY_W = 0x1A
        const val MEDIA_PLAY_PAUSE = 0x00CD
        const val MEDIA_STOP = 0x00B7
        const val MEDIA_NEXT = 0x00B5
        const val MEDIA_PREVIOUS = 0x00B6
        const val MEDIA_MUTE = 0x00E2
        const val MEDIA_VOLUME_UP = 0x00E9
        const val MEDIA_VOLUME_DOWN = 0x00EA
    }
}
