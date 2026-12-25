package id.terrafix.rtk.core.gnss

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

class BluetoothSppTransport(
    private val context: Context,
    private val address: String,
    deviceName: String
) : GnssTransport {
    override val label: String = "BT: $deviceName"
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    private val writeLock = Any()

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = mgr.adapter ?: error("Bluetooth adapter unavailable")
        val device = adapter.getRemoteDevice(address)
        adapter.cancelDiscovery()
        val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
        s.connect()
        socket = s
        input = s.inputStream
        output = s.outputStream
    }

    override fun incomingBytes(): Flow<ByteArray> = flow {
        val inp = input ?: return@flow
        val buf = ByteArray(2048)
        while (true) {
            val n = withContext(Dispatchers.IO) { inp.read(buf) }
            if (n <= 0) break
            emit(buf.copyOf(n))
        }
    }

    override suspend fun write(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        withContext(Dispatchers.IO) {
            val out = output ?: error("Bluetooth output stream closed")
            // Pace writes in 256-byte chunks so receiver BT UART RX FIFO never overflows on large RTCM3 bursts
            val chunkSize = 256
            var offset = 0
            while (offset < bytes.size) {
                val len = (bytes.size - offset).coerceAtMost(chunkSize)
                synchronized(writeLock) {
                    out.write(bytes, offset, len)
                    out.flush()
                }
                offset += len
                if (offset < bytes.size) delay(15L)
            }
        }
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null; input = null; output = null
    }
}

class BleUartTransport(
    private val context: Context,
    private val address: String,
    deviceName: String
) : GnssTransport {
    override val label: String = "BLE: $deviceName"
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect() {
        // Connection & characteristic discovery occur inside incomingBytes callbackFlow
    }

    @SuppressLint("MissingPermission")
    override fun incomingBytes(): Flow<ByteArray> = callbackFlow {
        val mgr = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val device = mgr.adapter?.getRemoteDevice(address) ?: run { close(); return@callbackFlow }
        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
                else if (newState == BluetoothProfile.STATE_DISCONNECTED) close()
            }
            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                for (svc in g.services) {
                    for (ch in svc.characteristics) {
                        val props = ch.properties
                        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                            g.setCharacteristicNotification(ch, true)
                            ch.descriptors.forEach { d ->
                                @Suppress("DEPRECATION")
                                d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                @Suppress("DEPRECATION")
                                g.writeDescriptor(d)
                            }
                        }
                        if ((props and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0) {
                            writeChar = ch
                        }
                    }
                }
            }
            @Suppress("DEPRECATION")
            override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
                ch.value?.let { trySend(it) }
            }
        }
        gatt = device.connectGatt(context, false, cb)
        awaitClose { close() }
    }

    @SuppressLint("MissingPermission")
    override suspend fun write(bytes: ByteArray) {
        val ch = writeChar ?: return
        @Suppress("DEPRECATION")
        ch.value = bytes
        @Suppress("DEPRECATION")
        gatt?.writeCharacteristic(ch)
    }

    @SuppressLint("MissingPermission")
    override fun close() {
        runCatching { gatt?.disconnect(); gatt?.close() }
        gatt = null; writeChar = null
    }
}

class TcpSocketTransport(
    private val host: String,
    private val port: Int
) : GnssTransport {
    override val label: String = "TCP: $host:$port"
    private var socket: Socket? = null
    private val writeLock = Any()

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val s = Socket()
        s.connect(InetSocketAddress(host, port), 8000)
        socket = s
    }

    override fun incomingBytes(): Flow<ByteArray> = flow {
        val inp = socket?.getInputStream() ?: return@flow
        val buf = ByteArray(2048)
        while (true) {
            val n = withContext(Dispatchers.IO) { inp.read(buf) }
            if (n <= 0) break
            emit(buf.copyOf(n))
        }
    }

    override suspend fun write(bytes: ByteArray) {
        withContext(Dispatchers.IO) {
            synchronized(writeLock) {
                socket?.getOutputStream()?.apply { write(bytes); flush() }
            }
        }
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}

class InternalGpsTransport(private val context: Context) : GnssTransport {
    override val label: String = "Internal GPS"
    private val parser = NmeaParser()

    override suspend fun connect() {}

    @SuppressLint("MissingPermission")
    override fun incomingBytes(): Flow<ByteArray> = callbackFlow {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = LocationListener { loc: Location ->
            val gga = parser.formatGga(loc.latitude, loc.longitude, loc.altitude)
            trySend(gga.toByteArray())
        }
        runCatching {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
        }
        awaitClose { runCatching { lm.removeUpdates(listener) } }
    }

    override suspend fun write(bytes: ByteArray) {}
    override fun close() {}
}

/**
 * Built-in offline RTK Simulator emitting realistic 1Hz NMEA around Jakarta (-6.20, 106.82).
 */
class SimulatedRtkTransport : GnssTransport {
    override val label: String = "RTK Simulator"
    @Volatile var simulatedFix: FixQuality = FixQuality.FIXED
    @Volatile var running = true
    private var tick = 0

    override suspend fun connect() { running = true }

    private fun nmea(body: String): ByteArray {
        var xor = 0
        for (c in body) xor = xor xor c.code
        return String.format(Locale.US, "$%s*%02X\r\n", body, xor).toByteArray()
    }

    override fun incomingBytes(): Flow<ByteArray> = flow {
        while (running) {
            tick++
            val angle = tick * 0.08
            val lat = -6.200000 + 0.00005 * sin(angle)
            val lon = 106.816667 + 0.00005 * cos(angle)
            val latAbs = kotlin.math.abs(lat)
            val latD = latAbs.toInt()
            val latM = (latAbs - latD) * 60.0
            val lonD = lon.toInt()
            val lonM = (lon - lonD) * 60.0
            val fixCode = when (simulatedFix) {
                FixQuality.NONE -> 0
                FixQuality.SINGLE -> 1
                FixQuality.DGPS -> 2
                FixQuality.FIXED -> 4
                FixQuality.FLOAT -> 5
            }
            val rms = when (simulatedFix) {
                FixQuality.FIXED -> 0.008
                FixQuality.FLOAT -> 0.180
                else -> 1.450
            }
            val gga = nmea(
                String.format(
                    Locale.US,
                    "GNGGA,%06d.00,%02d%07.4f,S,%03d%07.4f,E,%d,21,0.7,48.250,M,22.100,M,0.8,0012",
                    tick % 240000, latD, latM, lonD, lonM, fixCode
                )
            )
            val gst = nmea(String.format(Locale.US, "GPGST,%06d.00,0.01,0.01,0.01,0,%.3f,%.3f,%.3f", tick % 240000, rms, rms, rms * 1.5))
            val gsv = nmea("GPGSV,1,1,04,05,65,045,44,12,48,135,41,19,30,225,38,24,72,310,46")
            val bds = nmea("BDGSV,1,1,04,01,55,090,43,06,40,180,39,14,62,270,45,22,25,015,35")
            emit(gga + gst + gsv + bds)
            delay(1000L)
        }
    }

    override suspend fun write(bytes: ByteArray) {}
    override fun close() { running = false }
}
