package id.terrafix.rtk.core.gnss

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock

class MockLocationBridge(context: Context) {
    private val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var enabled = false

    fun setEnabled(enable: Boolean): Boolean {
        enabled = enable
        return runCatching {
            if (enable) {
                runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    lm.addTestProvider(
                        LocationManager.GPS_PROVIDER, false, false, false, false,
                        true, true, true,
                        ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE
                    )
                } else {
                    @Suppress("DEPRECATION")
                    lm.addTestProvider(LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true, 1, 1)
                }
                lm.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            } else {
                runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
            }
            true
        }.getOrDefault(false)
    }

    fun pushFix(state: GnssFixState) {
        if (!enabled || !state.connected || state.fixQuality == FixQuality.NONE) return
        runCatching {
            val loc = Location(LocationManager.GPS_PROVIDER).apply {
                latitude = state.latDeg
                longitude = state.lonDeg
                altitude = state.ellipHeight
                accuracy = state.hrms.toFloat().coerceAtLeast(0.01f)
                speed = state.speedMps.toFloat()
                bearing = state.headingDeg.toFloat()
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
            lm.setTestProviderLocation(LocationManager.GPS_PROVIDER, loc)
        }
    }
}
