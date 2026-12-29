package eu.kanade.tachiyomi.data.backup.telegram

import eu.kanade.tachiyomi.InMemorySharedPreferences
import eu.kanade.tachiyomi.core.security.BackupPassphraseCrypto
import eu.kanade.tachiyomi.data.backup.BackupReader
import eu.kanade.tachiyomi.data.backup.BackupWriter
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer
import okio.gzip
import okio.sink
import okio.source
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.source.service.SourceManager
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
class TelegramBackupTest {

    private class FakeDeviceCipher : DeviceSecretCipher {
        override fun encrypt(plaintext: String): String =
            "enc:" + Base64.encode(plaintext.encodeToByteArray())

        override fun decrypt(ciphertext: String): String? {
            if (!ciphertext.startsWith("enc:")) return null
            return Base64.decode(ciphertext.removePrefix("enc:")).decodeToString()
        }
    }

    private fun createSecretStore(): Pair<AndroidPreferenceStore, TelegramSecretStore> {
        val store = AndroidPreferenceStore(InMemorySharedPreferences())
        val backupPrefs = BackupPreferences(store)
        val secretStore = TelegramSecretStore(backupPrefs, FakeDeviceCipher())
        return store to secretStore
    }

    @Test
    fun `stored Bot Token and passphrase never leak into PreferenceBackupCreator`() {
        val (store, secretStore) = createSecretStore()
        val prefs = BackupPreferences(store)

        secretStore.setBotToken("12345:SECRET_TELEGRAM_TOKEN")
        secretStore.setPassphrase("RahasiaBackup123")
        prefs.telegramChatId.set("-100123456789")

        val sourceManager = mockk<SourceManager> { coEvery { getAll() } returns emptyList() }
        val exported = PreferenceBackupCreator(sourceManager, store)
            .createApp(includePrivatePreferences = true)
            .map { it.key }

        exported shouldNotContain prefs.telegramBotTokenCiphertext.key()
        exported shouldNotContain prefs.telegramBackupPassphraseCiphertext.key()
    }

    @Test
    fun `tachibk backup restores token with right passphrase and keeps other data on wrong passphrase`() {
        val parser = ProtoBuf
        val originalToken = "777888999:BotTokenForRestoreTest"
        val passphrase = "kunci-backup-kuat"

        val backupFile = Files.createTempFile("zomics-tg-test", ".tachibk").toFile()
        try {
            val encryptedToken = BackupPassphraseCrypto.encrypt(originalToken, passphrase)
            backupFile.outputStream().sink().gzip().buffer().use { sink ->
                val writer = BackupWriter(sink, parser)
                writer.writeEntry(BackupManga(source = 1L, url = "/manga/one-piece", title = "One Piece"))
                writer.writeMetadata(
                    Backup(
                        backupManga = emptyList(),
                        backupCategories = listOf(BackupCategory(name = "Favorit", order = 0L)),
                        encryptedTelegramToken = encryptedToken,
                    ),
                )
            }

            // Read back compressed .tachibk as if downloaded from Telegram
            val decodedEntries = mutableListOf<BackupManga>()
            val decodedMeta = backupFile.inputStream().source().gzip().buffer().use { src ->
                val reader = BackupReader(src, parser)
                while (reader.nextEntry()) {
                    decodedEntries += reader.readEntry()
                }
                reader.readMetadata()
            }

            decodedEntries.map { it.title } shouldBe listOf("One Piece")
            decodedMeta.backupCategories.map { it.name } shouldBe listOf("Favorit")

            val payload = decodedMeta.encryptedTelegramToken!!
            // Wrong passphrase fails only token decryption; manga/categories stay intact
            BackupPassphraseCrypto.decrypt(payload, "salah-total").shouldBeNull()

            // Correct passphrase restores Bot Token into target device Keystore wrapper
            val (_, restoredStore) = createSecretStore()
            val decrypted = BackupPassphraseCrypto.decrypt(payload, passphrase)!!
            restoredStore.setBotToken(decrypted)
            restoredStore.getBotToken() shouldBe originalToken
        } finally {
            backupFile.delete()
        }
    }

    @Test
    fun `TelegramBackupClient blocks files over 50 MB without calling network`() = runTest {
        val calls = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor {
                calls.incrementAndGet()
                error("Network must not be called")
            }
            .build()
        val api = TelegramBackupClient(client, kotlinx.serialization.json.Json { ignoreUnknownKeys = true })

        val oversizedFile = mockk<File> {
            every { exists() } returns true
            every { isFile } returns true
            every { length() } returns TelegramBackupClient.TELEGRAM_MAX_UPLOAD_BYTES + 1L
        }

        val res = api.sendBackupDocument(
            botToken = "1234:TOKEN",
            chatId = "999",
            file = oversizedFile,
            fileName = "big.tachibk",
            caption = "test",
        )

        calls.get() shouldBe 0
        val err = res.shouldBeInstanceOf<TelegramBackupClient.SendResult.PermanentError>()
        err.httpCode shouldBe 413
    }

    @Test
    fun `TelegramBackupClient handles testConnection, upload, 429 retry, 401 error, and token redaction`() = runTest {
        val token = "111222333:SUPER_SECRET_BOT_TOKEN"
        var nextCode = 200
        var nextBody = """{"ok":true,"result":{"message_id":1}}"""
        var throwIo: IOException? = null
        var lastUrl = ""

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req: Request = chain.request()
                lastUrl = req.url.toString()
                throwIo?.let { throw it }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(nextCode)
                    .message("HTTP $nextCode")
                    .body(nextBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val api = TelegramBackupClient(client, kotlinx.serialization.json.Json { ignoreUnknownKeys = true })

        api.testConnection(token, "123456") shouldBe TelegramBackupClient.SendResult.Success
        lastUrl shouldBe "https://api.telegram.org/bot$token/sendMessage"

        val backupFile = Files.createTempFile("zomics-upload", ".tachibk").toFile()
        try {
            backupFile.writeBytes(byteArrayOf(1, 2, 3, 4))

            // Success upload
            api.sendBackupDocument(token, "123456", backupFile, "test.tachibk", "cap") shouldBe
                TelegramBackupClient.SendResult.Success
            lastUrl shouldBe "https://api.telegram.org/bot$token/sendDocument"

            // Retryable HTTP 429
            nextCode = 429
            nextBody = """{"ok":false,"error_code":429,"description":"Too Many Requests: retry after 15"}"""
            api.sendBackupDocument(token, "123456", backupFile, "test.tachibk", "cap")
                .shouldBeInstanceOf<TelegramBackupClient.SendResult.RetryableError>()

            // Permanent HTTP 401
            nextCode = 401
            nextBody = """{"ok":false,"error_code":401,"description":"Unauthorized"}"""
            api.sendBackupDocument(token, "123456", backupFile, "test.tachibk", "cap")
                .shouldBeInstanceOf<TelegramBackupClient.SendResult.PermanentError>()

            // Network IOException leaks no bot token
            throwIo = IOException("Failed to connect to https://api.telegram.org/bot$token/sendDocument")
            val ioErr = api.sendBackupDocument(token, "123456", backupFile, "test.tachibk", "cap")
                .shouldBeInstanceOf<TelegramBackupClient.SendResult.RetryableError>()
            ioErr.message shouldNotContain token
        } finally {
            backupFile.delete()
        }
    }

    @Test
    fun `calculateInitialDelayMillis schedules today when future or tomorrow when already past`() {
        val tz = TimeZone.UTC
        // 2026-12-29T01:00:00Z -> target 02:00Z => 1 hour (3,600,000 ms)
        val beforeTargetMs = 1798506000000L
        TelegramBackupWorker.calculateInitialDelayMillis(beforeTargetMs, 2, 0, tz) shouldBe 3_600_000L

        // 2026-12-29T03:00:00Z -> target 02:00Z tomorrow => 23 hours (82,800,000 ms)
        val afterTargetMs = 1798513200000L
        TelegramBackupWorker.calculateInitialDelayMillis(afterTargetMs, 2, 0, tz) shouldBe 82_800_000L
    }
}
