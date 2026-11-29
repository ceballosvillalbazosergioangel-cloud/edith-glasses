package com.edith.glasses.media

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import kotlin.coroutines.resume

/**
 * Enlace con los lentes Hey Cyan para rescate de medios y vista en vivo.
 *
 * Protocolo (documentado en CyanBridge android/AGENTS.md):
 * - Los lentes exponen un servidor HTTP durante el modo transferencia.
 * - El teléfono se conecta por Wi-Fi Direct (P2P) y descarga por HTTP:
 *     GET http://<ip-lentes>/files/media.config   -> lista de archivos (texto plano)
 *     GET http://<ip-lentes>/files/<nombre>       -> bytes del archivo (JPG/MP4/OPUS)
 * - La IP de los lentes se obtiene por BLE en CyanBridge; aquí se descubre
 *   sondeando la subred P2P (192.168.49.x) en busca del servidor HTTP.
 *
 * Nota honesta: los lentes Hey Cyan NO transmiten video continuo. La "vista
 * en vivo" es una secuencia rápida de la última captura (casi en vivo).
 */
class GlassesLink(context: Context) {

    private val appContext = context.applicationContext
    private val p2pManager =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
    private val channel: WifiP2pManager.Channel =
        p2pManager.initialize(appContext, Looper.getMainLooper(), null)
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Volatile
    private var boundNetwork: Network? = null

    @Volatile
    var glassesIp: String? = null
        private set

    /** Conecta por Wi-Fi Direct y descubre la IP del servidor de los lentes. Devuelve true si quedó listo. */
    suspend fun connect(onStatus: (String) -> Unit = {}, knownIp: String? = null): Boolean = withContext(Dispatchers.IO) {
        onStatus("Buscando los lentes por Wi-Fi Direct…")
        val peer = discoverPeer() ?: run {
            onStatus("No se encontró ningún dispositivo Wi-Fi Direct. Revisa que los lentes estén en modo transferencia (CyanBridge o la app oficial lo activan).")
            return@withContext false
        }
        onStatus("Conectando con ${peer.deviceName.ifBlank { "los lentes" }}…")
        if (!connectToPeer(peer)) {
            onStatus("No se pudo conectar por Wi-Fi Direct.")
            return@withContext false
        }
        val info = waitForConnectionInfo(timeoutMs = 15_000) ?: run {
            onStatus("Se conectó el Wi-Fi Direct pero sin datos de grupo.")
            return@withContext false
        }
        if (!info.groupFormed) {
            onStatus("Wi-Fi Direct conectado sin grupo P2P.")
            return@withContext false
        }
        bindToP2pNetwork()
        val ip = knownIp ?: run {
            onStatus("Buscando el servidor de medios de los lentes…")
            findGlassesIp(info.groupOwnerAddress?.hostAddress)
        }
        if (ip == null) {
            onStatus("Wi-Fi Direct listo, pero los lentes no responden en la red. Activa el modo transferencia desde la app (botón Conectar) o desde CyanBridge e intenta de nuevo.")
            return@withContext false
        }
        glassesIp = ip
        onStatus("Lentes conectados ($ip).")
        true
    }

    /** Lista de archivos en los lentes (media.config). Null si no hay conexión. */
    suspend fun fetchMediaList(): List<String>? = withContext(Dispatchers.IO) {
        val ip = glassesIp ?: return@withContext null
        val text = httpGetText("http://$ip/files/media.config", timeoutMs = 5_000)
            ?: return@withContext null
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Descarga un archivo de los lentes. Null si falla. */
    suspend fun downloadFile(name: String): ByteArray? = withContext(Dispatchers.IO) {
        val ip = glassesIp ?: return@withContext null
        httpGetBytes("http://$ip/files/$name", timeoutMs = 60_000)
    }

    /** Guarda bytes en la galería (DCIM/CyanBridge). Devuelve la Uri o null. */
    fun saveToGallery(name: String, bytes: ByteArray): Uri? {
        val lower = name.lowercase()
        val (collection, mime) = when {
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") ->
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "image/jpeg"
            lower.endsWith(".mp4") ->
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "video/mp4"
            lower.endsWith(".opus") ->
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "audio/ogg"
            else -> return null
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/CyanBridge")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = appContext.contentResolver
        val uri = resolver.insert(collection, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Decodifica una foto descargada a Bitmap (para la vista en vivo). */
    fun decodePhoto(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    /** Cierra el grupo P2P y desata la red. */
    fun disconnect() {
        runCatching { connectivityManager.bindProcessToNetwork(null) }
        boundNetwork = null
        runCatching {
            p2pManager.removeGroup(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {}
                override fun onFailure(reason: Int) {}
            })
        }
        glassesIp = null
    }

    // ---------------- P2P interno ----------------

    private suspend fun discoverPeer(): WifiP2pDevice? = withTimeoutOrNull(20_000) {
        val discovered = suspendCancellableCoroutine<Boolean> { cont ->
            p2pManager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onFailure(reason: Int) {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
        if (!discovered) return@withTimeoutOrNull null
        // Espera breve a que el escaneo encuentre al peer y luego lee la lista.
        var peer: WifiP2pDevice? = null
        repeat(10) {
            delay(800)
            peer = suspendCancellableCoroutine { cont ->
                p2pManager.requestPeers(channel) { peers ->
                    cont.resume(peers.deviceList.firstOrNull())
                }
            }
            if (peer != null) return@withTimeoutOrNull peer
        }
        null
    }

    private suspend fun connectToPeer(peer: WifiP2pDevice): Boolean =
        suspendCancellableCoroutine { cont ->
            val config = WifiP2pConfig().apply {
                deviceAddress = peer.deviceAddress
                // wps.setup por defecto es PBC (0), que es lo que usan los lentes.
                groupOwnerIntent = 15
            }
            p2pManager.connect(channel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onFailure(reason: Int) {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }

    private suspend fun waitForConnectionInfo(timeoutMs: Long): WifiP2pInfo? =
        withTimeoutOrNull(timeoutMs) {
            while (true) {
                val info = suspendCancellableCoroutine<WifiP2pInfo?> { cont ->
                    p2pManager.requestConnectionInfo(channel) { cont.resume(it) }
                }
                if (info != null && info.groupFormed) return@withTimeoutOrNull info
                delay(700)
            }
            null
        }

    private fun bindToP2pNetwork() {
        // La red P2P es la Wi-Fi sin internet cuyo enlace usa la subred 192.168.49.x.
        val networks = connectivityManager.allNetworks
        val p2pNetwork = networks.firstOrNull { network ->
            val caps = connectivityManager.getNetworkCapabilities(network) ?: return@firstOrNull false
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@firstOrNull false
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@firstOrNull false
            val props = connectivityManager.getLinkProperties(network) ?: return@firstOrNull false
            props.linkAddresses.any { it.address.hostAddress?.startsWith("192.168.49.") == true }
        } ?: networks.firstOrNull { network ->
            val caps = connectivityManager.getNetworkCapabilities(network) ?: return@firstOrNull false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        if (p2pNetwork != null) {
            connectivityManager.bindProcessToNetwork(p2pNetwork)
            boundNetwork = p2pNetwork
        }
    }

    /** Descubre la IP del servidor HTTP de los lentes sondeando la subred P2P. */
    private suspend fun findGlassesIp(groupOwnerIp: String?): String? = coroutineScope {
        // Si el grupo lo creó el teléfono, groupOwnerAddress es el teléfono (192.168.49.1),
        // NO los lentes. Solo sirve si apunta a otra IP.
        if (groupOwnerIp != null && groupOwnerIp != "192.168.49.1" && probeServer(groupOwnerIp)) {
            return@coroutineScope groupOwnerIp
        }
        val semaphore = Semaphore(24)
        val candidates = (2..254).map { "192.168.49.$it" }
        val results = candidates.map { ip ->
            async {
                semaphore.withPermit {
                    if (probeServer(ip)) ip else null
                }
            }
        }
        results.awaitAll().firstOrNull { it != null }
    }

    private fun probeServer(ip: String): Boolean {
        return try {
            val conn = URL("http://$ip/files/media.config").openConnection() as HttpURLConnection
            conn.connectTimeout = 600
            conn.readTimeout = 600
            conn.requestMethod = "GET"
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
        } catch (e: Exception) {
            false
        }
    }

    // ---------------- HTTP interno ----------------

    private fun httpGetText(url: String, timeoutMs: Int): String? {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGetBytes(url: String, timeoutMs: Int): ByteArray? {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            if (conn.responseCode !in 200..299) return null
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
            }
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }
}
