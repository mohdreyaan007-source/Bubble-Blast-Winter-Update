package com.bubbleblast.game.data

import android.content.Context
import android.content.SharedPreferences
import com.bubbleblast.game.model.PowerUpType

class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("bubble_blast_prefs", Context.MODE_PRIVATE)

    var coins: Int
        get() = prefs.getInt("coins", 250)
        set(value) = prefs.edit().putInt("coins", maxOf(0, value)).apply()

    var highScore: Int
        get() = prefs.getInt("high_score", 0)
        set(value) = prefs.edit().putInt("high_score", value).apply()

    var unlockedLevel: Int
        get() = prefs.getInt("unlocked_level", 1).coerceIn(1, 2500)
        set(value) = prefs.edit().putInt("unlocked_level", value.coerceIn(1, 2500)).apply()

    /** Last date (yyyyMMdd) jab Winter gift claim kiya gaya. */
    var winterGiftDay: Int
        get() = prefs.getInt("ny_gift_day", 0)
        set(value) = prefs.edit().putInt("ny_gift_day", maxOf(0, value)).apply()

    var dailyHardDay: Int
        get() = prefs.getInt("daily_hard_day", 0)
        set(value) = prefs.edit().putInt("daily_hard_day", maxOf(0, value)).apply()

    var dailyHardWins: Int
        get() = prefs.getInt("daily_hard_wins", 0)
        set(value) = prefs.edit().putInt("daily_hard_wins", value.coerceIn(0, 5)).apply()

    fun recordDailyHardWin(todayKey: Int): Int {
        if (dailyHardDay != todayKey) {
            dailyHardDay = todayKey
            dailyHardWins = 0
        }
        if (dailyHardWins >= 5) return 1000
        dailyHardWins++
        if (dailyHardWins == 5) {
            coins += 1000
            return 1000
        }
        return 0
    }

    fun resetDailyHardProgress(todayKey: Int) {
        if (dailyHardDay != todayKey) dailyHardDay = todayKey
        dailyHardWins = 0
    }

    var soundEnabled: Boolean
        get() = prefs.getBoolean("sound_enabled", true)
        set(value) = prefs.edit().putBoolean("sound_enabled", value).apply()

    var musicEnabled: Boolean
        get() = prefs.getBoolean("music_enabled", true)
        set(value) = prefs.edit().putBoolean("music_enabled", value).apply()

    var vibrationEnabled: Boolean
        get() = prefs.getBoolean("vibration_enabled", true)
        set(value) = prefs.edit().putBoolean("vibration_enabled", value).apply()

    fun getStars(levelId: Int): Int = prefs.getInt("stars_$levelId", 0)

    fun saveStars(levelId: Int, stars: Int) {
        val best = maxOf(getStars(levelId), stars.coerceIn(0, 3))
        prefs.edit().putInt("stars_$levelId", best).apply()
    }

    fun getBestScore(levelId: Int): Int = prefs.getInt("best_score_$levelId", 0)

    fun saveBestScore(levelId: Int, score: Int) {
        val best = maxOf(getBestScore(levelId), score)
        prefs.edit().putInt("best_score_$levelId", best).apply()
        if (score > highScore) highScore = score
    }

    fun totalStars(): Int {
        var total = 0
        for (i in 1..2500) {
            total += getStars(i)
        }
        return total
    }

    // ---------- Account sync helpers ----------

    /** Sirf progress wali keys (sound/music/vibration settings cloud mein nahi jaati). */
    fun exportProgress(): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        out["coins"] = coins
        out["high_score"] = highScore
        out["unlocked_level"] = unlockedLevel
        out["ny_gift_day"] = winterGiftDay
        out["daily_hard_day"] = dailyHardDay
        out["daily_hard_wins"] = dailyHardWins
        for ((k, v) in prefs.all) {
            if (v is Int && (k.startsWith("stars_") || k.startsWith("best_score_")) && isProgressKey(k)) out[k] = v
        }
        for (t in PowerUpType.values()) out["powerup_${t.name}"] = getPowerUpCount(t)
        return out
    }

    /**
     * Cloud se aaya data local mein daalta hai.
     * takeMax = true: level/stars/score ke liye bada wala rakhta hai (coins/powerups local hi rehte hain).
     */
    fun importProgress(data: Map<String, Any?>, takeMax: Boolean) {
        val ed = prefs.edit()
        for ((k, v) in data) {
            if (!isProgressKey(k)) continue
            val n = (v as? Number)?.toInt() ?: continue
            val isCounter = k == "coins" || k.startsWith("powerup_")
            if (takeMax && isCounter) continue
            val clamped = when {
                k == "unlocked_level" -> n.coerceIn(1, 2500)
                k.startsWith("stars_") -> n.coerceIn(0, 3)
                k.startsWith("powerup_") -> n.coerceIn(0, 9999)
                k == "daily_hard_wins" -> n.coerceIn(0, 5)
                else -> maxOf(0, n)
            }
            val value = if (takeMax) {
                val current = if (k == "unlocked_level") unlockedLevel else prefs.getInt(k, 0)
                maxOf(current, clamped)
            } else clamped
            ed.putInt(k, value)
        }
        ed.apply()
    }

    /** Logout / naya login par purana progress saaf (settings nahi). */
    fun clearProgress() {
        val ed = prefs.edit()
        for (k in prefs.all.keys) if (isProgressKey(k)) ed.remove(k)
        ed.apply()
    }

    fun addChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(l)

    fun removeChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(l)

    companion object {
        private val progressKeyRegex =
            Regex("^(coins|high_score|unlocked_level|ny_gift_day|daily_hard_day|daily_hard_wins|stars_\\d+|best_score_\\d+|powerup_[A-Z_]+)$")

        fun isProgressKey(key: String): Boolean = progressKeyRegex.matches(key)
    }

    fun getPowerUpCount(type: PowerUpType): Int {
        val defaultCount = when (type) {
            PowerUpType.RAINBOW -> 1
            PowerUpType.BOMB -> 1
            PowerUpType.LIGHTNING -> 1
            PowerUpType.FIRE -> 1
            PowerUpType.EXTRA_SHOTS -> 1
        }
        return prefs.getInt("powerup_${type.name}", defaultCount)
    }

    fun addPowerUp(type: PowerUpType, amount: Int = 1) {
        val current = getPowerUpCount(type)
        prefs.edit().putInt("powerup_${type.name}", maxOf(0, current + amount)).apply()
    }

    fun consumePowerUp(type: PowerUpType): Boolean {
        val current = getPowerUpCount(type)
        if (current <= 0) return false
        prefs.edit().putInt("powerup_${type.name}", current - 1).apply()
        return true
    }
}
