package eu.kanade.tachiyomi.core.security

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore.InMemoryPreference

class ZoraLockManagerTest {

    @Test
    fun `fresh install disables Zora-Lock and rejects legacy defaults zora and decoy`() {
        val prefs = ZoraLockPreferences(InMemoryPreferenceStore())
        val manager = ZoraLockManager(prefs)

        prefs.zoraLockEnabled.get() shouldBe false
        manager.hasConfiguredPasscodes() shouldBe false
        manager.isActive() shouldBe false
        manager.tryUnlockWithCode("zora") shouldBe false
        manager.tryUnlockWithCode("decoy") shouldBe false
        manager.isMangaLocked(101L) shouldBe false
    }

    @Test
    fun `passcodes require non-blank and distinct primary and decoy values`() {
        val manager = ZoraLockManager(ZoraLockPreferences(InMemoryPreferenceStore()))

        manager.configurePasscodes("", "umpan1") shouldBe ZoraLockManager.PasscodeSetupError.EMPTY_PASSCODE
        manager.configurePasscodes("rahasia1", "   ") shouldBe ZoraLockManager.PasscodeSetupError.EMPTY_DECOY
        manager.configurePasscodes("SamaKode", "samakode") shouldBe ZoraLockManager.PasscodeSetupError.CODES_MUST_DIFFER
        manager.hasConfiguredPasscodes() shouldBe false

        manager.configurePasscodes("RahasiaKu", "UmpanKu") shouldBe null
        manager.hasConfiguredPasscodes() shouldBe true
        manager.isActive() shouldBe true

        manager.updatePrimaryPasscode("umpanku") shouldBe ZoraLockManager.PasscodeSetupError.MATCHES_DECOY
        manager.updateDecoyPasscode("rahasiaku") shouldBe ZoraLockManager.PasscodeSetupError.MATCHES_PRIMARY
    }

    @Test
    fun `passcodes are stored as salted hashes and verify case-insensitively`() {
        val prefs = ZoraLockPreferences(InMemoryPreferenceStore())
        val manager = ZoraLockManager(prefs)

        manager.configurePasscodes("KunciUtama99", "KunciUmpan88") shouldBe null

        val primaryHash1 = prefs.zoraLockPasscodeHash.get()
        val decoyHash = prefs.zoraLockDecoyPasscodeHash.get()
        primaryHash1 shouldStartWith "v1:"
        decoyHash shouldStartWith "v1:"
        primaryHash1 shouldNotContain "kunciutama99"
        decoyHash shouldNotContain "kunciumpan88"

        val primaryHash2 = ZoraLockPasscodeHasher.hash("KunciUtama99")
        primaryHash1 shouldNotBe primaryHash2

        manager.tryUnlockWithCode("  kunciutama99 ") shouldBe true
        manager.isAlterUnlocked.value shouldBe true
        manager.isDecoyUnlocked.value shouldBe false

        manager.tryUnlockWithCode("KUNCIUMPAN88") shouldBe true
        manager.isAlterUnlocked.value shouldBe false
        manager.isDecoyUnlocked.value shouldBe true
    }

    @Test
    fun `legacy user with custom plaintext codes migrates cleanly without losing access`() {
        val store = InMemoryPreferenceStore(
            sequenceOf<InMemoryPreference<*>>(
                InMemoryPreference("zora_lock_enabled", true, false),
                InMemoryPreference("zora_lock_passcode", "rahasiaLama", ""),
                InMemoryPreference("zora_lock_decoy_passcode", "umpanLama", ""),
                InMemoryPreference("zora_lock_manga_ids", setOf("77"), emptySet()),
            ),
        )

        val prefs = ZoraLockPreferences(store)
        val manager = ZoraLockManager(prefs)

        manager.isActive() shouldBe true
        manager.hasConfiguredPasscodes() shouldBe true
        prefs.legacyPasscode.isSet() shouldBe false
        prefs.legacyDecoyPasscode.isSet() shouldBe false

        manager.isMangaLocked(77L) shouldBe true
        manager.tryUnlockWithCode("rahasialama") shouldBe true
        manager.isAlterUnlocked.value shouldBe true
        manager.tryUnlockWithCode("umpanlama") shouldBe true
        manager.isDecoyUnlocked.value shouldBe true
    }

    @Test
    fun `legacy user who locked manga under old implicit defaults migrates cleanly`() {
        val store = InMemoryPreferenceStore(
            sequenceOf(
                InMemoryPreference("zora_lock_manga_ids", setOf("55"), emptySet()),
            ),
        )

        val prefs = ZoraLockPreferences(store)
        val manager = ZoraLockManager(prefs)

        manager.isActive() shouldBe true
        manager.isMangaLocked(55L) shouldBe true
        manager.tryUnlockWithCode("zora") shouldBe true
        manager.isAlterUnlocked.value shouldBe true
    }

    @Test
    fun `enabled state without configured hash on restored device never locks user out`() {
        val store = InMemoryPreferenceStore(
            sequenceOf<InMemoryPreference<*>>(
                InMemoryPreference(PreferenceKeys.V2_MIGRATED_ZOMICS, true, false),
                InMemoryPreference("zomics_lock_enabled", true, false),
                InMemoryPreference("zomics_lock_manga_ids", setOf("99"), emptySet<String>()),
            ),
        )

        val manager = ZoraLockManager(ZoraLockPreferences(store))

        manager.hasConfiguredPasscodes() shouldBe false
        manager.isActive() shouldBe false
        manager.isMangaLocked(99L) shouldBe false
    }

    @Test
    fun `legacy hashed v2 user migrates from zora_lock keys to zomics_lock keys seamlessly`() {
        val primaryHash = ZoraLockPasscodeHasher.hash("rahasiaV2")
        val decoyHash = ZoraLockPasscodeHasher.hash("umpanV2")
        val store = InMemoryPreferenceStore(
            sequenceOf<InMemoryPreference<*>>(
                InMemoryPreference(PreferenceKeys.V2_MIGRATED_LEGACY, true, false),
                InMemoryPreference("zora_lock_enabled", true, false),
                InMemoryPreference(PreferenceKeys.LEGACY_PRIMARY_HASH, primaryHash, ""),
                InMemoryPreference(PreferenceKeys.LEGACY_DECOY_HASH, decoyHash, ""),
                InMemoryPreference("zora_lock_manga_ids", setOf("42"), emptySet<String>()),
            ),
        )

        val prefs = ZoraLockPreferences(store)
        val manager = ZoraLockManager(prefs)

        prefs.zoraLockEnabled.key() shouldBe "zomics_lock_enabled"
        prefs.zoraLockPasscodeHash.key() shouldBe PreferenceKeys.ZOMICS_PRIMARY_HASH
        manager.isActive() shouldBe true
        manager.hasConfiguredPasscodes() shouldBe true
        manager.isMangaLocked(42L) shouldBe true
        manager.tryUnlockWithCode("rahasiaV2") shouldBe true
        manager.isAlterUnlocked.value shouldBe true
    }

    private object PreferenceKeys {
        val V2_MIGRATED_LEGACY = tachiyomi.core.common.preference.Preference.appStateKey("zora_lock_v2_migrated")
        val V2_MIGRATED_ZOMICS = tachiyomi.core.common.preference.Preference.appStateKey("zomics_lock_v2_migrated")
        val LEGACY_PRIMARY_HASH = tachiyomi.core.common.preference.Preference.appStateKey("zora_lock_passcode_hash")
        val LEGACY_DECOY_HASH = tachiyomi.core.common.preference.Preference.appStateKey("zora_lock_decoy_passcode_hash")
        val ZOMICS_PRIMARY_HASH = tachiyomi.core.common.preference.Preference.appStateKey("zomics_lock_passcode_hash")
    }
}
