package com.example

import android.app.Application
import com.example.ads.RewardedAdsManager
import com.example.data.IpCheckerService
import com.example.data.VpnRepository
import com.example.vpn.WarpProvisioner

class AegisVpnApp : Application() {
    lateinit var repository: VpnRepository
        private set
    lateinit var ipCheckerService: IpCheckerService
        private set
    lateinit var warpProvisioner: WarpProvisioner
        private set
    lateinit var rewardedAdsManager: RewardedAdsManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = VpnRepository(this)
        ipCheckerService = IpCheckerService()
        warpProvisioner = WarpProvisioner()
        rewardedAdsManager = RewardedAdsManager(this)
    }
}
