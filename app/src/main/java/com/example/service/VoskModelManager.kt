package com.example.service

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

sealed interface VoskModelState {
    data object NotInstalled : VoskModelState
    data class Downloading(val progressPercent: Int, val label: String) : VoskModelState
    data class Installed(val modelPath: String, val sizeMb: Int) : VoskModelState
    data class Error(val message: String) : VoskModelState
}

class VoskModelManager(private val context: Context) {

    companion object {
        const val MODEL_DIR_NAME = "vosk-model-es"
        const val DEFAULT_MODEL_URL =
            "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
    }

    private val modelDir = File(context.filesDir, MODEL_DIR_NAME)

    private val _state = MutableStateFlow(checkInstalledState())
    val state: StateFlow<VoskModelState> = _state.asStateFlow()

    fun isModelInstalled(): Boolean = findValidModelRoot(modelDir) != null

    fun getModelPath(): String? = findValidModelRoot(modelDir)?.absolutePath

    fun refreshState() {
        _state.value = checkInstalledState()
    }

    private fun checkInstalledState(): VoskModelState {
        val root = findValidModelRoot(modelDir)
        return if (root != null) {
            val sizeBytes = root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            VoskModelState.Installed(
                modelPath = root.absolutePath,
                sizeMb = (sizeBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
            )
        } else {
            VoskModelState.NotInstalled
        }
    }

    private fun findValidModelRoot(base: File): File? {
        if (!base.exists() || !base.isDirectory) return null
        if (File(base, "am/final.mdl").exists() || File(base, "conf/model.conf").exists()) {
            return base
        }
        val nested = base.listFiles()?.firstOrNull { child ->
            child.isDirectory &&
                (File(child, "am/final.mdl").exists() || File(child, "conf/model.conf").exists())
        }
        return nested
    }

    suspend fun downloadOfficialSpanishModel(url: String = DEFAULT_MODEL_URL) =
        withContext(Dispatchers.IO) {
            _state.value = VoskModelState.Downloading(0, "Conectando con servidor Vosk...")
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()

            val tempZip = File(context.cacheDir, "vosk_es_tmp.zip")
            try {
                val request = Request.Builder().url(url).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code} al descargar modelo Vosk")
                    }
                    val body = response.body ?: throw IllegalStateException("Respuesta vacía")
                    val total = body.contentLength()
                    var downloaded = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempZip).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val pct = ((downloaded * 90) / total).toInt().coerceIn(1, 90)
                                    _state.value = VoskModelState.Downloading(
                                        pct,
                                        "Descargando modelo Vosk ES ($pct%)..."
                                    )
                                }
                            }
                        }
                    }
                }

                _state.value = VoskModelState.Downloading(94, "Descomprimiendo modelo offline...")
                tempZip.inputStream().use { extractZipSafely(it) }
                _state.value = checkInstalledState()
                if (_state.value !is VoskModelState.Installed) {
                    _state.value = VoskModelState.Error("El archivo ZIP no contiene un modelo Vosk válido.")
                }
            } catch (e: Exception) {
                _state.value = VoskModelState.Error(
                    e.localizedMessage ?: "Error descargando el modelo Vosk."
                )
            } finally {
                tempZip.delete()
            }
        }

    suspend fun importModelZip(uri: Uri) = withContext(Dispatchers.IO) {
        _state.value = VoskModelState.Downloading(50, "Importando modelo Vosk local...")
        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("No se pudo abrir el archivo seleccionado.")
            stream.use { extractZipSafely(it) }
            _state.value = checkInstalledState()
            if (_state.value !is VoskModelState.Installed) {
                _state.value = VoskModelState.Error("El ZIP seleccionado no es un modelo Vosk válido.")
            }
        } catch (e: Exception) {
            _state.value = VoskModelState.Error(
                e.localizedMessage ?: "Error al importar modelo Vosk."
            )
        }
    }

    suspend fun removeModel() = withContext(Dispatchers.IO) {
        modelDir.deleteRecursively()
        _state.value = VoskModelState.NotInstalled
    }

    private fun extractZipSafely(inputStream: InputStream) {
        if (modelDir.exists()) {
            modelDir.deleteRecursively()
        }
        modelDir.mkdirs()
        val canonicalTarget = modelDir.canonicalPath + File.separator

        ZipInputStream(inputStream).use { zis ->
            val buffer = ByteArray(16 * 1024)
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(modelDir, entry.name)
                // Guard against Zip Slip path traversal
                if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                    throw SecurityException("Entrada ZIP inválida: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val count = zis.read(buffer)
                            if (count == -1) break
                            fos.write(buffer, 0, count)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
