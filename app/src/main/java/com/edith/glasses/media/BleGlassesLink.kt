package com.edith.glasses.media

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.oudmon.ble.base.bluetooth.BleAction
import com.oudmon.ble.base.bluetooth.BleBaseControl
import com.oudmon.ble.base.bluetooth.BleOperateManager
import com.oudmon.ble.base.bluetooth.QCBluetoothCallbackCloneReceiver
import com.oudmon.ble.base.communication.LargeDataHandler
import com.oudmon.ble.base.communication.bigData.resp.GlassesDeviceNotifyListener
import com.oudmon.ble.base.communication.bigData.resp.GlassesDeviceNotifyRsp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Enlace Bluetooth (BLE) con los lentes Hey Cyan usando el SDK del fabricante
 * (glasses_sdk_20250723_v01.aar, el mismo que usa CyanBridge).
 *
 * Flujo standalone (documentado en CyanBridge android/AGENTS.md y su código):
 * 1. Init del SDK: BleOperateManager + LargeDataHandler + receiver.
 * 2. Conexión BLE a los lentes emparejados (connectDirectly con la MAC).
 * 3. Modo transferencia: glassesControl([0x02,0x01,0x04]) por BLE.
 * 4. Los lentes reportan su IP Wi-Fi por notify (loadData[6]==0x08, IP en [7..10]).
 * 5. Con esa IP, GlassesLink conecta por Wi-Fi Direct y descarga por HTTP.
 *
 * Nota: si el firmware exige el "gate" de autenticación offline (comando con
 * NAK 0x03), el modo transferencia puede fallar; se reporta el error para
 * diagnosticarlo. El gate solo aplica a unidades que lo requieren.
 */
class BleGlassesLink(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    var bleConnected = false
        private set

    @Volatile
    var bleReady = false
        private set

    @Volatile
    var lastIp: String? = null
        private set

    @Volatile
    var lastError: String? = null
        private set

    private var initialized = false
    private var receiver: QCBluetoothCallbackCloneReceiver? = null
    private var notifyListener: GlassesDeviceNotifyListener? = null
    private var ipWaiter: CompletableDeferred<String?>? = null

    /** Inicializa el SDK y registra el receiver de eventos BLE. Idempotente. */
    @Synchronized
    fun init() {
        if (initialized) return
        val app = appContext as Application
        try {
            LargeDataHandler.getInstance()
            BleOperateManager.getInstance(app)
            BleOperateManager.getInstance().setApplication(app)
            BleOperateManager.getInstance().init()
            BleBaseControl.getInstance(app).setmContext(app)
        } catch (e: Exception) {
            Log.w(TAG, "SDK init failed", e)
            lastError = "No se pudo inicializar el SDK Bluetooth: ${e.message}"
            return
        }
        receiver = object : QCBluetoothCallbackCloneReceiver() {
            override fun connectStatue(device: BluetoothDevice?, connected: Boolean) {
                bleConnected = connected
                if (!connected) bleReady = false
                Log.i(TAG, "connectStatue connected=$connected device=${device?.address}")
            }

            override fun onServiceDiscovered() {
                try {
                    LargeDataHandler.getInstance().initEnable()
                } catch (e: Exception) {
                    Log.w(TAG, "initEnable failed", e)
                }
                try {
                    BleOperateManager.getInstance().isReady = true
                } catch (e: Exception) {
                    Log.w(TAG, "setReady failed", e)
                }
                bleReady = true
                Log.i(TAG, "onServiceDiscovered -> BLE listo")
            }

            override fun onCharacteristicChange(address: String?, uuid: String?, data: ByteArray?) {
                // Tap de notifies crudos (útil para diagnóstico / gate futuro).
                Log.d(TAG, "notify uuid=$uuid bytes=${data?.size ?: 0}")
            }

            override fun onCharacteristicRead(uuid: String?, data: ByteArray?) {}
        }
        try {
            LocalBroadcastManager.getInstance(appContext)
                .registerReceiver(receiver!!, BleAction.getIntentFilter())
        } catch (e: Exception) {
            Log.w(TAG, "receiver register failed", e)
            lastError = "No se pudo registrar el receptor Bluetooth: ${e.message}"
            return
        }
        initialized = true
        Log.i(TAG, "SDK BLE inicializado")
    }

    /** Busca la MAC de los lentes entre los dispositivos emparejados. */
    fun findGlassesMac(): String? {
        val adapter = try {
            BluetoothAdapter.getDefaultAdapter()
        } catch (e: Exception) {
            null
        } ?: return null
        val bonded = try {
            adapter.bondedDevices
        } catch (e: SecurityException) {
            Log.w(TAG, "bondedDevices sin permiso", e)
            null
        } ?: return null
        if (bonded.isEmpty()) return null
        val candidate = bonded.firstOrNull { device ->
            val name = try {
                device.name
            } catch (e: SecurityException) {
                null
            } ?: return@firstOrNull false
            name.contains("HeyCyan", ignoreCase = true) ||
                name.contains("Cyan", ignoreCase = true) ||
                name.startsWith("O_") || name.startsWith("Q_")
        }
        return (candidate ?: bonded.firstOrNull())?.address
    }

    /** Conecta por BLE a los lentes. Devuelve true si quedaron listos. */
    suspend fun connect(): Boolean {
        init()
        if (!initialized) return false
        if (bleReady && runCatching { BleOperateManager.getInstance().isConnected }.getOrDefault(false)) {
            return true
        }
        val mac = findGlassesMac() ?: run {
            lastError = "No se encontró ningún dispositivo emparejado parecido a los lentes. Empareja los lentes en Ajustes > Bluetooth."
            return false
        }
        val mgr = BleOperateManager.getInstance()
        try {
            mgr.reConnectMac = mac
            mgr.connectDirectly(mac)
        } catch (e: Exception) {
            Log.w(TAG, "connectDirectly failed", e)
            lastError = "Error al conectar por Bluetooth: ${e.message}"
            return false
        }
        val ok = withTimeoutOrNull(30_000) {
            while (!bleReady) delay(250)
            true
        } ?: false
        if (!ok) {
            lastError = "Los lentes no respondieron por Bluetooth (timeout). Revisa que estén encendidos y cerca."
        }
        return ok
    }

    private fun ensureNotifyListener() {
        if (notifyListener != null) return
        val listener = object : GlassesDeviceNotifyListener() {
            override fun parseData(cmdType: Int, response: GlassesDeviceNotifyRsp) {
                val data = response.loadData ?: return
                if (data.size <= 6) return
                when (data[6].toInt() and 0xFF) {
                    0x08 -> {
                        if (data.size >= 11) {
                            val ip = "${data[7].toInt() and 0xFF}." +
                                "${data[8].toInt() and 0xFF}." +
                                "${data[9].toInt() and 0xFF}." +
                                "${data[10].toInt() and 0xFF}"
                            lastIp = ip
                            Log.i(TAG, "BLE reportó IP Wi-Fi: $ip")
                            ipWaiter?.complete(ip)
                        }
                    }
                    0x09 -> {
                        val code = if (data.size > 7) data[7].toInt() and 0xFF else 0
                        Log.w(TAG, "Error Wi-Fi/P2P desde los lentes: $code")
                        lastError = "Los lentes reportaron un error de Wi-Fi (código $code)."
                    }
                    else -> Unit
                }
            }
        }
        notifyListener = listener
        try {
            LargeDataHandler.getInstance().addOutDeviceListener(100, listener)
        } catch (e: Exception) {
            Log.w(TAG, "addOutDeviceListener failed", e)
        }
    }

    /**
     * Activa el modo transferencia y espera la IP Wi-Fi reportada por BLE.
     * Devuelve la IP o null si falla.
     */
    suspend fun enterTransferMode(): String? {
        if (!bleReady) {
            lastError = "Bluetooth no está listo."
            return null
        }
        ensureNotifyListener()
        lastIp = null
        val waiter = CompletableDeferred<String?>()
        ipWaiter = waiter
        repeat(3) { attempt ->
            val callback = CompletableDeferred<Boolean>()
            try {
                LargeDataHandler.getInstance().glassesControl(
                    byteArrayOf(0x02, 0x01, 0x04)
                ) { _, resp ->
                    val ok = resp.dataType == 1 && resp.errorCode == 1
                    Log.i(
                        TAG,
                        "glassesControl transferencia -> dataType=${resp.dataType} error=${resp.errorCode}"
                    )
                    callback.complete(ok)
                }
            } catch (e: Exception) {
                Log.w(TAG, "glassesControl failed", e)
            }
            withTimeoutOrNull(5_000) { callback.await() }
            val ip = withTimeoutOrNull(10_000) { waiter.await() }
            if (ip != null) return ip
            Log.i(TAG, "Intento ${attempt + 1} sin IP, reintentando…")
            delay(1_500)
        }
        if (lastError == null) {
            lastError = "Los lentes no entraron en modo transferencia (sin IP por Bluetooth)."
        }
        return null
    }

    /** Sale del modo transferencia / resetea el P2P de los lentes. */
    fun exitTransferMode() {
        try {
            LargeDataHandler.getInstance().glassesControl(
                byteArrayOf(0x02, 0x01, 0x0F)
            ) { _, _ -> }
        } catch (e: Exception) {
            Log.w(TAG, "exitTransferMode failed", e)
        }
    }

    companion object {
        private const val TAG = "BleGlassesLink"
    }
}
