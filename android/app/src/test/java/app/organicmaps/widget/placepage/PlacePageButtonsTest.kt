package app.organicmaps.widget.placepage

import app.organicmaps.sdk.bookmarks.data.RoadWarningMarkType
import app.organicmaps.sdk.routing.RoutingController
import app.organicmaps.widget.placepage.PlacePageButtons.ButtonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class PlacePageButtonsTest {
    private fun primaries(buttons: List<ButtonType>, needsStart: Boolean): List<ButtonType> =
        buttons.filter { PlacePageButtons.isPrimary(it, buttons, needsStart) }

    private fun trackButtons(
        defaultMax: Int,
        stopAllowed: Boolean,
        canNavigate: Boolean = true,
        prefix: List<ButtonType> = emptyList(),
        startNeeded: Boolean = false,
    ): List<ButtonType> {
        val buttons = prefix.toMutableList()
        PlacePageButtons.addTrackButtons(buttons, defaultMax, stopAllowed, canNavigate, startNeeded)
        return buttons
    }

    private fun placeButtons(
        startNeeded: Boolean,
        stopAllowed: Boolean,
        bookmark: ButtonType = ButtonType.BOOKMARK_SAVE,
    ): List<ButtonType> {
        val buttons = mutableListOf<ButtonType>()
        PlacePageButtons.addRoutingButtons(buttons, startNeeded, stopAllowed, bookmark)
        return buttons
    }

    @Test
    fun directionsComesFirstOnAPlace() {
        assertEquals(listOf(ButtonType.ROUTE_TO, ButtonType.BOOKMARK_SAVE), placeButtons(false, stopAllowed = false))
        assertEquals(
            listOf(ButtonType.ROUTE_TO, ButtonType.ROUTE_ADD, ButtonType.BOOKMARK_DELETE),
            placeButtons(false, stopAllowed = true, bookmark = ButtonType.BOOKMARK_DELETE),
        )
    }

    @Test
    fun routeFromOnlyFillsAMissingStart() {
        for (stopAllowed in listOf(false, true)) {
            assertFalse(ButtonType.ROUTE_FROM in placeButtons(false, stopAllowed))
            assertFalse(ButtonType.ROUTE_FROM in trackButtons(4, stopAllowed))
            assertEquals(ButtonType.ROUTE_FROM, placeButtons(true, stopAllowed).first())
            assertEquals(ButtonType.ROUTE_FROM, trackButtons(4, stopAllowed, startNeeded = true).first())
        }
        val buttons = placeButtons(true, stopAllowed = false)
        assertEquals(listOf(ButtonType.ROUTE_FROM, ButtonType.ROUTE_TO, ButtonType.BOOKMARK_SAVE), buttons)
        assertEquals(listOf(ButtonType.ROUTE_FROM), primaries(buttons, true))
    }

    @Test
    fun directionsIsFilledOnlyOutsidePlanning() {
        assertTrue(PlacePageButtons.isDirections(ButtonType.ROUTE_TO, true, false))
        assertFalse(PlacePageButtons.isDirections(ButtonType.ROUTE_TO, true, true))
        // On a track page Navigate is the primary action, so Directions is a plain button there.
        assertFalse(PlacePageButtons.isDirections(ButtonType.ROUTE_TO, false, false))
        for (type in ButtonType.entries - ButtonType.ROUTE_TO) {
            assertFalse(type.toString(), PlacePageButtons.isDirections(type, true, false))
        }
    }

    @Test
    fun trackBarStartsWithDirections() {
        assertEquals(
            listOf(
                ButtonType.ROUTE_TO,
                ButtonType.BOOKMARK_SAVE,
                ButtonType.TRACK_NAVIGATE,
                ButtonType.TRACK_DELETE,
            ),
            trackButtons(4, stopAllowed = false),
        )
        assertEquals(
            listOf(
                ButtonType.ROUTE_TO,
                ButtonType.ROUTE_ADD,
                ButtonType.BOOKMARK_SAVE,
                ButtonType.TRACK_NAVIGATE,
                ButtonType.TRACK_DELETE,
            ),
            trackButtons(4, stopAllowed = true),
        )
    }

    @Test
    fun navigateAddsOneBarSlot() {
        assertEquals(5, PlacePageButtons.getMaxButtons(trackButtons(4, stopAllowed = false), 4))
        val withoutNavigate = trackButtons(4, stopAllowed = true, canNavigate = false)
        assertEquals(
            listOf(
                ButtonType.ROUTE_TO,
                ButtonType.ROUTE_ADD,
                ButtonType.BOOKMARK_SAVE,
                ButtonType.TRACK_DELETE,
            ),
            withoutNavigate,
        )
        assertEquals(4, PlacePageButtons.getMaxButtons(withoutNavigate, 4))
    }

    @Test
    fun navigateStaysAheadOfMoreBehindBack() {
        // Without stops all five actions fit.
        val short = trackButtons(4, stopAllowed = false, prefix = listOf(ButtonType.BACK))
        assertEquals(
            listOf(
                ButtonType.BACK,
                ButtonType.ROUTE_TO,
                ButtonType.BOOKMARK_SAVE,
                ButtonType.TRACK_NAVIGATE,
                ButtonType.TRACK_DELETE,
            ),
            short,
        )
        assertEquals(short.size, PlacePageButtons.getMaxButtons(short, 4))
        // The bar shows maxButtons - 1 actions ahead of More when they do not all fit.
        val buttons = trackButtons(4, stopAllowed = true, prefix = listOf(ButtonType.BACK))
        val shown = PlacePageButtons.getMaxButtons(buttons, 4) - 1
        assertEquals(
            listOf(ButtonType.BACK, ButtonType.ROUTE_TO, ButtonType.ROUTE_ADD, ButtonType.TRACK_NAVIGATE),
            buttons.take(shown),
        )
        assertEquals(listOf(ButtonType.BOOKMARK_SAVE, ButtonType.TRACK_DELETE), buttons.drop(shown))
    }

    @Test
    fun navigateIsTheOnlyPrimaryOnATrackPage() {
        for (stopAllowed in listOf(false, true)) {
            val buttons = trackButtons(4, stopAllowed)
            assertEquals(listOf(ButtonType.TRACK_NAVIGATE), primaries(buttons, false))
            assertEquals(listOf(ButtonType.TRACK_NAVIGATE), primaries(buttons, true))
        }
    }

    @Test
    fun followedTrackNeedsNoStart() {
        val routing = mock(RoutingController::class.java)
        assertFalse(PlacePageButtons.needsStart(routing))
        `when`(routing.isPlanning).thenReturn(true)
        assertTrue(PlacePageButtons.needsStart(routing))
        // A followed track has no route marks, so its start point is always null.
        `when`(routing.isFollowingTrack).thenReturn(true)
        assertFalse(PlacePageButtons.needsStart(routing))
        val buttons = listOf(ButtonType.ROUTE_TO, ButtonType.BOOKMARK_SAVE)
        assertEquals(listOf(ButtonType.ROUTE_TO), primaries(buttons, PlacePageButtons.needsStart(routing)))
    }

    @Test
    fun routeToWithoutRoute() {
        val buttons = listOf(ButtonType.ROUTE_TO, ButtonType.BOOKMARK_SAVE)
        assertEquals(listOf(ButtonType.ROUTE_TO), primaries(buttons, false))
    }

    @Test
    fun routeFromWhilePlanningWithoutStart() {
        val buttons = listOf(ButtonType.ROUTE_FROM, ButtonType.ROUTE_TO, ButtonType.BOOKMARK_SAVE)
        assertEquals(listOf(ButtonType.ROUTE_FROM), primaries(buttons, true))
    }

    @Test
    fun addStopWhenStopIsAllowed() {
        val buttons =
            listOf(ButtonType.ROUTE_TO, ButtonType.ROUTE_ADD, ButtonType.BOOKMARK_DELETE)
        assertEquals(listOf(ButtonType.ROUTE_ADD), primaries(buttons, false))
    }

    @Test
    fun pickedPointFromRoutePlan() {
        assertEquals(
            listOf(ButtonType.ROUTE_APPEND),
            primaries(listOf(ButtonType.ROUTE_APPEND, ButtonType.BOOKMARK_SAVE), false),
        )
        assertEquals(
            listOf(ButtonType.ROUTE_REPLACE),
            primaries(listOf(ButtonType.ROUTE_REPLACE, ButtonType.BOOKMARK_SAVE), true),
        )
    }

    @Test
    fun routeToStaysPrimaryForTrackWithBackButton() {
        val buttons =
            listOf(
                ButtonType.BACK,
                ButtonType.ROUTE_TO,
                ButtonType.BOOKMARK_SAVE,
                ButtonType.TRACK_DELETE,
            )
        assertEquals(listOf(ButtonType.ROUTE_TO), primaries(buttons, false))
    }

    @Test
    fun roadWarningsOfferTheirAvoidanceAction() {
        for (warning in RoadWarningMarkType.entries) {
            val expected =
                when (warning) {
                    RoadWarningMarkType.TOLL -> ButtonType.ROUTE_AVOID_TOLL

                    RoadWarningMarkType.FERRY -> ButtonType.ROUTE_AVOID_FERRY

                    RoadWarningMarkType.DIRTY -> ButtonType.ROUTE_AVOID_UNPAVED

                    RoadWarningMarkType.STEPS -> ButtonType.ROUTE_AVOID_STEPS

                    RoadWarningMarkType.DIFFICULT_TRAIL, RoadWarningMarkType.EXPERT_TRAIL ->
                        ButtonType.ROUTE_AVOID_DIFFICULT_TRAILS

                    RoadWarningMarkType.GATE, RoadWarningMarkType.LIFT_GATE, RoadWarningMarkType.UNKNOWN -> null
                }
            assertEquals(warning.name, expected, PlacePageController.toPlacePageButton(warning))
        }
    }

    @Test
    fun nonRoutingButtonsAreNeverPrimary() {
        val routing =
            setOf(
                ButtonType.ROUTE_FROM,
                ButtonType.ROUTE_TO,
                ButtonType.ROUTE_ADD,
                ButtonType.ROUTE_APPEND,
                ButtonType.ROUTE_REPLACE,
            )
        val all = ButtonType.entries - ButtonType.TRACK_NAVIGATE
        for (type in all.filterNot { it in routing }) {
            assertFalse(type.toString(), PlacePageButtons.isPrimary(type, all, false))
            assertFalse(type.toString(), PlacePageButtons.isPrimary(type, all, true))
        }
    }
}
