package com.gojo.assistant.vision

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions

/**
 * Live camera frames: on-device face detection plus a rolling JPEG the assistant can
 * look at when the user asks. Nothing here uploads; the ViewModel decides that, and
 * only with cloud-vision consent.
 */
class VisionController(context: Context) {

    private val appContext = context.applicationContext

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setMinFaceSize(0.12f)
            .build()
    )

    val cameraController: LifecycleCameraController = LifecycleCameraController(appContext).apply {
        setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
    }

    private val executor = ContextCompat.getMainExecutor(appContext)
    private var lastFaces = 0

    fun bind(owner: LifecycleOwner) {
        runCatching {
            cameraController.setImageAnalysisAnalyzer(executor) { proxy -> analyse(proxy) }
            cameraController.bindToLifecycle(owner)
            VisionBus.setWatching(true)
        }
    }

    fun unbind() {
        runCatching { cameraController.clearImageAnalysisAnalyzer() }
        runCatching { cameraController.unbind() }
        VisionBus.setWatching(false)
    }

    fun useFrontCamera() {
        cameraController.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
    }

    fun useBackCamera() {
        cameraController.cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    }

    private fun analyse(proxy: ImageProxy) {
        try {
            val bitmap = proxy.toBitmap()
            val rotated = VisionBus.rotate(bitmap, proxy.imageInfo.rotationDegrees)
            val small = VisionBus.downscale(rotated, 640)
            VisionBus.publish(VisionBus.encode(small), lastFaces)
            detector.process(InputImage.fromBitmap(small, 0))
                .addOnSuccessListener { faces ->
                    lastFaces = faces.size
                    VisionBus.publish(VisionBus.encode(small), faces.size)
                }
        } catch (_: Exception) {
            // A dropped frame is fine; the next one is ~100ms away.
        } finally {
            proxy.close()
        }
    }

    fun release() {
        unbind()
        runCatching { detector.close() }
    }
}
