package eu.kanade.presentation.more.help

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import mihon.core.navigation.HelpRoute
import mihon.core.navigation.HelpSection
import org.junit.jupiter.api.Test
import tachiyomi.core.common.Constants

class HelpRouteTest {

    @Test
    fun `HelpSection contains all five required offline help topics`() {
        HelpSection.entries shouldContainExactly listOf(
            HelpSection.USAGE,
            HelpSection.FAQ,
            HelpSection.BACKUP,
            HelpSection.DOWNLOADS,
            HelpSection.TROUBLESHOOTING,
        )
    }

    @Test
    fun `HelpRoute defaults to no preselected section and preserves target section`() {
        HelpRoute().initialSection shouldBe null
        HelpRoute(HelpSection.BACKUP).initialSection shouldBe HelpSection.BACKUP
    }

    @Test
    fun `Constants no longer points to upstream Mihon links`() {
        Constants.URL_HELP.contains("mihon", ignoreCase = true) shouldBe false
        Constants.URL_HELP_UPCOMING.contains("mihon", ignoreCase = true) shouldBe false
    }
}
