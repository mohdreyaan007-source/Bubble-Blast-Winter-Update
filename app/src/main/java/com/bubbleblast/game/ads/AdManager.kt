package com.bubbleblast.game.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

class AdManager(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var lastInterstitialShownMs: Long = 0L
    private var completedLevelsSinceLastAd: Int = 0
    private var isInitialized = false
    private var isLoadingInterstitial = false
    private var isLoadingRewarded = false

    fun initializeWithConsent(activity: Activity, onReady: () -> Unit = {}) {
        val params = ConsentRequestParameters.Builder().build()
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (consentInfo.canRequestAds()) {
                        initMobileAds(onReady)
                    } else {
                        mainHandler.post(onReady)
                    }
                }
            },
            {
                // Graceful fallback if offline or UMP unreachable
                initMobileAds(onReady)
            }
        )
    }

    private fun initMobileAds(onReady: () -> Unit) {
        if (isInitialized) {
            mainHandler.post(onReady)
            return
        }
        isInitialized = true
        runCatching {
            MobileAds.initialize(context) {
                mainHandler.post {
                    preloadInterstitial()
                    preloadRewarded()
                    onReady()
                }
            }
        }.onFailure {
            mainHandler.post(onReady)
        }
    }

    fun isRewardedAdReady(): Boolean = rewardedAd != null

    fun preloadInterstitial() {
        if (interstitialAd != null || isLoadingInterstitial) return
        isLoadingInterstitial = true
        runCatching {
            InterstitialAd.load(
                context,
                AdConfig.INTERSTITIAL_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isLoadingInterstitial = false
                        interstitialAd = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingInterstitial = false
                        interstitialAd = null
                    }
                }
            )
        }.onFailure {
            isLoadingInterstitial = false
        }
    }

    fun preloadRewarded() {
        if (rewardedAd != null || isLoadingRewarded) return
        isLoadingRewarded = true
        runCatching {
            RewardedAd.load(
                context,
                AdConfig.REWARDED_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        isLoadingRewarded = false
                        rewardedAd = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        isLoadingRewarded = false
                        rewardedAd = null
                    }
                }
            )
        }.onFailure {
            isLoadingRewarded = false
        }
    }

    fun onLevelCompleted(activity: Activity, onContinue: () -> Unit) {
        completedLevelsSinceLastAd++
        val now = System.currentTimeMillis()
        val cooldownMet = now - lastInterstitialShownMs >= AdConfig.INTERSTITIAL_MIN_COOLDOWN_MS
        val intervalMet = completedLevelsSinceLastAd >= AdConfig.INTERSTITIAL_LEVEL_INTERVAL

        val ad = interstitialAd
        if (ad != null && cooldownMet && intervalMet && !activity.isFinishing) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    lastInterstitialShownMs = System.currentTimeMillis()
                    completedLevelsSinceLastAd = 0
                    preloadInterstitial()
                    mainHandler.post(onContinue)
                }

                override fun onAdFailedToShowFullScreenContent(err: AdError) {
                    interstitialAd = null
                    preloadInterstitial()
                    mainHandler.post(onContinue)
                }
            }
            ad.show(activity)
        } else {
            if (ad == null) preloadInterstitial()
            mainHandler.post(onContinue)
        }
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null || activity.isFinishing) {
            preloadRewarded()
            mainHandler.post(onUnavailable)
            return
        }

        var rewardGranted = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                preloadRewarded()
                if (rewardGranted) {
                    mainHandler.post(onRewardEarned)
                } else {
                    mainHandler.post(onUnavailable)
                }
            }

            override fun onAdFailedToShowFullScreenContent(err: AdError) {
                rewardedAd = null
                preloadRewarded()
                mainHandler.post(onUnavailable)
            }
        }

        ad.show(activity) {
            // Reward granted ONLY when Google Mobile Ads SDK confirms full ad completion
            rewardGranted = true
        }
    }
}
