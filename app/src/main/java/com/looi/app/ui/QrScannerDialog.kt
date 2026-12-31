package com.looi.app.ui

import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun QrScannerDialog(
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
    onScannerActive: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scanned = remember { AtomicBoolean(false) }
    val currentOnResult = rememberUpdatedState(onResult)
    val currentOnScannerActive = rememberUpdatedState(onScannerActive)
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    BackHandler { onDismiss() }
    DisposableEffect(owner) {
        var disposed = false
        var provider: ProcessCameraProvider? = null
        var executor: ExecutorService? = null
        var scanner: com.google.mlkit.vision.barcode.BarcodeScanner? = null
        var previewUseCase: Preview? = null
        var analysisUseCase: ImageAnalysis? = null
        currentOnScannerActive.value(true)
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed) return@addListener
            try {
                val prov = future.get()
                if (disposed) return@addListener
                provider = prov
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                previewUseCase = preview
                val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysisUseCase = analysis
                val exec = Executors.newSingleThreadExecutor()
                executor = exec
                val bc = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
                scanner = bc
                analysis.setAnalyzer(exec) { proxy ->
                    if (disposed || scanned.get()) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                    bc.process(img).addOnSuccessListener { bars ->
                        if (disposed || scanned.get()) return@addOnSuccessListener
                        val raw = bars.firstOrNull()?.rawValue
                        if (!raw.isNullOrBlank() && scanned.compareAndSet(false, true)) {
                            ContextCompat.getMainExecutor(context).execute {
                                if (!disposed) currentOnResult.value(raw)
                            }
                        }
                    }.addOnCompleteListener { proxy.close() }
                }
                prov.unbindAll()
                prov.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) {
                try { scanner?.close() } catch (_: Exception) {}
                try { executor?.shutdown() } catch (_: Exception) {}
                scanner = null
                executor = null
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            scanned.set(true)
            val prov = provider
            val preview = previewUseCase
            val analysis = analysisUseCase
            try {
                if (prov != null && preview != null && analysis != null) prov.unbind(preview, analysis)
            } catch (_: Exception) {}
            try { executor?.shutdown() } catch (_: Exception) {}
            try { scanner?.close() } catch (_: Exception) {}
            currentOnScannerActive.value(false)
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Escanear QR do PC", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Aponte para o QR Code exibido na bandeja do pc-agent", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Fechar", tint = Color.White)
            }
        }
    }
}
