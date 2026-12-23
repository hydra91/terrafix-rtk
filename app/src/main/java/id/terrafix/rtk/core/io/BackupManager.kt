package id.terrafix.rtk.core.io

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class DeploymentSnapshot(
    val schemaVersion: Int,
    val exportedAtIso: String,
    val projectsJson: String,
    val pointsJson: String,
    val linesJson: String,
    val codesJson: String,
    val ntripJson: String,
    val receiversJson: String,
    val settingsJson: String
)

object BackupManager {
    private const val MANIFEST_ENTRY = "manifest.txt"

    private fun crcHex(text: String): String {
        val c = CRC32()
        c.update(text.toByteArray(Charsets.UTF_8))
        return c.value.toString(16)
    }

    fun writeZip(snapshot: DeploymentSnapshot, out: OutputStream) {
        val files = mapOf(
            "projects.json" to snapshot.projectsJson,
            "points.json" to snapshot.pointsJson,
            "lines.json" to snapshot.linesJson,
            "codes.json" to snapshot.codesJson,
            "ntrip.json" to snapshot.ntripJson,
            "receivers.json" to snapshot.receiversJson,
            "settings.json" to snapshot.settingsJson
        )
        val manifest = buildString {
            appendLine("schemaVersion=${snapshot.schemaVersion}")
            appendLine("exportedAtIso=${snapshot.exportedAtIso}")
            files.forEach { (k, v) -> appendLine("crc.$k=${crcHex(v)}") }
        }
        ZipOutputStream(out).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put(MANIFEST_ENTRY, manifest)
            files.forEach { (k, v) -> put(k, v) }
        }
    }

    fun readAndValidateZip(input: InputStream): Result<DeploymentSnapshot> = runCatching {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val manifestRaw = entries[MANIFEST_ENTRY] ?: error("Missing manifest.txt in backup archive")
        val meta = manifestRaw.lines().mapNotNull {
            val idx = it.indexOf('=')
            if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else null
        }.toMap()
        val version = meta["schemaVersion"]?.toIntOrNull() ?: error("Invalid schemaVersion")
        val required = listOf("projects.json", "points.json", "lines.json", "codes.json", "ntrip.json", "receivers.json", "settings.json")
        for (req in required) {
            val content = entries[req] ?: error("Missing $req")
            val expectedCrc = meta["crc.$req"] ?: error("Missing checksum for $req")
            if (crcHex(content) != expectedCrc) error("Checksum mismatch for $req")
        }
        DeploymentSnapshot(
            schemaVersion = version,
            exportedAtIso = meta["exportedAtIso"].orEmpty(),
            projectsJson = entries.getValue("projects.json"),
            pointsJson = entries.getValue("points.json"),
            linesJson = entries.getValue("lines.json"),
            codesJson = entries.getValue("codes.json"),
            ntripJson = entries.getValue("ntrip.json"),
            receiversJson = entries.getValue("receivers.json"),
            settingsJson = entries.getValue("settings.json")
        )
    }
}
