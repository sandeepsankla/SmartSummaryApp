package com.example.smartsummaryapp

import com.example.smartsummaryapp.databinding.ActivityMainBinding
import com.example.smartsummaryapp.model.SummarySource
import com.example.smartsummaryapp.model.SummaryState
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    // ViewBinding — no more findViewById
    private lateinit var binding: ActivityMainBinding

    // ViewModel — Hilt inject karta hai
    private val viewModel: SummaryViewModel by viewModels()

    // TranslationHelper — language display name ke liye
    @Inject
    lateinit var translationHelper: TranslationHelper

    // ── Lifecycle ─────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)

        setupTextInput()
        setupClickListeners()
        observeViewModel()
    }

    // ── Text Input Setup ──────────────────────────────────────────────

    private fun setupTextInput() {
        binding.etTextInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                val hasText = !s.isNullOrBlank()

                // Clear button — sirf tab dikhao jab text ho
                binding.btnClear.visibility =
                    if (hasText) View.VISIBLE else View.GONE

                // ViewModel ko bhi update karo
                // (user ne OCR text edit kiya hoga shayad)
                viewModel.updateExtractedText(s?.toString() ?: "")
            }
        })

        // OCR se aaya text — EditText mein set karo
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.extractedText.collect { text ->
                    // Sirf tab update karo jab alag ho
                    // warna cursor jump karta hai
                    if (text != binding.etTextInput.text?.toString()) {
                        binding.etTextInput.setText(text)
                        // Cursor end pe le jao
                        binding.etTextInput.setSelection(text.length)
                    }
                }
            }
        }
    }

    // ── Click Listeners ───────────────────────────────────────────────

    private fun setupClickListeners() {

        // ── Summarize button ─────────────────────────────────────────
        binding.btnSummarize.setOnClickListener {
            val inputText = binding.etTextInput.text?.toString()?.trim() ?: ""

            if (inputText.isBlank()) {
                showSnackbar("Pehle kuch text likho ya camera se scan karo")
                return@setOnClickListener
            }

            hideKeyboard()
            viewModel.summarizeText(inputText)
        }

        // ── Camera button ─────────────────────────────────────────────
        binding.btnCamera.setOnClickListener {
            hideKeyboard()
            openCameraFragment()
        }

        // ── Clear button ──────────────────────────────────────────────
        binding.btnClear.setOnClickListener {
            binding.etTextInput.setText("")
            viewModel.resetState()
            hideResultCard()
        }

        // ── Copy button ───────────────────────────────────────────────
        binding.btnCopy.setOnClickListener {
            val summaryText = binding.tvSummaryResult.text?.toString()
            if (!summaryText.isNullOrBlank()) {
                copyToClipboard(summaryText)
                showSnackbar("Summary copy ho gayi")
            }
        }

        // ── Original text toggle ──────────────────────────────────────
        binding.tvOriginalLabel.setOnClickListener {
            val isVisible = binding.tvOriginalText.visibility == View.VISIBLE
            binding.tvOriginalText.visibility =
                if (isVisible) View.GONE else View.VISIBLE
            binding.tvOriginalLabel.text =
                if (isVisible) "Original text ▸" else "Original text ▾"
        }

        binding.btnFindSimilar.setOnClickListener {
            val inputText = binding.etTextInput.text?.toString()?.trim() ?: ""
            if (inputText.isBlank()) {
                showSnackbar("Pehle kuch text likho")
                return@setOnClickListener
            }
            startActivity(
                Intent(this, RAGActivity::class.java).apply {
                    putExtra("query", inputText)
                }
            )
        }
    }

    // ── ViewModel Observer — Heart of MainActivity ────────────────────

    private fun observeViewModel() {
        lifecycleScope.launch {
            // repeatOnLifecycle — background mein collect nahi hoga
            // battery aur memory dono bachega
            repeatOnLifecycle(Lifecycle.State.STARTED) {

                // ── SummaryState collect karo ─────────────────────
                launch {
                    viewModel.summaryState.collect { state ->
                        handleSummaryState(state)
                    }
                }

                // ── On-device availability badge ──────────────────
                launch {
                    viewModel.isOnDeviceAvailable.collect { available ->
                        updateSourceBadge(available)
                    }
                }
            }
        }
    }

    /**
     * Har state ke liye UI update karo.
     * Yeh ek jagah se saara UI control hota hai — easy to debug.
     */
    private fun handleSummaryState(state: SummaryState) {
        when (state) {

            // ── Idle — sab hide karo ─────────────────────────────
            is SummaryState.Idle -> {
                hideLoadingCard()
                setButtonsEnabled(true)
                // Result card ko hide mat karo agar already result dikh raha hai
            }

            // ── Feature check chal raha hai ──────────────────────
            is SummaryState.CheckingFeature -> {
                showLoadingCard("AI feature check ho raha hai...")
                setButtonsEnabled(false)
            }

            // ── Model download ho raha hai ────────────────────────
            is SummaryState.Downloading -> {
                showLoadingCard("Model download ho raha hai... ${state.progress}%")
                setButtonsEnabled(false)
            }

            // ── Processing / Summarizing ──────────────────────────
            is SummaryState.Loading -> {
                hideResultCard()
                showLoadingCard(state.partialText.ifBlank { "Summary ban rahi hai..." })

                // Partial streaming text — agar kuch aa raha hai toh dikhao
                if (state.partialText.isNotBlank()) {
                    binding.tvPartialResult.visibility = View.VISIBLE
                    binding.tvPartialResult.text = state.partialText
                } else {
                    binding.tvPartialResult.visibility = View.GONE
                }

                setButtonsEnabled(false)
            }

            // ── Success ───────────────────────────────────────────
            is SummaryState.Success -> {
                hideLoadingCard()
                showResultCard(state)
                setButtonsEnabled(true)
            }

            // ── Error ─────────────────────────────────────────────
            is SummaryState.Error -> {
                hideLoadingCard()
                setButtonsEnabled(true)
                showSnackbar(state.message, isError = true)
            }
        }
    }

    // ── UI State Helpers ──────────────────────────────────────────────

    private fun showLoadingCard(message: String) {
        binding.cardLoading.visibility = View.VISIBLE
        binding.tvLoadingMessage.text = message
    }

    private fun hideLoadingCard() {
        binding.cardLoading.visibility = View.GONE
        binding.tvPartialResult.visibility = View.GONE
    }

    private fun showResultCard(state: SummaryState.Success) {
        binding.cardResult.visibility = View.VISIBLE

        // Summary text
        binding.tvSummaryResult.text = state.summary

        // Original text
        binding.tvOriginalText.text = state.originalText
        binding.tvOriginalText.visibility = View.GONE
        binding.tvOriginalLabel.text = "Original text ▸"

        // Translation badge — sirf tab dikhao jab translate hua ho
        if (state.wasTranslated) {
            val langName = translationHelper
                .getLanguageDisplayName(state.detectedLanguage)
            binding.tvTranslationBadge.text = "$langName → English"
            binding.tvTranslationBadge.visibility = View.VISIBLE
        } else {
            binding.tvTranslationBadge.visibility = View.GONE
        }

        // Source badge update
        binding.tvSourceBadge.text = when (state.source) {
            SummarySource.ON_DEVICE -> "On-Device (Gemini Nano)"
            SummarySource.API_FALLBACK -> "Cloud API"
        }
        binding.sourceBadgeRow.visibility = View.VISIBLE

        // Result card pe scroll karo
        scrollToResult()
    }

    private fun hideResultCard() {
        binding.cardResult.visibility = View.GONE
        binding.sourceBadgeRow.visibility = View.GONE
    }

    private fun updateSourceBadge(onDeviceAvailable: Boolean) {
        // Sirf tab update karo jab result already show ho raha ho
        if (binding.sourceBadgeRow.visibility == View.VISIBLE) return
        // Otherwise badge tab update hoga jab result aayega
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        binding.btnSummarize.isEnabled = enabled
        binding.btnCamera.isEnabled = enabled
        binding.btnClear.isEnabled = enabled

        // Visual feedback
        binding.btnSummarize.alpha = if (enabled) 1.0f else 0.6f
        binding.btnCamera.alpha = if (enabled) 1.0f else 0.6f
    }

    // ── Camera Fragment ───────────────────────────────────────────────

    private fun openCameraFragment() {
        // Full screen camera fragment open karo
        supportFragmentManager.beginTransaction()
            .add(
                android.R.id.content,  // Root view pe add karo — full screen
                CameraFragment(),
                CameraFragment::class.java.simpleName
            )
            .addToBackStack(null)
            .commit()
    }

    // ── Utility Functions ─────────────────────────────────────────────

    private fun scrollToResult() {
        // Result card visible hone ke baad scroll karo
        binding.cardResult.post {
            binding.root.scrollTo(0, binding.cardResult.top)
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(binding.root.windowToken, 0)
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Smart Summary", text)
        clipboard.setPrimaryClip(clip)
    }

    private fun showSnackbar(message: String, isError: Boolean = false) {
        val snackbar = Snackbar.make(
            binding.snackbarAnchor,
            message,
            if (isError) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT
        )

        if (isError) {
            snackbar.setBackgroundTint(
                getColor(R.color.purple_700)
            )
        }

        snackbar.show()
    }
}