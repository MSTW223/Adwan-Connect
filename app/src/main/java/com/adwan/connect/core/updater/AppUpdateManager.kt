package com.adwan.connect.core.updater

import android.content.Context
import android.content.Intent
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
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) : UpdaterRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun checkForUpdate(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(BuildConfig.UPDATE_MANIFEST_URL)
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                val body = response.body?.string() ?: error("Empty response")
                val info = json.decodeFromString<AppUpdateInfo>(body)
                if (info.versionCode > BuildConfig.VERSION_CODE) info else null
            }
        }
    }

    override fun downloadApk(apkUrl: String, versionName: String): Flow<UpdateDownloadState> = flow {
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
                val apkFile = File(updatesDir, "adwan-connect-$versionName.apk")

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
                emit(UpdateDownloadState.Completed(apkFile))
            }
        } catch (e: Exception) {
            emit(UpdateDownloadState.Failed(e.message ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun launchApkInstaller(apkFile: File) {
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
}
