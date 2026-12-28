package com.abel.screentextreader

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import com.abel.screentextreader.OcrImageLoader.ImageLoadResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.snackbar.Snackbar
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : AppCompatActivity() {

    private enum class StatusKind {
        IDLE,
        PROCESSING,
        SUCCESS,
        WARNING,
        ERROR
    }

    private lateinit var mainContainer: LinearLayout
    private lateinit var btnSelectImage: MaterialButton
    private lateinit var ivPreview: ImageView
    private lateinit var layoutPreviewPlaceholder: LinearLayout
    private lateinit var cardStatus: MaterialCardView
    private lateinit var progressStatus: CircularProgressIndicator
    private lateinit var ivStatusIcon: ImageView
    private lateinit var tvStatus: TextView
    private lateinit var tvTextStats: TextView
    private lateinit var scrollExtractedText: NestedScrollView
    private lateinit var tvExtractedText: TextView
    private lateinit var btnCopyText: MaterialButton
    private lateinit var btnClear: MaterialButton

    private lateinit var textRecognizer: TextRecognizer

    private var currentImageUri: Uri? = null
    private var currentBitmap: Bitmap? = null
    private var extractedText: String = ""
    private var currentStatusKind: StatusKind = StatusKind.IDLE
    private var currentStatusMessage: String = ""
    private var imageLoadJob: Job? = null
    private val activeRequestId = AtomicInteger(0)

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        handlePickerResult(uri)
    }

    private val fallbackDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        handlePickerResult(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        bindViews()
        applyWindowInsets()
        configureSystemBarIcons()
        configureNestedTextScroll()
        configureClickListeners()

        if (savedInstanceState != null) {
            restoreState(savedInstanceState)
        } else {
            updateStatus(StatusKind.IDLE, getString(R.string.status_ready))
            updateExtractedTextUi("")
            updateActionButtons()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_IMAGE_URI, currentImageUri?.toString())
        // Guard against TransactionTooLargeException on unusually massive text outputs.
        val textToSave = if (extractedText.length <= MAX_SAVED_TEXT_CHARS) extractedText else ""
        outState.putString(KEY_EXTRACTED_TEXT, textToSave)
        outState.putString(KEY_STATUS_KIND, currentStatusKind.name)
        outState.putString(KEY_STATUS_MESSAGE, currentStatusMessage)
    }

    override fun onDestroy() {
        imageLoadJob?.cancel()
        activeRequestId.incrementAndGet()
        if (::textRecognizer.isInitialized) {
            textRecognizer.close()
        }
        currentBitmap = null
        super.onDestroy()
    }

    private fun bindViews() {
        mainContainer = findViewById(R.id.mainContainer)
        btnSelectImage = findViewById(R.id.btnSelectImage)
        ivPreview = findViewById(R.id.ivPreview)
        layoutPreviewPlaceholder = findViewById(R.id.layoutPreviewPlaceholder)
        cardStatus = findViewById(R.id.cardStatus)
        progressStatus = findViewById(R.id.progressStatus)
        ivStatusIcon = findViewById(R.id.ivStatusIcon)
        tvStatus = findViewById(R.id.tvStatus)
        tvTextStats = findViewById(R.id.tvTextStats)
        scrollExtractedText = findViewById(R.id.scrollExtractedText)
        tvExtractedText = findViewById(R.id.tvExtractedText)
        btnCopyText = findViewById(R.id.btnCopyText)
        btnClear = findViewById(R.id.btnClear)
    }

    private fun applyWindowInsets() {
        val baseStart = mainContainer.paddingStart
        val baseTop = mainContainer.paddingTop
        val baseEnd = mainContainer.paddingEnd
        val baseBottom = mainContainer.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(mainContainer) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPaddingRelative(
                baseStart + systemBars.left,
                baseTop + systemBars.top,
                baseEnd + systemBars.right,
                baseBottom + systemBars.bottom
            )
            insets
        }
    }

    private fun configureSystemBarIcons() {
        val isDarkMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDarkMode
            isAppearanceLightNavigationBars = !isDarkMode
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun configureNestedTextScroll() {
        scrollExtractedText.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val canScroll = view.canScrollVertically(-1) || view.canScrollVertically(1)
                    if (canScroll) {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            false
        }
    }

    private fun configureClickListeners() {
        btnSelectImage.setOnClickListener { openImagePicker() }
        btnCopyText.setOnClickListener { copyExtractedText() }
        btnClear.setOnClickListener { clearAll() }
    }

    private fun restoreState(savedInstanceState: Bundle) {
        val savedUriString = savedInstanceState.getString(KEY_IMAGE_URI)
        val savedText = savedInstanceState.getString(KEY_EXTRACTED_TEXT).orEmpty()
        val savedKindName = savedInstanceState.getString(KEY_STATUS_KIND)
        val savedKind = StatusKind.entries.firstOrNull { it.name == savedKindName }
            ?: StatusKind.IDLE
        val savedMessage = savedInstanceState.getString(KEY_STATUS_MESSAGE)
            .takeUnless { it.isNullOrBlank() }
            ?: getString(R.string.status_ready)

        updateExtractedTextUi(savedText)

        if (!savedUriString.isNullOrBlank()) {
            val restoredUri = Uri.parse(savedUriString)
            currentImageUri = restoredUri
            // Restore OCR if the previous instance was interrupted mid-processing.
            val shouldRunOcr = savedKind == StatusKind.PROCESSING
            if (!shouldRunOcr) {
                updateStatus(savedKind, savedMessage)
            }
            loadSelectedImage(restoredUri, runOcr = shouldRunOcr)
        } else {
            updateStatus(
                if (savedKind == StatusKind.PROCESSING) StatusKind.IDLE else savedKind,
                if (savedKind == StatusKind.PROCESSING) getString(R.string.status_ready) else savedMessage
            )
        }

        updateActionButtons()
    }

    private fun openImagePicker() {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                fallbackDocumentLauncher.launch(arrayOf("image/*"))
            } catch (_: ActivityNotFoundException) {
                updateStatus(StatusKind.ERROR, getString(R.string.status_error_picker_unavailable))
                showMessage(getString(R.string.status_error_picker_unavailable))
            }
        } catch (_: SecurityException) {
            updateStatus(StatusKind.ERROR, getString(R.string.status_error_picker_unavailable))
            showMessage(getString(R.string.status_error_picker_unavailable))
        }
    }

    private fun handlePickerResult(uri: Uri?) {
        if (uri == null) {
            updateStatus(StatusKind.IDLE, getString(R.string.status_cancelled))
            return
        }

        currentImageUri = uri
        updateExtractedTextUi("")
        updateActionButtons()
        loadSelectedImage(uri, runOcr = true)
    }

    private fun loadSelectedImage(uri: Uri, runOcr: Boolean) {
        imageLoadJob?.cancel()
        val requestId = activeRequestId.incrementAndGet()

        if (runOcr) {
            updateStatus(StatusKind.PROCESSING, getString(R.string.status_loading_image))
        }

        imageLoadJob = lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                OcrImageLoader.loadBitmap(contentResolver, uri)
            }

            if (requestId != activeRequestId.get() || isDestroyed) {
                if (result is ImageLoadResult.Success) {
                    result.bitmap.recycle()
                }
                return@launch
            }

            when (result) {
                is ImageLoadResult.Success -> {
                    displayPreviewBitmap(result.bitmap)
                    updateActionButtons()
                    if (runOcr) {
                        recognizeText(result.bitmap, requestId)
                    }
                }
                ImageLoadResult.UnsupportedFormat -> {
                    if (runOcr) {
                        clearPreviewOnly()
                        currentImageUri = null
                        updateStatus(StatusKind.ERROR, getString(R.string.status_error_unsupported))
                        updateActionButtons()
                    }
                }
                ImageLoadResult.Unreadable -> {
                    if (runOcr) {
                        clearPreviewOnly()
                        currentImageUri = null
                        updateStatus(StatusKind.ERROR, getString(R.string.status_error_unreadable))
                        updateActionButtons()
                    }
                }
                ImageLoadResult.OutOfMemory -> {
                    if (runOcr) {
                        clearPreviewOnly()
                        currentImageUri = null
                        updateStatus(StatusKind.ERROR, getString(R.string.status_error_memory))
                        updateActionButtons()
                    }
                }
            }
        }
    }

    private fun recognizeText(bitmap: Bitmap, requestId: Int) {
        updateStatus(StatusKind.PROCESSING, getString(R.string.status_recognizing))

        val inputImage = try {
            InputImage.fromBitmap(bitmap, 0)
        } catch (e: Exception) {
            val reason = e.localizedMessage ?: getString(R.string.status_error_unknown)
            updateStatus(StatusKind.ERROR, getString(R.string.status_error_ocr_failed, reason))
            updateActionButtons()
            return
        }

        textRecognizer.process(inputImage)
            .addOnSuccessListener { visionText ->
                if (requestId != activeRequestId.get() || isDestroyed) return@addOnSuccessListener

                val formattedText = OcrTextFormatter.formatRecognitionResult(visionText)
                updateExtractedTextUi(formattedText)

                if (formattedText.isEmpty()) {
                    updateStatus(StatusKind.WARNING, getString(R.string.status_no_text))
                } else {
                    val wordCount = OcrTextFormatter.countWords(formattedText)
                    updateStatus(
                        StatusKind.SUCCESS,
                        resources.getQuantityString(R.plurals.status_success_words, wordCount, wordCount)
                    )
                }
                scrollExtractedText.scrollTo(0, 0)
                updateActionButtons()
            }
            .addOnFailureListener { exception ->
                if (requestId != activeRequestId.get() || isDestroyed) return@addOnFailureListener

                val reason = exception.localizedMessage ?: getString(R.string.status_error_unknown)
                updateExtractedTextUi("")
                updateStatus(StatusKind.ERROR, getString(R.string.status_error_ocr_failed, reason))
                updateActionButtons()
            }
    }

    private fun displayPreviewBitmap(bitmap: Bitmap) {
        currentBitmap = bitmap
        ivPreview.setImageBitmap(bitmap)
        ivPreview.visibility = View.VISIBLE
        layoutPreviewPlaceholder.visibility = View.GONE
    }

    private fun clearPreviewOnly() {
        ivPreview.setImageDrawable(null)
        ivPreview.visibility = View.GONE
        layoutPreviewPlaceholder.visibility = View.VISIBLE
        currentBitmap = null
    }

    private fun updateExtractedTextUi(text: String) {
        extractedText = text
        tvExtractedText.text = text

        if (text.isEmpty()) {
            tvTextStats.visibility = View.GONE
            tvTextStats.text = ""
        } else {
            val words = OcrTextFormatter.countWords(text)
            tvTextStats.text = resources.getQuantityString(
                R.plurals.text_stats_words,
                words,
                words,
                text.length
            )
            tvTextStats.visibility = View.VISIBLE
        }
    }

    private fun updateStatus(kind: StatusKind, message: String) {
        currentStatusKind = kind
        currentStatusMessage = message
        tvStatus.text = message

        val (bgRes, fgRes, iconRes) = when (kind) {
            StatusKind.IDLE -> Triple(
                R.color.status_idle_bg,
                R.color.status_idle_fg,
                R.drawable.ic_status_ready
            )
            StatusKind.PROCESSING -> Triple(
                R.color.status_processing_bg,
                R.color.status_processing_fg,
                R.drawable.ic_status_ready
            )
            StatusKind.SUCCESS -> Triple(
                R.color.status_success_bg,
                R.color.status_success_fg,
                R.drawable.ic_status_check
            )
            StatusKind.WARNING -> Triple(
                R.color.status_warning_bg,
                R.color.status_warning_fg,
                R.drawable.ic_status_warning
            )
            StatusKind.ERROR -> Triple(
                R.color.status_error_bg,
                R.color.status_error_fg,
                R.drawable.ic_status_error
            )
        }

        val bgColor = ContextCompat.getColor(this, bgRes)
        val fgColor = ContextCompat.getColor(this, fgRes)

        cardStatus.setCardBackgroundColor(bgColor)
        tvStatus.setTextColor(fgColor)

        if (kind == StatusKind.PROCESSING) {
            progressStatus.setIndicatorColor(fgColor)
            progressStatus.visibility = View.VISIBLE
            ivStatusIcon.visibility = View.GONE
        } else {
            progressStatus.visibility = View.GONE
            ivStatusIcon.visibility = View.VISIBLE
            ivStatusIcon.setImageResource(iconRes)
            ImageViewCompat.setImageTintList(ivStatusIcon, ColorStateList.valueOf(fgColor))
        }
    }

    private fun updateActionButtons() {
        val hasText = extractedText.isNotEmpty()
        val hasContent = hasText || currentImageUri != null || currentBitmap != null
        btnCopyText.isEnabled = hasText
        btnClear.isEnabled = hasContent
    }

    private fun copyExtractedText() {
        if (extractedText.isEmpty()) {
            showMessage(getString(R.string.msg_nothing_to_copy))
            return
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            showMessage(getString(R.string.status_error_unknown))
            return
        }

        val clip = ClipData.newPlainText(getString(R.string.clipboard_label), extractedText)
        clipboard.setPrimaryClip(clip)
        showMessage(getString(R.string.msg_copied))
    }

    private fun clearAll() {
        imageLoadJob?.cancel()
        activeRequestId.incrementAndGet()
        currentImageUri = null
        clearPreviewOnly()
        updateExtractedTextUi("")
        updateStatus(StatusKind.IDLE, getString(R.string.status_ready))
        scrollExtractedText.scrollTo(0, 0)
        updateActionButtons()
        showMessage(getString(R.string.msg_cleared))
    }

    private fun showMessage(message: String) {
        Snackbar.make(mainContainer, message, Snackbar.LENGTH_SHORT).show()
    }

    companion object {
        private const val KEY_IMAGE_URI = "key_image_uri"
        private const val KEY_EXTRACTED_TEXT = "key_extracted_text"
        private const val KEY_STATUS_KIND = "key_status_kind"
        private const val KEY_STATUS_MESSAGE = "key_status_message"
        private const val MAX_SAVED_TEXT_CHARS = 200_000
    }
}
