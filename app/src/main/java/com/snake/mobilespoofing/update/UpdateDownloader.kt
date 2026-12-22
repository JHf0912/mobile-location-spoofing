package com.snake.mobilespoofing.update

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.snake.mobilespoofing.BuildConfig
import com.snake.mobilespoofing.R
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Lifecycle of an in-app APK download. */
enum class UpdateDownloadPhase { IDLE, DOWNLOADING, DOWNLOADED, FAILED }

/** UI-facing snapshot of the in-app update download. */
data class UpdateDownloadState(
    val phase: UpdateDownloadPhase = UpdateDownloadPhase.IDLE,
    val percent: Int? = null,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val error: String? = null,
    val filePath: String? = null,
)

/**
 * Resolves the advertised download URL against the API base URL, using the same rule the old
 * browser flow used: a leading `/` is a server-relative path appended to [baseUrl]; anything else
 * must be an absolute URL. Only `https://` is accepted — a plaintext download is rejected so the
 * APK can never be fetched over an insecure channel. Returns null when the result is not usable.
 */
object UpdateUrl {
    fun resolve(advertised: String, baseUrl: String): String? {
        val trimmed = advertised.trim()
        if (trimmed.isEmpty()) return null
        val resolved = if (trimmed.startsWith("/")) {
            baseUrl.trimEnd('/') + trimmed
        } else {
            trimmed
        }
        return if (resolved.startsWith("https://")) resolved else null
    }
}

/** Integer download percentage with clamping; null while the total length is unknown. */
object UpdateDownloadMath {
    fun percent(downloaded: Long, total: Long): Int? {
        if (total <= 0L) return null
        val raw = downloaded.toDouble() * 100.0 / total.toDouble()
        return raw.toInt().coerceIn(0, 100)
    }
}

/**
 * Turns a version name into a filesystem-safe token: only `[0-9A-Za-z._-]` survive, and an empty
 * result falls back to `update`.
 */
internal fun sanitizeVersionName(versionName: String): String {
    val cleaned = versionName.filter { character ->
        character in '0'..'9' || character in 'A'..'Z' || character in 'a'..'z' ||
            character == '.' || character == '_' || character == '-'
    }
    return cleaned.ifEmpty { "update" }
}

/**
 * Downloads an update APK into the app's private files directory and launches the system installer.
 *
 * The download is written to a `.part` file and only renamed once the archive has been verified to
 * belong to this package, carry a newer versionCode and be signed by the same certificate set as
 * the installed app, so a truncated, oversized or tampered APK never reaches the installer.
 */
class UpdateDownloader(@ApplicationContext private val context: Context) {

    /**
     * Whether the app may currently start a package install (Android 8+ "install unknown apps").
     * minSdk is 26, so [PackageManager.canRequestPackageInstalls] is always available.
     */
    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Opens the per-app "install unknown apps" settings screen, falling back to the app details
     * screen if the former is unavailable. Returns whether a settings screen was launched.
     */
    fun openInstallPermissionSettings(): Boolean {
        val packageUri = Uri.parse("package:${context.packageName}")
        return try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: Exception) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Downloads [url] to `filesDir/updates/app-<versionName>.apk`, reporting streamed progress.
     * Old update artifacts are removed first. Throws [IOException] when the transfer fails, the
     * size is wrong / too large, or the resulting archive fails verification.
     */
    suspend fun download(
        url: String,
        versionName: String,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val safeName = sanitizeVersionName(versionName)
        val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
        val target = File(updatesDir, "app-$safeName.apk")
        val part = File(updatesDir, "app-$safeName.apk.part")
        cleanupOldFiles(updatesDir, keep = target.name)
        if (part.exists()) part.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openConnection(url)
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            val total = connection.contentLengthLong

            var downloaded = 0L
            connection.inputStream.use { input ->
                BufferedOutputStream(part.outputStream()).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        // Cooperative cancellation: the loop has no suspension points, so without
                        // this a cancelled job would keep writing the whole file.
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > MAX_APK_BYTES) {
                            throw IOException(context.getString(R.string.update_apk_too_large))
                        }
                        output.write(buffer, 0, read)
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }

            val written = part.length()
            if (written <= 0L) throw IOException("empty download")
            if (total > 0L && written != total) {
                throw IOException(context.getString(R.string.update_download_incomplete))
            }
            verifyApk(part)

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            target
        } catch (e: Throwable) {
            part.delete()
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    /** Deletes any partial download left for [versionName] (used when the user cancels). */
    fun discardPartial(versionName: String) {
        val safeName = sanitizeVersionName(versionName)
        File(File(context.filesDir, "updates"), "app-$safeName.apk.part").delete()
    }

    /** Launches the system package installer for an already downloaded APK. */
    fun installApk(file: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            // Some installer surfaces read the URI only from clipData; set it so the grant applies.
            intent.clipData = ClipData.newRawUri("", uri)
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens a connection, following redirects manually. Every hop is re-parsed and must stay on
     * `https` and on the initial host (or a subdomain of it), so a redirect can never downgrade to
     * plaintext or bounce to an attacker host. Each abandoned connection is disconnected.
     */
    private fun openConnection(url: String): HttpURLConnection {
        val initial = URL(url)
        if (initial.protocol != "https") throw IOException("insecure url")
        val initialHost = initial.host
        var current = initial
        var redirects = 0
        while (true) {
            val connection = current.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/octet-stream")
            val code = try {
                connection.responseCode
            } catch (e: Exception) {
                connection.disconnect()
                throw e
            }
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                    throw IOException("redirect failed")
                }
                val next = URL(current, location)
                if (next.protocol != "https" || !isSameHost(initialHost, next.host)) {
                    throw IOException("insecure redirect")
                }
                current = next
                redirects++
                continue
            }
            return connection
        }
    }

    /** True when [host] is [initialHost] or one of its subdomains. */
    private fun isSameHost(initialHost: String, host: String): Boolean =
        host.equals(initialHost, ignoreCase = true) ||
            host.endsWith(".$initialHost", ignoreCase = true)

    /** Deletes stale update artifacts, keeping the file this download is about to produce. */
    private fun cleanupOldFiles(dir: File, keep: String) {
        dir.listFiles()?.forEach { existing ->
            val name = existing.name
            if (name != keep && name != "$keep.part") existing.delete()
        }
    }

    /**
     * Verifies that [file] is an archive of this package, with a versionCode newer than the running
     * build, signed by the same certificate set as the installed app. Any mismatch deletes the
     * file and throws [IOException].
     */
    private fun verifyApk(file: File) {
        val pm = context.packageManager
        val archive = getArchivePackageInfo(pm, file)
        if (archive == null || archive.packageName != context.packageName) {
            file.delete()
            throw IOException(context.getString(R.string.update_apk_invalid))
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveVersionCode <= BuildConfig.VERSION_CODE.toLong()) {
            file.delete()
            throw IOException(context.getString(R.string.update_apk_invalid))
        }
        if (!signaturesMatch(pm, file)) {
            file.delete()
            throw IOException(context.getString(R.string.update_apk_invalid_signature))
        }
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(pm: PackageManager, file: File): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
        }

    private fun signaturesMatch(pm: PackageManager, file: File): Boolean {
        val archiveDigests = archiveSignerDigests(pm, file) ?: return false
        val installedDigests = installedSignerDigests(pm) ?: return false
        return archiveDigests.isNotEmpty() && archiveDigests == installedDigests
    }

    private fun archiveSignerDigests(pm: PackageManager, file: File): Set<String>? {
        val info = getArchivePackageInfo(pm, file) ?: return null
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return null
        return signatures.map { it.toByteArray().sha256Hex() }.toSet()
    }

    private fun installedSignerDigests(pm: PackageManager): Set<String>? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            } ?: return null
            signatures.map { it.toByteArray().sha256Hex() }.toSet()
        } catch (_: Exception) {
            null
        }
    }

    private fun ByteArray.sha256Hex(): String =
        MessageDigest.getInstance("SHA-256").digest(this)
            .joinToString("") { byte -> String.format(Locale.ROOT, "%02x", byte) }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 60_000
        const val MAX_REDIRECTS = 5
        const val MAX_APK_BYTES = 200L * 1024 * 1024
    }
}
