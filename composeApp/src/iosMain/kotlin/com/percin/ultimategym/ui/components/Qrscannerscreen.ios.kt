package com.percin.ultimategym.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.*
import platform.AVFoundation.*
import platform.CoreGraphics.CGRectZero
import platform.UIKit.*
import platform.darwin.NSObject

@ExperimentalForeignApi
@Composable
actual fun QrScannerScreen(
    onResult : (String) -> Unit,
    onDismiss: () -> Unit
) {
    var resultSent by remember { mutableStateOf(false) }

    val controller = remember {
        QrCaptureController(
            onQrDetected = { raw ->
                if (!resultSent) {
                    resultSent = true
                    onResult(raw)
                }
            },
            onDismiss = onDismiss
        )
    }

    // Ekran nasil kapanirsa kapansin kamera dursun.
    DisposableEffect(controller) {
        onDispose { controller.stop() }
    }

    UIKitView(
        factory    = { controller.view },
        modifier   = Modifier,
        update     = {},
        onRelease  = {},
        properties = UIKitInteropProperties(isInteractive = true, isNativeAccessibilityEnabled = true)
    )
}

@OptIn(ExperimentalForeignApi::class)
private class QrCaptureController(
    private val onQrDetected: (String) -> Unit,
    private val onDismiss   : () -> Unit
) : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {

    private val session        = AVCaptureSession()
    private val previewLayer   = AVCaptureVideoPreviewLayer(session = session)
    val view: UIView           = UIView(frame = CGRectZero.readValue())

    init {
        setupSession()
        setupPreview()
        setupCloseButton()
        session.startRunning()
    }

    fun stop() {
        if (session.isRunning()) session.stopRunning()
    }

    private fun setupSession() {
        val device = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return
        val input  = runCatching { AVCaptureDeviceInput(device = device, error = null) }.getOrNull() ?: return

        if (session.canAddInput(input)) session.addInput(input)

        val output = AVCaptureMetadataOutput()
        if (session.canAddOutput(output)) {
            session.addOutput(output)
            output.setMetadataObjectsDelegate(this, queue = platform.darwin.dispatch_get_main_queue())
            output.metadataObjectTypes = listOf(AVMetadataObjectTypeQRCode)
        }
    }

    private fun setupPreview() {
        previewLayer.videoGravity = AVLayerVideoGravityResizeAspectFill
        previewLayer.frame        = view.bounds
        view.layer.addSublayer(previewLayer)

        val overlayView = UIView(frame = view.bounds)
        overlayView.backgroundColor = UIColor.blackColor.colorWithAlphaComponent(0.0)
        view.addSubview(overlayView)
    }

    @OptIn(BetaInteropApi::class)
    private fun setupCloseButton() {
        val button = UIButton.buttonWithType(UIButtonTypeSystem)
        button.setTitle("✕", forState = UIControlStateNormal)
        button.setTitleColor(UIColor.whiteColor, forState = UIControlStateNormal)
        button.titleLabel?.font = UIFont.systemFontOfSize(20.0)
        button.backgroundColor  = UIColor.blackColor.colorWithAlphaComponent(0.5)
        button.layer.cornerRadius = 20.0
        button.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(button)

        NSLayoutConstraint.activateConstraints(listOf(
            button.topAnchor.constraintEqualToAnchor(view.safeAreaLayoutGuide.topAnchor, constant = 16.0),
            button.trailingAnchor.constraintEqualToAnchor(view.trailingAnchor, constant = -16.0),
            button.widthAnchor.constraintEqualToConstant(40.0),
            button.heightAnchor.constraintEqualToConstant(40.0)
        ))

        button.addTarget(
            target = object : NSObject() {
                @ObjCAction fun tapped() { session.stopRunning(); onDismiss() }
            },
            action = platform.objc.sel_registerName("tapped"),
            forControlEvents = UIControlEventTouchUpInside
        )
    }

    override fun captureOutput(
        output              : AVCaptureOutput,
        didOutputMetadataObjects: List<*>,
        fromConnection      : AVCaptureConnection
    ) {
        val qrObject = didOutputMetadataObjects
            .filterIsInstance<AVMetadataMachineReadableCodeObject>()
            .firstOrNull { it.type == AVMetadataObjectTypeQRCode }
            ?: return

        val raw = qrObject.stringValue ?: return
        session.stopRunning()
        onQrDetected(raw)
    }
}