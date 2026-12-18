package com.bubbleblast.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.bubbleblast.game.ads.AdManager
import com.bubbleblast.game.audio.SoundEngine
import com.bubbleblast.game.data.AccountManager
import com.bubbleblast.game.data.ProgressStore
import com.bubbleblast.game.ui.AuthScreen
import com.bubbleblast.game.ui.BubbleBlastApp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    private lateinit var adManager: AdManager
    private lateinit var store: ProgressStore
    private lateinit var soundEngine: SoundEngine
    private lateinit var accountManager: AccountManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ProgressStore(this)
        soundEngine = SoundEngine(this, store)
        accountManager = AccountManager(this, store)
        adManager = AdManager(this)
        adManager.initializeWithConsent(this)

        setContent {
            if (accountManager.currentId == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF1A0F3C), Color(0xFF121036), Color(0xFF0A081C))
                            )
                        )
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    AuthScreen(accountManager)
                }
            } else {
                BubbleBlastApp(
                    adManager = adManager,
                    store = store,
                    soundEngine = soundEngine,
                    accountManager = accountManager
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        accountManager.flush()
    }
}
