package com.percin.ultimategym.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

private const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

actual class FileSharingHandler(
    private val context: Context,
    private val activity: ComponentActivity
) {
    private var pickerCallback: ((Result<String?>) -> Unit)? = null

    private val pickFileLauncher: ActivityResultLauncher<Array<String>> =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val callback = pickerCallback
            pickerCallback = null
            if (uri == null) {
                callback?.invoke(Result.success(null))
                return@registerForActivityResult
            }
            CoroutineScope(Dispatchers.IO).launch {
                val result = runCatching<String?> { readLimited(uri) }
                withContext(Dispatchers.Main) { callback?.invoke(result) }
            }
        }

    // Icerik once buraya yazilir: dosya gezgini acikken activity yeniden
    // olusturulursa sonuc yeni handler'a gelir ve kayit yine tamamlanir.
    private val pendingSave = File(context.cacheDir, "pending_backup.json")
    private var saveCallback: ((Result<Boolean>) -> Unit)? = null

    // Kayit sirasi sonuc anahtarini belirler; pickFileLauncher'dan sonra kalmali.
    private val saveFileLauncher: ActivityResultLauncher<String> =
        activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            val callback = saveCallback
            saveCallback = null
            CoroutineScope(Dispatchers.IO).launch {
                val result = runCatching {
                    if (uri != null) writePendingTo(uri)
                    uri != null
                }
                pendingSave.delete()
                withContext(Dispatchers.Main) { callback?.invoke(result) }
            }
        }

    // "wt": var olan bir dosyanin uzerine yazilirsa eski icerik kalmasin.
    private fun writePendingTo(uri: Uri) {
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
        output.use { out -> pendingSave.inputStream().use { it.copyTo(out) } }
    }

    // Mesajsiz IOException: arayuz kendi "dosya okunamadi" metnini gosterir.
    private fun readLimited(uri: Uri): String {
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out    = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > MAX_BACKUP_BYTES) throw IOException()
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        } catch (e: Exception) {
            throw IOException(null, e)
        } ?: throw IOException()
        return bytes.decodeToString()
    }

    actual suspend fun shareJsonFile(fileName: String, jsonContent: String, shareTitle: String) {
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, fileName)
            file.writeText(jsonContent)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type    = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(
                    Intent.createChooser(intent, shareTitle)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    actual suspend fun saveJsonFile(fileName: String, jsonContent: String): Boolean {
        withContext(Dispatchers.IO) { pendingSave.writeText(jsonContent) }
        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                saveCallback = { if (cont.isActive) cont.resumeWith(it) }
                saveFileLauncher.launch(fileName)
            }
        }
    }

    actual suspend fun pickJsonFile(): String? =
        suspendCancellableCoroutine { cont ->
            pickerCallback = { if (cont.isActive) cont.resumeWith(it) }
            pickFileLauncher.launch(arrayOf("application/json", "*/*"))
        }
}