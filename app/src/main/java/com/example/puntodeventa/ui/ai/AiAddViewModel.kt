package com.example.puntodeventa.ui.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.ai.AiKeyStore
import com.example.puntodeventa.data.ai.DraftProduct
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.ai.GeminiClient
import com.example.puntodeventa.data.ai.applyChanges
import com.example.puntodeventa.data.ai.promptProducts
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.repository.AiCatalogSaver
import com.example.puntodeventa.data.repository.NewUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

const val MAX_PHOTOS = 5
private const val MAX_IMAGE_SIDE = 1600

data class AiAddUiState(
    val isOpen: Boolean = false,
    val hasKey: Boolean = false,
    val editingKey: Boolean = false,
    val text: String = "",
    val photos: List<Uri> = emptyList(),
    val isBusy: Boolean = false,
    val error: String? = null,
    val drafts: List<DraftProduct> = emptyList(),
    val pantry: Pantry = Pantry(),
    val followUp: String = "",
    val savedCount: Int? = null
)

class AiAddViewModel(
    private val keyStore: AiKeyStore,
    private val saver: AiCatalogSaver,
    private val client: GeminiClient = GeminiClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAddUiState())
    val uiState = _uiState.asStateFlow()
    private var job: Job? = null

    fun open() = _uiState.update { it.copy(isOpen = true, hasKey = keyStore.get().isNotBlank()) }

    fun close() {
        job?.cancel()
        _uiState.value = AiAddUiState()
    }

    fun saveKey(key: String) {
        if (key.isBlank()) return
        keyStore.save(key)
        _uiState.update { it.copy(hasKey = true, editingKey = false, error = null) }
    }

    fun editKey() = _uiState.update { it.copy(editingKey = true) }
    fun setText(value: String) = _uiState.update { it.copy(text = value) }
    fun addPhotos(uris: List<Uri>) = _uiState.update { it.copy(photos = (it.photos + uris).distinct().take(MAX_PHOTOS)) }
    fun removePhoto(uri: Uri) = _uiState.update { it.copy(photos = it.photos - uri) }
    fun discardDrafts() = _uiState.update { it.copy(drafts = emptyList(), error = null) }

    fun setFollowUp(value: String) = _uiState.update { it.copy(followUp = value) }

    fun updateDraft(index: Int, draft: DraftProduct) = _uiState.update { state ->
        state.copy(drafts = state.drafts.mapIndexed { i, old -> if (i == index) draft else old })
    }

    fun addUnit(unit: NewUnit) {
        _uiState.update { it.copy(pantry = it.pantry.copy(units = it.pantry.units + unit.unit)) }
        viewModelScope.launch { saver.saveUnit(unit) }
    }

    fun generate(context: Context, menuId: String) {
        val state = _uiState.value
        if (state.text.isBlank() && state.photos.isEmpty()) return
        val appContext = context.applicationContext
        ask(menuId, state.text) { state.photos.map { encodeJpeg(appContext, it) } }
    }

    /** Asks for more changes on top of the list being reviewed. */
    fun refine(menuId: String) {
        val request = _uiState.value.followUp
        if (request.isNotBlank()) ask(menuId, request) { emptyList() }
    }

    private fun ask(menuId: String, request: String, images: () -> List<String>) {
        val state = _uiState.value
        if (state.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        job = viewModelScope.launch {
            try {
                val encoded = withContext(Dispatchers.IO) { images() }
                val existing = saver.existingProducts(menuId)
                val pantry = saver.pantry()
                val changes = client.extractProducts(
                    keyStore.get(), request, encoded, saver.categoryNames(menuId),
                    promptProducts(state.drafts, existing), pantry
                )
                val drafts = applyChanges(state.drafts, existing, changes, pantry)
                // Edits typed while waiting would be overwritten, so the screen blocks them.
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        drafts = drafts,
                        pantry = pantry,
                        followUp = "",
                        error = if (drafts == state.drafts) "La IA no propuso cambios. Intenta decirlo de otra forma" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, error = e.message ?: "No se pudo generar") }
            }
        }
    }
    fun save(menuId: String) {
        val state = _uiState.value
        if (state.isBusy) return
        _uiState.update { it.copy(isBusy = true, error = null) }
        job = viewModelScope.launch {
            try {
                val count = saver.save(menuId, state.drafts)
                _uiState.value = AiAddUiState(savedCount = count)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, error = "No se pudo guardar: ${e.message}") }
            }
        }
    }

    fun clearSavedCount() = _uiState.update { it.copy(savedCount = null) }

    /** Downscales the picture so the upload stays small; ImageDecoder also applies camera rotation. */
    private fun encodeJpeg(context: Context, uri: Uri): String {
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val largest = maxOf(info.size.width, info.size.height)
                if (largest > MAX_IMAGE_SIDE) {
                    val scale = MAX_IMAGE_SIDE.toFloat() / largest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: error("No se pudo leer una foto")
        }
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AiAddViewModel(
                AiKeyStore(context),
                AiCatalogSaver(AppDatabase.getInstance(context.applicationContext))
            ) as T
    }
}
