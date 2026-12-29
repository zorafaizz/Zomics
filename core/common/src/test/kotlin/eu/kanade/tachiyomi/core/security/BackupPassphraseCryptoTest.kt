package eu.kanade.tachiyomi.core.security

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test

class BackupPassphraseCryptoTest {

    @Test
    fun `encrypt and decrypt round-trips Bot Token with random salt and IV`() {
        val token = "123456789:ABCdefGHI_jklMNO-pqrsTUVwxyz"
        val passphrase = "sandi-rahasia-zomics"

        val encrypted1 = BackupPassphraseCrypto.encrypt(token, passphrase)
        val encrypted2 = BackupPassphraseCrypto.encrypt(token, passphrase)

        encrypted1 shouldStartWith "zmbk1:"
        encrypted1 shouldNotBe encrypted2
        encrypted1 shouldNotContain token
        encrypted1 shouldNotContain passphrase

        BackupPassphraseCrypto.decrypt(encrypted1, passphrase) shouldBe token
        BackupPassphraseCrypto.decrypt(encrypted2, passphrase) shouldBe token
    }

    @Test
    fun `wrong passphrase, empty passphrase, or tampered payload returns null safely`() {
        val token = "987654321:XYZ_test_bot_token"
        val encrypted = BackupPassphraseCrypto.encrypt(token, "passphrase-benar")

        BackupPassphraseCrypto.decrypt(encrypted, "passphrase-salah").shouldBeNull()
        BackupPassphraseCrypto.decrypt(encrypted, "").shouldBeNull()
        BackupPassphraseCrypto.decrypt(encrypted.dropLast(4) + "AAAA", "passphrase-benar").shouldBeNull()
        BackupPassphraseCrypto.decrypt("invalid-payload", "passphrase-benar").shouldBeNull()
    }
}
