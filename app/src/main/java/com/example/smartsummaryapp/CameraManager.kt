package com.example.smartsummaryapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.inject.Inject

/**
 * CameraX ka sara kaam yahan hoga.
 * Fragment sirf startCamera() aur takePhoto() call karega.
 */
class CameraManager @Inject constructor() {

    // ImageCapture use case — photo lene ke liye
    private var imageCapture: ImageCapture? = null

    // Background thread — camera operations main thread pe nahi honge
    private lateinit var cameraExecutor: ExecutorService

    /**
     * Camera initialize karo aur PreviewView se connect karo.
     *
     * @param context         Application context
     * @param lifecycleOwner  Fragment/Activity — camera lifecycle se bind hoga
     * @param previewView     XML mein wala PreviewView
     * @param onError         Kuch gadbad ho toh callback
     */
    fun startCamera(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        onError: (String) -> Unit
    ) {
        cameraExecutor = Executors.newSingleThreadExecutor()

        // ProcessCameraProvider — camera hardware se connection manage karta hai
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                // ── Use Case 1: Preview ──────────────────────────────
                // Yeh PreviewView mein live feed dikhata hai
                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                // ── Use Case 2: ImageCapture ─────────────────────────
                // Yeh actual photo lene ke liye hai
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        // MINIMIZE_LATENCY = fast capture, quality thodi kam
                        // MAXIMIZE_QUALITY = slow but better — OCR ke liye better!
                        ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    )
                    .build()

                // ── Camera Selector ──────────────────────────────────
                // Rear camera use karo — text scan ke liye rear better hai
                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                // ── Bind to Lifecycle ────────────────────────────────
                // Pehle unbind karo — warna "already bound" error aayega
                cameraProvider.unbindAll()

                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,        // live preview
                    imageCapture    // photo capture
                )

            } catch (e: Exception) {
                onError("Camera start nahi hua: ${e.message}")
            }

        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Photo lo aur Bitmap return karo.
     * Yeh Bitmap seedha OcrHelper mein jayega.
     *
     * @param context    Temp file banana ke liye
     * @param onSuccess  Bitmap milne pe callback
     * @param onError    Failure pe callback
     */
    fun takePhoto(
        context: Context,
        onSuccess: (Bitmap) -> Unit,
        onError: (String) -> Unit
    ) {
        // ImageCapture initialize nahi hai toh return
        val imageCaptureRef = imageCapture ?: run {
            onError("Camera abhi ready nahi hai")
            return
        }

        // Temp file banao — cache directory mein
        val photoFile = File(
            context.cacheDir,
            "smart_summary_${System.currentTimeMillis()}.jpg"
        )

        // OutputFileOptions — photo kahan save hogi
        val outputOptions = ImageCapture.OutputFileOptions
            .Builder(photoFile)
            .build()

        // ── Actual Photo Capture ──────────────────────────────────────
        imageCaptureRef.takePicture(
            outputOptions,
            cameraExecutor,   // background thread pe chalega
            object : ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    // File se Bitmap banao
                    val bitmap = photoFile
                        .toBitmap()
                        .rotateIfNeeded()   // orientation fix karo

                    // Temp file delete karo — space bachao
                    photoFile.delete()

                    // Success callback — main thread pe
                    onSuccess(bitmap)
                }

                override fun onError(exception: ImageCaptureException) {
                    photoFile.delete()
                    onError("Photo nahi li gayi: ${exception.message}")
                }
            }
        )
    }

    /**
     * Camera band karo — Fragment destroy hone pe call karo.
     */
    fun shutdown() {
        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdown()
        }
    }

    // ── Private Extension Functions ───────────────────────────────────

    private fun File.toBitmap(): Bitmap =
        BitmapFactory.decodeFile(absolutePath)

    /**
     * Phone portrait mein ho lekin camera landscape capture kare —
     * toh image sideways aati hai. Yeh fix karta hai.
     *
     * Simple fix: agar width > height hai toh 90 degree rotate karo.
     * Production mein EXIF data padho for accurate rotation.
     */
    private fun Bitmap.rotateIfNeeded(): Bitmap {
        return if (width > height) {
            val matrix = Matrix().apply { postRotate(90f) }
            Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
        } else {
            this
        }
    }
}