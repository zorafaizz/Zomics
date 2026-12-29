package eu.kanade.tachiyomi.ui.reader.viewer.navigation

import androidx.compose.ui.geometry.Offset
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.TappingInvertMode
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation.Action
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.CustomNavigation.CustomTapAction
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test

class CustomNavigationTest {

    @Test
    fun `serialize and deserialize round-trip preserves 3x3 grid`() {
        val grid = listOf(
            CustomTapAction.PREV,
            CustomTapAction.MENU,
            CustomTapAction.NEXT,
            CustomTapAction.LEFT,
            CustomTapAction.NONE,
            CustomTapAction.RIGHT,
            CustomTapAction.PREV,
            CustomTapAction.MENU,
            CustomTapAction.NEXT,
        )

        val raw = CustomNavigation.serialize(grid)
        CustomNavigation.deserialize(raw) shouldBe grid
    }

    @Test
    fun `deserialize falls back when input is malformed`() {
        CustomNavigation.deserialize("INVALID,MENU", CustomNavigation.DEFAULT_WEBTOON) shouldBe
            CustomNavigation.DEFAULT_WEBTOON
    }

    @Test
    fun `3x3 grid maps each cell to the expected action including NONE and RTL`() {
        val grid = listOf(
            CustomTapAction.PREV, CustomTapAction.MENU, CustomTapAction.NEXT,
            CustomTapAction.LEFT, CustomTapAction.NONE, CustomTapAction.RIGHT,
            CustomTapAction.PREV, CustomTapAction.NEXT, CustomTapAction.NONE,
        )

        val ltr = CustomNavigation(TappingInvertMode.NONE, isReversed = false, actions = grid)
        ltr.getAction(Offset(0.15f, 0.15f)) shouldBe Action.BACKWARD
        ltr.getAction(Offset(0.50f, 0.15f)) shouldBe Action.MENU
        ltr.getAction(Offset(0.85f, 0.15f)) shouldBe Action.FORWARD
        ltr.getAction(Offset(0.15f, 0.50f)) shouldBe Action.BACKWARD
        ltr.getAction(Offset(0.50f, 0.50f)) shouldBe Action.NONE
        ltr.getAction(Offset(0.85f, 0.50f)) shouldBe Action.FORWARD
        ltr.getAction(Offset(0.85f, 0.85f)) shouldBe Action.NONE

        val rtl = CustomNavigation(TappingInvertMode.NONE, isReversed = true, actions = grid)
        rtl.getAction(Offset(0.15f, 0.50f)) shouldBe Action.FORWARD
        rtl.getAction(Offset(0.85f, 0.50f)) shouldBe Action.BACKWARD
    }

    @Test
    fun `equality distinguishes different grids`() {
        val a = CustomNavigation(TappingInvertMode.NONE, false, CustomNavigation.DEFAULT_PAGER)
        val b = CustomNavigation(TappingInvertMode.NONE, false, CustomNavigation.DEFAULT_WEBTOON)
        val aCopy = CustomNavigation(TappingInvertMode.NONE, false, CustomNavigation.DEFAULT_PAGER)

        a shouldBe aCopy
        a shouldNotBe b
    }
}
