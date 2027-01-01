package com.plum0.jabralibre

import androidx.annotation.StringRes

/**
 * Button mapping, topic `139a`. One slot is addressed by three bytes and holds
 * one action byte:
 *
 *     read one slot                       49 139a <situation> <side> <presses>
 *     reply                               ca 139a <situation> <side> <presses> <action>
 *     read all six slots of a situation   47 139a <situation>, answered by six such entries
 *     write one slot                      8a 139a <situation> <side> <presses> <action>
 *
 * Observed on the Elite 10, firmware 4.6.0, by changing one slot at a time in
 * Sound+ and reading it back. In a capture of the Elite Active 75t, reading
 * slots works the same way and returns the same action codes.
 */
enum class Situation(val wire: Int, @StringRes val label: Int, val actions: List<ButtonAction>) {
    MEDIA(
        0x00, R.string.situation_media,
        listOf(
            ButtonAction.NONE, ButtonAction.PLAY_PAUSE, ButtonAction.NEXT,
            ButtonAction.PREVIOUS, ButtonAction.ASSISTANT, ButtonAction.SOUND_MODE
        )
    ),
    INCOMING_CALL(
        0x01, R.string.situation_incoming,
        listOf(
            ButtonAction.NONE, ButtonAction.REJECT, ButtonAction.ACCEPT,
            ButtonAction.ACCEPT_AND_HOLD, ButtonAction.MUTE, ButtonAction.SIDETONE
        )
    ),
    ACTIVE_CALL(
        0x02, R.string.situation_active,
        listOf(
            ButtonAction.NONE, ButtonAction.END_CALL, ButtonAction.HOLD,
            ButtonAction.MUTE, ButtonAction.SIDETONE
        )
    )
}

enum class Side(val wire: Int) { LEFT(0x00), RIGHT(0x01) }

enum class Presses(val wire: Int, @StringRes val label: Int) {
    ONE(0x00, R.string.press_once),
    TWO(0x01, R.string.press_twice),
    THREE(0x02, R.string.press_three)
}

enum class ButtonAction(val wire: Int, @StringRes val label: Int) {
    NONE(0x00, R.string.button_none),
    PLAY_PAUSE(0x01, R.string.button_play_pause),
    NEXT(0x02, R.string.button_next),
    PREVIOUS(0x03, R.string.button_previous),
    ASSISTANT(0x04, R.string.button_assistant),
    SOUND_MODE(0x05, R.string.button_sound_mode),
    REJECT(0x06, R.string.button_reject),
    ACCEPT(0x07, R.string.button_accept),
    ACCEPT_AND_HOLD(0x08, R.string.button_accept_hold),
    END_CALL(0x09, R.string.button_end_call),
    HOLD(0x0a, R.string.button_hold),
    MUTE(0x0b, R.string.button_mute),
    SIDETONE(0x0c, R.string.button_sidetone);

    companion object {
        fun of(wire: Int) = entries.firstOrNull { it.wire == wire }
    }
}

data class ButtonSlot(val situation: Situation, val side: Side, val presses: Presses) {
    companion object {
        /**
         * Slots of a `139a` reply, one or several, with their raw action byte. The byte stays
         * raw so that an action only another model knows can still be shown.
         */
        fun parse(payload: ByteArray): Map<ButtonSlot, Int> =
            payload.toList().chunked(4).filter { it.size == 4 }.mapNotNull { e ->
                val (situation, side, presses, action) = e.map { it.toInt() and 0xff }
                val slot = ButtonSlot(
                    Situation.entries.firstOrNull { it.wire == situation } ?: return@mapNotNull null,
                    Side.entries.firstOrNull { it.wire == side } ?: return@mapNotNull null,
                    Presses.entries.firstOrNull { it.wire == presses } ?: return@mapNotNull null
                )
                slot to action
            }.toMap()
    }
}
