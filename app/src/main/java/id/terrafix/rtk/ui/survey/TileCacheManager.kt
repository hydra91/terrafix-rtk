package id.terrafix.rtk.ui.survey

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.*

enum class BasemapLayer(val label: String) {
    ESRI_SATELLITE("Esri Satelit"),
    GOOGLE_HYBRID("Google Hybrid"),
    GOOGLE_ROAD("Google Maps"),
    OSM("OSM"),
    OFFLINE_GRID("Grid Offline");

    fun tileUrl(z: Int, x: Int, y: Int): String = when (this) {
        ESRI_SATELLITE -> "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
        GOOGLE_HYBRID -> "https://mt1.google.com/vt/lyrs=y&x=$x&y=$y&z=$z"
        GOOGLE_ROAD -> "https://mt1.google.com/vt/lyrs=m&x=$x&y=$y&z=$z"
        OSM -> "https://tile.openstreetmap.org/$z/$x/$y.png"
        OFFLINE_GRID -> ""
    }
}

object TileCacheManager {
    private val memCache = LruCache<String, ImageBitmap>(96)
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    fun key(layer: BasemapLayer, z: Int, x: Int, y: Int) = "${layer.name}/$z/$x/$y"

    fun getMemory(layer: BasemapLayer, z: Int, x: Int, y: Int): ImageBitmap? = memCache.get(key(layer, z, x, y))

    suspend fun loadTile(context: Context, layer: BasemapLayer, z: Int, x: Int, y: Int): ImageBitmap? {
        if (layer == BasemapLayer.OFFLINE_GRID) return null
        val k = key(layer, z, x, y)
        memCache.get(k)?.let { return it }
        if (!inflight.add(k)) return null
        return try {
            withContext(Dispatchers.IO) {
                val diskFile = File(context.cacheDir, "map_tiles/${layer.name}/$z/$x/$y.tile")
                val bytes = if (diskFile.exists() && diskFile.length() > 100) {
                    diskFile.readBytes()
                } else {
                    val conn = (URL(layer.tileUrl(z, x, y)).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 7000
                        readTimeout = 7000
                        setRequestProperty("User-Agent", "TerraFixRTK/1.0 Android")
                    }
                    try {
                        if (conn.responseCode != 200) return@withContext null
                        val data = conn.inputStream.readBytes()
                        diskFile.parentFile?.mkdirs()
                        runCatching { diskFile.writeBytes(data) }
                        data
                    } finally {
                        conn.disconnect()
                    }
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                if (bmp != null) memCache.put(k, bmp)
                bmp
            }
        } catch (_: Exception) {
            null
        } finally {
            inflight.remove(k)
        }
    }

    fun latLonToTileDouble(latDeg: Double, lonDeg: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val latRad = Math.toRadians(latDeg.coerceIn(-85.0511, 85.0511))
        val x = (lonDeg + 180.0) / 360.0 * n
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return x to y
    }

    fun tileToLatLon(x: Double, y: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom).toDouble()
        val lon = x / n * 360.0 - 180.0
        val latRad = atan(sinh(PI * (1.0 - 2.0 * y / n)))
        return Math.toDegrees(latRad) to lon
    }
}
