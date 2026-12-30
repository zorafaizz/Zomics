package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.InMemorySharedPreferences
import eu.kanade.tachiyomi.core.security.ZoraLockManager
import eu.kanade.tachiyomi.core.security.ZoraLockPreferences
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.domain.source.service.SourceManager

class ZoraLockBackupExclusionTest {

    @Test
    fun `backup preferences exclude Zora-Lock passcode and decoy hashes even when private settings are included`() {
        val sharedPrefs = InMemorySharedPreferences()
        val store = AndroidPreferenceStore(sharedPrefs)
        val prefs = ZoraLockPreferences(store)
        val manager = ZoraLockManager(prefs)

        manager.configurePasscodes("RahasiaUnik1", "UmpanUnik2") shouldBe null

        val sourceManager = mockk<SourceManager> {
            coEvery { getAll() } returns emptyList()
        }
        val creator = PreferenceBackupCreator(
            sourceManager = sourceManager,
            preferenceStore = store,
        )

        val backedUpKeys = creator.createApp(includePrivatePreferences = true).map { it.key }
        backedUpKeys shouldContain prefs.zoraLockEnabled.key()
        backedUpKeys shouldNotContain prefs.zoraLockPasscodeHash.key()
        backedUpKeys shouldNotContain prefs.zoraLockDecoyPasscodeHash.key()
        backedUpKeys shouldNotContain "zomics_lock_passcode"
        backedUpKeys shouldNotContain "zomics_lock_decoy_passcode"
        backedUpKeys shouldNotContain "zora_lock_passcode"
        backedUpKeys shouldNotContain "zora_lock_decoy_passcode"
    }
}
