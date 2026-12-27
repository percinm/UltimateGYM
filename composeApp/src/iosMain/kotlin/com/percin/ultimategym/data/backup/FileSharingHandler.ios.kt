package com.percin.ultimategym.data.backup

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.darwin.NSObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_BACKUP_BYTES = 10L * 1024 * 1024

actual class FileSharingHandler {

    // UIDocumentPicker delegate'i zayif referansla tutar; secim bitene kadar burada yasatilir.
    private var pickerDelegate: UIDocumentPickerDelegateProtocol? = null

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun shareJsonFile(fileName: String, jsonContent: String, shareTitle: String) {
        val tempDir  = NSTemporaryDirectory()
        val filePath = "$tempDir$fileName"
        val nsString = jsonContent as NSString
        nsString.writeToFile(filePath, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        val fileUrl  = NSURL.fileURLWithPath(filePath)

        suspendCancellableCoroutine { cont ->
            val activityVC = UIActivityViewController(
                activityItems        = listOf(fileUrl),
                applicationActivities = null
            )
            activityVC.completionWithItemsHandler = { _, _, _, _ ->
                if (cont.isActive) cont.resume(Unit)
            }
            val rootVC = UIApplication.sharedApplication.keyWindow?.rootViewController
            rootVC?.presentViewController(activityVC, animated = true, completion = null)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun saveJsonFile(fileName: String, jsonContent: String): Boolean {
        val filePath = NSTemporaryDirectory() + fileName
        val written  = (jsonContent as NSString)
            .writeToFile(filePath, atomically = true, encoding = NSUTF8StringEncoding, error = null)
        val rootVC   = UIApplication.sharedApplication.keyWindow?.rootViewController
        check(written && rootVC != null)

        return suspendCancellableCoroutine { cont ->
            val picker = UIDocumentPickerViewController(
                forExportingURLs = listOf(NSURL.fileURLWithPath(filePath)),
                asCopy           = true
            )
            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>
                ) { if (cont.isActive) cont.resume(true) }
                override fun documentPickerWasCancelled(
                    controller: UIDocumentPickerViewController
                ) { if (cont.isActive) cont.resume(false) }
            }
            pickerDelegate  = delegate
            picker.delegate = delegate
            rootVC.presentViewController(picker, animated = true, completion = null)
        }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual suspend fun pickJsonFile(): String? =
        suspendCancellableCoroutine { cont ->
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = listOf(UTTypeJSON),
                asCopy                 = true
            )
            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>
                ) {
                    val url  = didPickDocumentsAtURLs.firstOrNull() as? NSURL
                    val path = url?.path
                    val size = path?.let {
                        NSFileManager.defaultManager.attributesOfItemAtPath(it, error = null)
                            ?.get(NSFileSize) as? NSNumber
                    }?.longLongValue
                    val text = if (path != null && size != null && size <= MAX_BACKUP_BYTES) {
                        NSString.stringWithContentsOfFile(path, encoding = NSUTF8StringEncoding, error = null)
                    } else null
                    // Mesajsiz hata: arayuz kendi "dosya okunamadi" metnini gosterir.
                    if (text != null) cont.resume(text) else cont.resumeWithException(IllegalStateException())
                }
                override fun documentPickerWasCancelled(
                    controller: UIDocumentPickerViewController
                ) { cont.resume(null) }
            }
            pickerDelegate  = delegate
            picker.delegate = delegate
            val rootVC = UIApplication.sharedApplication.keyWindow?.rootViewController
            rootVC?.presentViewController(picker, animated = true, completion = null)
        }
}