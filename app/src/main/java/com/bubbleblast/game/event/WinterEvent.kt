package com.bubbleblast.game.event

import com.bubbleblast.game.model.PowerUpType
import java.util.Calendar

/**
 * Winter Update event.
 * Event chalne ke dauran: har level jeetne par DOUBLE coins + roz ek free gift.
 */
object WinterEvent {
    const val GIFT_COINS = 100

    private fun at(year: Int, month: Int, day: Int): Long {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, month - 1, day, 0, 0, 0)
        return c.timeInMillis
    }

    /** Winter Update: 18 Dec 2026 se 1 Feb 2027 tak. */
    val startMs: Long = at(2026, 12, 18)
    val winterHighlightMs: Long = at(2027, 1, 1)
    val endMs: Long = at(2027, 2, 1)

    fun isActive(now: Long = System.currentTimeMillis()): Boolean = now >= startMs && now < endMs

    fun hasWinterHighlightArrived(now: Long = System.currentTimeMillis()): Boolean = now >= winterHighlightMs

    fun remainingMs(now: Long = System.currentTimeMillis()): Long = (winterHighlightMs - now).coerceAtLeast(0L)

    /** Aaj ki date jaise 20261218 (gift roz ek baar claim hota hai). */
    fun todayKey(now: Long = System.currentTimeMillis()): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    /** Roz alag power-up gift. */
    fun giftPowerUp(now: Long = System.currentTimeMillis()): PowerUpType {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        val all = PowerUpType.entries
        return all[c.get(Calendar.DAY_OF_YEAR) % all.size]
    }
}
