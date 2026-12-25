package id.terrafix.rtk.core.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String
)

sealed interface UpdateCheckOutcome {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckOutcome
    data class UpToDate(val latestTag: String) : UpdateCheckOutcome
}

object AppUpdater {

    fun evaluateUpdate(release: ReleaseInfo, currentVersion: String): UpdateCheckOutcome =
        if (isNewerVersion(release.tagName, currentVersion)) UpdateCheckOutcome.UpdateAvailable(release)
        else UpdateCheckOutcome.UpToDate(release.tagName)

    fun isNewerVersion(latestTag: String, currentVersion: String): Boolean {
        fun parts(v: String): List<Int> = v.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .split('.')
            .map { it.toIntOrNull() ?: 0 }
        val l = parts(latestTag)
        val c = parts(currentVersion)
        val maxLen = maxOf(l.size, c.size)
        for (i in 0 until maxLen) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    fun parseLatestReleaseJson(json: String): ReleaseInfo? {
        val tag = Regex(""""tag_name"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.get(1) ?: return null
        val body = Regex(""""body"\s*:\s*"((?:[^"\\]|\\.)*)"""").find(json)?.groupValues?.get(1)
            ?.replace("\\r\\n", "\n")?.replace("\\n", "\n")?.replace("\\\"", "\"")
            .orEmpty()
        val apkUrl = Regex(""""browser_download_url"\s*:\s*"([^"]+\.apk)"""").find(json)?.groupValues?.get(1) ?: return null
        val apkName = apkUrl.substringAfterLast('/')
        return ReleaseInfo(
            tagName = tag,
            versionName = tag.removePrefix("v").removePrefix("V"),
            releaseNotes = body.ifBlank { "Pembaruan versi $tag" },
            apkDownloadUrl = apkUrl,
            apkFileName = apkName
        )
    }

    suspend fun checkLatestRelease(ownerRepo: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = ownerRepo.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
            require(clean.contains('/')) { "Format repo harus: username/nama-repo" }
            val conn = (URL("https://api.github.com/repos/$clean/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TerraFixRTK-Updater/1.0")
            }
            try {
                if (conn.responseCode == 404) error("Belum ada Release di GitHub ($clean) atau repo masih Private.")
                if (conn.responseCode != 200) error("GitHub HTTP ${conn.responseCode}")
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                parseLatestReleaseJson(json) ?: error("Release ditemukan, tetapi belum ada file .apk terlampir.")
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = File(context.cacheDir, "terrafix-update.apk")
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TerraFixRTK-Updater/1.0")
            }
            try {
                if (conn.responseCode !in 200..299) error("Download gagal: HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                var downloaded = 0L
                conn.inputStream.use { inp ->
                    outFile.outputStream().use { out ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = inp.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun launchInstallIntent(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
