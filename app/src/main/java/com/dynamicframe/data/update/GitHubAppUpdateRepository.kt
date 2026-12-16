package com.dynamicframe.data.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dynamicframe.BuildConfig
import com.dynamicframe.data.remote.github.GitHubReleasesApi
import com.dynamicframe.domain.model.AppUpdateDownload
import com.dynamicframe.domain.model.AppUpdateInfo
import com.dynamicframe.domain.repository.AppUpdateRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Busca la última versión en GitHub Releases (`release.yml` publica
 * `DynamicFrame-vX.Y.Z-tv.apk` y `DynamicFrame-vX.Y.Z-mobile.apk`), la descarga
 * y abre el instalador del sistema.
 */
@Singleton
class GitHubAppUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: GitHubReleasesApi,
    okHttpClient: OkHttpClient,
) : AppUpdateRepository {

    private val downloadClient: OkHttpClient = okHttpClient.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override val currentVersion: String = BuildConfig.VERSION_NAME

    override val isDebugBuild: Boolean = BuildConfig.DEBUG

    private val assetSuffix: String = if (BuildConfig.IS_TV) "-tv.apk" else "-mobile.apk"

    override suspend fun fetchLatestRelease(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val release = api.latestRelease(REPO_OWNER, REPO_NAME)
            val tag = release.tagName?.takeIf { it.isNotBlank() }
                ?: throw IOException("La versión publicada no tiene número.")
            val asset = release.assets.orEmpty().firstOrNull {
                it.name?.endsWith(assetSuffix, ignoreCase = true) == true && !it.downloadUrl.isNullOrBlank()
            } ?: throw IOException("La versión $tag no incluye el APK para este dispositivo.")
            AppUpdateInfo(
                versionName = tag.removePrefix("v").removePrefix("V"),
                notes = release.body.orEmpty().trim(),
                downloadUrl = asset.downloadUrl!!,
                sizeBytes = asset.size,
                releasePageUrl = release.htmlUrl.orEmpty(),
            )
        }.recoverCatching { e ->
            throw IOException(friendlyMessage(e), e)
        }
    }

    override fun download(info: AppUpdateInfo): Flow<AppUpdateDownload> = flow {
        val dir = updatesDir().apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val target = File(dir, "DynamicFrame-${info.versionName}$assetSuffix")
        val partial = File(dir, target.name + ".part")

        emit(AppUpdateDownload.InProgress(0f))
        val request = Request.Builder().url(info.downloadUrl).build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Descarga fallida (HTTP ${response.code}).")
            val body = response.body ?: throw IOException("Descarga vacía.")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes.takeIf { it > 0 }
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    var lastEmitted = -1
                    while (input.read(buffer).also { read = it } != -1) {
                        currentCoroutineContext().ensureActive()
                        output.write(buffer, 0, read)
                        done += read
                        if (total != null) {
                            val percent = ((done * 100) / total).toInt()
                            if (percent != lastEmitted) {
                                lastEmitted = percent
                                emit(AppUpdateDownload.InProgress((done.toFloat() / total).coerceIn(0f, 1f)))
                            }
                        } else if (lastEmitted == -1) {
                            lastEmitted = 0
                            emit(AppUpdateDownload.InProgress(null))
                        }
                    }
                }
            }
        }
        if (!partial.renameTo(target)) throw IOException("No se pudo guardar el APK.")
        // API < 24: el instalador lee la ruta directamente (file://).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) target.setReadable(true, false)
        emit(AppUpdateDownload.Completed(target.absolutePath))
    }.flowOn(Dispatchers.IO)

    override fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    override fun openInstallPermissionSettings(): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@runCatching
        val direct = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(direct)
        } catch (_: ActivityNotFoundException) {
            // Algunos Android TV no tienen esa pantalla: ajustes de seguridad generales.
            try {
                context.startActivity(
                    Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: ActivityNotFoundException) {
                throw IOException(
                    "Este TV no permite abrir el ajuste. Ve a Ajustes › Apps › Acceso especial › " +
                        "Instalar apps desconocidas y activa DynamicFrame."
                )
            }
        }
    }

    override fun launchInstaller(filePath: String): Result<Unit> = runCatching {
        val file = File(filePath)
        if (!file.exists()) throw IOException("El APK descargado ya no existe; vuelve a descargarlo.")
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        } else {
            Uri.fromFile(file)
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            throw IOException("Este dispositivo no tiene instalador de paquetes disponible.")
        }
    }

    private fun updatesDir(): File =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            File(context.cacheDir, "updates")
        } else {
            File(context.externalCacheDir ?: context.cacheDir, "updates")
        }

    private fun friendlyMessage(e: Throwable): String = when {
        e is retrofit2.HttpException && e.code() == 404 -> "Aún no hay versiones publicadas."
        e is retrofit2.HttpException && e.code() == 403 -> "GitHub limitó las consultas; prueba en una hora."
        e is java.net.UnknownHostException -> "Sin conexión a internet."
        e is java.net.SocketTimeoutException -> "GitHub no respondió a tiempo."
        else -> e.message ?: "No se pudo comprobar la versión."
    }

    companion object {
        const val REPO_OWNER = "zilongsys"
        const val REPO_NAME = "DynamicFrame"
        private const val APK_MIME = "application/vnd.android.package-archive"
    }
}
