package com.bubbleblast.game.ui

import android.app.Activity
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import com.bubbleblast.game.R
import com.bubbleblast.game.data.AccountManager
import com.bubbleblast.game.event.WinterEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.bubbleblast.game.ads.AdConfig
import com.bubbleblast.game.ads.AdManager
import com.bubbleblast.game.audio.SoundEngine
import com.bubbleblast.game.data.LevelRepository
import com.bubbleblast.game.data.ProgressStore
import com.bubbleblast.game.engine.BubbleEngine
import com.bubbleblast.game.model.*
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private enum class AppScreen { HOME, LEVELS, GAME, SHOP, SETTINGS }

private fun checkInternetConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

@Composable
fun BubbleBlastApp(
    adManager: AdManager,
    store: ProgressStore,
    soundEngine: SoundEngine,
    accountManager: AccountManager
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var isOnline by remember { mutableStateOf(checkInternetConnected(context)) }
    var networkRetryFailed by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnline = checkInternetConnected(context)
                if (isOnline) networkRetryFailed = false
            }

            override fun onLost(network: Network) {
                isOnline = checkInternetConnected(context)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                isOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (isOnline) networkRetryFailed = false
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm?.registerNetworkCallback(req, callback)
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Throwable) {
            }
        }
    }

    var screen by remember { mutableStateOf(AppScreen.HOME) }
    var activeLevelId by remember { mutableIntStateOf(store.unlockedLevel) }
    var playSessionKey by remember { mutableIntStateOf(0) }
    var perfectAimBoost by remember { mutableStateOf(false) }
    var bonusShotsBoost by remember { mutableIntStateOf(0) }
    var pendingPreLevelId by remember { mutableIntStateOf(0) }

    var coins by remember { mutableIntStateOf(store.coins) }
    var unlockedLevel by remember { mutableIntStateOf(store.unlockedLevel) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var giftDay by remember { mutableIntStateOf(store.winterGiftDay) }
    var dailyHardWins by remember { mutableIntStateOf(store.dailyHardWins) }
    var dailyHardDay by remember { mutableIntStateOf(store.dailyHardDay) }
    var soundOn by remember { mutableStateOf(store.soundEnabled) }

    fun refreshStoreState() {
        coins = store.coins
        unlockedLevel = store.unlockedLevel
        giftDay = store.winterGiftDay
        dailyHardWins = store.dailyHardWins
        dailyHardDay = store.dailyHardDay
        soundOn = store.soundEnabled
    }

    // Cloud se progress merge hone par UI refresh
    LaunchedEffect(accountManager.syncVersion) { refreshStoreState() }

    fun startLevelDirectly(levelId: Int, perfectAim: Boolean = false, bonusShots: Int = 0) {
        activeLevelId = levelId
        perfectAimBoost = perfectAim
        bonusShotsBoost = bonusShots
        playSessionKey++
        pendingPreLevelId = 0
        screen = AppScreen.GAME
    }

    // Phone ka back button: ek screen peeche jao (pehle seedha app band ho jata tha)
    BackHandler(enabled = screen != AppScreen.HOME) {
        screen = when (screen) {
            AppScreen.GAME -> AppScreen.LEVELS
            else -> AppScreen.HOME
        }
    }
    BackHandler(enabled = pendingPreLevelId > 0) { pendingPreLevelId = 0 }

    val bgBrush = Brush.verticalGradient(
        listOf(Color(0xFF1A0F3C), Color(0xFF121036), Color(0xFF0A081C))
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (screen) {
                AppScreen.HOME -> HomeScreen(
                    coins = coins,
                    unlockedLevel = unlockedLevel,
                    totalStars = store.totalStars(),
                    highScore = store.highScore,
                    soundEnabled = soundOn,
                    playerId = accountManager.currentId,
                    eventActive = WinterEvent.isActive(),
                    giftAvailable = WinterEvent.isActive() && giftDay != WinterEvent.todayKey(),
                    dailyHardWins = if (dailyHardDay == WinterEvent.todayKey()) dailyHardWins else 0,
                    onClaimGift = {
                        val key = WinterEvent.todayKey()
                        if (WinterEvent.isActive() && store.winterGiftDay != key) {
                            val gift = WinterEvent.giftPowerUp()
                            store.winterGiftDay = key
                            store.coins += WinterEvent.GIFT_COINS
                            store.addPowerUp(gift, 1)
                            refreshStoreState()
                            soundEngine.playWin()
                            statusNotice = "Gift claimed: +${WinterEvent.GIFT_COINS} coins & 1x ${gift.label}!"
                        }
                    },
                    onPlay = {
                        soundEngine.playClick()
                        pendingPreLevelId = unlockedLevel
                    },
                    onLevelSelect = {
                        soundEngine.playClick()
                        screen = AppScreen.LEVELS
                    },
                    onShop = {
                        soundEngine.playClick()
                        screen = AppScreen.SHOP
                    },
                    onSettings = {
                        soundEngine.playClick()
                        screen = AppScreen.SETTINGS
                    },
                    onToggleSound = {
                        store.soundEnabled = !store.soundEnabled
                        soundOn = store.soundEnabled
                        if (soundOn) soundEngine.playClick()
                    },
                    onWatchRewardedCoins = {
                        soundEngine.playClick()
                        if (activity != null) {
                            adManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    store.coins += 50
                                    refreshStoreState()
                                    soundEngine.playWin()
                                    statusNotice = "+50 Bonus Coins added!"
                                },
                                onUnavailable = {
                                    statusNotice = "Rewarded ad is loading or offline. Try again in a moment."
                                }
                            )
                        }
                    }
                )

                AppScreen.LEVELS -> LevelRoadScreen(
                    coins = coins,
                    unlockedLevel = unlockedLevel,
                    eventActive = WinterEvent.isActive(),
                    store = store,
                    soundEngine = soundEngine,
                    onSelectLevel = { levelId ->
                        soundEngine.playClick()
                        pendingPreLevelId = levelId
                    },
                    onBack = {
                        soundEngine.playClick()
                        screen = AppScreen.HOME
                    }
                )

                AppScreen.SHOP -> ShopScreen(
                    coins = coins,
                    store = store,
                    onBuyPowerUp = { powerUp ->
                        if (store.coins >= powerUp.cost) {
                            store.coins -= powerUp.cost
                            store.addPowerUp(powerUp, 1)
                            refreshStoreState()
                            soundEngine.playPop(3)
                            statusNotice = "Purchased 1x ${powerUp.label}!"
                        } else {
                            soundEngine.playClick()
                            statusNotice = "Not enough coins! Complete levels or watch a rewarded ad."
                        }
                    },
                    onBack = {
                        soundEngine.playClick()
                        screen = AppScreen.HOME
                    }
                )

                AppScreen.SETTINGS -> SettingsScreen(
                    store = store,
                    soundEngine = soundEngine,
                    accountManager = accountManager,
                    onBack = {
                        soundEngine.playClick()
                        screen = AppScreen.HOME
                    }
                )

                AppScreen.GAME -> GameScreen(
                    levelId = activeLevelId,
                    sessionKey = playSessionKey,
                    initialPerfectAim = perfectAimBoost,
                    initialBonusShots = bonusShotsBoost,
                    externalPaused = !isOnline,
                    adManager = adManager,
                    store = store,
                    soundEngine = soundEngine,
                    activity = activity,
                    onCoinsOrProgressChanged = { refreshStoreState() },
                    onStatusNotice = { msg -> statusNotice = msg },
                    onRestart = {
                        soundEngine.playClick()
                        store.resetDailyHardProgress(WinterEvent.todayKey())
                        refreshStoreState()
                        playSessionKey++
                    },
                    onNextLevel = { nextId ->
                        soundEngine.playClick()
                        startLevelDirectly(nextId, perfectAim = false, bonusShots = 0)
                    },
                    onExitToLevels = {
                        soundEngine.playClick()
                        screen = AppScreen.LEVELS
                    },
                    onExitHome = {
                        soundEngine.playClick()
                        screen = AppScreen.HOME
                    }
                )
            }

            // Pre-Level Boost Modal (Optional Rewarded Ad abilities before starting a level)
            if (pendingPreLevelId > 0) {
                val previewLevel = remember(pendingPreLevelId) { LevelRepository.getLevel(pendingPreLevelId) }
                PreLevelBoostModal(
                    level = previewLevel,
                    onStartNormal = {
                        soundEngine.playClick()
                        startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 0)
                    },
                    onWatchPerfectAimAd = {
                        soundEngine.playClick()
                        if (activity != null) {
                            adManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    startLevelDirectly(previewLevel.id, perfectAim = true, bonusShots = 0)
                                },
                                onUnavailable = {
                                    statusNotice = "Ad unavailable right now. Starting normal mode."
                                    startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 0)
                                }
                            )
                        } else {
                            startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 0)
                        }
                    },
                    onWatchExtraShotsAd = {
                        soundEngine.playClick()
                        if (activity != null) {
                            adManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 5)
                                },
                                onUnavailable = {
                                    statusNotice = "Ad unavailable right now. Starting normal mode."
                                    startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 0)
                                }
                            )
                        } else {
                            startLevelDirectly(previewLevel.id, perfectAim = false, bonusShots = 0)
                        }
                    },
                    onDismiss = {
                        soundEngine.playClick()
                        pendingPreLevelId = 0
                    }
                )
            }

            // Non-blocking status notice toast
            statusNotice?.let { msg ->
                LaunchedEffect(msg) {
                    kotlinx.coroutines.delay(2600L)
                    if (statusNotice == msg) statusNotice = null
                }
                Surface(
                    color = Color(0xFF1E1B4B),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF8B5CF6)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Dedicated non-overlapping Banner Ad slot on Home & Level Select screens only
        if (screen == AppScreen.HOME || screen == AppScreen.LEVELS) {
            BannerAdBar()
        }
        }

        // Strict Network Required Blocking Gate
        if (!isOnline) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF509061A))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = Color(0xFF170F34),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFB7185).copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = "No Internet",
                                tint = Color(0xFFFDA4AF),
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = "Try to Connect with Network",
                            color = Color.White,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Internet connection is required to play Bubble Blast. Please turn on Wi-Fi or mobile data to continue.",
                            color = Color(0xFFD8B4FE),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        if (networkRetryFailed) {
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                color = Color(0xFFFB7185).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "Still offline — check your network and try again.",
                                    color = Color(0xFFFECDD3),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                soundEngine.playClick()
                                val ok = checkInternetConnected(context)
                                isOnline = ok
                                networkRetryFailed = !ok
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Retry Connection", fontWeight = FontWeight.ExtraBold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameScreen(
    levelId: Int,
    sessionKey: Int,
    initialPerfectAim: Boolean,
    initialBonusShots: Int,
    externalPaused: Boolean,
    adManager: AdManager,
    store: ProgressStore,
    soundEngine: SoundEngine,
    activity: Activity?,
    onCoinsOrProgressChanged: () -> Unit,
    onStatusNotice: (String) -> Unit,
    onRestart: () -> Unit,
    onNextLevel: (Int) -> Unit,
    onExitToLevels: () -> Unit,
    onExitHome: () -> Unit
) {
    val level = remember(levelId) { LevelRepository.getLevel(levelId) }

    val initialSplit = remember(levelId, sessionKey) {
        val maxRow = level.grid.maxOfOrNull { it.row } ?: 0
        val total = maxRow + 1
        val reserveCount = maxOf(0, total - BubbleEngine.VISIBLE_ROWS)
        val reserves = (0 until reserveCount).map { r -> level.grid.filter { it.row == r } }
        val visible = level.grid
            .filter { it.row >= reserveCount }
            .map { it.copy(row = it.row - reserveCount) }
        Triple(total, reserves, visible)
    }

    val totalLayers = initialSplit.first
    var reserveRows by remember(levelId, sessionKey) { mutableStateOf(initialSplit.second) }
    var gridParity by remember(levelId, sessionKey) { mutableIntStateOf(initialSplit.second.size % 2) }
    var slideOffsetRows by remember(levelId, sessionKey) { mutableFloatStateOf(0f) }
    var grid by remember(levelId, sessionKey) { mutableStateOf(initialSplit.third) }
    var score by remember(levelId, sessionKey) { mutableIntStateOf(0) }
    var combo by remember(levelId, sessionKey) { mutableIntStateOf(0) }
    var shotsLeft by remember(levelId, sessionKey) { mutableIntStateOf(level.shots + initialBonusShots) }
    var shotsTaken by remember(levelId, sessionKey) { mutableIntStateOf(0) }
    var ceilingOffsetRows by remember(levelId, sessionKey) { mutableIntStateOf(0) }
    var perfectAimEnabled by remember(levelId, sessionKey) { mutableStateOf(initialPerfectAim) }

    var currentColor by remember(levelId, sessionKey) {
        mutableStateOf(BubbleEngine.pickNextColor(initialSplit.third, level.colors))
    }
    var nextColor by remember(levelId, sessionKey) {
        mutableStateOf(BubbleEngine.pickNextColor(initialSplit.third, level.colors))
    }
    var activePowerUp by remember(levelId, sessionKey) { mutableStateOf<PowerUpType?>(null) }
    var aimAngle by remember(levelId, sessionKey) { mutableFloatStateOf((-PI / 2).toFloat()) }

    var projectile by remember(levelId, sessionKey) { mutableStateOf<ActiveProjectile?>(null) }
    var fallingBubbles by remember(levelId, sessionKey) { mutableStateOf<List<FallingBubble>>(emptyList()) }
    var popParticles by remember(levelId, sessionKey) { mutableStateOf<List<PopParticle>>(emptyList()) }
    var trailPoints by remember(levelId, sessionKey) { mutableStateOf<List<Offset>>(emptyList()) }
    var recoilProgress by remember(levelId, sessionKey) { mutableFloatStateOf(0f) }
    var impactCenter by remember(levelId, sessionKey) { mutableStateOf<Offset?>(null) }
    var impactAge by remember(levelId, sessionKey) { mutableFloatStateOf(1f) }
    var boardSize by remember { mutableStateOf(IntSize(720, 1080)) }

    var paused by remember(levelId, sessionKey) { mutableStateOf(false) }
    var showRestartConfirm by remember(levelId, sessionKey) { mutableStateOf(false) }
    var buyingPowerUp by remember(levelId, sessionKey) { mutableStateOf<PowerUpType?>(null) }
    var powerUpRefreshKey by remember(levelId, sessionKey) { mutableIntStateOf(0) }
    var victoryStars by remember(levelId, sessionKey) { mutableStateOf<Int?>(null) }
    var lastWinCoins by remember(levelId, sessionKey) { mutableIntStateOf(10) }
    var gameOverReason by remember(levelId, sessionKey) { mutableStateOf<GameOverReason?>(null) }
    var adReviveUsed by remember(levelId, sessionKey) { mutableStateOf(false) }
    var reviveAdsWatched by remember(levelId, sessionKey) { mutableIntStateOf(0) }

    // Trigger 60fps physics loop whenever gameplay is active and connected to network
    val loopActive = !paused && !showRestartConfirm && buyingPowerUp == null && victoryStars == null && gameOverReason == null && !externalPaused

    LaunchedEffect(levelId, sessionKey, loopActive) {
        if (!loopActive) return@LaunchedEffect
        var lastNanos = 0L
        while (isActive) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
                lastNanos = frameNanos

                if (recoilProgress > 0f) {
                    recoilProgress = (recoilProgress - dt * 7f).coerceAtLeast(0f)
                }
                if (kotlin.math.abs(slideOffsetRows) > 0.01f) {
                    slideOffsetRows *= 0.80f
                } else if (slideOffsetRows != 0f) {
                    slideOffsetRows = 0f
                }
                if (impactCenter != null) {
                    impactAge += dt
                    if (impactAge >= 0.48f) impactCenter = null
                }

                val geom = BubbleEngine.computeGeometry(
                    width = boardSize.width.toFloat().coerceAtLeast(320f),
                    height = boardSize.height.toFloat().coerceAtLeast(480f),
                    ceilingOffsetRows = ceilingOffsetRows
                )

                // Update pop particles
                if (popParticles.isNotEmpty()) {
                    popParticles = popParticles.mapNotNull { p ->
                        val nextLife = p.life - dt
                        if (nextLife <= 0f) null
                        else p.copy(
                            x = p.x + p.vx * dt,
                            y = p.y + p.vy * dt,
                            vy = p.vy + 420f * dt,
                            life = nextLife
                        )
                    }
                }

                // Update falling bubbles
                if (fallingBubbles.isNotEmpty()) {
                    fallingBubbles = fallingBubbles.mapNotNull { fb ->
                        val ny = fb.y + fb.vy * dt
                        if (ny > geom.height + geom.radius * 2f) null
                        else fb.copy(
                            x = fb.x + fb.vx * dt,
                            y = ny,
                            vy = fb.vy + 1650f * dt
                        )
                    }
                }

                // Update projectile movement & collision detection
                val p = projectile
                if (p != null) {
                    val subSteps = 4
                    val subDt = dt / subSteps
                    var px = p.x
                    var py = p.y
                    var pvx = p.vx
                    var pvy = p.vy
                    val leftWall = geom.sidePad + geom.radius
                    val rightWall = geom.width - geom.sidePad - geom.radius

                    var hitBubble: GridBubble? = null
                    var hitCeiling = false

                    for (s in 0 until subSteps) {
                        px += pvx * subDt
                        py += pvy * subDt

                        if (px <= leftWall) {
                            px = leftWall + (leftWall - px)
                            pvx = abs(pvx)
                            soundEngine.playBounce()
                        } else if (px >= rightWall) {
                            px = rightWall - (px - rightWall)
                            pvx = -abs(pvx)
                            soundEngine.playBounce()
                        }

                        if (py - geom.radius <= geom.ceilingY) {
                            py = geom.ceilingY + geom.radius
                            hitCeiling = true
                            break
                        }

                        val collided = grid.firstOrNull { b ->
                            val (bx, by) = BubbleEngine.cellCenter(b.row, b.col, geom, gridParity)
                            hypot(bx - px, by - py) <= geom.radius * BubbleEngine.COLLISION_FACTOR
                        }
                        if (collided != null) {
                            hitBubble = collided
                            break
                        }
                    }

                    if (hitCeiling || hitBubble != null) {
                        trailPoints = emptyList()
                        val (snapRow, snapCol) = BubbleEngine.findNearestSnapCell(
                            px = px,
                            py = py,
                            grid = grid,
                            hitBubble = hitBubble,
                            geom = geom,
                            gridParity = gridParity
                        )
                        val (sx, sy) = BubbleEngine.cellCenter(snapRow, snapCol, geom, gridParity)
                        impactCenter = Offset(sx, sy)
                        impactAge = 0f

                        val result = BubbleEngine.resolveShot(
                            placedRow = snapRow,
                            placedCol = snapCol,
                            color = p.color,
                            powerUp = p.powerUp,
                            grid = grid,
                            geom = geom,
                            combo = combo,
                            gridParity = gridParity,
                            hitBubbleId = hitBubble?.id
                        )

                        var updatedGrid = BubbleEngine.advanceDynamicBubbles(result.remainingGrid, gridParity)
                        score += result.scoreDelta

                        if (result.blackholeAbsorbedCount > 0) {
                            soundEngine.playPop(combo + 2)
                            soundEngine.vibrate(25L)
                            onStatusNotice("Blackhole absorbed ${result.blackholeAbsorbedCount}/2! Hit 1 more to blast!")
                        } else if (result.blackholeTriggered) {
                            combo++
                            soundEngine.playBlast()
                            soundEngine.vibrate(55L)
                            onStatusNotice("BLACKHOLE BLAST!")
                        } else if (result.poppedCount + result.droppedCount > 0 || result.damagedCount > 0) {
                            combo++
                            if (p.powerUp != null) soundEngine.playBlast() else soundEngine.playPop(combo)
                            soundEngine.vibrate(if (p.powerUp != null) 42L else 20L)
                        } else {
                            soundEngine.playSnap()
                            combo = 0
                        }

                        // Spawn pop particles
                        if (result.removedBubbles.isNotEmpty()) {
                            val newParticles = mutableListOf<PopParticle>()
                            for (rb in result.removedBubbles) {
                                val (rx, ry) = BubbleEngine.cellCenter(rb.row, rb.col, geom, gridParity)
                                for (k in 0 until 6) {
                                    val ang = Random.nextFloat() * (2f * PI.toFloat())
                                    val spd = 120f + Random.nextFloat() * 240f
                                    newParticles.add(
                                        PopParticle(
                                            x = rx,
                                            y = ry,
                                            vx = cos(ang) * spd,
                                            vy = sin(ang) * spd - 90f,
                                            color = rb.color.core,
                                            radius = geom.radius * 0.24f,
                                            life = 0.42f,
                                            maxLife = 0.42f
                                        )
                                    )
                                }
                            }
                            popParticles = popParticles + newParticles
                        }

                        // Spawn falling disconnected bubbles
                        if (result.droppedBubbles.isNotEmpty()) {
                            val spawnedFalls = result.droppedBubbles.map { db ->
                                val (dx, dy) = BubbleEngine.cellCenter(db.row, db.col, geom, gridParity)
                                FallingBubble(
                                    id = db.id,
                                    x = dx,
                                    y = dy,
                                    vx = (Random.nextFloat() - 0.5f) * 140f,
                                    vy = -120f - Random.nextFloat() * 140f,
                                    color = db.color,
                                    kind = db.kind
                                )
                            }
                            fallingBubbles = fallingBubbles + spawnedFalls
                        }

                        projectile = null
                        shotsTaken++

                        // Periodic ceiling descent pressure on harder levels
                        if (level.descentInterval > 0 && shotsTaken % level.descentInterval == 0 && ceilingOffsetRows < 3) {
                            ceilingOffsetRows++
                        }

                        // Reserve-Layer Swipe-Down: pull upper layers down to maintain 10 visible layers!
                        val maxRow = updatedGrid.maxOfOrNull { it.row } ?: -1
                        if (reserveRows.isNotEmpty() && maxRow < BubbleEngine.VISIBLE_ROWS - 1) {
                            val pullCount = minOf(reserveRows.size, BubbleEngine.VISIBLE_ROWS - 1 - maxRow)
                            if (pullCount > 0) {
                                val pulled = reserveRows.takeLast(pullCount)
                                reserveRows = reserveRows.dropLast(pullCount)
                                val shifted = updatedGrid.map { it.copy(row = it.row + pullCount) }
                                val incoming = pulled.flatMapIndexed { idx, rowList ->
                                    rowList.map { it.copy(row = idx) }
                                }
                                updatedGrid = incoming + shifted
                                gridParity = (gridParity + pullCount) % 2
                                slideOffsetRows = -pullCount.toFloat()
                                ceilingOffsetRows = maxOf(0, ceilingOffsetRows - 1)
                            }
                        }
                        grid = updatedGrid

                        // Refresh launcher colors so next shots match remaining visible board colors
                        val activeColors = updatedGrid
                            .filter {
                                it.kind != BubbleKind.STONE &&
                                    it.kind != BubbleKind.BOSS_CORE &&
                                    it.kind != BubbleKind.BLACKHOLE
                            }
                            .map { it.color }
                            .toSet()
                        if (activeColors.isNotEmpty()) {
                            if (currentColor !in activeColors) {
                                currentColor = BubbleEngine.pickNextColor(updatedGrid, level.colors)
                            }
                            if (nextColor !in activeColors) {
                                nextColor = BubbleEngine.pickNextColor(updatedGrid, level.colors)
                            }
                        }

                        // Check win condition (reserve layers must be empty)
                        val reserveFlat = reserveRows.flatten()
                        val allRemaining = updatedGrid + reserveFlat
                        val won = when (level.objective) {
                            LevelObjective.CLEAR_ALL -> reserveRows.isEmpty() && allRemaining.none {
                                it.kind != BubbleKind.STONE && it.kind != BubbleKind.BLACKHOLE
                            }
                            LevelObjective.RESCUE_STARS -> reserveRows.isEmpty() && allRemaining.none { it.kind == BubbleKind.STAR }
                            LevelObjective.TARGET_SCORE -> score >= level.targetScore || (
                                reserveRows.isEmpty() && allRemaining.none {
                                    it.kind != BubbleKind.STONE && it.kind != BubbleKind.BLACKHOLE
                                }
                                )
                            LevelObjective.SHATTER_CORES -> reserveRows.isEmpty() && allRemaining.none { it.kind == BubbleKind.BOSS_CORE }
                        }

                        if (won) {
                            val remainingBonus = shotsLeft * 120
                            val finalScore = score + remainingBonus
                            score = finalScore
                            val stars = when {
                                finalScore >= level.targetScore + 900 || shotsLeft >= 8 -> 3
                                finalScore >= level.targetScore -> 2
                                else -> 1
                            }
                            val winCoins = (10 + (stars - 1) * 4 + if (level.id >= 250) 2 else if (level.id >= 50) 1 else 0).coerceIn(10, 20)
                            val eventBonus = if (WinterEvent.isActive()) winCoins else 0
                            val totalWinCoins = winCoins + eventBonus
                            lastWinCoins = totalWinCoins
                            store.saveStars(level.id, stars)
                            store.saveBestScore(level.id, finalScore)
                            store.coins += totalWinCoins
                            val dailyBonus = store.recordDailyHardWin(WinterEvent.todayKey())
                            if (dailyBonus > 0) {
                                onStatusNotice("Daily Hard complete: +1000 Coins!")
                            }
                            if (level.id >= store.unlockedLevel && level.id < 2500) {
                                store.unlockedLevel = level.id + 1
                            }
                            onCoinsOrProgressChanged()
                            soundEngine.playWin()
                            victoryStars = stars
                        } else {
                            // Check Game Over conditions
                            val dangerCrossed = updatedGrid.any {
                                it.row >= BubbleEngine.DANGER_ROW - ceilingOffsetRows
                            }
                            if (dangerCrossed) {
                                soundEngine.playGameOver()
                                store.resetDailyHardProgress(WinterEvent.todayKey())
                                onCoinsOrProgressChanged()
                                gameOverReason = GameOverReason.DANGER_LINE
                            } else if (shotsLeft <= 0) {
                                soundEngine.playGameOver()
                                store.resetDailyHardProgress(WinterEvent.todayKey())
                                onCoinsOrProgressChanged()
                                gameOverReason = GameOverReason.OUT_OF_SHOTS
                            }
                        }
                    } else {
                        trailPoints = (trailPoints + Offset(px, py)).takeLast(14)
                        projectile = p.copy(x = px, y = py, vx = pvx, vy = pvy)
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top HUD (coins, shots, score progress)
            val layersRemaining = reserveRows.size + (grid.maxOfOrNull { it.row + 1 } ?: 0)
            val hudCoins = remember(powerUpRefreshKey, victoryStars, buyingPowerUp, paused) { store.coins }
            val goalFrac = (score.toFloat() / level.targetScore.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF1B1448), Color(0xFF120D33))))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = {
                            soundEngine.playClick()
                            paused = true
                        }) {
                            Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "Level ${level.id}",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "${level.objective.label} · L$layersRemaining/$totalLayers",
                                color = Color(0xFFD8B4FE),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CoinPill(coins = hudCoins, compact = true, showX2 = WinterEvent.isActive())
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (shotsLeft <= 5) Color(0xFF9F1239) else Color(0xFF111C4E),
                            border = BorderStroke(
                                1.5.dp,
                                if (shotsLeft <= 5) Color(0xFFF472B6) else Color(0xFF67E8F9).copy(alpha = 0.75f)
                            )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "$shotsLeft",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp
                                )
                                Text("CHANCES", color = Color.White.copy(alpha = 0.82f), fontSize = 9.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$score",
                        color = Color(0xFFFACC15),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(goalFrac)
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFFFACC15))))
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Goal ${level.targetScore}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp
                    )
                }
            }

            // Main Interactive Canvas Playfield
            BubbleCanvasView(
                grid = grid,
                projectile = projectile,
                fallingBubbles = fallingBubbles,
                popParticles = popParticles,
                trailPoints = trailPoints,
                recoilProgress = recoilProgress,
                impactCenter = impactCenter,
                impactAge = impactAge,
                currentColor = currentColor,
                nextColor = nextColor,
                activePowerUp = activePowerUp,
                aimAngle = aimAngle,
                ceilingOffsetRows = ceilingOffsetRows,
                gridParity = gridParity,
                slideOffsetRows = slideOffsetRows,
                perfectAimEnabled = perfectAimEnabled,
                canShoot = projectile == null && shotsLeft > 0 && loopActive,
                onBoardSizeChanged = { boardSize = it },
                onAimChange = { aimAngle = it },
                onSwap = {
                    if (projectile == null && loopActive) {
                        val tmp = currentColor
                        currentColor = nextColor
                        nextColor = tmp
                        soundEngine.playSwap()
                    }
                },
                onShoot = { angle ->
                    if (projectile == null && shotsLeft > 0 && loopActive) {
                        val geom = BubbleEngine.computeGeometry(
                            width = boardSize.width.toFloat().coerceAtLeast(320f),
                            height = boardSize.height.toFloat().coerceAtLeast(480f),
                            ceilingOffsetRows = ceilingOffsetRows
                        )
                        val speed = geom.radius * 44f
                        val usedPower = activePowerUp

                        trailPoints = emptyList()
                        recoilProgress = 1f
                        projectile = ActiveProjectile(
                            x = geom.launcherX,
                            y = geom.launcherY,
                            vx = cos(angle) * speed,
                            vy = sin(angle) * speed,
                            color = currentColor,
                            powerUp = usedPower
                        )
                        activePowerUp = null
                        shotsLeft--
                        currentColor = nextColor
                        nextColor = BubbleEngine.pickNextColor(grid, level.colors)
                        soundEngine.playShoot()
                    }
                },
                modifier = Modifier.weight(1f)
            )

            // Bottom Power-Up Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF140E33).copy(alpha = 0.95f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PowerUpType.entries.forEach { powerUp ->
                    val count = remember(powerUpRefreshKey, activePowerUp) { store.getPowerUpCount(powerUp) }
                    val isSelected = activePowerUp == powerUp
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isSelected -> powerUp.accent.copy(alpha = 0.35f)
                            count > 0 -> Color.White.copy(alpha = 0.08f)
                            else -> Color(0xFFF59E0B).copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = when {
                                isSelected -> powerUp.accent
                                count > 0 -> Color.White.copy(alpha = 0.14f)
                                else -> Color(0xFFFBBF24).copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = projectile == null && loopActive) {
                                if (count <= 0 && !isSelected) {
                                    soundEngine.playClick()
                                    buyingPowerUp = powerUp
                                } else if (powerUp == PowerUpType.EXTRA_SHOTS) {
                                    if (store.consumePowerUp(PowerUpType.EXTRA_SHOTS)) {
                                        shotsLeft += 5
                                        powerUpRefreshKey++
                                        soundEngine.playWin()
                                        onStatusNotice("+5 Extra Shots added!")
                                    }
                                } else if (isSelected) {
                                    store.addPowerUp(powerUp, 1)
                                    activePowerUp = null
                                    powerUpRefreshKey++
                                    soundEngine.playClick()
                                } else if (activePowerUp == null && store.consumePowerUp(powerUp)) {
                                    activePowerUp = powerUp
                                    powerUpRefreshKey++
                                    soundEngine.playClick()
                                }
                            }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .padding(vertical = 8.dp, horizontal = 2.dp)
                        ) {
                            Text(
                                text = powerUp.label,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = if (count > 0) "x$count" else "${powerUp.cost}c",
                                color = if (count > 0) powerUp.accent else Color(0xFFFDE047),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }

        // Pause Modal
        if (paused) {
            GameOverlayModal(title = "PAUSED") {
                Button(
                    onClick = {
                        soundEngine.playClick()
                        paused = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Resume Game", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        soundEngine.playClick()
                        paused = false
                        showRestartConfirm = true
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Restart Level", color = Color.White)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onExitToLevels,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Level Map", color = Color.White)
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onExitHome, modifier = Modifier.fillMaxWidth()) {
                    Text("Exit to Home", color = Color(0xFFD8B4FE))
                }
            }
        }

        // Restart Confirmation Modal
        if (showRestartConfirm) {
            GameOverlayModal(title = "RESTART LEVEL?") {
                Text(
                    text = "Your current score on Level ${level.id} will reset.",
                    color = Color(0xFFD8B4FE),
                    textAlign = TextAlign.Center,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            soundEngine.playClick()
                            showRestartConfirm = false
                        },
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        onClick = {
                            showRestartConfirm = false
                            onRestart()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Restart", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Victory Modal (with frequency-capped Interstitial Ad on Next Level)
        victoryStars?.let { stars ->
            GameOverlayModal(title = "LEVEL ${level.id} CLEAR!") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in 1..3) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = if (s <= stars) Color(0xFFFACC15) else Color.White.copy(alpha = 0.2f),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Score: $score", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (WinterEvent.isActive()) {
                        "Earned +$lastWinCoins Coins (Cold Winter x2!)"
                    } else {
                        "Earned +$lastWinCoins Coins"
                    },
                    color = Color(0xFF34D399),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        val nextId = if (level.id < 2500) level.id + 1 else 1
                        if (activity != null) {
                            adManager.onLevelCompleted(activity) {
                                onNextLevel(nextId)
                            }
                        } else {
                            onNextLevel(nextId)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = if (level.id < 2500) "NEXT LEVEL (${level.id + 1})" else "PLAY AGAIN",
                        fontWeight = FontWeight.Black
                    )
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onExitToLevels, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to Levels", color = Color(0xFFD8B4FE))
                }
            }
        }

        // In-Game Quick Buy Modal (when player taps a 0-count special ability)
        buyingPowerUp?.let { pType ->
            val currentCoins = remember(powerUpRefreshKey, buyingPowerUp) { store.coins }
            val canAfford = currentCoins >= pType.cost
            GameOverlayModal(title = "BUY ${pType.label.uppercase()}") {
                Text(
                    text = if (pType == PowerUpType.EXTRA_SHOTS) {
                        "Add +5 extra shots right now to keep playing!"
                    } else {
                        "Buy +1 ${pType.label} ball and load it straight into your cannon!"
                    },
                    color = Color(0xFFD8B4FE),
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Your Coins", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                        Text(
                            text = "$currentCoins Coins",
                            color = Color(0xFFFACC15),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    enabled = canAfford,
                    onClick = {
                        if (store.coins >= pType.cost) {
                            store.coins -= pType.cost
                            if (pType == PowerUpType.EXTRA_SHOTS) {
                                shotsLeft += 5
                                ceilingOffsetRows = maxOf(0, ceilingOffsetRows - 1)
                                soundEngine.playWin()
                                onStatusNotice("+5 Extra Shots bought & added!")
                            } else {
                                if (activePowerUp != null && activePowerUp != pType) {
                                    store.addPowerUp(activePowerUp!!, 1)
                                }
                                activePowerUp = pType
                                soundEngine.playBlast()
                                onStatusNotice("${pType.label} loaded in cannon!")
                            }
                            powerUpRefreshKey++
                            onCoinsOrProgressChanged()
                            buyingPowerUp = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (canAfford) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.12f)
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        text = if (canAfford) "Buy & Use (${pType.cost} Coins)" else "Need ${pType.cost} Coins",
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!canAfford) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            soundEngine.playClick()
                            if (activity != null) {
                                adManager.showRewardedAd(
                                    activity = activity,
                                    onRewardEarned = {
                                        store.coins += 50
                                        powerUpRefreshKey++
                                        onCoinsOrProgressChanged()
                                        soundEngine.playWin()
                                        onStatusNotice("+50 Coins added!")
                                    },
                                    onUnavailable = {
                                        onStatusNotice("Rewarded ad unavailable right now.")
                                    }
                                )
                            } else {
                                onStatusNotice("Rewarded ad unavailable.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Watch Ad (+50 Coins)", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        soundEngine.playClick()
                        buyingPowerUp = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel", color = Color(0xFFD8B4FE))
                }
            }
        }

        // Game Over Modal (Watch 3 Ads -> +5 Chances & 1 Special Ball in same game)
        gameOverReason?.let { reason ->
            GameOverlayModal(title = reason.title) {
                Text(
                    text = reason.message,
                    color = Color(0xFFD8B4FE),
                    textAlign = TextAlign.Center,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(8.dp))
                Text("Score: $score", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))

                if (!adReviveUsed) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "+5 Shots + 1 Special Ball",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$reviveAdsWatched/3 Ads",
                                    color = Color(0xFFFACC15),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (stepIdx in 0 until 3) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (stepIdx < reviveAdsWatched) Color(0xFF34D399)
                                                else Color.White.copy(alpha = 0.18f)
                                            )
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    soundEngine.playClick()
                                    if (activity != null) {
                                        adManager.showRewardedAd(
                                            activity = activity,
                                            onRewardEarned = {
                                                val nextAds = reviveAdsWatched + 1
                                                if (nextAds < 3) {
                                                    reviveAdsWatched = nextAds
                                                    soundEngine.playClick()
                                                    onStatusNotice("Ad $nextAds/3 complete! Watch ${3 - nextAds} more to revive.")
                                                } else {
                                                    val specialPool = listOf(
                                                        PowerUpType.BOMB,
                                                        PowerUpType.RAINBOW,
                                                        PowerUpType.LIGHTNING,
                                                        PowerUpType.FIRE
                                                    )
                                                    val bonusSpecial = specialPool[Random.nextInt(specialPool.size)]
                                                    adReviveUsed = true
                                                    reviveAdsWatched = 0
                                                    shotsLeft = 5
                                                    ceilingOffsetRows = 0
                                                    grid = grid.filter { it.row < BubbleEngine.DANGER_ROW - 1 }
                                                    activePowerUp = bonusSpecial
                                                    gameOverReason = null
                                                    soundEngine.playWin()
                                                    onStatusNotice("+5 Shots & 1 ${bonusSpecial.label} Ball unlocked!")
                                                }
                                            },
                                            onUnavailable = {
                                                onStatusNotice("Rewarded ad unavailable right now. Retry level!")
                                            }
                                        )
                                    } else {
                                        onStatusNotice("Rewarded ad unavailable.")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.PlayCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (reviveAdsWatched < 2) {
                                        "Watch Ad (${reviveAdsWatched + 1}/3) · Revive"
                                    } else {
                                        "Watch Last Ad (3/3) · Revive!"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Button(
                    onClick = onRestart,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Retry Level", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onExitHome, modifier = Modifier.fillMaxWidth()) {
                    Text("Home", color = Color(0xFFD8B4FE))
                }
            }
        }
    }
}

@Composable
private fun PreLevelBoostModal(
    level: LevelDef,
    onStartNormal: () -> Unit,
    onWatchPerfectAimAd: () -> Unit,
    onWatchExtraShotsAd: () -> Unit,
    onDismiss: () -> Unit
) {
    GameOverlayModal(title = "LEVEL ${level.id}") {
        Text(
            text = "${level.objective.label} · ${level.shots} Shots",
            color = Color(0xFFD8B4FE),
            fontSize = 14.sp
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onWatchPerfectAimAd,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Watch Ad: Perfect Wall Aim", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onWatchExtraShotsAd,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.PlayCircle, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Watch Ad: +5 Starting Shots", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onStartNormal,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("START LEVEL", fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onDismiss) {
            Text("Cancel", color = Color(0xFFD8B4FE))
        }
    }
}

@Composable
private fun ShopScreen(
    coins: Int,
    store: ProgressStore,
    onBuyPowerUp: (PowerUpType) -> Unit,
    onBack: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White)
            }
            Text("POWER-UP SHOP", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text("$coins Coins", color = Color(0xFFFACC15), fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        PowerUpType.entries.forEach { powerUp ->
            val owned = store.getPowerUpCount(powerUp)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(powerUp.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Owned: $owned", color = powerUp.accent, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onBuyPowerUp(powerUp) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED))
                    ) {
                        Text("${powerUp.cost} Coins", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    store: ProgressStore,
    soundEngine: SoundEngine,
    accountManager: AccountManager,
    onBack: () -> Unit
) {
    var sound by remember { mutableStateOf(store.soundEnabled) }
    var music by remember { mutableStateOf(store.musicEnabled) }
    var vibration by remember { mutableStateOf(store.vibrationEnabled) }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White)
            }
            Text("SETTINGS", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(20.dp))
        SettingToggleRow("Sound Effects", sound) {
            sound = it
            store.soundEnabled = it
            if (it) soundEngine.playClick()
        }
        SettingToggleRow("Background Music", music) {
            music = it
            store.musicEnabled = it
            soundEngine.playClick()
        }
        SettingToggleRow("Vibration Feedback", vibration) {
            vibration = it
            store.vibrationEnabled = it
            soundEngine.playClick()
        }
        Spacer(Modifier.height(24.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = 0.06f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Logged in as ${accountManager.currentId ?: "-"}. Your levels, stars and coins are saved to your account and come back when you login again.",
                color = Color(0xFFD8B4FE),
                fontSize = 13.sp,
                modifier = Modifier.padding(16.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                soundEngine.playClick()
                accountManager.logout()
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("LOGOUT", fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun SettingToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun GameOverlayModal(title: String, content: @Composable ColumnScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1A103D),
            border = BorderStroke(1.5.dp, Color(0xFF8B5CF6)),
            modifier = Modifier.fillMaxWidth().padding(28.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
fun BannerAdBar() {
    val context = LocalContext.current
    var adFailed by remember { mutableStateOf(false) }

    if (adFailed) return

    val adView = remember {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = AdConfig.BANNER_AD_UNIT_ID
            adListener = object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    adFailed = true
                }
            }
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(54.dp),
        factory = { adView }
    )
}
