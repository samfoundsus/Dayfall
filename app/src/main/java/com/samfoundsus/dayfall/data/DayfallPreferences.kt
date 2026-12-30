package com.samfoundsus.dayfall.data

import android.content.Context
import com.samfoundsus.dayfall.imagegen.NormalizedCropRect

enum class WallpaperMode {
    TWO_IMAGES,
    ONE_IMAGE,
}

enum class AutoStyle {
    SOFT,
    FLIP,
}

enum class ContrastLevel {
    STANDARD,
    MEDIUM,
    HIGH,
}

enum class SlotOrigin {
    PLACEHOLDER,
    CUSTOM,
    SOURCE,
    AUTO,
}

data class SlotDraft(
    val origin: SlotOrigin = SlotOrigin.PLACEHOLDER,
    val crop: NormalizedCropRect = NormalizedCropRect(),
    val blur: Int = 0,
    val dim: Int = 0,
    val accentArgb: Int? = null,
) {
    val isUneditedPlaceholderImage: Boolean
        get() = origin == SlotOrigin.PLACEHOLDER && blur == 0 && dim == 0 && isFullCrop(crop)

    val isUneditedPlaceholder: Boolean
        get() = isUneditedPlaceholderImage && accentArgb == null

    private fun isFullCrop(rect: NormalizedCropRect): Boolean {
        val c = rect.clamped()
        return c.left <= 0.0005f && c.top <= 0.0005f && c.right >= 0.9995f && c.bottom >= 0.9995f
    }
}

data class DraftState(
    val mode: WallpaperMode = WallpaperMode.TWO_IMAGES,
    val lightSlot: SlotDraft = SlotDraft(),
    val darkSlot: SlotDraft = SlotDraft(),
    val autoSourceIsDark: Boolean = false,
    val autoStyle: AutoStyle = AutoStyle.SOFT,
    val autoStrength: Int = DayfallPreferences.DEFAULT_AUTO_STRENGTH,
    val parallaxEnabled: Boolean = false,
    val draftRevision: Long = 0L,
    val appliedRevision: Long = 0L,
    val sourcePairId: String? = null,
    val isPairEdited: Boolean = false,
) {
    val hasUnappliedChanges: Boolean
        get() = draftRevision != appliedRevision

    val hasAnyAutoSlot: Boolean
        get() = mode == WallpaperMode.ONE_IMAGE &&
            (lightSlot.origin == SlotOrigin.AUTO || darkSlot.origin == SlotOrigin.AUTO)

    fun slotFor(isDark: Boolean): SlotDraft = if (isDark) darkSlot else lightSlot

    fun withSlot(isDark: Boolean, slot: SlotDraft, incrementRevision: Boolean = true): DraftState {
        val nextRev = if (incrementRevision) draftRevision + 1L else draftRevision
        val nextEdited = if (incrementRevision && sourcePairId != null) true else isPairEdited
        return if (isDark) {
            copy(darkSlot = slot, draftRevision = nextRev, isPairEdited = nextEdited)
        } else {
            copy(lightSlot = slot, draftRevision = nextRev, isPairEdited = nextEdited)
        }
    }
}

/**
 * Persists Dayfall's draft state, last-applied snapshot metadata, and update-check timestamp.
 */
class DayfallPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isDraftInitialized: Boolean
        get() = prefs.getBoolean(KEY_DRAFT_INITIALIZED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DRAFT_INITIALIZED, value).apply()
        }

    var lastUpdateCheckTimestampMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()
        }

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, value).apply()
        }

    var appliedPairId: String?
        get() = prefs.getString(KEY_APPLIED_PAIR_ID, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_APPLIED_PAIR_ID)
                else putString(KEY_APPLIED_PAIR_ID, value)
            }.apply()
        }

    var contrastLevel: ContrastLevel
        get() {
            val stored = prefs.getString(KEY_CONTRAST_LEVEL, ContrastLevel.STANDARD.name)
            return runCatching { ContrastLevel.valueOf(stored ?: ContrastLevel.STANDARD.name) }
                .getOrDefault(ContrastLevel.STANDARD)
        }
        set(value) {
            prefs.edit().putString(KEY_CONTRAST_LEVEL, value.name).apply()
        }

    fun shouldRunAutomaticUpdateCheck(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!autoCheckUpdates) return false
        val last = lastUpdateCheckTimestampMs
        return last == 0L || (nowMs - last) >= AUTO_UPDATE_INTERVAL_MS
    }

    /** Reads legacy Phase 3 preferences during one-time migration to draft/live separation. */
    fun readLegacyMode(): WallpaperMode {
        return when (prefs.getString(KEY_LEGACY_MODE, WallpaperMode.TWO_IMAGES.name)) {
            WallpaperMode.ONE_IMAGE.name -> WallpaperMode.ONE_IMAGE
            else -> WallpaperMode.TWO_IMAGES
        }
    }

    fun readLegacyAutoSourceIsDark(): Boolean = prefs.getBoolean(KEY_LEGACY_AUTO_SOURCE_IS_DARK, false)

    fun readLegacyAutoStyle(): AutoStyle {
        return when (prefs.getString(KEY_LEGACY_AUTO_STYLE, AutoStyle.SOFT.name)) {
            AutoStyle.FLIP.name -> AutoStyle.FLIP
            else -> AutoStyle.SOFT
        }
    }

    fun readLegacyAutoStrength(): Int =
        prefs.getInt(KEY_LEGACY_AUTO_STRENGTH, DEFAULT_AUTO_STRENGTH).coerceIn(0, 100)

    fun loadDraftState(): DraftState = readState(PREFIX_DRAFT)

    fun saveDraftState(state: DraftState) {
        writeState(PREFIX_DRAFT, state)
    }

    fun loadAppliedState(): DraftState = readState(PREFIX_APPLIED)

    fun saveAppliedState(state: DraftState) {
        writeState(PREFIX_APPLIED, state)
    }

    private fun readState(prefix: String): DraftState {
        val mode = when (prefs.getString("${prefix}mode", WallpaperMode.TWO_IMAGES.name)) {
            WallpaperMode.ONE_IMAGE.name -> WallpaperMode.ONE_IMAGE
            else -> WallpaperMode.TWO_IMAGES
        }
        val style = when (prefs.getString("${prefix}auto_style", AutoStyle.SOFT.name)) {
            AutoStyle.FLIP.name -> AutoStyle.FLIP
            else -> AutoStyle.SOFT
        }
        return DraftState(
            mode = mode,
            lightSlot = readSlot("${prefix}light_"),
            darkSlot = readSlot("${prefix}dark_"),
            autoSourceIsDark = prefs.getBoolean("${prefix}auto_source_is_dark", false),
            autoStyle = style,
            autoStrength = prefs.getInt("${prefix}auto_strength", DEFAULT_AUTO_STRENGTH).coerceIn(0, 100),
            parallaxEnabled = prefs.getBoolean("${prefix}parallax_enabled", false),
            draftRevision = prefs.getLong("${prefix}draft_rev", 0L),
            appliedRevision = prefs.getLong("${prefix}applied_rev", 0L),
            sourcePairId = prefs.getString("${prefix}source_pair_id", null)?.takeIf { it.isNotBlank() },
            isPairEdited = prefs.getBoolean("${prefix}is_pair_edited", false),
        )
    }

    private fun writeState(prefix: String, state: DraftState) {
        prefs.edit().apply {
            putString("${prefix}mode", state.mode.name)
            putBoolean("${prefix}auto_source_is_dark", state.autoSourceIsDark)
            putString("${prefix}auto_style", state.autoStyle.name)
            putInt("${prefix}auto_strength", state.autoStrength.coerceIn(0, 100))
            putBoolean("${prefix}parallax_enabled", state.parallaxEnabled)
            putLong("${prefix}draft_rev", state.draftRevision)
            putLong("${prefix}applied_rev", state.appliedRevision)
            if (state.sourcePairId != null) {
                putString("${prefix}source_pair_id", state.sourcePairId)
            } else {
                remove("${prefix}source_pair_id")
            }
            putBoolean("${prefix}is_pair_edited", state.isPairEdited)
            writeSlot(this, "${prefix}light_", state.lightSlot)
            writeSlot(this, "${prefix}dark_", state.darkSlot)
        }.apply()
    }

    private fun readSlot(prefix: String): SlotDraft {
        val originName = prefs.getString("${prefix}origin", SlotOrigin.PLACEHOLDER.name)
        val origin = runCatching { SlotOrigin.valueOf(originName ?: SlotOrigin.PLACEHOLDER.name) }
            .getOrDefault(SlotOrigin.PLACEHOLDER)
        val crop = NormalizedCropRect(
            left = prefs.getFloat("${prefix}crop_l", 0f),
            top = prefs.getFloat("${prefix}crop_t", 0f),
            right = prefs.getFloat("${prefix}crop_r", 1f),
            bottom = prefs.getFloat("${prefix}crop_b", 1f),
        ).clamped()
        val blur = prefs.getInt("${prefix}blur", 0).coerceIn(0, 100)
        val dim = prefs.getInt("${prefix}dim", 0).coerceIn(0, 40)
        val hasAccent = prefs.getBoolean("${prefix}has_accent", false)
        val accentArgb = if (hasAccent) {
            AccentColors.opaqueArgb(prefs.getInt("${prefix}accent_argb", 0))
        } else {
            null
        }
        return SlotDraft(origin = origin, crop = crop, blur = blur, dim = dim, accentArgb = accentArgb)
    }

    private fun writeSlot(
        editor: android.content.SharedPreferences.Editor,
        prefix: String,
        slot: SlotDraft,
    ) {
        val c = slot.crop.clamped()
        editor.putString("${prefix}origin", slot.origin.name)
        editor.putFloat("${prefix}crop_l", c.left)
        editor.putFloat("${prefix}crop_t", c.top)
        editor.putFloat("${prefix}crop_r", c.right)
        editor.putFloat("${prefix}crop_b", c.bottom)
        editor.putInt("${prefix}blur", slot.blur.coerceIn(0, 100))
        editor.putInt("${prefix}dim", slot.dim.coerceIn(0, 40))
        if (slot.accentArgb != null) {
            editor.putBoolean("${prefix}has_accent", true)
            editor.putInt("${prefix}accent_argb", AccentColors.opaqueArgb(slot.accentArgb))
        } else {
            editor.putBoolean("${prefix}has_accent", false)
            editor.remove("${prefix}accent_argb")
        }
    }

    companion object {
        private const val PREFS_NAME = "dayfall_prefs"
        private const val KEY_DRAFT_INITIALIZED = "draft_initialized_v4"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_APPLIED_PAIR_ID = "applied_pair_id"
        private const val KEY_CONTRAST_LEVEL = "contrast_level"

        private const val KEY_LEGACY_MODE = "wallpaper_mode"
        private const val KEY_LEGACY_AUTO_SOURCE_IS_DARK = "auto_source_is_dark"
        private const val KEY_LEGACY_AUTO_STYLE = "auto_style"
        private const val KEY_LEGACY_AUTO_STRENGTH = "auto_strength"

        private const val PREFIX_DRAFT = "draft_"
        private const val PREFIX_APPLIED = "applied_"

        const val DEFAULT_AUTO_STRENGTH = 80
        private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
