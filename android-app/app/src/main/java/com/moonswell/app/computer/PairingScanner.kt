package com.moonswell.app.computer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.TextureView
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal object PairingQr {
    private fun decode(bitmap: BinaryBitmap, hint: DecodeHintType): String? = try {
        val result = QRCodeReader().decode(bitmap, mapOf(hint to true))
        result.text?.takeIf { it.length <= 6200 }
    } catch (_: ReaderException) {
        null
    } catch (_: RuntimeException) {
        // Treat malformed input or a failed grid sample as a miss on the camera worker.
        null
    }

    private fun read(source: LuminanceSource): String? {
        // With a dense, clean QR export the perspective detector can pick the wrong alignment
        // pattern. Sample the same grid as a pure barcode before reporting a format error.
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        return decode(bitmap, DecodeHintType.TRY_HARDER) ?: decode(bitmap, DecodeHintType.PURE_BARCODE)
    }

    fun fromPixels(pixels: IntArray, w: Int, h: Int): String? {
        val source = RGBLuminanceSource(w, h, pixels)
        return read(source) ?: read(source.invert())
    }

    fun open(context: Context, uri: Uri): String {
        ensure(uri.scheme == "content",LinkProblem.FORMAT)
        val source = ImageDecoder.createSource(context.contentResolver,uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val edge = max(info.size.width,info.size.height)
            ensure(edge in 1..20_000, LinkProblem.FORMAT)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            if (edge > 2048) decoder.setTargetSampleSize((edge+2047)/2048)
        }
        return try {
            val pixels = IntArray(bitmap.width*bitmap.height)
            bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            fromPixels(pixels,bitmap.width,bitmap.height) ?: throw LinkError(LinkProblem.FORMAT)
        } finally { bitmap.recycle() }
    }

    fun frame(luma: ByteArray, w: Int, h: Int): String? {
        val size = min(w,h)
        return read(PlanarYUVLuminanceSource(luma,w,h,(w-size)/2,(h-size)/2,size,size,false))
    }
}

/** Only live while the pairing sheet is visible and resumed. No frame is written to disk. */
internal class PairingScanner(
    context: Context,
    private val found: (String) -> Unit,
    private val unavailable: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {
    private val thread = HandlerThread("PairingQr").apply { start() }
    private val work = Handler(thread.looper)
    private val closed = AtomicBoolean()
    private val done = AtomicBoolean()
    private var device: CameraDevice? = null
    private var preview: Surface? = null
    private var reader: ImageReader? = null
    private var lastFrame: Long = 0L
    private var previewRatio = 1f

    init { surfaceTextureListener = this }

    fun release() {
        if (closed.getAndSet(true)) return
        work.post {
            device?.close()
            reader?.close()
            preview?.release()
            thread.quitSafely()
        }
    }

    private fun failed() {
        if (!closed.get() && done.compareAndSet(false,true)) post { if (!closed.get()) unavailable() }
    }

    private fun decode(source: ImageReader) {
        if (closed.get() || done.get()) return
        val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return
        image.use {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastFrame < 175L) return
            lastFrame = now
            val plane = image.planes.firstOrNull() ?: return
            val stride = plane.rowStride
            val buffer = plane.buffer
            val w = image.width
            val h = image.height
            if (plane.pixelStride != 1 || stride < w || buffer.remaining() < (h-1)*stride+w) return
            val base = buffer.position()
            val luma = ByteArray(w*h)
            for (y in 0 until h) {
                buffer.position(base + y*stride)
                buffer.get(luma,y*w,w)
            }
            val text = PairingQr.frame(luma,w,h) ?: return
            if (done.compareAndSet(false,true)) post { if (!closed.get()) found(text) }
        }
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean { release(); return true }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture,w: Int,h: Int) = transform(w,h)

    private fun transform(w: Int, h: Int) {
        if (h <= 0 || w <= 0) return
        val wide = display?.rotation in listOf(Surface.ROTATION_90,Surface.ROTATION_270)
        val frameRatio = if (wide) previewRatio else 1f / previewRatio
        val scale = frameRatio*h/w
        setTransform(Matrix().apply {
            setScale(max(scale,1f),max(1f/scale,1f),w*.5f,h*.5f)
            if (wide) postRotate(if (display?.rotation == Surface.ROTATION_90) -90f else 90f,w*.5f,h*.5f)
        })
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    override fun onSurfaceTextureAvailable(texture: SurfaceTexture,w: Int,h: Int) {
        if (closed.get()) return
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            failed()
            return
        }
        work.post {
            runCatching {
                val manager = context.getSystemService(CameraManager::class.java)
                val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
                    ?: manager.cameraIdList.first()
                val config = manager.getCameraCharacteristics(id)
                val map = config.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: error("camera")
                val available = map.getOutputSizes(SurfaceTexture::class.java).toSet()
                val size = map.getOutputSizes(ImageFormat.YUV_420_888).filter { it in available &&
                    it.width <= 1920 && it.height <= 1440 }.minByOrNull {
                        abs(it.width-1280)+abs(it.height-960)
                    } ?: error("camera")
                texture.setDefaultBufferSize(size.width,size.height)
                post { previewRatio = size.width.toFloat()/size.height; transform(w,h) }
                val output = ImageReader.newInstance(size.width,size.height,ImageFormat.YUV_420_888,3)
                reader = output
                output.setOnImageAvailableListener(::decode,work)
                val view = Surface(texture)
                preview = view
                if (closed.get()) return@runCatching
                manager.openCamera(id,object : CameraDevice.StateCallback() {
                    override fun onError(camera: CameraDevice,error: Int) { camera.close(); failed() }
                    override fun onDisconnected(camera: CameraDevice) { camera.close(); failed() }
                    override fun onOpened(camera: CameraDevice) {
                        if (closed.get()) { camera.close(); return }
                        device = camera
                        runCatching {
                            camera.createCaptureSession(listOf(view,output.surface),object : CameraCaptureSession.StateCallback() {
                                override fun onConfigureFailed(session: CameraCaptureSession) = failed()
                                override fun onConfigured(session: CameraCaptureSession) {
                                    if (closed.get()) { session.close();return }
                                    runCatching {
                                        val request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(view)
                                            addTarget(output.surface)
                                            if (config.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
                                                    ?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true) {
                                                set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                            }
                                        }
                                        session.setRepeatingRequest(request.build(),null,work)
                                    }.onFailure { failed() }
                                }
                            },work)
                        }.onFailure { failed() }
                    }
                },work)
            }.onFailure { failed() }
        }
    }
}
