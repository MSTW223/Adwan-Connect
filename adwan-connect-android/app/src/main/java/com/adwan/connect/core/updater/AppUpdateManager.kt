package com.adwan.connect.core.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.adwan.connect.BuildConfig
import com.adwan.connect.domain.model.AppUpdateInfo
import com.adwan.connect.domain.repository.UpdateDownloadState
import com.adwan.connect.domain.repository.UpdaterRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * GitHub Releases in-place APK updater with SHA-256 verification and signing certificate compatibility check.
 * Preserves applicationId, SQLCipher databases, EncryptedSharedPreferences, and call history across updates.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) : UpdaterRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        val urls = listOf(BuildConfig.UPDATE_MANIFEST_URL, BuildConfig.UPDATE_FALLBACK_URL)
            .filter { it.isNotBlank() }
            .distinct()

        var lastError: Throwable? = null
        for (url in urls) {
            val attempt = runCatching {
                val request = Request.Builder().url(url).get().build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val body = response.body?.string() ?: error("Empty update manifest")
                    val info = json.decodeFromString<AppUpdateInfo>(body)
                    if (info.versionCode > BuildConfig.VERSION_CODE) info else null
                }
            }
            if (attempt.isSuccess) {
                return@withContext attempt
            } else {
                lastError = attempt.exceptionOrNull()
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to reach update manifest"))
    }

    override fun downloadApk(
        apkUrl: String,
        versionName: String,
        expectedSha256: String
    ): Flow<UpdateDownloadState> = flow {
        try {
            val request = Request.Builder().url(apkUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(UpdateDownloadState.Failed("HTTP ${response.code}"))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(UpdateDownloadState.Failed("Empty APK body"))
                    return@flow
                }
                val total = body.contentLength()
                val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
                val safeVersion = versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val apkFile = File(updatesDir, "adwan-connect-$safeVersion.apk")

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (total > 0) ((downloaded * 100) / total).toInt() else 0
                            emit(UpdateDownloadState.Progress(pct, downloaded, total))
                        }
                        output.flush()
                    }
                }

                // 1. Optional SHA-256 verification
                val cleanExpected = expectedSha256.trim().lowercase()
                if (cleanExpected.isNotBlank()) {
                    val actualSha = computeFileSha256(apkFile)
                    if (actualSha != cleanExpected) {
                        apkFile.delete()
                        emit(UpdateDownloadState.Failed("APK checksum verification failed"))
                        return@flow
                    }
                }

                // 2. Verify package name, higher versionCode, and matching signing certificate
                val verificationError = verifyDownloadedApkCompatibility(apkFile)
                if (verificationError != null) {
                    apkFile.delete()
                    emit(UpdateDownloadState.Failed(verificationError))
                    return@flow
                }

                emit(UpdateDownloadState.Completed(apkFile, signatureVerified = true))
            }
        } catch (e: Exception) {
            emit(UpdateDownloadState.Failed(e.message ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallUnknownAppsSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(apkFile: File) {
        if (!canRequestPackageInstalls()) {
            openInstallUnknownAppsSettings()
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun verifyDownloadedApkCompatibility(apkFile: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

        val archiveInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return "Invalid APK archive"

        if (archiveInfo.packageName != context.packageName) {
            return "Package mismatch (${archiveInfo.packageName})"
        }

        val installedInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, flags)
        }

        val archiveVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        val installedVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installedInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            installedInfo.versionCode.toLong()
        }

        if (archiveVersion <= installedVersion) {
            return "Downloaded APK version ($archiveVersion) is not newer than installed ($installedVersion)"
        }

        val installedCerts = extractCertDigests(installedInfo)
        val archiveCerts = extractCertDigests(archiveInfo)
        if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() && installedCerts.intersect(archiveCerts).isEmpty()) {
            return "Signing certificate mismatch: cannot update in-place over existing installation"
        }

        return null
    }

    private fun extractCertDigests(info: PackageInfo): Set<String> {
        val sigBytesList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { it.toByteArray() }.orEmpty()
        }
        val digest = MessageDigest.getInstance("SHA-256")
        return sigBytesList.map { bytes ->
            digest.digest(bytes).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

object UpdateManifestEvaluator {
    fun isUpdateRequiredOrAvailable(
        installedVersionCode: Int,
        remoteVersionCode: Int,
        minimumSupportedVersion: Int
    ): Pair<Boolean, Boolean> {
        val hasNewer = remoteVersionCode > installedVersionCode
        val belowMinimum = installedVersionCode < minimumSupportedVersion
        return hasNewer to belowMinimum
    }
}
