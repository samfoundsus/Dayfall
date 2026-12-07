package com.samfoundsus.dayfall.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import com.samfoundsus.dayfall.imagegen.OklabRemapper
import com.samfoundsus.dayfall.imagegen.SlotRenderParams
import com.samfoundsus.dayfall.imagegen.WallpaperPipeline
import com.samfoundsus.dayfall.service.ParallaxMath
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImageLoadFailureReason {
    TOO_LARGE,
    UNSUPPORTED_FORMAT,
    READ_ERROR,
}

sealed interface ImageLoadResult {
    data class Success(val bitmap: Bitmap) : ImageLoadResult
    data class Failure(val reason: ImageLoadFailureReason) : ImageLoadResult
}

data class DiscardUndoBackup(
    val previousDraft: DraftState,
)

/**
 * Manages the persisted DRAFT wallpaper state inside `filesDir/draft/`, non-destructive source
 * images, live preview rendering (360 px wide), Discard/Undo snapshots, and full-resolution
 * Apply commits into [LiveWallpaperStore].
 *
 * Edits in this repository NEVER touch live `light.jpg` / `dark.jpg` or notify `:wallpaper`
 * until [applyDraftToLive] is explicitly invoked.
 */
class DraftRepository(
    private val context: Context,
    val liveStore: LiveWallpaperStore = LiveWallpaperStore(context.applicationContext),
    val preferences: DayfallPreferences = DayfallPreferences(context.applicationContext),
) {

    private val draftDir: File = File(context.filesDir, DRAFT_DIR_NAME)
    private val appliedSnapshotDir: File = File(context.filesDir, APPLIED_SNAPSHOT_DIR_NAME)
    private val undoSnapshotDir: File = File(context.filesDir, UNDO_SNAPSHOT_DIR_NAME)

    fun getDraftDir(): File = draftDir
    fun getDraftLightSourceFile(): File = File(draftDir, LIGHT_SOURCE_NAME)
    fun getDraftDarkSourceFile(): File = File(draftDir, DARK_SOURCE_NAME)
    fun getDraftAutoSourceFile(): File = File(draftDir, AUTO_SOURCE_NAME)

    fun hasDraftAutoSource(): Boolean {
        val file = getDraftAutoSourceFile()
        return file.exists() && file.length() > 0L
    }

    /**
     * Loads the persisted draft state, initializing it from the current live files on first
     * launch or after upgrading from Phase 3 so the screen immediately matches what is applied.
     */
    fun initializeAndLoadDraft(): DraftState {
        ensureDir(draftDir)
        ensureDir(appliedSnapshotDir)

        if (!preferences.isDraftInitialized) {
            val migrated = migrateFromLiveState()
            preferences.saveDraftState(migrated)
            preferences.saveAppliedState(migrated)
            copyDirectoryContents(draftDir, appliedSnapshotDir)
            preferences.isDraftInitialized = true
            return migrated
        }

        return preferences.loadDraftState()
    }

    fun persistDraft(state: DraftState) {
        preferences.saveDraftState(state)
    }

    /**
     * Decodes a picked image URI on a background thread (max ~2x screen size, ARGB_8888).
     * Uses [ImageDecoder] on API 28+ and two-stream [BitmapFactory] + AndroidX [ExifInterface]
     * below API 28, retrying once with doubled sample size on [OutOfMemoryError].
     */
    fun decodeUriForCrop(uri: Uri): ImageLoadResult {
        val (screenW, screenH) = liveStore.getScreenSize()
        val maxTargetDim = (max(screenW, screenH) * 2).coerceAtLeast(1)

        var lastOom: OutOfMemoryError? = null
        for (sampleMultiplier in intArrayOf(1, 2)) {
            try {
                val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    decodeUriWithImageDecoder(uri, maxTargetDim, sampleMultiplier)
                } else {
                    decodeUriWithBitmapFactory(uri, maxTargetDim, sampleMultiplier)
                }
                if (bitmap == null) {
                    val ex = IllegalArgumentException("Decoder returned null bitmap")
                    Log.e(LOG_TAG, "Image load failed: $uri", ex)
                    return ImageLoadResult.Failure(ImageLoadFailureReason.UNSUPPORTED_FORMAT)
                }
                Log.d(
                    LOG_TAG,
                    "Loaded crop source bitmap: ${bitmap.width}x${bitmap.height}, ${bitmap.byteCount} bytes",
                )
                return ImageLoadResult.Success(bitmap)
            } catch (oom: OutOfMemoryError) {
                lastOom = oom
                Log.e(LOG_TAG, "Image load failed (OOM, multiplier=$sampleMultiplier): $uri", oom)
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Image load failed: $uri", e)
                return ImageLoadResult.Failure(classifyException(e))
            }
        }

        Log.e(LOG_TAG, "Image load failed: $uri", lastOom)
        return ImageLoadResult.Failure(ImageLoadFailureReason.TOO_LARGE)
    }

    /**
     * Saves a non-destructive screen-scaled source copy for a slot in `draft/` so future
     * repositioning never loses quality. Does not touch live files.
     */
    fun saveDraftSlotSource(isDark: Boolean, bitmap: Bitmap): Boolean {
        ensureDir(draftDir)
        val target = if (isDark) getDraftDarkSourceFile() else getDraftLightSourceFile()
        return writeSourceBitmapAtomically(bitmap, target)
    }

    /**
     * Saves a non-destructive source copy as `draft/auto_source.jpg` for one-image mode and
     * detects whether the source image (within [initialCrop]) is dark using mean Oklab L.
     */
    fun saveDraftAutoSource(bitmap: Bitmap, initialCrop: NormalizedCropRect): Pair<Boolean, Boolean> {
        ensureDir(draftDir)
        val saved = writeSourceBitmapAtomically(bitmap, getDraftAutoSourceFile())
        if (!saved) return false to false

        // Remove any old slot-specific overrides so both slots derive cleanly from the new source.
        getDraftLightSourceFile().delete()
        getDraftDarkSourceFile().delete()

        val sample = WallpaperPipeline.renderCroppedBitmap(
            source = bitmap,
            crop = initialCrop,
            outputWidth = 96,
            outputHeight = 208,
        )
        val sourceIsLight = try {
            OklabRemapper.detectIsLightSource(sample)
        } finally {
            if (!sample.isRecycled) sample.recycle()
        }
        return true to !sourceIsLight
    }

    fun deleteDraftSlotSource(isDark: Boolean) {
        val file = if (isDark) getDraftDarkSourceFile() else getDraftLightSourceFile()
        if (file.exists()) file.delete()
    }

    fun deleteAllDraftSources() {
        getDraftAutoSourceFile().delete()
        getDraftLightSourceFile().delete()
        getDraftDarkSourceFile().delete()
    }

    /**
     * Loads the non-destructive source bitmap for [isDark] at crop-friendly resolution
     * so the user can reposition (zoom & drag) without losing quality.
     */
    fun loadSlotSourceForPositioning(draft: DraftState, isDark: Boolean): Bitmap? {
        val (screenW, screenH) = liveStore.getScreenSize()
        val maxDim = (max(screenW, screenH) * 2).coerceAtLeast(1)
        val file = resolveSourceFileForSlot(draft, isDark)
        return if (file != null && file.exists() && file.length() > 0L) {
            decodeFileWithinMaxDim(file, maxDim)
        } else {
            decodeResourceWithinMaxDim(liveStore.getPlaceholderResource(isDark), maxDim)
        }
    }

    /**
     * Loads a small (~360 px wide) source copy for [isDark] so live editor / slider previews
     * execute quickly on `Dispatchers.Default` with minimal RAM.
     */
    fun loadSlotSourceForPreview(
        draft: DraftState,
        isDark: Boolean,
        targetWidth: Int = PREVIEW_WIDTH_PX,
    ): Bitmap? {
        val maxDim = (targetWidth * 2).coerceAtLeast(PREVIEW_WIDTH_PX)
        val file = resolveSourceFileForSlot(draft, isDark)
        return if (file != null && file.exists() && file.length() > 0L) {
            decodeFileWithinMaxDim(file, maxDim)
        } else {
            decodeResourceWithinMaxDim(liveStore.getPlaceholderResource(isDark), maxDim)
        }
    }

    /**
     * Renders a small (~360 px wide) preview bitmap for [isDark] through the shared
     * [WallpaperPipeline.applyPipeline], recycling the temporary source immediately.
     */
    fun renderSlotPreview(
        draft: DraftState,
        isDark: Boolean,
        previewWidth: Int = PREVIEW_WIDTH_PX,
    ): Bitmap? {
        val source = loadSlotSourceForPreview(draft, isDark, previewWidth) ?: return null
        return try {
            val params = buildSlotRenderParams(draft, isDark)
            WallpaperPipeline.applyPipeline(
                source = source,
                params = params,
                targetWidth = previewWidth,
            )
        } finally {
            if (!source.isRecycled) source.recycle()
        }
    }

    /**
     * Builds the [SlotRenderParams] for [isDark] from [draft].
     */
    fun buildSlotRenderParams(draft: DraftState, isDark: Boolean): SlotRenderParams {
        val slot = draft.slotFor(isDark)
        val shouldRemap = draft.mode == WallpaperMode.ONE_IMAGE && slot.origin == SlotOrigin.AUTO
        return SlotRenderParams(
            crop = slot.crop,
            applyOklabRemap = shouldRemap,
            remapToDark = isDark,
            remapFlip = (draft.autoStyle == AutoStyle.FLIP),
            remapStrength = draft.autoStrength.toFloat(),
            blur = slot.blur.toFloat(),
            dim = slot.dim.coerceIn(0, WallpaperPipeline.MAX_DIM_PERCENT),
        )
    }

    /**
     * Full-resolution Apply render: runs [WallpaperPipeline.applyPipeline] for Light and Dark
     * sequentially at device screen resolution (or 12% wider when Parallax is enabled),
     * atomically writes `light.tmp` & `dark.tmp`, renames both only after both succeed,
     * snapshots the applied draft, and broadcasts reload ONCE.
     */
    fun applyDraftToLive(draft: DraftState): DraftState? {
        return try {
            val (screenW, screenH) = liveStore.getScreenSize()
            val renderW = ParallaxMath.targetWidthForParallax(screenW, draft.parallaxEnabled)
            val ok = liveStore.applyLivePair(
                renderLight = { renderFullResSlotCommit(draft, isDark = false, renderW, screenH) },
                renderDark = { renderFullResSlotCommit(draft, isDark = true, renderW, screenH) },
                lightAccentArgb = draft.lightSlot.accentArgb,
                darkAccentArgb = draft.darkSlot.accentArgb,
                parallaxEnabled = draft.parallaxEnabled,
                sendReloadBroadcast = true,
            )
            if (!ok) return null

            val applied = draft.copy(appliedRevision = draft.draftRevision)
            ensureDir(appliedSnapshotDir)
            copyDirectoryContents(draftDir, appliedSnapshotDir)
            preferences.appliedPairId = if (!applied.isPairEdited) applied.sourcePairId else null
            preferences.saveAppliedState(applied)
            preferences.saveDraftState(applied)
            clearUndoBackup()
            applied
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed applying draft to live wallpaper", e)
            null
        } catch (oom: OutOfMemoryError) {
            Log.e(LOG_TAG, "Out of memory applying draft to live wallpaper", oom)
            null
        }
    }

    /**
     * Replaces the current draft files & metadata with [newDraft] while saving an undo snapshot
     * of [currentDraft] so a Snackbar "Undo" action restores the previous draft cleanly.
     * Never modifies live files or notifies `:wallpaper`.
     */
    fun replaceDraftWithUndoBackup(
        currentDraft: DraftState,
        newDraft: DraftState,
        populateDraftSources: (targetDraftDir: File) -> Unit,
    ): DiscardUndoBackup {
        ensureDir(undoSnapshotDir)
        copyDirectoryContents(draftDir, undoSnapshotDir)
        val backup = DiscardUndoBackup(previousDraft = currentDraft)

        ensureDir(draftDir)
        draftDir.listFiles()?.forEach { it.delete() }
        populateDraftSources(draftDir)
        preferences.saveDraftState(newDraft)
        return backup
    }

    /**
     * Resets the draft to the last applied live state while saving an undo snapshot so a
     * Snackbar "Undo" action can restore the discarded draft without loss.
     */
    fun discardDraftToApplied(currentDraft: DraftState): Pair<DraftState, DiscardUndoBackup> {
        ensureDir(undoSnapshotDir)
        copyDirectoryContents(draftDir, undoSnapshotDir)
        val backup = DiscardUndoBackup(previousDraft = currentDraft)

        ensureDir(draftDir)
        copyDirectoryContents(appliedSnapshotDir, draftDir)
        val applied = preferences.loadAppliedState().let { saved ->
            saved.copy(draftRevision = saved.appliedRevision)
        }
        preferences.saveDraftState(applied)
        return applied to backup
    }

    fun undoDiscard(backup: DiscardUndoBackup): DraftState {
        ensureDir(draftDir)
        copyDirectoryContents(undoSnapshotDir, draftDir)
        preferences.saveDraftState(backup.previousDraft)
        clearUndoBackup()
        return backup.previousDraft
    }

    fun clearUndoBackup() {
        if (undoSnapshotDir.exists()) {
            undoSnapshotDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun renderFullResSlotCommit(
        draft: DraftState,
        isDark: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): LiveSlotCommit? {
        val slot = draft.slotFor(isDark)
        val params = buildSlotRenderParams(draft, isDark)
        if (slot.isUneditedPlaceholderImage && !params.applyOklabRemap) {
            return LiveSlotCommit.UsePlaceholder
        }

        val source = loadSlotSourceForFullRes(draft, isDark, screenWidth, screenHeight) ?: return null
        return try {
            val rendered = WallpaperPipeline.applyPipeline(
                source = source,
                params = params,
                targetWidth = screenWidth,
                targetHeight = screenHeight,
            )
            LiveSlotCommit.RenderedBitmap(rendered)
        } finally {
            if (!source.isRecycled) source.recycle()
        }
    }

    private fun loadSlotSourceForFullRes(
        draft: DraftState,
        isDark: Boolean,
        screenWidth: Int,
        screenHeight: Int,
    ): Bitmap? {
        val file = resolveSourceFileForSlot(draft, isDark)
        val maxDim = (max(screenWidth, screenHeight) * 2).coerceAtLeast(1)
        return if (file != null && file.exists() && file.length() > 0L) {
            decodeFileWithinMaxDim(file, maxDim)
        } else {
            decodeResourceWithinMaxDim(liveStore.getPlaceholderResource(isDark), maxDim)
        }
    }

    private fun resolveSourceFileForSlot(draft: DraftState, isDark: Boolean): File? {
        val slot = draft.slotFor(isDark)
        return when (slot.origin) {
            SlotOrigin.PLACEHOLDER -> null
            SlotOrigin.SOURCE, SlotOrigin.AUTO -> getDraftAutoSourceFile().takeIf { it.exists() }
            SlotOrigin.CUSTOM -> {
                val own = if (isDark) getDraftDarkSourceFile() else getDraftLightSourceFile()
                own.takeIf { it.exists() }
            }
        }
    }

    private fun migrateFromLiveState(): DraftState {
        val legacyMode = preferences.readLegacyMode()
        val legacySourceFile = File(context.filesDir, LEGACY_SOURCE_FILE_NAME)
        val liveLight = liveStore.getLiveFile(isDark = false)
        val liveDark = liveStore.getLiveFile(isDark = true)

        val autoSourceIsDark = preferences.readLegacyAutoSourceIsDark()
        val autoStyle = preferences.readLegacyAutoStyle()
        val autoStrength = preferences.readLegacyAutoStrength()

        if (legacyMode == WallpaperMode.ONE_IMAGE && legacySourceFile.exists() && legacySourceFile.length() > 0L) {
            copyFile(legacySourceFile, getDraftAutoSourceFile())
            val lightOrigin = if (autoSourceIsDark) SlotOrigin.AUTO else SlotOrigin.SOURCE
            val darkOrigin = if (autoSourceIsDark) SlotOrigin.SOURCE else SlotOrigin.AUTO
            return DraftState(
                mode = WallpaperMode.ONE_IMAGE,
                lightSlot = SlotDraft(origin = lightOrigin),
                darkSlot = SlotDraft(origin = darkOrigin),
                autoSourceIsDark = autoSourceIsDark,
                autoStyle = autoStyle,
                autoStrength = autoStrength,
                draftRevision = 1L,
                appliedRevision = 1L,
            )
        }

        val lightOrigin = if (liveLight.exists() && liveLight.length() > 0L) {
            copyFile(liveLight, getDraftLightSourceFile())
            SlotOrigin.CUSTOM
        } else {
            SlotOrigin.PLACEHOLDER
        }
        val darkOrigin = if (liveDark.exists() && liveDark.length() > 0L) {
            copyFile(liveDark, getDraftDarkSourceFile())
            SlotOrigin.CUSTOM
        } else {
            SlotOrigin.PLACEHOLDER
        }

        return DraftState(
            mode = legacyMode,
            lightSlot = SlotDraft(origin = lightOrigin),
            darkSlot = SlotDraft(origin = darkOrigin),
            autoSourceIsDark = autoSourceIsDark,
            autoStyle = autoStyle,
            autoStrength = autoStrength,
            draftRevision = 1L,
            appliedRevision = 1L,
        )
    }

    private fun writeSourceBitmapAtomically(bitmap: Bitmap, targetFile: File): Boolean {
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
        return try {
            FileOutputStream(tempFile).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, SOURCE_JPEG_QUALITY, out)
                out.flush()
                if (!ok) {
                    tempFile.delete()
                    return false
                }
            }
            if (targetFile.exists()) targetFile.delete()
            val renamed = tempFile.renameTo(targetFile)
            if (!renamed) tempFile.delete()
            renamed
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed writing draft source ${targetFile.name}", e)
            tempFile.delete()
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun decodeUriWithImageDecoder(
        uri: Uri,
        maxTargetDim: Int,
        sampleMultiplier: Int,
    ): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val effectiveMax = (maxTargetDim / sampleMultiplier).coerceAtLeast(1)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val srcW = info.size.width
            val srcH = info.size.height
            val longSide = max(srcW, srcH)
            if (longSide > effectiveMax) {
                val scale = effectiveMax.toFloat() / longSide.toFloat()
                val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                decoder.setTargetSize(targetW, targetH)
            } else if (sampleMultiplier > 1) {
                decoder.setTargetSampleSize(sampleMultiplier)
            }
        }
    }

    private fun decodeUriWithBitmapFactory(
        uri: Uri,
        maxTargetDim: Int,
        sampleMultiplier: Int,
    ): Bitmap? {
        val resolver = context.contentResolver

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        val openedBounds = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
            true
        } ?: false
        if (!openedBounds) {
            throw IOException("ContentResolver returned null InputStream for bounds")
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val baseSample = LiveWallpaperStore.calculateSampleSizeForMaxDim(
            sourceWidth = boundsOptions.outWidth,
            sourceHeight = boundsOptions.outHeight,
            maxDim = maxTargetDim,
        )
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = (baseSample * sampleMultiplier).coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val orientation = readExifOrientation(uri)
        return applyExifOrientation(decoded, orientation)
    }

    private fun readExifOrientation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return try {
            val transformed = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true,
            )
            if (transformed != bitmap) bitmap.recycle()
            transformed
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun classifyException(e: Exception): ImageLoadFailureReason {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && e is ImageDecoder.DecodeException) {
            return when (e.error) {
                ImageDecoder.DecodeException.SOURCE_EXCEPTION -> ImageLoadFailureReason.READ_ERROR
                else -> ImageLoadFailureReason.UNSUPPORTED_FORMAT
            }
        }
        return when (e) {
            is IllegalArgumentException -> ImageLoadFailureReason.UNSUPPORTED_FORMAT
            is SecurityException, is IOException -> ImageLoadFailureReason.READ_ERROR
            else -> ImageLoadFailureReason.READ_ERROR
        }
    }

    private fun decodeFileWithinMaxDim(file: File, maxDim: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = LiveWallpaperStore.calculateSampleSizeForMaxDim(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                maxDim = maxDim,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null
        return scaleDownWithinMaxDim(decoded, maxDim)
    }

    private fun decodeResourceWithinMaxDim(resId: Int, maxDim: Int): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inScaled = false
        }
        BitmapFactory.decodeResource(context.resources, resId, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = LiveWallpaperStore.calculateSampleSizeForMaxDim(
                sourceWidth = boundsOptions.outWidth,
                sourceHeight = boundsOptions.outHeight,
                maxDim = maxDim,
            )
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(context.resources, resId, decodeOptions) ?: return null
        return scaleDownWithinMaxDim(decoded, maxDim)
    }

    private fun scaleDownWithinMaxDim(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longSide.toFloat()
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }

    private fun ensureDir(dir: File) {
        if (!dir.exists()) dir.mkdirs()
    }

    private fun copyDirectoryContents(fromDir: File, toDir: File) {
        ensureDir(toDir)
        toDir.listFiles()?.forEach { it.delete() }
        fromDir.listFiles()?.forEach { file ->
            if (file.isFile && !file.name.endsWith(".tmp")) {
                copyFile(file, File(toDir, file.name))
            }
        }
    }

    private fun copyFile(src: File, dst: File) {
        try {
            src.inputStream().use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed copying ${src.name} to ${dst.name}", e)
        }
    }

    companion object {
        private const val LOG_TAG = "Dayfall"
        private const val DRAFT_DIR_NAME = "draft"
        private const val APPLIED_SNAPSHOT_DIR_NAME = "draft_applied"
        private const val UNDO_SNAPSHOT_DIR_NAME = "draft_undo"

        const val LIGHT_SOURCE_NAME = "light_source.jpg"
        const val DARK_SOURCE_NAME = "dark_source.jpg"
        const val AUTO_SOURCE_NAME = "auto_source.jpg"
        private const val LEGACY_SOURCE_FILE_NAME = "source.jpg"

        private const val SOURCE_JPEG_QUALITY = 95
        const val PREVIEW_WIDTH_PX = 360
    }
}
