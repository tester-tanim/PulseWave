package io.github.testertanim.pulsewave

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.QueueItem
import io.github.testertanim.pulsewave.ui.queue.QueueActions
import io.github.testertanim.pulsewave.ui.queue.QueueScreen
import io.github.testertanim.pulsewave.ui.theme.PulseWaveTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class QueueScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private val queue = listOf("First", "দ্বিতীয়", "Third").mapIndexed { index, title ->
        QueueItem(index + 1L, SongId("local:$index"), title, null, null)
    }

    private fun show(items: List<QueueItem> = queue) {
        compose.setContent {
            PulseWaveTheme {
                QueueScreen(
                    queue = items,
                    currentKey = 1,
                    actions = QueueActions(
                        play = { events += "play $it" },
                        move = { key, to -> events += "move $key to $to" },
                        remove = { events += "remove $it" },
                        back = {},
                    ),
                )
            }
        }
    }

    @Test
    fun aSongCanBePlayedOrRemoved() {
        show()

        compose.onNodeWithText("Third").performClick()
        compose.onNodeWithContentDescription("Remove দ্বিতীয় from the queue").performClick()

        assertEquals(listOf("play 3", "remove 2"), events)
    }

    @Test
    fun draggingTheHandleMovesASong() {
        show()

        compose.onNodeWithText("First").performTouchInput {
            // The handle is at the end of the row.
            down(Offset(width - 40.dp.toPx(), height / 2f))
            repeat(12) {
                moveBy(Offset(0f, height / 10f))
                advanceEventTime(16)
            }
            up()
        }

        compose.runOnIdle { assertEquals(listOf("move 1 to 1"), events) }
    }

    @Test
    fun talkBackCanMoveSongsToo() {
        show()

        val actions = compose.onNodeWithText("দ্বিতীয়")
            .fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle {
            actions.single { it.label == "Move up" }.action()
            actions.single { it.label == "Move down" }.action()
        }

        assertEquals(listOf("move 2 to 0", "move 2 to 2"), events)
    }

    @Test
    fun itSaysWhenThereIsNothingQueued() {
        show(emptyList())

        compose.onNodeWithText("The queue is empty.").assertExists()
    }
}
