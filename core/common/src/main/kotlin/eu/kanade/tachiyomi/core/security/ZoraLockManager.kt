package eu.kanade.tachiyomi.core.security

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Inject
@SingleIn(AppScope::class)
class ZoraLockManager(
    val preferences: ZoraLockPreferences,
) {
    enum class PasscodeSetupError {
        EMPTY_PASSCODE,
        EMPTY_DECOY,
        CODES_MUST_DIFFER,
        MATCHES_DECOY,
        MATCHES_PRIMARY,
    }

    private val _isAlterUnlocked = MutableStateFlow(false)
    val isAlterUnlocked: StateFlow<Boolean> = _isAlterUnlocked.asStateFlow()

    private val _isDecoyUnlocked = MutableStateFlow(false)
    val isDecoyUnlocked: StateFlow<Boolean> = _isDecoyUnlocked.asStateFlow()

    init {
        migrateLegacyStateIfNeeded()
    }

    fun hasPrimaryPasscode(): Boolean = preferences.zoraLockPasscodeHash.get().isNotBlank()

    fun hasConfiguredPasscodes(): Boolean {
        return preferences.zoraLockPasscodeHash.get().isNotBlank() &&
            preferences.zoraLockDecoyPasscodeHash.get().isNotBlank()
    }

    fun isActive(): Boolean {
        return preferences.zoraLockEnabled.get() && hasPrimaryPasscode()
    }

    /**
     * Validates and saves distinct primary and decoy passcodes as salted hashes.
     */
    fun configurePasscodes(
        passcode: String,
        decoyPasscode: String,
        enable: Boolean = true,
    ): PasscodeSetupError? {
        val normalizedPrimary = ZoraLockPasscodeHasher.normalize(passcode)
        val normalizedDecoy = ZoraLockPasscodeHasher.normalize(decoyPasscode)
        if (normalizedPrimary.isEmpty()) return PasscodeSetupError.EMPTY_PASSCODE
        if (normalizedDecoy.isEmpty()) return PasscodeSetupError.EMPTY_DECOY
        if (normalizedPrimary == normalizedDecoy) return PasscodeSetupError.CODES_MUST_DIFFER

        preferences.zoraLockPasscodeHash.set(ZoraLockPasscodeHasher.hash(normalizedPrimary))
        preferences.zoraLockDecoyPasscodeHash.set(ZoraLockPasscodeHasher.hash(normalizedDecoy))
        preferences.legacyPasscode.delete()
        preferences.legacyDecoyPasscode.delete()
        if (enable) {
            preferences.zoraLockEnabled.set(true)
        }
        return null
    }

    fun updatePrimaryPasscode(newPasscode: String): PasscodeSetupError? {
        val normalized = ZoraLockPasscodeHasher.normalize(newPasscode)
        if (normalized.isEmpty()) return PasscodeSetupError.EMPTY_PASSCODE
        val existingDecoy = preferences.zoraLockDecoyPasscodeHash.get()
        if (ZoraLockPasscodeHasher.verify(normalized, existingDecoy)) {
            return PasscodeSetupError.MATCHES_DECOY
        }
        preferences.zoraLockPasscodeHash.set(ZoraLockPasscodeHasher.hash(normalized))
        preferences.legacyPasscode.delete()
        return null
    }

    fun updateDecoyPasscode(newDecoyPasscode: String): PasscodeSetupError? {
        val normalized = ZoraLockPasscodeHasher.normalize(newDecoyPasscode)
        if (normalized.isEmpty()) return PasscodeSetupError.EMPTY_DECOY
        val existingPrimary = preferences.zoraLockPasscodeHash.get()
        if (ZoraLockPasscodeHasher.verify(normalized, existingPrimary)) {
            return PasscodeSetupError.MATCHES_PRIMARY
        }
        preferences.zoraLockDecoyPasscodeHash.set(ZoraLockPasscodeHasher.hash(normalized))
        preferences.legacyDecoyPasscode.delete()
        return null
    }

    /**
     * Checks if the search query matches the secret or decoy passcode hash.
     * Only active when ZoMics-Lock is enabled and configured.
     */
    fun tryUnlockWithCode(query: String?): Boolean {
        if (!isActive() || query.isNullOrBlank()) return false

        val primaryHash = preferences.zoraLockPasscodeHash.get()
        if (ZoraLockPasscodeHasher.verify(query, primaryHash)) {
            val newState = !_isAlterUnlocked.value
            _isAlterUnlocked.value = newState
            _isDecoyUnlocked.value = false
            return true
        }

        val decoyHash = preferences.zoraLockDecoyPasscodeHash.get()
        if (ZoraLockPasscodeHasher.verify(query, decoyHash)) {
            val newState = !_isDecoyUnlocked.value
            _isDecoyUnlocked.value = newState
            _isAlterUnlocked.value = false
            return true
        }

        return false
    }

    var onLockListener: (() -> Unit)? = null

    fun lock() {
        _isAlterUnlocked.value = false
        _isDecoyUnlocked.value = false
        onLockListener?.invoke()
    }

    fun unlock() {
        _isAlterUnlocked.value = true
        _isDecoyUnlocked.value = false
    }

    fun toggle() {
        _isAlterUnlocked.update { !it }
        _isDecoyUnlocked.value = false
    }

    fun isMangaLocked(mangaId: Long, categoryIds: Collection<Long> = emptyList()): Boolean {
        if (!isActive()) return false
        val lockedManga = preferences.zoraLockMangaIds.get()
        if (mangaId.toString() in lockedManga) return true
        val lockedCategories = preferences.zoraLockCategories.get()
        return categoryIds.any { it.toString() in lockedCategories }
    }

    fun isCategoryLocked(categoryId: Long): Boolean {
        if (!isActive()) return false
        return categoryId.toString() in preferences.zoraLockCategories.get()
    }

    fun isExtensionLocked(isNsfw: Boolean, pkgName: String? = null): Boolean {
        if (!isActive()) return false
        return preferences.zoraLockHideNsfwExtensions.get() && isNsfw
    }

    fun toggleMangaLock(mangaId: Long) {
        val current = preferences.zoraLockMangaIds.get().toMutableSet()
        val idStr = mangaId.toString()
        if (idStr in current) {
            current.remove(idStr)
        } else {
            current.add(idStr)
        }
        preferences.zoraLockMangaIds.set(current)
    }

    fun toggleCategoryLock(categoryId: Long) {
        val current = preferences.zoraLockCategories.get().toMutableSet()
        val idStr = categoryId.toString()
        if (idStr in current) {
            current.remove(idStr)
        } else {
            current.add(idStr)
        }
        preferences.zoraLockCategories.set(current)
    }

    private fun migrateLegacyStateIfNeeded() {
        // 1. Carry forward any prior zora_lock_* preferences to zomics_lock_* keys seamlessly.
        if (preferences.legacyMangaIds.isSet() && preferences.legacyMangaIds.get().isNotEmpty()) {
            preferences.zoraLockMangaIds.set(preferences.zoraLockMangaIds.get() + preferences.legacyMangaIds.get())
            preferences.legacyMangaIds.delete()
        }
        if (preferences.legacyCategories.isSet() && preferences.legacyCategories.get().isNotEmpty()) {
            preferences.zoraLockCategories.set(
                preferences.zoraLockCategories.get() + preferences.legacyCategories.get(),
            )
            preferences.legacyCategories.delete()
        }
        if (preferences.legacyPasscodeHash.isSet() &&
            preferences.legacyPasscodeHash.get().isNotBlank() &&
            preferences.zoraLockPasscodeHash.get().isBlank()
        ) {
            preferences.zoraLockPasscodeHash.set(preferences.legacyPasscodeHash.get())
            preferences.legacyPasscodeHash.delete()
        }
        if (preferences.legacyDecoyPasscodeHash.isSet() &&
            preferences.legacyDecoyPasscodeHash.get().isNotBlank() &&
            preferences.zoraLockDecoyPasscodeHash.get().isBlank()
        ) {
            preferences.zoraLockDecoyPasscodeHash.set(preferences.legacyDecoyPasscodeHash.get())
            preferences.legacyDecoyPasscodeHash.delete()
        }

        val legacyPrimaryPref = preferences.legacyPasscode
        val legacyDecoyPref = preferences.legacyDecoyPasscode
        val hasLegacyPlaintext = legacyPrimaryPref.isSet() || legacyDecoyPref.isSet()
        val hasLegacyEnabled = preferences.legacyEnabled.isSet()
        if (preferences.zoraLockV2Migrated.get() && !hasLegacyPlaintext && !hasLegacyEnabled) return

        val enabledPref = preferences.zoraLockEnabled
        val legacyExplicitlyEnabled = (preferences.legacyEnabled.isSet() && preferences.legacyEnabled.get()) ||
            (enabledPref.isSet() && enabledPref.get())
        val legacyExplicitlyDisabled = (preferences.legacyEnabled.isSet() && !preferences.legacyEnabled.get()) ||
            (enabledPref.isSet() && !enabledPref.get())
        val hasLockedContent = preferences.zoraLockMangaIds.get().isNotEmpty() ||
            preferences.zoraLockCategories.get().isNotEmpty()
        val rawLegacyPrimary = legacyPrimaryPref.takeIf { it.isSet() }?.get()?.trim().orEmpty()
        val rawLegacyDecoy = legacyDecoyPref.takeIf { it.isSet() }?.get()?.trim().orEmpty()

        val shouldActivateLegacyDefaults = (hasLockedContent && !legacyExplicitlyDisabled) || legacyExplicitlyEnabled
        val shouldMigrateCodes = hasLegacyPlaintext || shouldActivateLegacyDefaults

        if (shouldMigrateCodes && preferences.zoraLockPasscodeHash.get().isBlank()) {
            val primaryToMigrate = rawLegacyPrimary.ifBlank {
                if (shouldActivateLegacyDefaults) LEGACY_DEFAULT_PASSCODE else ""
            }
            val decoyToMigrate = rawLegacyDecoy.ifBlank {
                if (shouldActivateLegacyDefaults) LEGACY_DEFAULT_DECOY else ""
            }
            if (primaryToMigrate.isNotBlank()) {
                preferences.zoraLockPasscodeHash.set(ZoraLockPasscodeHasher.hash(primaryToMigrate))
            }
            if (
                decoyToMigrate.isNotBlank() &&
                ZoraLockPasscodeHasher.normalize(decoyToMigrate) !=
                ZoraLockPasscodeHasher.normalize(primaryToMigrate)
            ) {
                preferences.zoraLockDecoyPasscodeHash.set(ZoraLockPasscodeHasher.hash(decoyToMigrate))
            }
            if (shouldActivateLegacyDefaults) {
                enabledPref.set(true)
            }
        } else if (legacyExplicitlyEnabled) {
            enabledPref.set(true)
        }

        if (preferences.legacyEnabled.isSet()) preferences.legacyEnabled.delete()
        if (legacyPrimaryPref.isSet()) legacyPrimaryPref.delete()
        if (legacyDecoyPref.isSet()) legacyDecoyPref.delete()
        preferences.zoraLockV2Migrated.set(true)
    }

    private companion object {
        const val LEGACY_DEFAULT_PASSCODE = "zora"
        const val LEGACY_DEFAULT_DECOY = "decoy"
    }
}
