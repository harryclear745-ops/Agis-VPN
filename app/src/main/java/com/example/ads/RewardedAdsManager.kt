package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RewardedAdUiState {
    data object Idle : RewardedAdUiState
    data object Loading : RewardedAdUiState
    data object Ready : RewardedAdUiState
    data object Showing : RewardedAdUiState
    data class Unavailable(val reason: String) : RewardedAdUiState
    data object DisabledAdFree : RewardedAdUiState
}

class RewardedAdsManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val _adState = MutableStateFlow<RewardedAdUiState>(RewardedAdUiState.Idle)
    val adState: StateFlow<RewardedAdUiState> = _adState.asStateFlow()

    private var rewardedAd: RewardedAd? = null
    private var sdkInitialized = false
    private var adsDisabled = false

    fun syncAdsDisabled(disabled: Boolean) {
        adsDisabled = disabled
        if (disabled) {
            rewardedAd = null
            _adState.value = RewardedAdUiState.DisabledAdFree
        } else {
            initializeIfNeeded()
            if (rewardedAd == null && _adState.value !is RewardedAdUiState.Loading) {
                loadRewardedAd()
            }
        }
    }

    fun initializeIfNeeded() {
        if (adsDisabled || sdkInitialized) return
        sdkInitialized = true
        runCatching {
            MobileAds.initialize(appContext) {
                if (!adsDisabled) {
                    loadRewardedAd()
                }
            }
        }.onFailure { err ->
            sdkInitialized = false
            _adState.value = RewardedAdUiState.Unavailable(
                err.message ?: "Mobile Ads SDK initialization failed"
            )
        }
    }

    fun loadRewardedAd() {
        if (adsDisabled) {
            _adState.value = RewardedAdUiState.DisabledAdFree
            return
        }
        if (!sdkInitialized) {
            initializeIfNeeded()
        }
        if (rewardedAd != null) {
            _adState.value = RewardedAdUiState.Ready
            return
        }
        if (_adState.value is RewardedAdUiState.Loading) return

        _adState.value = RewardedAdUiState.Loading
        val adUnitId = appContext.getString(R.string.admob_rewarded_ad_unit_id)
        val request = AdRequest.Builder().build()

        RewardedAd.load(
            appContext,
            adUnitId,
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    if (adsDisabled) {
                        rewardedAd = null
                        _adState.value = RewardedAdUiState.DisabledAdFree
                        return
                    }
                    rewardedAd = ad
                    _adState.value = RewardedAdUiState.Ready
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    rewardedAd = null
                    _adState.value = if (adsDisabled) {
                        RewardedAdUiState.DisabledAdFree
                    } else {
                        RewardedAdUiState.Unavailable(loadAdError.message)
                    }
                }
            }
        )
    }

    fun showRewardedAdWhenDisconnected(
        activity: Activity,
        isDisconnected: Boolean,
        onRewardEarned: (amount: Int, type: String) -> Unit,
        onNotReady: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (adsDisabled) {
            _adState.value = RewardedAdUiState.DisabledAdFree
            return
        }
        if (!isDisconnected) {
            onError("Rewarded ads can only be played while the VPN is disconnected.")
            return
        }

        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd()
            onNotReady("Loading rewarded video ad... Please try again in a moment.")
            return
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                rewardedAd = null
                _adState.value = RewardedAdUiState.Showing
            }

            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _adState.value = if (adsDisabled) {
                    RewardedAdUiState.DisabledAdFree
                } else {
                    RewardedAdUiState.Idle
                }
                if (!adsDisabled) {
                    loadRewardedAd()
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _adState.value = RewardedAdUiState.Unavailable(adError.message)
                onError("Unable to display rewarded ad: ${adError.message}")
                if (!adsDisabled) {
                    loadRewardedAd()
                }
            }
        }

        ad.show(activity) { rewardItem ->
            onRewardEarned(rewardItem.amount, rewardItem.type)
        }
    }
}
