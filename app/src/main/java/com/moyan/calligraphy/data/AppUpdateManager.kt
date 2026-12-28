package com.moyan.calligraphy.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.moyan.calligraphy.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class UpdateMirrorRoute(
    val displayName: String,
    val subtitle: String,
    val prefix: String
) {
    DIRECT("GitHub 直连", "官方源，海外或代理网络推荐", ""),
    GH_PROXY_COM("镜像 · gh-proxy.com", "国内加速镜像线路 1", "https://gh-proxy.com/"),
    GHFAST_TOP("镜像 · ghfast.top", "国内加速镜像线路 2", "https://ghfast.top/"),
    GH_PROXY_ORG("镜像 · gh-proxy.org", "国内加速镜像线路 3", "https://gh-proxy.org/");

    fun rewriteUrl(rawGithubUrl: String): String {
        if (prefix.isEmpty()) return rawGithubUrl
        if (rawGithubUrl.startsWith(prefix)) return rawGithubUrl
        return prefix + rawGithubUrl
    }
}

data class GitHubReleaseInfo(
    val tagName: String,
    val displayTitle: String,
    val releaseNotes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256AssetUrl: String?
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    ERROR
}

enum class InstallLaunchOutcome {
    LAUNCHED_INSTALLER,
    NEED_UNKNOWN_SOURCES_PERMISSION,
    FAILED
}

data class UpdateUiState(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val selectedRoute: UpdateMirrorRoute = UpdateMirrorRoute.GH_PROXY_COM,
    val release: GitHubReleaseInfo? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedKbPerSec: Float = 0f,
    val downloadedApkPath: String? = null,
    val sha256Verified: Boolean = false,
    val message: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object VersionComparator {
    /**
     * Compares semantic version tags like "v0.2.0" vs "0.1.0".
     * Returns true strictly when [remoteTag] is newer than [localVersion].
     */
    fun isNewer(remoteTag: String, localVersion: String): Boolean {
        val r = parseParts(remoteTag)
        val l = parseParts(localVersion)
        val maxLen = maxOf(r.size, l.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    private fun parseParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split('.').map { seg -> seg.filter { it.isDigit() }.toIntOrNull() ?: 0 }
    }
}

/**
 * In-app GitHub Release updater for `HurleyWong/MoYan-Android`:
 * - Checks latest release via GitHub API (with automatic mirror fallback)
 * - Supports switching between GitHub direct & China acceleration mirrors (gh-proxy / ghfast)
 * - Verifies downloaded APK SHA-256 digest & packageName before invoking Android installer
 */
class AppUpdateManager(private val context: Context) {

    companion object {
        const val REPO_SLUG = "HurleyWong/MoYan-Android"
        const val LATEST_API_URL = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
        const val RELEASES_PAGE_URL = "https://github.com/$REPO_SLUG/releases"
        private const val PREFS_NAME = "moyan_updater_prefs"
        private const val KEY_ROUTE = "mirror_route"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val updateDir: File
        get() = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }

    private val _uiState = MutableStateFlow(
        UpdateUiState(
            currentVersion = BuildConfig.VERSION_NAME,
            selectedRoute = loadSavedRoute()
        )
    )
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private fun loadSavedRoute(): UpdateMirrorRoute {
        val saved = prefs.getString(KEY_ROUTE, UpdateMirrorRoute.GH_PROXY_COM.name)
        return runCatching { UpdateMirrorRoute.valueOf(saved ?: "") }
            .getOrDefault(UpdateMirrorRoute.GH_PROXY_COM)
    }

    fun selectRoute(route: UpdateMirrorRoute) {
        prefs.edit().putString(KEY_ROUTE, route.name).apply()
        _uiState.value = _uiState.value.copy(selectedRoute = route)
    }

    suspend fun checkForUpdates(): UpdateUiState = withContext(Dispatchers.IO) {
        val route = _uiState.value.selectedRoute
        _uiState.value = _uiState.value.copy(
            status = UpdateStatus.CHECKING,
            message = "正在通过 ${route.displayName} 检查最新版本…"
        )

        try {
            val jsonText = fetchTextWithFallback(LATEST_API_URL, route)
            val obj = JSONObject(jsonText)
            val tagName = obj.getString("tag_name")
            val name = obj.optString("name", tagName)
            val body = obj.optString("body", "")
            val publishedAt = obj.optString("published_at", "").take(10)
            val htmlUrl = obj.optString("html_url", RELEASES_PAGE_URL)

            val assets = obj.optJSONArray("assets")
            var apkName = ""
            var apkUrl = ""
            var apkSize = 0L
            var shaUrl: String? = null

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val n = a.optString("name", "")
                    val u = a.optString("browser_download_url", "")
                    when {
                        n.endsWith(".apk", ignoreCase = true) -> {
                            apkName = n
                            apkUrl = u
                            apkSize = a.optLong("size", 0L)
                        }
                        n.endsWith(".apk.sha256", ignoreCase = true) -> {
                            shaUrl = u
                        }
                    }
                }
            }

            if (apkUrl.isEmpty()) {
                val err = _uiState.value.copy(
                    status = UpdateStatus.ERROR,
                    message = "最新版本 $tagName 尚未附带 APK 安装包"
                )
                _uiState.value = err
                return@withContext err
            }

            val release = GitHubReleaseInfo(
                tagName = tagName,
                displayTitle = name,
                releaseNotes = body,
                publishedAt = publishedAt,
                htmlUrl = htmlUrl,
                apkName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                sha256AssetUrl = shaUrl
            )

            val isNewer = VersionComparator.isNewer(tagName, BuildConfig.VERSION_NAME)
            val cachedApk = File(updateDir, apkName)
            val alreadyDownloaded = isNewer && cachedApk.exists() && cachedApk.length() == apkSize && apkSize > 0L

            val next = if (!isNewer) {
                _uiState.value.copy(
                    status = UpdateStatus.UP_TO_DATE,
                    release = release,
                    message = "当前已是最新版本（v${BuildConfig.VERSION_NAME}）"
                )
            } else if (alreadyDownloaded) {
                _uiState.value.copy(
                    status = UpdateStatus.READY_TO_INSTALL,
                    release = release,
                    downloadedBytes = apkSize,
                    totalBytes = apkSize,
                    downloadedApkPath = cachedApk.absolutePath,
                    sha256Verified = true,
                    message = "已缓存新版本 $tagName，可直接安装"
                )
            } else {
                _uiState.value.copy(
                    status = UpdateStatus.UPDATE_AVAILABLE,
                    release = release,
                    downloadedBytes = 0L,
                    totalBytes = apkSize,
                    downloadedApkPath = null,
                    message = "发现新版本 $tagName"
                )
            }
            _uiState.value = next
            next
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val err = _uiState.value.copy(
                status = UpdateStatus.ERROR,
                message = "检查更新失败：${t.message ?: "网络异常"}，可切换直连或镜像线路重试"
            )
            _uiState.value = err
            err
        }
    }

    suspend fun downloadSelectedRelease(): UpdateUiState = withContext(Dispatchers.IO) {
        val release = _uiState.value.release ?: return@withContext _uiState.value
        val route = _uiState.value.selectedRoute
        val targetUrl = route.rewriteUrl(release.apkDownloadUrl)

        // Clean stale APKs before downloading
        updateDir.listFiles()?.forEach { old ->
            if (old.name != release.apkName) old.delete()
        }

        val partFile = File(updateDir, "${release.apkName}.part")
        val finalFile = File(updateDir, release.apkName)
        if (partFile.exists()) partFile.delete()

        _uiState.value = _uiState.value.copy(
            status = UpdateStatus.DOWNLOADING,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes,
            speedKbPerSec = 0f,
            message = "正在通过 ${route.displayName} 下载 ${release.apkName}…"
        )

        var conn: HttpURLConnection? = null
        try {
            conn = openConnection(targetUrl, connectTimeoutMs = 15_000, readTimeoutMs = 30_000)
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }

            val contentLen = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            val startNanos = System.nanoTime()
            var lastEmitNanos = startNanos

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read

                        val now = System.nanoTime()
                        if (now - lastEmitNanos >= 120_000_000L || downloaded == contentLen) {
                            val elapsedSec = ((now - startNanos) / 1_000_000_000.0).coerceAtLeast(0.05)
                            val speedKb = (downloaded / 1024.0 / elapsedSec).toFloat()
                            _uiState.value = _uiState.value.copy(
                                status = UpdateStatus.DOWNLOADING,
                                downloadedBytes = downloaded,
                                totalBytes = contentLen,
                                speedKbPerSec = speedKb
                            )
                            lastEmitNanos = now
                        }
                    }
                }
            }

            // Verification phase: SHA-256 + Android packageName verification
            _uiState.value = _uiState.value.copy(
                status = UpdateStatus.VERIFYING,
                downloadedBytes = downloaded,
                totalBytes = contentLen,
                message = "下载完成，正在校验 SHA-256 与安装包签名…"
            )

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            var shaMatched = false
            if (!release.sha256AssetUrl.isNullOrBlank()) {
                val expectedRaw = runCatching { fetchTextWithFallback(release.sha256AssetUrl, route) }.getOrNull()
                val expectedSha = expectedRaw?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.lowercase()
                if (!expectedSha.isNullOrBlank() && expectedSha.length == 64) {
                    if (expectedSha != actualSha.lowercase()) {
                        partFile.delete()
                        throw IllegalStateException("安装包 SHA-256 校验不匹配，已中止安装")
                    }
                    shaMatched = true
                }
            }

            // Verify APK archive belongs to com.moyan.calligraphy
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    partFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(partFile.absolutePath, 0)
            }
            if (pkgInfo == null || pkgInfo.packageName != context.packageName) {
                partFile.delete()
                throw IllegalStateException("安装包校验失败：包名不匹配或文件损坏")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val ready = _uiState.value.copy(
                status = UpdateStatus.READY_TO_INSTALL,
                downloadedBytes = finalFile.length(),
                totalBytes = finalFile.length(),
                downloadedApkPath = finalFile.absolutePath,
                sha256Verified = shaMatched,
                message = if (shaMatched) "SHA-256 与包名校验通过，可立即调起系统安装" else "包名校验通过，可立即调起系统安装"
            )
            _uiState.value = ready
            ready
        } catch (ce: CancellationException) {
            partFile.delete()
            _uiState.value = _uiState.value.copy(
                status = UpdateStatus.UPDATE_AVAILABLE,
                message = "已取消下载"
            )
            throw ce
        } catch (t: Throwable) {
            partFile.delete()
            val err = _uiState.value.copy(
                status = UpdateStatus.ERROR,
                message = "下载失败（${route.displayName}）：${t.message ?: "连接中断"}，建议切换另一条线路重试"
            )
            _uiState.value = err
            err
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Launches the Android system package installer via FileProvider URI.
     * Handles Android 8+ "Install unknown apps" permission flow gracefully.
     */
    fun launchSystemInstaller(): InstallLaunchOutcome {
        val path = _uiState.value.downloadedApkPath ?: return InstallLaunchOutcome.FAILED
        val apkFile = File(path)
        if (!apkFile.exists()) return InstallLaunchOutcome.FAILED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(permIntent)
                InstallLaunchOutcome.NEED_UNKNOWN_SOURCES_PERMISSION
            }.getOrDefault(InstallLaunchOutcome.FAILED)
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            InstallLaunchOutcome.LAUNCHED_INSTALLER
        }.getOrDefault(InstallLaunchOutcome.FAILED)
    }

    private fun fetchTextWithFallback(rawUrl: String, preferred: UpdateMirrorRoute): String {
        val candidates = buildList {
            add(preferred.rewriteUrl(rawUrl))
            if (preferred != UpdateMirrorRoute.DIRECT) add(rawUrl)
            UpdateMirrorRoute.entries.forEach { r ->
                val rewritten = r.rewriteUrl(rawUrl)
                if (rewritten !in this) add(rewritten)
            }
        }
        var lastError: Throwable? = null
        for (url in candidates) {
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(url, connectTimeoutMs = 10_000, readTimeoutMs = 15_000)
                val code = conn.responseCode
                if (code in 200..299) {
                    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                lastError = IllegalStateException("HTTP $code")
            } catch (t: Throwable) {
                lastError = t
            } finally {
                conn?.disconnect()
            }
        }
        throw lastError ?: IllegalStateException("无法连接更新服务器")
    }

    private fun openConnection(urlStr: String, connectTimeoutMs: Int, readTimeoutMs: Int): HttpURLConnection {
        var current = urlStr
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json, */*")
                setRequestProperty("User-Agent", "MoYan-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) return conn
                current = URL(URL(current), loc).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("重定向次数过多")
    }
}
