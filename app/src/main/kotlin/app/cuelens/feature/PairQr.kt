package app.cuelens.feature

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.cuelens.R
import app.cuelens.domain.Invitation
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal fun qrMatrix(invite: Invitation) = QRCodeWriter().encode(invite.qr(), BarcodeFormat.QR_CODE, 1, 1)

@Composable
internal fun InvitationImage(invite: Invitation) {
    val matrix = remember(invite.qr()) { qrMatrix(invite) }
    Canvas(Modifier.size(248.dp)) {
        val cell = kotlin.math.floor(size.minDimension / matrix.width)
        val edge = (size.minDimension - cell * matrix.width) / 2
        drawRect(Color.White)
        for (x in 0 until matrix.width) for (y in 0 until matrix.height) {
            if (matrix[x, y]) drawRect(Color.Black, Offset(edge + cell * x, edge + cell * y), Size(cell, cell))
        }
    }
}

private fun decode(frame: ImageProxy): Invitation? {
    val plane = frame.planes[0]
    val buffer = plane.buffer
    val width = frame.width
    val height = frame.height
    val pixels = ByteArray(width * height)
    for (line in 0 until height) {
        buffer.position(line * plane.rowStride)
        buffer.get(pixels, line * width, width)
    }
    val image = PlanarYUVLuminanceSource(pixels, width, height, 0, 0, width, height, false)
    val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(image)))
    return Invitation.parse(result.text)
}

@Composable
internal fun ScanCamera(found: (Invitation) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    var error by remember { mutableStateOf(false) }
    var invalid by remember { mutableStateOf(false) }
    if (error) Text(stringResource(R.string.qr_scan_error))
    else {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().height(275.dp))
        if (invalid) Text(stringResource(R.string.invalid_code))
        DisposableEffect(view, owner) {
            val live = AtomicBoolean(true)
            val executor = Executors.newSingleThreadExecutor()
            val controller = LifecycleCameraController(context)
            fun fail() { if (live.get()) error = true }
            try {
                controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
                controller.setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                controller.setImageAnalysisAnalyzer(executor) { frame ->
                    try {
                        val invite = decode(frame)
                        if (invite != null) view.post { if (live.compareAndSet(true, false)) found(invite) }
                    } catch (_: ReaderException) {
                        // No decodable QR in this frame. The next image is independent.
                    } catch (_: IllegalArgumentException) {
                        view.post { if (live.get()) invalid = true }
                    } catch (_: RuntimeException) {
                        view.post { fail() }
                    } finally {
                        frame.close()
                    }
                }
                view.controller = controller
                controller.bindToLifecycle(owner)
                val ready = controller.initializationFuture
                ready.addListener({ try { ready.get() } catch (_: Exception) { fail() } }, context.mainExecutor)
            } catch (_: RuntimeException) { fail() }
            onDispose {
                live.set(false)
                controller.clearImageAnalysisAnalyzer()
                view.controller = null
                controller.unbind()
                executor.shutdown()
            }
        }
    }
}
