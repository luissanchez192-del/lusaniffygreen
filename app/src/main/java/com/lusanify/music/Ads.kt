package com.lusanify.music

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

// IDs de PRUEBA publicados por Google. Para ganar dinero real hay que crear tus
// propias unidades en admob.google.com y reemplazar estos valores.
private const val BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
private const val INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

// Muestra un anuncio de pantalla completa cada 4 canciones iniciadas.
private const val SONGS_BETWEEN_ADS = 4

@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = BANNER_UNIT_ID
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() }
    )
}

object InterstitialManager {
    private var ad: InterstitialAd? = null
    private var songsStarted = 0

    fun load(context: Context) {
        InterstitialAd.load(
            context.applicationContext,
            INTERSTITIAL_UNIT_ID,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(loaded: InterstitialAd) {
                    ad = loaded
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    ad = null
                }
            }
        )
    }

    fun onSongStarted(activity: Activity) {
        songsStarted += 1
        if (songsStarted % SONGS_BETWEEN_ADS != 0) return
        val loaded = ad
        if (loaded == null) {
            load(activity)
            return
        }
        loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                ad = null
                load(activity)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                ad = null
                load(activity)
            }
        }
        ad = null
        loaded.show(activity)
    }
}
