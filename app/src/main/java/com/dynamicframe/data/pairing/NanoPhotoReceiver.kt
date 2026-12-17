package com.dynamicframe.data.pairing

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.pairing.PhonePairing
import com.dynamicframe.domain.pairing.ReceiveTarget
import com.dynamicframe.domain.pairing.ReceivedFile
import com.dynamicframe.domain.repository.AppDebugLogger
import com.dynamicframe.domain.repository.PhotoReceiver
import com.dynamicframe.domain.security.PinAttemptLimiter
import dagger.hilt.android.qualifiers.ApplicationContext
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Servidor HTTP (NanoHTTPD) que solo existe mientras la pantalla «Recibir del móvil»
 * está abierta. Toda subida necesita el código de 6 cifras; tras 5 fallos se bloquea
 * un rato. Solo acepta fotos y vídeos y como mucho [PhonePairing.MAX_FILE_BYTES] por archivo.
 */
@Singleton
class NanoPhotoReceiver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val debug: AppDebugLogger,
) : PhotoReceiver {

    private val _received = MutableSharedFlow<ReceivedFile>(extraBufferCapacity = 64)
    override val received: SharedFlow<ReceivedFile> = _received.asSharedFlow()

    override val canWriteGallery: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    private var server: Server? = null

    private fun appFolder(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        return File(base, APP_FOLDER_NAME).apply { mkdirs() }
    }

    override fun appFolderUri(): String = Uri.fromFile(appFolder()).toString()

    override suspend fun start(code: String, target: ReceiveTarget): Result<String> = withContext(Dispatchers.IO) {
        stop()
        val host = localIpv4() ?: return@withContext Result.failure(
            IllegalStateException("No hay conexión a la red de casa (wifi o cable).")
        )
        var lastError: Throwable? = null
        for (port in PORTS) {
            val candidate = Server(port, code, target)
            try {
                candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
                server = candidate
                debug.i("Pairing", "Servidor abierto en $host:$port destino=$target")
                return@withContext Result.success("http://$host:$port")
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("No se pudo abrir el servidor."))
    }

    override fun stop() {
        server?.let {
            runCatching { it.stop() }
            debug.i("Pairing", "Servidor cerrado")
        }
        server = null
    }

    /** Primera IPv4 privada (wifi o Ethernet) del dispositivo. */
    private fun localIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .sortedBy { iface ->
                when {
                    iface.name.startsWith("wlan") -> 0
                    iface.name.startsWith("eth") -> 1
                    else -> 2
                }
            }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()

    private inner class Server(
        port: Int,
        private val code: String,
        private val target: ReceiveTarget,
    ) : NanoHTTPD(port) {

        private val limiter = PinAttemptLimiter(maxAttempts = 5, lockoutMillis = 60_000L)

        override fun serve(session: IHTTPSession): Response = try {
            when {
                session.method == Method.GET && (session.uri == "/" || session.uri == "/index.html") ->
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", PhonePairingPage.HTML)
                session.method == Method.POST && session.uri == "/check" ->
                    authorize(session) ?: text(Response.Status.OK, "ok")
                session.method == Method.POST && session.uri == "/upload" ->
                    authorize(session) ?: upload(session)
                else -> text(Response.Status.NOT_FOUND, "No encontrado")
            }
        } catch (e: Exception) {
            debug.w("Pairing", "Error atendiendo ${session.uri}: ${e.message}")
            text(Response.Status.INTERNAL_ERROR, "Error en el marco")
        }

        /** `null` si el código es correcto; si no, la respuesta de error. */
        private fun authorize(session: IHTTPSession): Response? = synchronized(limiter) {
            val now = System.currentTimeMillis()
            val wait = limiter.remainingLockMillis(now)
            if (wait > 0) {
                return text(
                    Response.Status.FORBIDDEN,
                    "Demasiados intentos. Espera ${(wait / 1000) + 1} s.",
                ).closing()
            }
            if (PhonePairing.codeMatches(code, session.headers["x-pair-code"])) {
                limiter.registerSuccess()
                null
            } else {
                limiter.registerFailure(now)
                text(Response.Status.FORBIDDEN, "Código incorrecto.").closing()
            }
        }

        private fun upload(session: IHTTPSession): Response {
            val rawName = session.headers["x-file-name"]
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                ?: return text(Response.Status.BAD_REQUEST, "Falta el nombre del archivo.").closing()
            val type = PhonePairing.mediaTypeOf(rawName)
                ?: return text(Response.Status.BAD_REQUEST, "Solo fotos o vídeos.").closing()
            val length = session.headers["content-length"]?.toLongOrNull()
                ?: return text(Response.Status.BAD_REQUEST, "Falta el tamaño.").closing()
            if (length <= 0 || length > PhonePairing.MAX_FILE_BYTES) {
                return text(Response.Status.BAD_REQUEST, "Archivo demasiado grande (máx. 300 MB).").closing()
            }
            val fileName = PhonePairing.safeFileName(rawName, System.currentTimeMillis())
            val saved = when (target) {
                ReceiveTarget.APP_FOLDER -> saveToAppFolder(session.inputStream, length, fileName)
                ReceiveTarget.GALLERY -> saveToGallery(session.inputStream, length, fileName, type)
            }
            if (!saved) return text(Response.Status.INTERNAL_ERROR, "No se pudo guardar.").closing()
            _received.tryEmit(ReceivedFile(rawName, type))
            debug.i("Pairing", "Recibido $fileName ($length bytes)")
            return text(Response.Status.OK, "ok")
        }

        private fun saveToAppFolder(input: InputStream, length: Long, fileName: String): Boolean {
            val dir = appFolder()
            val part = File(dir, "$fileName.part")
            return try {
                part.outputStream().use { copyExactly(input, it, length) }
                part.renameTo(File(dir, fileName))
            } catch (e: Exception) {
                part.delete()
                false
            }
        }

        private fun saveToGallery(input: InputStream, length: Long, fileName: String, type: MediaType): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
            val resolver = context.contentResolver
            val ext = fileName.substringAfterLast('.', "")
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: if (type == MediaType.IMAGE) "image/jpeg" else "video/mp4"
            val collection = if (type == MediaType.IMAGE) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    if (type == MediaType.IMAGE) "${Environment.DIRECTORY_PICTURES}/DynamicFrame"
                    else "${Environment.DIRECTORY_MOVIES}/DynamicFrame",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return false
            return try {
                resolver.openOutputStream(uri)?.use { copyExactly(input, it, length) }
                    ?: throw IllegalStateException("sin salida")
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                true
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                false
            }
        }

        /** Copia exactamente [length] bytes: el resto de la conexión no se toca. */
        private fun copyExactly(input: InputStream, output: OutputStream, length: Long) {
            val buffer = ByteArray(64 * 1024)
            var remaining = length
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (read < 0) throw IllegalStateException("Subida incompleta")
                output.write(buffer, 0, read)
                remaining -= read
            }
        }

        private fun text(status: Response.IStatus, body: String): Response =
            newFixedLengthResponse(status, "text/plain; charset=utf-8", body)

        /** Tras un error el cuerpo no se ha leído: cerrar para no mezclarlo con la siguiente petición. */
        private fun Response.closing(): Response = apply { closeConnection(true) }
    }

    private companion object {
        const val APP_FOLDER_NAME = "Desde el móvil"
        val PORTS = 8765..8774
    }
}
