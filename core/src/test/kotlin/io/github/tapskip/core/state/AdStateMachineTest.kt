package io.github.tapskip.core.state

import io.github.tapskip.core.screen.Rect
import io.github.tapskip.core.screen.ScreenSnapshot
import io.github.tapskip.core.tap.DelayRange
import io.github.tapskip.core.tap.TapRandomizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

class AdStateMachineTest {
    // A single-value range makes the delay exact: 500 ms.
    private val machine = machine()

    // Entering and leaving YouTube

    @Test
    fun `starts outside YouTube and moves to the video when YouTube is shown`() {
        assertEquals(AdState.OUTSIDE_YOUTUBE, machine.state)

        val decision = machine.onSnapshot(video(), 0)

        assertEquals(Decision(emptyList(), null), decision)
        assertEquals(AdState.VIDEO, machine.state)
    }

    @Test
    fun `mutes when an ad starts and scans at least every second`() {
        machine.onSnapshot(video(), 0)

        val decision = machine.onSnapshot(ad(), 100)

        assertEquals(Decision(listOf(Action.Mute), 1_100), decision)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `handles an ad already playing when YouTube comes to the foreground`() {
        assertEquals(listOf(Action.Mute), machine.onSnapshot(ad(), 0).actions)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `does not mute when muting is off`() {
        val machine = machine(muteEnabled = false)

        assertEquals(emptyList<Action>(), machine.onSnapshot(ad(), 0).actions)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `restores the sound and records nothing when YouTube leaves during an ad`() {
        machine.onSnapshot(ad(), 0)

        val decision = machine.onSnapshot(ScreenSnapshot.OUTSIDE_YOUTUBE, 300)

        assertEquals(Decision(listOf(Action.Unmute), null), decision)
        assertEquals(AdState.OUTSIDE_YOUTUBE, machine.state)
    }

    @Test
    fun `starts a new ad period when YouTube comes back`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ScreenSnapshot.OUTSIDE_YOUTUBE, 300)

        assertEquals(listOf(Action.Mute), machine.onSnapshot(ad(), 600).actions)
    }

    // End of the ad

    @Test
    fun `ends the ad after 500 ms without any ad sign`() {
        machine.onSnapshot(ad(), 0)

        val first = machine.onSnapshot(video(), 1_000)
        val beforeEnd = machine.onSnapshot(video(), 1_499)
        val end = machine.onSnapshot(video(), 1_500)

        assertEquals(Decision(emptyList(), 1_500), first)
        assertEquals(Decision(emptyList(), 1_500), beforeEnd)
        assertEquals(Decision(listOf(Action.Unmute, Action.RecordMuted), null), end)
        assertEquals(AdState.VIDEO, machine.state)
    }

    @Test
    fun `keeps the sound muted between two back-to-back ads`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(video(), 1_000)

        val secondAd = machine.onSnapshot(ad(), 1_400)
        val later = machine.onSnapshot(video(), 1_900)

        assertEquals(emptyList<Action>(), secondAd.actions)
        assertEquals(emptyList<Action>(), later.actions)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `records nothing at the end of an ad when muting is off`() {
        val machine = machine(muteEnabled = false)
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(video(), 1_000)

        assertEquals(emptyList<Action>(), machine.onSnapshot(video(), 1_500).actions)
        assertEquals(AdState.VIDEO, machine.state)
    }

    // Scheduling the tap

    @Test
    fun `waits for the button to stand still for two scans`() {
        machine.onSnapshot(ad(), 0)

        val firstSight = machine.onSnapshot(ad(skip = BUTTON), 1_000)

        assertEquals(Decision(emptyList(), 1_150), firstSight)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `schedules the tap from the first sight of the button`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)

        val still = machine.onSnapshot(ad(skip = BUTTON), 1_150)

        assertEquals(Decision(emptyList(), 1_500), still)
        assertEquals(AdState.TAP_SCHEDULED, machine.state)
    }

    @Test
    fun `keeps counting from the first sight while the button moves`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)

        val moving = machine.onSnapshot(ad(skip = MOVED), 1_150)
        val still = machine.onSnapshot(ad(skip = MOVED), 1_300)

        assertEquals(1_300L, moving.wakeUpAtMs)
        assertEquals(1_500L, still.wakeUpAtMs)
        assertEquals(AdState.TAP_SCHEDULED, machine.state)
    }

    @Test
    fun `starts over when the button disappears before standing still`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)
        machine.onSnapshot(ad(), 1_150)

        machine.onSnapshot(ad(skip = BUTTON), 2_000)
        val still = machine.onSnapshot(ad(skip = BUTTON), 2_150)

        assertEquals(2_500L, still.wakeUpAtMs)
    }

    @Test
    fun `taps at once when standing still took longer than the delay`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)

        val still = machine.onSnapshot(ad(skip = BUTTON), 1_600)

        assertTap(still.actions.single())
        assertEquals(AdState.TAP_SENT, machine.state)
    }

    @Test
    fun `never schedules a tap without an ad sign in the same snapshot`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)

        machine.onSnapshot(snapshot(adActive = false, skip = BUTTON), 1_150)

        assertEquals(AdState.AD, machine.state)
    }

    // Tapping

    @Test
    fun `taps when the delay is over and the button has not moved`() {
        scheduleTap()

        val due = machine.onSnapshot(ad(skip = BUTTON, remainingMs = 12_000), 1_500)

        assertTap(due.actions.single())
        assertEquals(2_500L, due.wakeUpAtMs)
        assertEquals(AdState.TAP_SENT, machine.state)
    }

    @Test
    fun `does not tap before the delay is over`() {
        scheduleTap()

        val early = machine.onSnapshot(ad(skip = BUTTON), 1_400)

        assertEquals(Decision(emptyList(), 1_500), early)
        assertEquals(AdState.TAP_SCHEDULED, machine.state)
    }

    @Test
    fun `goes back to the ad when the button is gone at tap time`() {
        scheduleTap()

        val due = machine.onSnapshot(ad(), 1_500)

        assertEquals(emptyList<Action>(), due.actions)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `waits for the ad sign before tapping`() {
        scheduleTap()

        val noSign = machine.onSnapshot(snapshot(adActive = false, skip = BUTTON), 1_500)
        val sign = machine.onSnapshot(ad(skip = BUTTON), 1_700)

        assertEquals(emptyList<Action>(), noSign.actions)
        assertEquals(2_000L, noSign.wakeUpAtMs)
        assertTap(sign.actions.single())
    }

    @Test
    fun `schedules a new attempt when the button moved at tap time`() {
        scheduleTap()

        val moved = machine.onSnapshot(ad(skip = MOVED), 1_500)
        val due = machine.onSnapshot(ad(skip = MOVED), 2_000)

        assertEquals(Decision(emptyList(), 2_000), moved)
        assertEquals((due.actions.single() as Action.Tap).bounds, MOVED)
    }

    @Test
    fun `gives up when the button moved at tap time twice`() {
        scheduleTap()
        machine.onSnapshot(ad(skip = MOVED), 1_500)

        val movedAgain = machine.onSnapshot(ad(skip = BUTTON), 2_000)

        assertEquals(emptyList<Action>(), movedAgain.actions)
        assertEquals(AdState.GAVE_UP, machine.state)
    }

    // After the tap

    @Test
    fun `records the skip with the remaining time read at tap time`() {
        tapOnce(remainingMs = 12_000)

        val gone = machine.onSnapshot(ad(remainingMs = 3_000), 1_800)

        assertEquals(listOf(Action.RecordSkip(12_000)), gone.actions)
        assertEquals(AdState.AD, machine.state)
    }

    @Test
    fun `records 10 s saved when the remaining time was not readable`() {
        tapOnce(remainingMs = null)

        assertEquals(
            listOf(Action.RecordSkip(10_000)),
            machine.onSnapshot(ad(), 1_800).actions,
        )
    }

    @Test
    fun `restores the sound without recording a muted ad after a skip`() {
        tapOnce()
        machine.onSnapshot(video(), 1_800)

        val end = machine.onSnapshot(video(), 2_300)

        assertEquals(listOf(Action.Unmute), end.actions)
        assertEquals(AdState.VIDEO, machine.state)
    }

    @Test
    fun `records the skip when the button and the ad sign go together`() {
        tapOnce()

        val gone = machine.onSnapshot(video(), 1_800)

        assertEquals(listOf<Action>(Action.RecordSkip(10_000)), gone.actions)
        assertEquals(2_300L, gone.wakeUpAtMs)
    }

    @Test
    fun `tries a second time when the button is still there after 1 s`() {
        tapOnce()

        val stillThere = machine.onSnapshot(ad(skip = BUTTON), 2_500)
        val due = machine.onSnapshot(ad(skip = BUTTON), 3_000)

        assertEquals(Decision(emptyList(), 3_000), stillThere)
        assertTap(due.actions.single())
    }

    @Test
    fun `waits up to 1 s for the button to disappear`() {
        tapOnce()

        val early = machine.onSnapshot(ad(skip = BUTTON), 2_400)

        assertEquals(Decision(emptyList(), 2_500), early)
        assertEquals(AdState.TAP_SENT, machine.state)
    }

    @Test
    fun `gives up after two taps without effect, then records a muted ad`() {
        tapOnce()
        machine.onSnapshot(ad(skip = BUTTON), 2_500)
        machine.onSnapshot(ad(skip = BUTTON), 3_000)

        val giveUp = machine.onSnapshot(ad(skip = BUTTON), 4_000)
        val later = machine.onSnapshot(ad(skip = BUTTON), 10_000)
        machine.onSnapshot(video(), 11_000)
        val end = machine.onSnapshot(video(), 11_500)

        assertEquals(emptyList<Action>(), giveUp.actions)
        assertEquals(emptyList<Action>(), later.actions)
        assertEquals(listOf(Action.Unmute, Action.RecordMuted), end.actions)
    }

    @Test
    fun `gives the next ad of the same period its own attempts`() {
        tapOnce()
        machine.onSnapshot(ad(), 1_800)

        // Second ad: first tap at 5,500, still there at 6,500, second tap at 7,000. Without a
        // reset, the first ad's attempt would have made the machine give up at 6,500.
        machine.onSnapshot(ad(skip = BUTTON), 5_000)
        machine.onSnapshot(ad(skip = BUTTON), 5_150)
        val firstTap = machine.onSnapshot(ad(skip = BUTTON), 5_500)
        machine.onSnapshot(ad(skip = BUTTON), 6_500)
        val secondTap = machine.onSnapshot(ad(skip = BUTTON), 7_000)

        assertTap(firstTap.actions.single())
        assertTap(secondTap.actions.single())
    }

    // Pause

    @Test
    fun `restores the sound and drops the tap when paused`() {
        scheduleTap()

        val pause = machine.onPausedChanged(paused = true, nowMs = 1_200)
        val ignored = machine.onSnapshot(ad(skip = BUTTON), 1_500)

        assertEquals(Decision(listOf(Action.Unmute), null), pause)
        assertEquals(Decision(emptyList(), null), ignored)
        assertEquals(AdState.PAUSED, machine.state)
    }

    @Test
    fun `pauses outside an ad without unmuting`() {
        machine.onSnapshot(video(), 0)

        assertEquals(Decision(emptyList(), null), machine.onPausedChanged(true, 100))
    }

    @Test
    fun `asks for a scan when resumed, then mutes an ad in progress`() {
        machine.onSnapshot(ad(), 0)
        machine.onPausedChanged(paused = true, nowMs = 100)

        val resume = machine.onPausedChanged(paused = false, nowMs = 200)
        val scan = machine.onSnapshot(ad(), 210)

        assertEquals(Decision(emptyList(), 200), resume)
        assertEquals(AdState.AD, machine.state)
        assertEquals(listOf(Action.Mute), scan.actions)
    }

    @Test
    fun `ignores a pause or resume that changes nothing`() {
        machine.onSnapshot(ad(), 0)

        assertEquals(Decision(emptyList(), 1_100), machine.onPausedChanged(false, 100))
        machine.onPausedChanged(true, 200)
        assertEquals(Decision(emptyList(), null), machine.onPausedChanged(true, 300))
    }

    // Settings

    @Test
    fun `restores the sound when muting is turned off during an ad`() {
        machine.onSnapshot(ad(), 0)

        val off = machine.onSettingsChanged(settings(muteEnabled = false), 100)
        machine.onSnapshot(video(), 200)
        val end = machine.onSnapshot(video(), 700)

        assertEquals(Decision(listOf(Action.Unmute), 1_100), off)
        assertEquals(emptyList<Action>(), end.actions)
    }

    @Test
    fun `mutes when muting is turned on during an ad`() {
        val machine = machine(muteEnabled = false)
        machine.onSnapshot(ad(), 0)

        assertEquals(listOf(Action.Mute), machine.onSettingsChanged(settings(), 100).actions)
    }

    @Test
    fun `changes nothing outside an ad when settings change`() {
        machine.onSnapshot(video(), 0)

        assertEquals(
            Decision(emptyList(), null),
            machine.onSettingsChanged(settings(muteEnabled = false), 100),
        )
    }

    @Test
    fun `draws the next delay in the new range`() {
        machine.onSnapshot(ad(), 0)
        machine.onSettingsChanged(settings(delayMs = 2_000), 100)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)
        machine.onSnapshot(ad(skip = BUTTON), 1_150)

        // Due at 1,000 + 2,000.
        assertEquals(emptyList<Action>(), machine.onSnapshot(ad(skip = BUTTON), 2_999).actions)
        assertTap(machine.onSnapshot(ad(skip = BUTTON), 3_000).actions.single())
    }

    @Test
    fun `scans every second while waiting for a long delay`() {
        machine.onSettingsChanged(settings(delayMs = 5_000), 0)
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)

        assertEquals(2_150L, machine.onSnapshot(ad(skip = BUTTON), 1_150).wakeUpAtMs)
    }

    // Wake-ups

    @Test
    fun `cancels the wake-up outside an ad`() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(video(), 1_000)

        assertNull(machine.onSnapshot(video(), 1_500).wakeUpAtMs)
    }

    @Test
    fun `keeps scanning every second while giving up`() {
        tapOnce()
        machine.onSnapshot(ad(skip = BUTTON), 2_500)
        machine.onSnapshot(ad(skip = BUTTON), 3_000)

        assertEquals(5_000L, machine.onSnapshot(ad(skip = BUTTON), 4_000).wakeUpAtMs)
        assertEquals(AdState.GAVE_UP, machine.state)
    }

    // Helpers

    /** Ad from 0, button first seen at 1,000, still at 1,150: tap due at 1,500. */
    private fun scheduleTap() {
        machine.onSnapshot(ad(), 0)
        machine.onSnapshot(ad(skip = BUTTON), 1_000)
        machine.onSnapshot(ad(skip = BUTTON), 1_150)
        assertEquals(AdState.TAP_SCHEDULED, machine.state)
    }

    /** Same as [scheduleTap], then the tap at 1,500. */
    private fun tapOnce(remainingMs: Long? = null) {
        scheduleTap()
        assertTap(
            machine
                .onSnapshot(
                    ad(skip = BUTTON, remainingMs = remainingMs),
                    1_500,
                ).actions
                .single(),
        )
    }

    private fun assertTap(action: Action) {
        assertTrue(action is Action.Tap, "$action")
        assertEquals(BUTTON, (action as Action.Tap).bounds)
    }

    private fun machine(
        muteEnabled: Boolean = true,
        delayMs: Long = 500,
    ) = AdStateMachine(settings(muteEnabled, delayMs), TapRandomizer(Random(0)))

    private fun settings(
        muteEnabled: Boolean = true,
        delayMs: Long = 500,
    ) = MachineSettings(muteEnabled, DelayRange(delayMs, delayMs))

    private fun video() = snapshot(adActive = false)

    private fun ad(
        skip: Rect? = null,
        remainingMs: Long? = null,
    ) = snapshot(adActive = true, skip = skip, remainingMs = remainingMs)

    private fun snapshot(
        adActive: Boolean,
        skip: Rect? = null,
        remainingMs: Long? = null,
    ) = ScreenSnapshot(
        youTubeForeground = true,
        adActive = adActive,
        skipButton = skip,
        remainingMs = remainingMs,
    )

    private companion object {
        val BUTTON = Rect(800, 1_500, 1_040, 1_620)
        val MOVED = Rect(820, 1_500, 1_060, 1_620)
    }
}
