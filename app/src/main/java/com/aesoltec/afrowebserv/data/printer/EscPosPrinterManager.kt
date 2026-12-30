package com.aesoltec.afrowebserv.data.printer

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

data class DiscoveredBluetoothPrinter(
    val name: String,
    val address: String,
    val isBonded: Boolean = true
)

data class DiscoveredUsbPrinter(
    val deviceName: String,
    val displayName: String,
    val vendorId: Int,
    val productId: Int,
    val isPrinterClass: Boolean,
    val hasBulkOutEndpoint: Boolean,
    val hasPermission: Boolean
)

/**
 * Gestionnaire d'impression thermique ESC/POS via Bluetooth Classic SPP et USB Host (OTG).
 * Conçu pour le terrain hors-ligne avec découpage par paquets et fermeture propre des sockets.
 */
class EscPosPrinterManager(private val context: Context) {

    private val appContext = context.applicationContext
    val store = EscPosPrinterStore(appContext)

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isBluetoothEnabled(): Boolean {
        val manager = appContext.getSystemService(BluetoothManager::class.java) ?: return false
        return manager.adapter?.isEnabled == true
    }

    @SuppressLint("MissingPermission")
    fun listPairedBluetoothDevices(): List<DiscoveredBluetoothPrinter> {
        if (!hasBluetoothConnectPermission()) return emptyList()
        val manager = appContext.getSystemService(BluetoothManager::class.java) ?: return emptyList()
        val adapter = manager.adapter ?: return emptyList()
        return runCatching {
            adapter.bondedDevices
                .orEmpty()
                .map { device ->
                    DiscoveredBluetoothPrinter(
                        name = device.name?.takeIf { it.isNotBlank() } ?: "Appareil Bluetooth",
                        address = device.address,
                        isBonded = true
                    )
                }
                .sortedWith(
                    compareByDescending<DiscoveredBluetoothPrinter> {
                        val n = it.name.lowercase()
                        n.contains("print") || n.contains("pos") || n.contains("mpt") ||
                            n.contains("xprint") || n.contains("rpp") || n.contains("mtp") ||
                            n.contains("thermal") || n.contains("58") || n.contains("80")
                    }.thenBy { it.name.lowercase() }
                )
        }.getOrDefault(emptyList())
    }

    fun listUsbDevices(): List<DiscoveredUsbPrinter> {
        val usbManager = appContext.getSystemService(UsbManager::class.java) ?: return emptyList()
        return usbManager.deviceList.values.map { device ->
            val target = findBulkOutTarget(device)
            val label = buildUsbDisplayName(device)
            DiscoveredUsbPrinter(
                deviceName = device.deviceName,
                displayName = label,
                vendorId = device.vendorId,
                productId = device.productId,
                isPrinterClass = hasPrinterClass(device),
                hasBulkOutEndpoint = target != null,
                hasPermission = usbManager.hasPermission(device)
            )
        }.sortedWith(
            compareByDescending<DiscoveredUsbPrinter> { it.isPrinterClass }
                .thenByDescending { it.hasBulkOutEndpoint }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun requestUsbPermission(deviceName: String): Boolean {
        val usbManager = appContext.getSystemService(UsbManager::class.java) ?: return false
        val device = usbManager.deviceList[deviceName] ?: return false
        if (usbManager.hasPermission(device)) return true
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(appContext.packageName)
        }
        val pendingIntent = PendingIntent.getBroadcast(appContext, 0, intent, flags)
        usbManager.requestPermission(device, pendingIntent)
        return false
    }

    suspend fun printUsingSavedDefault(payload: ByteArray): Result<String> {
        val cfg = store.load()
        if (!cfg.hasSelectedPrinter) {
            return Result.failure(IllegalStateException("Aucune imprimante thermique par défaut configurée."))
        }
        return when (cfg.transport) {
            PrinterTransport.BLUETOOTH -> printViaBluetooth(cfg.btAddress, payload)
            PrinterTransport.USB -> printViaUsbByIds(cfg.usbVendorId, cfg.usbProductId, payload)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printViaBluetooth(address: String, payload: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        if (payload.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Contenu d'impression vide."))
        }
        if (address.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Adresse MAC Bluetooth manquante."))
        }
        if (!hasBluetoothConnectPermission()) {
            return@withContext Result.failure(SecurityException("Permission Bluetooth (BLUETOOTH_CONNECT) requise."))
        }
        val manager = appContext.getSystemService(BluetoothManager::class.java)
            ?: return@withContext Result.failure(IllegalStateException("Adaptateur Bluetooth indisponible."))
        val adapter = manager.adapter
            ?: return@withContext Result.failure(IllegalStateException("Adaptateur Bluetooth indisponible."))
        if (!adapter.isEnabled) {
            return@withContext Result.failure(IllegalStateException("Le Bluetooth est désactivé."))
        }

        var socket: BluetoothSocket? = null
        try {
            val device = adapter.getRemoteDevice(address)
            runCatching {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                ) {
                    adapter.cancelDiscovery()
                }
            }
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            val out = socket.outputStream
            var offset = 0
            while (offset < payload.size) {
                val len = (payload.size - offset).coerceAtMost(BT_CHUNK_SIZE)
                out.write(payload, offset, len)
                out.flush()
                offset += len
            }
            val label = device.name?.takeIf { it.isNotBlank() } ?: address
            Result.success("Ticket envoyé via Bluetooth vers $label (${payload.size} octets)")
        } catch (e: SecurityException) {
            Result.failure(SecurityException("Accès Bluetooth refusé : ${e.message}"))
        } catch (e: IOException) {
            Result.failure(IOException("Échec connexion Bluetooth ($address) : ${e.message ?: "vérifiez que l'imprimante est allumée"}"))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { socket?.close() }
        }
    }

    suspend fun printViaUsbByIds(vendorId: Int, productId: Int, payload: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        val usbManager = appContext.getSystemService(UsbManager::class.java)
            ?: return@withContext Result.failure(IllegalStateException("USB Host indisponible sur cet appareil."))
        val device = usbManager.deviceList.values.firstOrNull {
            it.vendorId == vendorId && it.productId == productId
        } ?: return@withContext Result.failure(
            IllegalStateException("Imprimante USB (%04X:%04X) non branchée.".format(vendorId, productId))
        )
        printViaUsb(device.deviceName, payload)
    }

    suspend fun printViaUsb(deviceName: String, payload: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        if (payload.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Contenu d'impression vide."))
        }
        val usbManager = appContext.getSystemService(UsbManager::class.java)
            ?: return@withContext Result.failure(IllegalStateException("USB Host indisponible sur cet appareil."))
        val device = usbManager.deviceList[deviceName]
            ?: return@withContext Result.failure(IllegalStateException("Périphérique USB introuvable ou débranché."))
        if (!usbManager.hasPermission(device)) {
            return@withContext Result.failure(SecurityException("Autorisation USB requise. Cliquez sur « Autoriser USB »."))
        }
        val target = findBulkOutTarget(device)
            ?: return@withContext Result.failure(IllegalStateException("Aucun endpoint USB Bulk OUT compatible ESC/POS trouvé."))

        val connection = usbManager.openDevice(device)
            ?: return@withContext Result.failure(IOException("Impossible d'ouvrir la connexion USB."))

        var claimed = false
        try {
            claimed = connection.claimInterface(target.first, true)
            if (!claimed) {
                return@withContext Result.failure(IOException("Impossible de réserver l'interface USB de l'imprimante."))
            }
            var offset = 0
            while (offset < payload.size) {
                val len = (payload.size - offset).coerceAtMost(USB_CHUNK_SIZE)
                val chunk = if (offset == 0 && len == payload.size) payload else payload.copyOfRange(offset, offset + len)
                val transferred = connection.bulkTransfer(target.second, chunk, chunk.size, USB_TIMEOUT_MS)
                if (transferred < 0) {
                    return@withContext Result.failure(IOException("Erreur de transfert USB (code $transferred)."))
                }
                offset += len
            }
            Result.success("Ticket envoyé via USB vers ${buildUsbDisplayName(device)} (${payload.size} octets)")
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            if (claimed) runCatching { connection.releaseInterface(target.first) }
            runCatching { connection.close() }
        }
    }

    private fun hasPrinterClass(device: UsbDevice): Boolean {
        if (device.deviceClass == UsbConstants.USB_CLASS_PRINTER) return true
        for (i in 0 until device.interfaceCount) {
            if (device.getInterface(i).interfaceClass == UsbConstants.USB_CLASS_PRINTER) return true
        }
        return false
    }

    private fun findBulkOutTarget(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        var fallback: Pair<UsbInterface, UsbEndpoint>? = null
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                if (ep.direction == UsbConstants.USB_DIR_OUT && ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    val pair = intf to ep
                    if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return pair
                    if (fallback == null) fallback = pair
                }
            }
        }
        return fallback
    }

    private fun buildUsbDisplayName(device: UsbDevice): String {
        val mfg = device.manufacturerName?.trim().orEmpty()
        val prod = device.productName?.trim().orEmpty()
        val combined = listOf(mfg, prod).filter { it.isNotBlank() }.joinToString(" ")
        return combined.ifBlank { "Imprimante USB %04X:%04X".format(device.vendorId, device.productId) }
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.aesoltec.afrowebserv.USB_PRINTER_PERMISSION"
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val BT_CHUNK_SIZE = 512
        private const val USB_CHUNK_SIZE = 4096
        private const val USB_TIMEOUT_MS = 4000
    }
}
