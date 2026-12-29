package eu.kanade.tachiyomi.util.system

import io.kotest.matchers.collections.shouldBeIn
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class LocaleHelperTest {

    @Test
    fun `resolveTargetLocale maps Indonesian tags and leaves empty for system default`() {
        LocaleHelper.resolveTargetLocale("in").shouldNotBeNull().language shouldBeIn listOf("id", "in")
        LocaleHelper.resolveTargetLocale("id").shouldNotBeNull().language shouldBeIn listOf("id", "in")
        LocaleHelper.resolveTargetLocale("en").shouldNotBeNull().language shouldBe "en"
        LocaleHelper.resolveTargetLocale("").shouldBeNull()
    }

    @Test
    fun `normalizeAppLocaleTag maps id and in consistently`() {
        LocaleHelper.normalizeAppLocaleTag("id") shouldBe "in"
        LocaleHelper.normalizeAppLocaleTag("ID") shouldBe "in"
        LocaleHelper.normalizeAppLocaleTag("in") shouldBe "in"
        LocaleHelper.normalizeAppLocaleTag("IN") shouldBe "in"
        LocaleHelper.normalizeAppLocaleTag("en") shouldBe "en"
        LocaleHelper.normalizeAppLocaleTag("") shouldBe ""
        LocaleHelper.normalizeAppLocaleTag(null) shouldBe ""
    }

    @Test
    fun `getDefaultEnabledLanguages includes Indonesian and English`() {
        LocaleHelper.getDefaultEnabledLanguages() shouldContainAll listOf("all", "id", "en")
    }
}
