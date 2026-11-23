package com.lusanify.music

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

// IDs de PRUEBA publicados por Google. Para ganar dinero real hay que crear tus
// propias unidades en admob.google.com y reemplazar estos valores.
private const val BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
private const val INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
private const val APP_OPEN_UNIT_ID = "ca-app-pub-3940256099942544/9257395921"

// Anuncio de pantalla completa: como mínimo cada 5 canciones y nunca antes de 4 minutos desde el
// anterior, para no interrumpir de más a quien está escuchando (política de AdMob).
private const val SONGS_BETWEEN_ADS = 5
private const val MIN_MILLIS_BETWEEN_ADS = 4 * 60 * 1000L

// Banner adaptable al ancho de la pantalla, con la etiqueta "Publicidad" para que quede claro
// qué es anuncio y qué es contenido.
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    return
    val widthDp = LocalConfiguration.current.screenWidthDp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0B0B0B))
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("PUBLICIDAD", color = Color(0xFF6B6B7A), fontSize = 9.sp, letterSpacing = 1.5.sp)
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context ->
                AdView(context).apply {
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
                    adUnitId = BANNER_UNIT_ID
                    loadAd(AdRequest.Builder().build())
                }
            },
            onRelease = { it.destroy() }
        )
    }
}

object InterstitialManager {
    private var ad: InterstitialAd? = null
    private var songsStarted = 0
    private var lastShownAt = System.currentTimeMillis()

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
        return
        songsStarted += 1
        if (songsStarted % SONGS_BETWEEN_ADS != 0) return
        if (System.currentTimeMillis() - lastShownAt < MIN_MILLIS_BETWEEN_ADS) return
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
        lastShownAt = System.currentTimeMillis()
        loaded.show(activity)
    }
}

// Anuncio al abrir la app (formato "App Open" de AdMob, pensado justo para el arranque).
// Sale una vez al abrir y como máximo cada 4 horas. El usuario puede cerrarlo: AdMob no permite
// anuncios de arranque que no se puedan saltar.
object AppOpenManager {
    private const val MIN_MILLIS_BETWEEN = 4 * 60 * 60 * 1000L
    private var loading = false

    fun loadAndShow(activity: Activity) {
        return
        val prefs = activity.applicationContext.getSharedPreferences("ads", Context.MODE_PRIVATE)
        val last = prefs.getLong("app_open_last", 0L)
        if (System.currentTimeMillis() - last < MIN_MILLIS_BETWEEN || loading) return
        loading = true
        AppOpenAd.load(
            activity.applicationContext,
            APP_OPEN_UNIT_ID,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(loaded: AppOpenAd) {
                    loading = false
                    if (activity.isFinishing || activity.isDestroyed) return
                    prefs.edit().putLong("app_open_last", System.currentTimeMillis()).apply()
                    loaded.show(activity)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    loading = false
                }
            }
        )
    }
}
