package com.example.smartsummaryapp

import com.example.smartsummaryapp.databinding.FragmentCameraBinding


import android.Manifest
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class CameraFragment : Fragment() {

    private var _binding: FragmentCameraBinding? = null
    private val binding get() = _binding!!

    // ViewModel — MainActivity ke saath share hoga (activityViewModels)
    // OcrHelper result yahan bhejenge, MainActivity display karega
    private val viewModel: SummaryViewModel by activityViewModels()

    // CameraManager inject karo (Hilt)
    @Inject
    lateinit var cameraManager: CameraManager

    // ── Permission Launcher ───────────────────────────────────────────
    /**
     * ActivityResultContracts.RequestPermission — modern way to ask permission
     * - onRequestPermissionsResult() override karne ki zaroorat nahi
     * - lifecycle-safe hai
     */
    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                // Permission mili — camera start karo
                startCameraPreview()
            } else {
                // Permission nahi mili — user ko explain karo
                showPermissionDeniedMessage()
            }
        }

    // ── Lifecycle ─────────────────────────────────────────────────────

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCameraBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupClickListeners()

        // Fragment open hote hi permission check karo
        checkCameraPermissionAndStart()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cameraManager.shutdown()   // executor band karo — memory leak bachao
        _binding = null
    }

    // ── Permission Flow ───────────────────────────────────────────────

    private fun checkCameraPermissionAndStart() {
        when {
            // Case 1: Permission pehle se hai
            requireContext().hasPermission(Manifest.permission.CAMERA) -> {
                startCameraPreview()
            }

            // Case 2: Permission pehle deny hui thi — rationale dikhao
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                showPermissionRationale()
            }

            // Case 3: Pehli baar maang rahe hain
            else -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    private fun showPermissionRationale() {
        Snackbar.make(
            binding.root,
            "Text scan karne ke liye camera permission zaroori hai",
            Snackbar.LENGTH_INDEFINITE
        ).setAction("Allow") {
            // User ne Allow dabaya — dobara maango
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }.show()
    }

    private fun showPermissionDeniedMessage() {
        Snackbar.make(
            binding.root,
            "Camera permission nahi mili. Settings se enable karo.",
            Snackbar.LENGTH_LONG
        ).show()
    }

    // ── Camera Flow ───────────────────────────────────────────────────

    private fun startCameraPreview() {
        cameraManager.startCamera(
            context = requireContext(),
            lifecycleOwner = viewLifecycleOwner,  // Fragment ka lifecycle
            previewView = binding.previewView,
            onError = { errorMsg ->
                requireActivity().runOnUiThread {
                    Snackbar.make(binding.root, errorMsg, Snackbar.LENGTH_LONG).show()
                }
            }
        )
    }

    // ── Click Listeners ───────────────────────────────────────────────

    private fun setupClickListeners() {

        // ── Capture Button ───────────────────────────────────────────
        binding.btnCapture.setOnClickListener {
            // Button disable karo — double tap se bachao
            binding.btnCapture.isEnabled = false
            showProcessingOverlay(true)

            cameraManager.takePhoto(
                context = requireContext(),

                onSuccess = { bitmap ->
                    // ── Bitmap → ViewModel → OcrHelper ──────────────
                    // ViewModel mein OCR trigger karo
                    // OcrHelper Step 3.2 mein banayenge
                    viewModel.processImageWithOcr(bitmap)

                    // Fragment band karo — MainActivity pe wapas
                    requireActivity().runOnUiThread {
                        showProcessingOverlay(false)
                        binding.btnCapture.isEnabled = true
                        parentFragmentManager.popBackStack()
                    }
                },

                onError = { errorMsg ->
                    requireActivity().runOnUiThread {
                        showProcessingOverlay(false)
                        binding.btnCapture.isEnabled = true
                        Snackbar.make(binding.root, errorMsg, Snackbar.LENGTH_LONG).show()
                    }
                }
            )
        }

        // ── Close Button ─────────────────────────────────────────────
        binding.btnCloseCamera.setOnClickListener {
            parentFragmentManager.popBackStack()
        }
    }

    private fun showProcessingOverlay(show: Boolean) {
        binding.processingOverlay.visibility = if (show) View.VISIBLE else View.GONE
    }
}

// ── Extension Function ────────────────────────────────────────────────

/**
 * Clean helper — permission check ka boilerplate hatao
 */
fun android.content.Context.hasPermission(permission: String): Boolean =
    androidx.core.content.ContextCompat.checkSelfPermission(
        this, permission
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED