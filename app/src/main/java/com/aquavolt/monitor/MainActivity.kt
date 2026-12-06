package com.aquavolt.monitor

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import org.json.JSONObject
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val serviceUuid = UUID.fromString("a0a00001-1234-5678-1234-56789abcdef0")
    private val dataUuid = UUID.fromString("a0a00002-1234-5678-1234-56789abcdef0")
    private val cccdUuid = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private val requestCode = 700
    private lateinit var status: TextView
    private lateinit var battery: TextView
    private lateinit var solar: TextView
    private lateinit var tdsIn: TextView
    private lateinit var tdsOut: TextView
    private lateinit var reduction: TextView
    private lateinit var power: TextView
    private lateinit var scanButton: Button
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private val handler = Handler(Looper.getMainLooper())
    private var demo = false
    private var demoTick = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        requestBlePermissionsIfNeeded()
        startDemo()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 20)
            setBackgroundColor(Color.rgb(7, 20, 17))
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "AquaVolt"
            textSize = 30f
            setTextColor(Color.rgb(37, 197, 138))
            gravity = Gravity.CENTER_VERTICAL
        }
        val subtitle = TextView(this).apply {
            text = "SMART DESALINATION MONITOR"
            textSize = 11f
            setTextColor(Color.LTGRAY)
        }
        status = label("DEMO MODE · بيانات تجريبية", 14f, Color.rgb(255, 202, 90))
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scanButton = Button(this).apply {
            text = "بحث عن ESP32"
            setOnClickListener { startBleScan() }
        }
        val demoButton = Button(this).apply {
            text = "تشغيل الديمو"
            setOnClickListener { startDemo() }
        }
        buttons.addView(scanButton, LinearLayout.LayoutParams(0, -2, 1f))
        buttons.addView(demoButton, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(title)
        content.addView(subtitle)
        content.addView(status)
        content.addView(buttons)
        battery = metric(content, "BATTERY", "-- %")
        solar = metric(content, "SOLAR VOLTAGE", "-- V")
        tdsIn = metric(content, "INPUT WATER · TDS", "-- ppm")
        tdsOut = metric(content, "OUTPUT WATER · TDS", "-- ppm")
        reduction = metric(content, "TDS REDUCTION", "-- %")
        power = metric(content, "POWER CONSUMPTION", "-- mW")
        val note = TextView(this).apply {
            text = "ملاحظة: بيانات الديمو افتراضية للتجربة فقط وليست قياسات حقيقية أو دليلاً على صلاحية الماء للشرب."
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(4, 20, 4, 10)
        }
        content.addView(note)
        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun label(textValue: String, size: Float, color: Int) = TextView(this).apply {
        text = textValue; textSize = size; setTextColor(color); setPadding(2, 12, 2, 12)
    }

    private fun metric(parent: LinearLayout, name: String, initial: String): TextView {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(Color.rgb(17, 39, 32))
            val p = LinearLayout.LayoutParams(-1, -2)
            p.setMargins(0, 8, 0, 2)
            layoutParams = p
        }
        card.addView(TextView(this).apply { text = name; textSize = 11f; setTextColor(Color.LTGRAY) })
        val value = TextView(this).apply { text = initial; textSize = 25f; setTextColor(Color.WHITE); setPadding(0, 4, 0, 0) }
        card.addView(value)
        parent.addView(card)
        return value
    }

    private fun requestBlePermissionsIfNeeded() {
        val permissions = if (Build.VERSION.SDK_INT >= 31) arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        ) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = permissions.filter { ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) ActivityCompat.requestPermissions(this, missing.toTypedArray(), requestCode)
    }

    @SuppressLint("MissingPermission")
    private fun startBleScan() {
        demo = false
        if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            requestBlePermissionsIfNeeded(); status.text = "اسمح بصلاحيات Bluetooth ثم أعد البحث"; return
        }
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter
        if (adapter == null || !adapter.isEnabled) { status.text = "فعّل Bluetooth أولاً"; return }
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) { status.text = "تعذر بدء Bluetooth LE"; return }
        status.text = "جاري البحث عن AquaVolt-ESP32..."
        scanButton.isEnabled = false
        val filters = listOf(ScanFilter.Builder().setDeviceName("AquaVolt-ESP32").build())
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner?.startScan(filters, settings, scanCallback)
        handler.postDelayed({ stopScan(); scanButton.isEnabled = true; if (gatt == null) status.text = "لم يتم العثور على الجهاز. تحقق من ESP32 أو شغّل الديمو." }, 12000)
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            stopScan()
            scanButton.isEnabled = true
            status.text = "تم العثور على الجهاز، جاري الاتصال..."
            gatt = result.device.connectGatt(this@MainActivity, false, gattCallback)
        }
        override fun onScanFailed(errorCode: Int) {
            runOnUiThread { status.text = "فشل البحث: $errorCode"; scanButton.isEnabled = true }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScan() { try { scanner?.stopScan(scanCallback) } catch (_: Exception) {} }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(g: BluetoothGatt, statusCode: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt = g
                runOnUiThread { status.text = "متصل بمحطة AquaVolt" }
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                runOnUiThread { status.text = "انقطع الاتصال" }
                g.close(); gatt = null
            }
        }
        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(g: BluetoothGatt, statusCode: Int) {
            val characteristic = g.getService(serviceUuid)?.getCharacteristic(dataUuid)
            if (characteristic == null) { runOnUiThread { status.text = "خدمة البيانات غير موجودة؛ راجع UUID في ESP32" }; return }
            g.setCharacteristicNotification(characteristic, true)
            val descriptor = characteristic.getDescriptor(cccdUuid)
            if (descriptor != null) {
                if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                else { @Suppress("DEPRECATION") descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; @Suppress("DEPRECATION") g.writeDescriptor(descriptor) }
            }
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            handlePayload(String(value, Charsets.UTF_8))
        }
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            characteristic.value?.let { handlePayload(String(it, Charsets.UTF_8)) }
        }
    }

    private fun handlePayload(payload: String) {
        try {
            val j = JSONObject(payload)
            runOnUiThread {
                demo = false
                status.text = "متصل · بيانات حقيقية من ESP32"
                battery.text = "${j.optDouble("battery_percent", 0.0).toInt()} %"
                solar.text = "${j.optDouble("solar_voltage", 0.0)} V"
                tdsIn.text = "${j.optDouble("tds_in", 0.0).toInt()} ppm"
                tdsOut.text = "${j.optDouble("tds_out", 0.0).toInt()} ppm"
                reduction.text = "${j.optDouble("tds_reduction", 0.0)} %"
                power.text = "${j.optDouble("power_mw", 0.0)} mW"
            }
        } catch (_: Exception) { runOnUiThread { status.text = "وصلت بيانات لكن صيغة JSON غير صحيحة" } }
    }

    private fun startDemo() {
        stopScan(); demo = true; demoTick = 0
        status.text = "DEMO MODE · بيانات افتراضية"
        handler.removeCallbacksAndMessages(null)
        val demoRunnable = object : Runnable {
            override fun run() {
                if (!demo) return
                demoTick++
                val input = 1800
                val output = 720 - (demoTick % 5) * 12
                battery.text = "${(82 - demoTick % 10)} %"
                solar.text = "${(4.7 + (demoTick % 4) * 0.1).format(2)} V"
                tdsIn.text = "$input ppm"
                tdsOut.text = "$output ppm"
                reduction.text = "${((input - output) * 100.0 / input).format(1)} %"
                power.text = "${(850 + (demoTick % 6) * 35)} mW"
                handler.postDelayed(this, 2000)
            }
        }
        handler.post(demoRunnable)
    }

    private fun Double.format(digits: Int) = "%1$.${digits}f".format(this)

    override fun onDestroy() {
        demo = false
        stopScan()
        gatt?.close(); gatt = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
