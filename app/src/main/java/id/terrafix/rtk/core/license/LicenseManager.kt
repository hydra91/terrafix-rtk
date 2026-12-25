package id.terrafix.rtk.core.license

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import id.terrafix.rtk.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

sealed class LicenseStatus {
    data class ProActive(val deviceId: String, val activatedBy: String) : LicenseStatus()
    data class TrialActive(val deviceId: String, val remainingMs: Long) : LicenseStatus()
    data class TrialExpired(val deviceId: String) : LicenseStatus()
}

object LicenseManager {
    const val TRIAL_DURATION_MS: Long = 48L * 60L * 60L * 1000L // 2 hari (48 jam)
    const val PRICE_IDR: Int = 45_000
    const val SAWERIA_URL: String = "https://saweria.co/hydra91"
    const val LICENSE_SERVER: String = "https://terrafix-license.chronopoly-aeon.workers.dev"

    private const val PREFS_NAME = "terrafix_license_store"
    private const val KEY_FIRST_LAUNCH = "first_launch_ms"
    private const val KEY_LAST_SEEN = "last_seen_ms"
    private const val KEY_LICENSE_TOKEN = "license_token"
    private const val KEY_ACTIVATED_BY = "activated_by"
    private const val KEY_FORCED_LOCKED = "forced_locked"
    private val LICENSE_SECRET: String get() = BuildConfig.LICENSE_SECRET

    @SuppressLint("HardwareIds")
    fun getDeviceId(context: Context): String {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "terrafix-fallback-device" }
        return computeDeviceId(raw)
    }

    fun computeDeviceId(rawAndroidId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${rawAndroidId.trim()}:terrafix-rtk".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }
        return "TFX-${hex.substring(0, 4)}-${hex.substring(4, 8)}"
    }

    fun computeActivationCode(deviceId: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(LICENSE_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val raw = mac.doFinal(deviceId.uppercase().trim().toByteArray(Charsets.UTF_8))
        val hex = raw.joinToString("") { "%02X".format(it) }
        return "${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    fun verifyActivationCode(deviceId: String, candidate: String): Boolean {
        val expected = computeActivationCode(deviceId).replace("-", "").uppercase()
        val actual = candidate.trim().replace("-", "").replace(" ", "").uppercase()
        if (actual.length != expected.length) return false
        var diff = 0
        for (i in expected.indices) {
            diff = diff or (expected[i].code xor actual[i].code)
        }
        return diff == 0
    }

    fun evaluateStatus(
        deviceId: String,
        firstLaunchMs: Long,
        lastSeenMs: Long,
        nowMs: Long,
        savedToken: String?,
        activatedBy: String = "Saweria"
    ): LicenseStatus {
        if (!savedToken.isNullOrBlank() && verifyActivationCode(deviceId, savedToken)) {
            return LicenseStatus.ProActive(deviceId, activatedBy)
        }
        val effectiveNow = maxOf(nowMs, lastSeenMs)
        val elapsed = (effectiveNow - firstLaunchMs).coerceAtLeast(0L)
        val remaining = TRIAL_DURATION_MS - elapsed
        return if (remaining > 0L) {
            LicenseStatus.TrialActive(deviceId, remaining)
        } else {
            LicenseStatus.TrialExpired(deviceId)
        }
    }

    fun loadStatus(context: Context): LicenseStatus {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val deviceId = getDeviceId(context)
        val now = System.currentTimeMillis()
        var firstLaunch = prefs.getLong(KEY_FIRST_LAUNCH, 0L)
        var lastSeen = prefs.getLong(KEY_LAST_SEEN, 0L)
        if (firstLaunch <= 0L) {
            firstLaunch = now
            lastSeen = now
            prefs.edit().putLong(KEY_FIRST_LAUNCH, firstLaunch).putLong(KEY_LAST_SEEN, lastSeen).apply()
        } else if (now > lastSeen) {
            lastSeen = now
            prefs.edit().putLong(KEY_LAST_SEEN, lastSeen).apply()
        }
        val token = prefs.getString(KEY_LICENSE_TOKEN, null)
        val by = prefs.getString(KEY_ACTIVATED_BY, "Saweria") ?: "Saweria"
        if (prefs.getBoolean(KEY_FORCED_LOCKED, false)) {
            return LicenseStatus.TrialExpired(deviceId)
        }
        return evaluateStatus(deviceId, firstLaunch, lastSeen, now, token, by)
    }

    fun activateWithManualCode(context: Context, inputCode: String): Boolean {
        val deviceId = getDeviceId(context)
        if (!verifyActivationCode(deviceId, inputCode)) return false
        val normalized = computeActivationCode(deviceId)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LICENSE_TOKEN, normalized)
            .putString(KEY_ACTIVATED_BY, "Kode Aktivasi")
            .putBoolean(KEY_FORCED_LOCKED, false)
            .apply()
        return true
    }

    suspend fun checkOnlineApproval(context: Context): Result<LicenseStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val deviceId = getDeviceId(context)
            val localStatus = loadStatus(context)
            val trialState = when (localStatus) {
                is LicenseStatus.ProActive -> "pro"
                is LicenseStatus.TrialActive -> "trial"
                is LicenseStatus.TrialExpired -> "expired"
            }
            val model = URLEncoder.encode("${Build.MANUFACTURER} ${Build.MODEL}".trim(), "UTF-8")
            val version = URLEncoder.encode(BuildConfig.VERSION_NAME, "UTF-8")
            val queryUrl = "$LICENSE_SERVER/status?device_id=$deviceId&model=$model&version=$version&trial_state=$trialState"
            val conn = (URL(queryUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "TerraFix-RTK-Android")
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code !in 200..299) error("Server lisensi error (HTTP $code)")
            val json = JSONObject(body)
            val licensed = json.optBoolean("licensed", false)
            val forcedLocked = json.optBoolean("forcedLocked", false)
            val serverStatus = json.optString("status", "")
            val token = json.optString("token", "")
            val donator = json.optString("donator", "Saweria Auto-Approve")
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            when {
                licensed && verifyActivationCode(deviceId, token) -> {
                    prefs.edit()
                        .putString(KEY_LICENSE_TOKEN, token)
                        .putString(KEY_ACTIVATED_BY, donator)
                        .putBoolean(KEY_FORCED_LOCKED, false)
                        .apply()
                    LicenseStatus.ProActive(deviceId, donator)
                }
                forcedLocked -> {
                    prefs.edit()
                        .remove(KEY_LICENSE_TOKEN)
                        .putBoolean(KEY_FORCED_LOCKED, true)
                        .apply()
                    LicenseStatus.TrialExpired(deviceId)
                }
                serverStatus == "trial" -> {
                    prefs.edit()
                        .remove(KEY_LICENSE_TOKEN)
                        .putBoolean(KEY_FORCED_LOCKED, false)
                        .apply()
                    loadStatus(context)
                }
                else -> loadStatus(context)
            }
        }
    }

    fun formatRemaining(remainingMs: Long): String {
        val totalMin = (remainingMs / 60_000L).coerceAtLeast(0L)
        val hours = totalMin / 60L
        val mins = totalMin % 60L
        val days = hours / 24L
        val remHours = hours % 24L
        return when {
            days > 0 -> "${days} hari ${remHours} jam"
            hours > 0 -> "${hours} jam ${mins} menit"
            else -> "${mins} menit"
        }
    }
}
