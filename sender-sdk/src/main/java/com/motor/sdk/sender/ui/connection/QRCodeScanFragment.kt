package com.motor.sdk.sender.ui.connection

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.motor.sdk.sender.R
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 二维码扫描Fragment
 */
class QRCodeScanFragment : Fragment() {
    
    private var previewView: PreviewView? = null
    private var cameraExecutor: ExecutorService? = null
    private var imageAnalyzer: ImageAnalysis? = null
    
    private var isScanning = true
    
    companion object {
        private const val TAG = "QRCodeScanFragment"
        
        fun newInstance() = QRCodeScanFragment()
    }
    
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_qr_scan, container, false)
    }
    
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        previewView = view.findViewById(R.id.preview_view)
        
        view.findViewById<View>(R.id.btn_back).setOnClickListener {
            activity?.onBackPressed()
        }
        
        cameraExecutor = Executors.newSingleThreadExecutor()
        startCamera()
    }
    
    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())
        
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            
            // Preview
            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(previewView?.surfaceProvider)
                }
            
            // ImageAnalysis
            imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor!!, QRCodeAnalyzer())
                }
            
            // 选择后置摄像头
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    viewLifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalyzer
                )
            } catch (e: Exception) {
                Log.e(TAG, "相机绑定失败", e)
                Toast.makeText(requireContext(), "相机启动失败", Toast.LENGTH_SHORT).show()
            }
            
        }, ContextCompat.getMainExecutor(requireContext()))
    }
    
    /**
     * 二维码分析器
     */
    private inner class QRCodeAnalyzer : ImageAnalysis.Analyzer {
        
        private val scanner = BarcodeScanning.getClient()
        
        @androidx.camera.core.ExperimentalGetImage
        override fun analyze(imageProxy: ImageProxy) {
            val mediaImage = imageProxy.image
            if (mediaImage != null && isScanning) {
                val image = InputImage.fromMediaImage(
                    mediaImage,
                    imageProxy.imageInfo.rotationDegrees
                )
                
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        for (barcode in barcodes) {
                            val rawValue = barcode.rawValue
                            if (rawValue != null && isScanning) {
                                isScanning = false
                                onQRCodeDetected(rawValue)
                                break
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "二维码识别失败", e)
                    }
                    .addOnCompleteListener {
                        imageProxy.close()
                    }
            } else {
                imageProxy.close()
            }
        }
    }
    
    private fun onQRCodeDetected(qrCode: String) {
        activity?.runOnUiThread {
            Toast.makeText(requireContext(), "识别到二维码", Toast.LENGTH_SHORT).show()
            
            // 通知Activity
            (activity as? DeviceConnectionActivity)?.onQRCodeScanned(qrCode)
        }
    }
    
    override fun onDestroyView() {
        super.onDestroyView()
        cameraExecutor?.shutdown()
        imageAnalyzer?.clearAnalyzer()
    }
}
