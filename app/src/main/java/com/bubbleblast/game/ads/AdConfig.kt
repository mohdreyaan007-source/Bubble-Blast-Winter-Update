package com.bubbleblast.game.ads

/**
 * Centralized AdMob configuration.
 * Configured with live production AdMob Ad Unit IDs.
 * IMPORTANT: Register your test phone in AdMob console (or switch IS_TEST_MODE)
 * and never click your own live ads during testing.
 */
object AdConfig {
    const val IS_TEST_MODE = false

    // Live Production Android AdMob Ad Unit IDs
    const val BANNER_AD_UNIT_ID = "ca-app-pub-9032752850294665/3009536512"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-9032752850294665/7108563622"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-9032752850294665/4482400283"

    // Frequency cap: Show interstitial at most once every 3 completed levels & 90s gap
    const val INTERSTITIAL_LEVEL_INTERVAL = 3
    const val INTERSTITIAL_MIN_COOLDOWN_MS = 90_000L
}
