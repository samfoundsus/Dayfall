package com.samfoundsus.dayfall.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/**
 * Snapshot of a saved Light + Dark wallpaper pair stored in `files/library/<id>/pair.json`.
 */
data class SavedPair(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val mode: WallpaperMode,
    val lightSlot: SlotDraft,
    val darkSlot: SlotDraft,
    val autoSourceIsDark: Boolean,
    val autoStyle: AutoStyle,
    val autoStrength: Int,
    val parallaxEnabled: Boolean = false,
) {
    fun toDraftState(nextRevision: Long, appliedRevision: Long): DraftState {
        return DraftState(
            mode = mode,
            lightSlot = lightSlot,
            darkSlot = darkSlot,
            autoSourceIsDark = autoSourceIsDark,
            autoStyle = autoStyle,
            autoStrength = autoStrength,
            parallaxEnabled = parallaxEnabled,
            draftRevision = nextRevision,
            appliedRevision = appliedRevision,
            sourcePairId = id,
            isPairEdited = false,
        )
    }
}

sealed interface SavePairResult {
    data class Success(val pair: SavedPair) : SavePairResult
    data object LimitReached : SavePairResult
    data object Failed : SavePairResult
}

/**
 * Pure JSON serialization and deserialization for [SavedPair] using Android's built-in `org.json`.
 */
object SavedPairJson {

    private const val KEY_ID = "id"
    private const val KEY_NAME = "name"
    private const val KEY_CREATED_AT = "createdAt"
    private const val KEY_UPDATED_AT = "updatedAt"
    private const val KEY_MODE = "mode"
    private const val KEY_LIGHT_SLOT = "lightSlot"
    private const val KEY_DARK_SLOT = "darkSlot"
    private const val KEY_AUTO_SOURCE_IS_DARK = "autoSourceIsDark"
    private const val KEY_AUTO_STYLE = "autoStyle"
    private const val KEY_AUTO_STRENGTH = "autoStrength"
    private const val KEY_PARALLAX_ENABLED = "parallaxEnabled"

    private const val KEY_ORIGIN = "origin"
    private const val KEY_CROP_L = "cropLeft"
    private const val KEY_CROP_T = "cropTop"
    private const val KEY_CROP_R = "cropRight"
    private const val KEY_CROP_B = "cropBottom"
    private const val KEY_BLUR = "blur"
    private const val KEY_DIM = "dim"
    private const val KEY_ACCENT_ARGB = "accentArgb"

    fun toJson(pair: SavedPair): JSONObject = mapToJsonObject(toMap(pair))

    fun toJsonString(pair: SavedPair): String = toJson(pair).toString(2)

    fun fromJsonString(rawJson: String): SavedPair? {
        return try {
            fromJson(JSONObject(rawJson))
        } catch (_: Exception) {
            null
        }
    }

    fun fromJson(obj: JSONObject): SavedPair? = fromMap(jsonObjectToMap(obj))

    fun toMap(pair: SavedPair): Map<String, Any?> {
        return linkedMapOf(
            KEY_ID to pair.id,
            KEY_NAME to pair.name,
            KEY_CREATED_AT to pair.createdAt,
            KEY_UPDATED_AT to pair.updatedAt,
            KEY_MODE to pair.mode.name,
            KEY_LIGHT_SLOT to slotToMap(pair.lightSlot),
            KEY_DARK_SLOT to slotToMap(pair.darkSlot),
            KEY_AUTO_SOURCE_IS_DARK to pair.autoSourceIsDark,
            KEY_AUTO_STYLE to pair.autoStyle.name,
            KEY_AUTO_STRENGTH to pair.autoStrength.coerceIn(0, 100),
            KEY_PARALLAX_ENABLED to pair.parallaxEnabled,
        )
    }

    fun fromMap(map: Map<String, Any?>): SavedPair? {
        val id = (map[KEY_ID] as? String)?.trim().orEmpty()
        val name = (map[KEY_NAME] as? String)?.trim().orEmpty()
        if (id.isEmpty() || name.isEmpty()) return null

        val createdAt = (map[KEY_CREATED_AT] as? Number)?.toLong() ?: 0L
        val updatedAt = (map[KEY_UPDATED_AT] as? Number)?.toLong() ?: createdAt
        val mode = when (map[KEY_MODE] as? String) {
            WallpaperMode.ONE_IMAGE.name -> WallpaperMode.ONE_IMAGE
            else -> WallpaperMode.TWO_IMAGES
        }
        val autoStyle = when (map[KEY_AUTO_STYLE] as? String) {
            AutoStyle.FLIP.name -> AutoStyle.FLIP
            else -> AutoStyle.SOFT
        }
        val autoStrength = ((map[KEY_AUTO_STRENGTH] as? Number)?.toInt()
            ?: DayfallPreferences.DEFAULT_AUTO_STRENGTH).coerceIn(0, 100)
        val autoSourceIsDark = (map[KEY_AUTO_SOURCE_IS_DARK] as? Boolean) ?: false
        val parallaxEnabled = (map[KEY_PARALLAX_ENABLED] as? Boolean) ?: false

        @Suppress("UNCHECKED_CAST")
        val lightSlot = (map[KEY_LIGHT_SLOT] as? Map<String, Any?>)?.let(::slotFromMap) ?: SlotDraft()

        @Suppress("UNCHECKED_CAST")
        val darkSlot = (map[KEY_DARK_SLOT] as? Map<String, Any?>)?.let(::slotFromMap) ?: SlotDraft()

        return SavedPair(
            id = id,
            name = name,
            createdAt = createdAt,
            updatedAt = updatedAt,
            mode = mode,
            lightSlot = lightSlot,
            darkSlot = darkSlot,
            autoSourceIsDark = autoSourceIsDark,
            autoStyle = autoStyle,
            autoStrength = autoStrength,
            parallaxEnabled = parallaxEnabled,
        )
    }

    private fun slotToMap(slot: SlotDraft): Map<String, Any?> {
        val crop = slot.crop.clamped()
        return linkedMapOf<String, Any?>(
            KEY_ORIGIN to slot.origin.name,
            KEY_CROP_L to crop.left.toDouble(),
            KEY_CROP_T to crop.top.toDouble(),
            KEY_CROP_R to crop.right.toDouble(),
            KEY_CROP_B to crop.bottom.toDouble(),
            KEY_BLUR to slot.blur.coerceIn(0, 100),
            KEY_DIM to slot.dim.coerceIn(0, 40),
        ).apply {
            if (slot.accentArgb != null) {
                put(KEY_ACCENT_ARGB, AccentColors.opaqueArgb(slot.accentArgb))
            }
        }
    }

    private fun slotFromMap(map: Map<String, Any?>): SlotDraft {
        val originName = (map[KEY_ORIGIN] as? String) ?: SlotOrigin.PLACEHOLDER.name
        val origin = runCatching { SlotOrigin.valueOf(originName) }
            .getOrDefault(SlotOrigin.PLACEHOLDER)
        val crop = NormalizedCropRect(
            left = (map[KEY_CROP_L] as? Number)?.toFloat() ?: 0f,
            top = (map[KEY_CROP_T] as? Number)?.toFloat() ?: 0f,
            right = (map[KEY_CROP_R] as? Number)?.toFloat() ?: 1f,
            bottom = (map[KEY_CROP_B] as? Number)?.toFloat() ?: 1f,
        ).clamped()
        val blur = ((map[KEY_BLUR] as? Number)?.toInt() ?: 0).coerceIn(0, 100)
        val dim = ((map[KEY_DIM] as? Number)?.toInt() ?: 0).coerceIn(0, 40)
        val accentArgb = (map[KEY_ACCENT_ARGB] as? Number)?.toInt()?.let(AccentColors::opaqueArgb)
        return SlotDraft(
            origin = origin,
            crop = crop,
            blur = blur,
            dim = dim,
            accentArgb = accentArgb,
        )
    }

    private fun mapToJsonObject(map: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        for ((key, value) in map) {
            when (value) {
                null -> Unit
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    obj.put(key, mapToJsonObject(value as Map<String, Any?>))
                }
                else -> obj.put(key, value)
            }
        }
        return obj
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            out[key] = when {
                value == null || value === JSONObject.NULL -> null
                value is JSONObject -> jsonObjectToMap(value)
                else -> value
            }
        }
        return out
    }
}

/**
 * Manages the user's saved wallpaper pairs library under `files/library/<id>/`.
 *
 * Stores only draft source images, small rendered thumbnails (~360 px wide), and `pair.json`.
 * Never stores full-resolution rendered wallpapers and is never read by `:wallpaper`.
 * All mutating writes are performed atomically via temp folders/files before rename.
 */
class LibraryRepository(
    context: Context,
    private val draftRepo: DraftRepository = DraftRepository(context.applicationContext),
) {

    private val libraryDir: File = File(context.applicationContext.filesDir, LIBRARY_DIR_NAME)

    fun listPairs(): List<SavedPair> {
        if (!libraryDir.exists()) return emptyList()
        val dirs = libraryDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?: return emptyList()

        return dirs.mapNotNull { dir ->
            val jsonFile = File(dir, PAIR_JSON_NAME)
            if (!jsonFile.exists() || jsonFile.length() == 0L) return@mapNotNull null
            runCatching { SavedPairJson.fromJsonString(jsonFile.readText()) }.getOrNull()
        }.sortedByDescending { it.updatedAt }
    }

    fun getPair(id: String): SavedPair? {
        val jsonFile = File(pairDir(id), PAIR_JSON_NAME)
        if (!jsonFile.exists() || jsonFile.length() == 0L) return null
        return runCatching { SavedPairJson.fromJsonString(jsonFile.readText()) }.getOrNull()
    }

    fun countPairs(excludeIds: Set<String> = emptySet()): Int {
        return listPairs().count { it.id !in excludeIds }
    }

    fun computeStorageBytes(excludeIds: Set<String> = emptySet()): Long {
        if (!libraryDir.exists()) return 0L
        var total = 0L
        libraryDir.listFiles()?.forEach { dir ->
            if (dir.isDirectory && !dir.name.startsWith(".") && dir.name !in excludeIds) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile) total += file.length()
                }
            }
        }
        return total
    }

    fun loadPairThumbnails(pairId: String): Pair<Bitmap?, Bitmap?> {
        val dir = pairDir(pairId)
        val light = decodeThumbnail(File(dir, LIGHT_THUMB_NAME))
        val dark = decodeThumbnail(File(dir, DARK_THUMB_NAME))
        return light to dark
    }

    /**
     * Atomically saves the current [draft] as a new library pair under `files/library/<id>/`.
     */
    fun saveDraftAsNewPair(
        draft: DraftState,
        name: String,
        excludeIdsForLimit: Set<String> = emptySet(),
    ): SavePairResult {
        ensureLibraryDir()
        val existing = listPairs().filter { it.id !in excludeIdsForLimit }
        if (existing.size >= MAX_SAVED_PAIRS) {
            return SavePairResult.LimitReached
        }

        val now = System.currentTimeMillis()
        val cleanName = name.trim().ifEmpty { nextDefaultPairName(existing) }
        val id = UUID.randomUUID().toString()
        val pair = SavedPair(
            id = id,
            name = cleanName,
            createdAt = now,
            updatedAt = now,
            mode = draft.mode,
            lightSlot = draft.lightSlot,
            darkSlot = draft.darkSlot,
            autoSourceIsDark = draft.autoSourceIsDark,
            autoStyle = draft.autoStyle,
            autoStrength = draft.autoStrength,
            parallaxEnabled = draft.parallaxEnabled,
        )

        val tempDir = File(libraryDir, ".tmp_$id")
        val finalDir = pairDir(id)
        return try {
            if (!writePairFolderFromDraft(tempDir, pair, draft)) {
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!tempDir.renameTo(finalDir)) {
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            SavePairResult.Success(pair)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed saving new pair", e)
            tempDir.deleteRecursively()
            SavePairResult.Failed
        }
    }

    /**
     * Atomically overwrites an existing library pair with the current [draft] and updated [name].
     */
    fun updateExistingPair(
        pairId: String,
        draft: DraftState,
        name: String,
    ): SavePairResult {
        ensureLibraryDir()
        val existing = getPair(pairId) ?: return SavePairResult.Failed
        val now = System.currentTimeMillis()
        val cleanName = name.trim().ifEmpty { existing.name }
        val updated = SavedPair(
            id = existing.id,
            name = cleanName,
            createdAt = existing.createdAt,
            updatedAt = now,
            mode = draft.mode,
            lightSlot = draft.lightSlot,
            darkSlot = draft.darkSlot,
            autoSourceIsDark = draft.autoSourceIsDark,
            autoStyle = draft.autoStyle,
            autoStrength = draft.autoStrength,
            parallaxEnabled = draft.parallaxEnabled,
        )

        val token = UUID.randomUUID().toString()
        val tempDir = File(libraryDir, ".tmp_$token")
        val backupDir = File(libraryDir, ".bak_$token")
        val finalDir = pairDir(existing.id)

        return try {
            if (!writePairFolderFromDraft(tempDir, updated, draft)) {
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            if (finalDir.exists() && !finalDir.renameTo(backupDir)) {
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            if (!tempDir.renameTo(finalDir)) {
                if (backupDir.exists()) backupDir.renameTo(finalDir)
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            backupDir.deleteRecursively()
            SavePairResult.Success(updated)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed updating pair $pairId", e)
            if (!finalDir.exists() && backupDir.exists()) {
                backupDir.renameTo(finalDir)
            }
            tempDir.deleteRecursively()
            SavePairResult.Failed
        }
    }

    /**
     * Atomically renames a saved pair by rewriting `pair.json.tmp` and renaming over `pair.json`.
     */
    fun renamePair(pairId: String, newName: String): SavedPair? {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return null
        val existing = getPair(pairId) ?: return null
        val updated = existing.copy(name = trimmed, updatedAt = System.currentTimeMillis())
        val dir = pairDir(pairId)
        val tmpJson = File(dir, "$PAIR_JSON_NAME.tmp")
        val finalJson = File(dir, PAIR_JSON_NAME)
        return try {
            tmpJson.writeText(SavedPairJson.toJsonString(updated))
            if (finalJson.exists()) finalJson.delete()
            if (!tmpJson.renameTo(finalJson)) {
                tmpJson.delete()
                return null
            }
            updated
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed renaming pair $pairId", e)
            tmpJson.delete()
            null
        }
    }

    /**
     * Atomically duplicates a saved pair (copying its sources, thumbnails, and metadata).
     */
    fun duplicatePair(
        pairId: String,
        copySuffix: String,
        excludeIdsForLimit: Set<String> = emptySet(),
    ): SavePairResult {
        ensureLibraryDir()
        val existingList = listPairs().filter { it.id !in excludeIdsForLimit }
        if (existingList.size >= MAX_SAVED_PAIRS) {
            return SavePairResult.LimitReached
        }
        val source = getPair(pairId) ?: return SavePairResult.Failed
        val sourceDir = pairDir(pairId)
        if (!sourceDir.exists()) return SavePairResult.Failed

        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val copyName = "${source.name} $copySuffix".trim()
        val duplicated = source.copy(
            id = newId,
            name = copyName,
            createdAt = now,
            updatedAt = now,
        )

        val tempDir = File(libraryDir, ".tmp_$newId")
        val finalDir = pairDir(newId)
        return try {
            tempDir.mkdirs()
            sourceDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name != PAIR_JSON_NAME && !file.name.endsWith(".tmp")) {
                    copyFile(file, File(tempDir, file.name))
                }
            }
            File(tempDir, PAIR_JSON_NAME).writeText(SavedPairJson.toJsonString(duplicated))
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!tempDir.renameTo(finalDir)) {
                tempDir.deleteRecursively()
                return SavePairResult.Failed
            }
            SavePairResult.Success(duplicated)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed duplicating pair $pairId", e)
            tempDir.deleteRecursively()
            SavePairResult.Failed
        }
    }

    /**
     * Loads a saved pair into the DRAFT folder and preferences without touching live files.
     * Returns the new [DraftState] plus a [DiscardUndoBackup] so the user can Undo.
     */
    fun loadPairIntoDraft(
        pair: SavedPair,
        currentDraft: DraftState,
    ): Pair<DraftState, DiscardUndoBackup>? {
        val sourceDir = pairDir(pair.id)
        if (!sourceDir.exists()) return null

        val newDraft = pair.toDraftState(
            nextRevision = currentDraft.draftRevision + 1L,
            appliedRevision = currentDraft.appliedRevision,
        )
        val backup = draftRepo.replaceDraftWithUndoBackup(
            currentDraft = currentDraft,
            newDraft = newDraft,
            populateDraftSources = { targetDraftDir ->
                for (fileName in SOURCE_FILE_NAMES) {
                    val src = File(sourceDir, fileName)
                    if (src.exists() && src.length() > 0L) {
                        copyFile(src, File(targetDraftDir, fileName))
                    }
                }
            },
        )
        return newDraft to backup
    }

    /**
     * Permanently deletes the on-disk folders for [pairIds]. Called only after the Undo Snackbar
     * expires without Undo.
     */
    fun deletePairFiles(pairIds: Collection<String>) {
        val prefs = draftRepo.preferences
        val activeId = prefs.appliedPairId
        pairIds.forEach { id ->
            val dir = pairDir(id)
            if (dir.exists()) {
                dir.deleteRecursively()
            }
            if (activeId == id) {
                prefs.appliedPairId = null
            }
        }
    }

    private fun writePairFolderFromDraft(
        targetDir: File,
        pair: SavedPair,
        draft: DraftState,
    ): Boolean {
        if (!targetDir.exists() && !targetDir.mkdirs()) return false

        // 1. Copy draft source files (never full-res rendered wallpapers).
        val draftDir = draftRepo.getDraftDir()
        for (fileName in SOURCE_FILE_NAMES) {
            val src = File(draftDir, fileName)
            if (src.exists() && src.length() > 0L) {
                if (!copyFile(src, File(targetDir, fileName))) return false
            }
        }

        // 2. Render and store ~360 px wide thumbnails for both slots.
        val lightThumb = draftRepo.renderSlotPreview(draft, isDark = false, previewWidth = THUMB_WIDTH_PX)
        if (lightThumb != null) {
            val ok = try {
                writeJpeg(lightThumb, File(targetDir, LIGHT_THUMB_NAME))
            } finally {
                if (!lightThumb.isRecycled) lightThumb.recycle()
            }
            if (!ok) return false
        }

        val darkThumb = draftRepo.renderSlotPreview(draft, isDark = true, previewWidth = THUMB_WIDTH_PX)
        if (darkThumb != null) {
            val ok = try {
                writeJpeg(darkThumb, File(targetDir, DARK_THUMB_NAME))
            } finally {
                if (!darkThumb.isRecycled) darkThumb.recycle()
            }
            if (!ok) return false
        }

        // 3. Write pair.json metadata.
        File(targetDir, PAIR_JSON_NAME).writeText(SavedPairJson.toJsonString(pair))
        return true
    }

    private fun pairDir(id: String): File = File(libraryDir, id)

    private fun ensureLibraryDir() {
        if (!libraryDir.exists()) libraryDir.mkdirs()
    }

    private fun decodeThumbnail(file: File): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (_: Exception) {
            null
        }
    }

    private fun writeJpeg(bitmap: Bitmap, target: File): Boolean {
        return try {
            FileOutputStream(target).use { out ->
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
                out.flush()
                ok
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed writing thumbnail ${target.name}", e)
            false
        }
    }

    private fun copyFile(src: File, dst: File): Boolean {
        return try {
            src.inputStream().use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output)
                    output.flush()
                }
            }
            true
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed copying ${src.name} to library", e)
            false
        }
    }

    companion object {
        private const val LOG_TAG = "Dayfall"
        private const val LIBRARY_DIR_NAME = "library"
        private const val PAIR_JSON_NAME = "pair.json"
        private const val LIGHT_THUMB_NAME = "light_thumb.jpg"
        private const val DARK_THUMB_NAME = "dark_thumb.jpg"
        private const val THUMB_WIDTH_PX = DraftRepository.PREVIEW_WIDTH_PX
        private const val THUMB_JPEG_QUALITY = 85

        const val MAX_SAVED_PAIRS = 30

        private val SOURCE_FILE_NAMES = listOf(
            DraftRepository.LIGHT_SOURCE_NAME,
            DraftRepository.DARK_SOURCE_NAME,
            DraftRepository.AUTO_SOURCE_NAME,
        )

        fun nextDefaultPairName(existingPairs: List<SavedPair>, prefix: String = "Pair"): String {
            val usedNames = existingPairs.map { it.name.trim().lowercase(Locale.ROOT) }.toSet()
            var index = 1
            while ("$prefix $index".lowercase(Locale.ROOT) in usedNames) {
                index++
            }
            return "$prefix $index"
        }

        fun formatStorageBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) {
                return String.format(Locale.US, "%d KB", kb.toInt().coerceAtLeast(1))
            }
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.1f MB", mb)
        }
    }
}
