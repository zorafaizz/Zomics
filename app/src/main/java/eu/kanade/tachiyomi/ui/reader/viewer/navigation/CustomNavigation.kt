package eu.kanade.tachiyomi.ui.reader.viewer.navigation

import androidx.compose.ui.geometry.Rect
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.TappingInvertMode
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation
import tachiyomi.i18n.MR

/**
 * Kotatsu-style 3x3 customizable tap grid navigation.
 */
class CustomNavigation(
    invertMode: TappingInvertMode,
    isReversed: Boolean,
    val actions: List<CustomTapAction>,
) : ViewerNavigation(invertMode, isReversed) {

    enum class CustomTapAction(
        val region: NavigationRegion,
        val titleRes: StringResource,
    ) {
        PREV(NavigationRegion.PREV, MR.strings.nav_zone_prev),
        NEXT(NavigationRegion.NEXT, MR.strings.nav_zone_next),
        LEFT(NavigationRegion.LEFT, MR.strings.nav_zone_left),
        RIGHT(NavigationRegion.RIGHT, MR.strings.nav_zone_right),
        MENU(NavigationRegion.MENU, MR.strings.action_menu),
        NONE(NavigationRegion.NONE, MR.strings.nav_zone_none),
    }

    override val regionList: List<Region> = buildList(GRID_SIZE) {
        val normalized = if (actions.size == GRID_SIZE) actions else DEFAULT_PAGER
        for (index in 0 until GRID_SIZE) {
            val row = index / GRID_COLUMNS
            val col = index % GRID_COLUMNS
            val left = col / GRID_COLUMNS.toFloat()
            val top = row / GRID_ROWS.toFloat()
            val right = (col + 1) / GRID_COLUMNS.toFloat()
            val bottom = (row + 1) / GRID_ROWS.toFloat()
            add(
                Region(
                    rect = Rect(left, top, right, bottom),
                    type = normalized[index].region,
                ),
            )
        }
    }

    override fun equals(other: Any?): Boolean {
        return super.equals(other) && other is CustomNavigation && other.actions == actions
    }

    override fun hashCode(): Int {
        return 31 * super.hashCode() + actions.hashCode()
    }

    companion object {
        const val GRID_COLUMNS = 3
        const val GRID_ROWS = 3
        const val GRID_SIZE = GRID_COLUMNS * GRID_ROWS

        val DEFAULT_PAGER = listOf(
            CustomTapAction.LEFT, CustomTapAction.MENU, CustomTapAction.RIGHT,
            CustomTapAction.LEFT, CustomTapAction.MENU, CustomTapAction.RIGHT,
            CustomTapAction.LEFT, CustomTapAction.NEXT, CustomTapAction.RIGHT,
        )

        val DEFAULT_WEBTOON = listOf(
            CustomTapAction.PREV, CustomTapAction.PREV, CustomTapAction.PREV,
            CustomTapAction.LEFT, CustomTapAction.MENU, CustomTapAction.RIGHT,
            CustomTapAction.NEXT, CustomTapAction.NEXT, CustomTapAction.NEXT,
        )

        val PRESET_MENU_ONLY = listOf(
            CustomTapAction.NONE, CustomTapAction.NONE, CustomTapAction.NONE,
            CustomTapAction.NONE, CustomTapAction.MENU, CustomTapAction.NONE,
            CustomTapAction.NONE, CustomTapAction.NONE, CustomTapAction.NONE,
        )

        fun serialize(actions: List<CustomTapAction>): String {
            val normalized = if (actions.size == GRID_SIZE) actions else DEFAULT_PAGER
            return normalized.joinToString(",") { it.name }
        }

        fun deserialize(
            raw: String,
            fallback: List<CustomTapAction> = DEFAULT_PAGER,
        ): List<CustomTapAction> {
            val parsed = raw.split(",")
                .mapNotNull { token ->
                    val name = token.trim()
                    CustomTapAction.entries.find { it.name == name }
                }
            return if (parsed.size == GRID_SIZE) parsed else fallback
        }
    }
}
