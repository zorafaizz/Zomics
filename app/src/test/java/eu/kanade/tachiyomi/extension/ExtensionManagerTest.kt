package eu.kanade.tachiyomi.extension

import android.content.Context
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import mihon.domain.extension.model.ExtensionStore
import mihon.domain.extension.repository.ExtensionStoreRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class ExtensionManagerTest {

    private lateinit var sourcePreferences: SourcePreferences
    private lateinit var extensionStoreRepository: ExtensionStoreRepository
    private lateinit var extensionManager: ExtensionManager

    @BeforeEach
    fun setUp() {
        mockkObject(ExtensionLoader)
        coEvery { ExtensionLoader.loadExtensions(any(), any()) } returns emptyList()

        sourcePreferences = SourcePreferences(InMemoryPreferenceStore())
        extensionStoreRepository = mockk(relaxed = true) {
            every { getAllAsFlow() } returns emptyFlow()
            coEvery { getAll() } returns emptyList()
            coEvery { fetchExtensions() } returns emptyList()
        }
        extensionManager = ExtensionManager(
            // Cancel scope before construction so init {} background IO doesn't race with Android IntentFilter stubs
            scope = CoroutineScope(Job().apply { cancel() }),
            context = mockk<Context>(relaxed = true),
            preferences = sourcePreferences,
            trustExtension = mockk { every { changes() } returns emptyFlow() },
            extensionStoreRepository = extensionStoreRepository,
            updateExtensionStores = mockk(relaxed = true),
            installer = mockk(relaxed = true),
            extensionUpdateNotifier = mockk(relaxed = true),
        )
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(ExtensionLoader)
    }

    @Test
    fun `does not seed any default extension repository on first launch`() = runTest {
        extensionManager.loadExtensions()
        extensionManager.findAvailableExtensions()

        extensionManager.getLoadedExtensions().shouldBeEmpty()
        coVerify(exactly = 0) { extensionStoreRepository.upsert(any()) }
        coVerify(exactly = 0) { extensionStoreRepository.insert(any()) }
        coVerify(exactly = 0) { extensionStoreRepository.insertFromPreference(any(), any()) }
        coVerify(exactly = 0) { extensionStoreRepository.remove(any()) }
    }

    @Test
    fun `preserves existing user-added extension repositories without deleting or modifying them`() = runTest {
        val userStore = ExtensionStore(
            indexUrl = "https://example.com/repo/index.pb",
            name = "Custom Repo",
            badgeLabel = "CST",
            signingKey = "abcd1234",
            contact = ExtensionStore.Contact("https://example.com", null),
            isLegacy = false,
            extensionListUrl = null,
            iconUrl = null,
        )
        coEvery { extensionStoreRepository.getAll() } returns listOf(userStore)

        extensionManager.loadExtensions()
        extensionManager.findAvailableExtensions()

        coVerify(exactly = 0) { extensionStoreRepository.upsert(any()) }
        coVerify(exactly = 0) { extensionStoreRepository.insert(any()) }
        coVerify(exactly = 0) { extensionStoreRepository.insertFromPreference(any(), any()) }
        coVerify(exactly = 0) { extensionStoreRepository.remove(any()) }
        extensionStoreRepository.getAll() shouldContainExactly listOf(userStore)
    }
}
