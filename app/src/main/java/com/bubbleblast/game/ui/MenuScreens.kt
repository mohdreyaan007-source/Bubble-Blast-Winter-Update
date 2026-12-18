package com.bubbleblast.game.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bubbleblast.game.R
import com.bubbleblast.game.audio.SoundEngine
import com.bubbleblast.game.data.ProgressStore
import com.bubbleblast.game.event.WinterEvent
import com.bubbleblast.game.model.BubbleColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// =====================================================================
//  Shared pieces
// =====================================================================

/** Golden coin counter. Home, Level Road aur game ke andar dikhta hai. */
@Composable
internal fun CoinPill(
    coins: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showX2: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF3B2A06), Color(0xFF6B4510))))
            .border(1.5.dp, Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B))), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 4.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.MonetizationOn,
            contentDescription = "Coins",
            tint = Color(0xFFFACC15),
            modifier = Modifier.size(if (compact) 16.dp else 22.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$coins",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = if (compact) 13.sp else 16.sp
        )
        if (showX2) {
            Spacer(Modifier.width(4.dp))
            Text("x2", color = Color(0xFFFDE047), fontWeight = FontWeight.Black, fontSize = 10.sp)
        }
    }
}

/**
 * Ocean-blue backdrop with rising glossy bubbles.
 * festive = true: Cold Winter fireworks + confetti bhi chalte hain.
 */
@Composable
internal fun FestiveBackground(festive: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "bgTransition")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 30000, easing = LinearEasing)),
        label = "bgT"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF0B1F6B), Color(0xFF1346B5), Color(0xFF0A1F5E))
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF67E8F9).copy(alpha = 0.45f), Color(0xFF38BDF8).copy(alpha = 0f)),
                    center = Offset(w / 2f, h * 0.95f),
                    radius = h * 0.7f
                ),
                radius = h * 0.7f,
                center = Offset(w / 2f, h * 0.95f)
            )
        }

        // Rising glossy bubbles
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f }) {
            val w = size.width
            val h = size.height
            val d = density
            val colors = BubbleColor.entries
            for (i in 0 until 12) {
                val prog = (t + i * 0.137f) % 1f
                val r = (12f + (i % 4) * 8f) * d
                val x = w * (((i * 53 + 11) % 100) / 100f) + sin(prog * 2f * PI.toFloat() + i) * 12f * d
                val y = h + r - prog * (h + 2f * r)
                drawMenuBubble(Offset(x, y), r, colors[i % colors.size])
            }
        }

        if (festive) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val d = density
                val palette = listOf(
                    Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFF67E8F9),
                    Color(0xFFA78BFA), Color(0xFF86EFAC)
                )
                // Fireworks
                val bx = floatArrayOf(0.22f, 0.78f, 0.50f, 0.90f)
                val by = floatArrayOf(0.16f, 0.12f, 0.30f, 0.36f)
                for (b in 0 until 4) {
                    val p = (t * 4f + b * 0.25f) % 1f
                    if (p < 0.85f) {
                        val q = p / 0.85f
                        val ease = 1f - (1f - q) * (1f - q)
                        val fade = (1f - q) * (1f - q)
                        val cx = w * bx[b]
                        val cy = h * by[b]
                        val col = palette[b % palette.size]
                        for (k in 0 until 16) {
                            val ang = k * (2f * PI.toFloat() / 16f)
                            val rr = 70f * d * ease
                            drawCircle(
                                color = col.copy(alpha = fade),
                                radius = (3.2f * (1f - q) + 1f) * d,
                                center = Offset(cx + cos(ang) * rr, cy + sin(ang) * rr)
                            )
                            drawCircle(
                                color = col.copy(alpha = fade * 0.45f),
                                radius = 1.6f * d,
                                center = Offset(cx + cos(ang) * rr * 0.78f, cy + sin(ang) * rr * 0.78f)
                            )
                        }
                    }
                }
                // Confetti
                for (i in 0 until 18) {
                    val prog = (t * 2f + i * 0.053f) % 1f
                    val x = w * (((i * 37 + 5) % 100) / 100f) + sin(prog * 12f + i) * 10f * d
                    val y = prog * h
                    drawCircle(
                        color = palette[i % palette.size].copy(alpha = 0.8f),
                        radius = (2.2f + (i % 3)) * d,
                        center = Offset(x, y)
                    )
                }
            }
        }
    }
}

// =====================================================================
//  HOME
// =====================================================================

@Composable
internal fun HomeScreen(
    coins: Int,
    unlockedLevel: Int,
    totalStars: Int,
    highScore: Int,
    soundEnabled: Boolean,
    playerId: String?,
    eventActive: Boolean,
    giftAvailable: Boolean,
    dailyHardWins: Int,
    onPlay: () -> Unit,
    onLevelSelect: () -> Unit,
    onShop: () -> Unit,
    onSettings: () -> Unit,
    onToggleSound: () -> Unit,
    onWatchRewardedCoins: () -> Unit,
    onClaimGift: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "homeTransition")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "playPulse"
    )
    val bob by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoBob"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        FestiveBackground(festive = eventActive)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoinPill(coins = coins, showX2 = eventActive, onClick = onShop)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundIconButton(
                        icon = if (soundEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        description = "Sound",
                        onClick = onToggleSound
                    )
                    RoundIconButton(icon = Icons.Rounded.Settings, description = "Settings", onClick = onSettings)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Hero: logo + title
            Box(contentAlignment = Alignment.Center, modifier = Modifier.offset(y = bob.dp)) {
                Box(
                    modifier = Modifier
                        .size(150.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF67E8F9).copy(alpha = 0.55f), Color(0xFF67E8F9).copy(alpha = 0f))
                            ),
                            CircleShape
                        )
                )
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = "Bubble Blast logo",
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .border(2.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(26.dp))
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "BUBBLE BLAST",
                style = TextStyle(
                    brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFBAE6FD))),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.5.sp,
                    shadow = Shadow(color = Color(0xFF0B1F6B), offset = Offset(0f, 6f), blurRadius = 12f)
                )
            )
            if (!playerId.isNullOrBlank()) {
                Text(
                    text = "Playing as $playerId",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatChip(label = "LEVEL", value = "$unlockedLevel", modifier = Modifier.weight(1f))
                StatChip(label = "STARS", value = "$totalStars", modifier = Modifier.weight(1f))
                StatChip(label = "BEST", value = "$highScore", modifier = Modifier.weight(1f))
            }

            if (eventActive) {
                Spacer(Modifier.height(12.dp))
                WinterCard(giftAvailable = giftAvailable, onClaimGift = onClaimGift)
            }

            Spacer(Modifier.height(12.dp))
            DailyHardCard(wins = dailyHardWins)

            Spacer(Modifier.height(16.dp))

            // Big PLAY button
            val playShape = RoundedCornerShape(36.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(70.dp)
                    .graphicsLayer {
                        scaleX = pulse
                        scaleY = pulse
                    }
                    .clip(playShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF3FA4), Color(0xFFFF8A3D))))
                    .border(2.dp, Color.White.copy(alpha = 0.65f), playShape)
                    .clickable { onPlay() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("PLAY", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("LEVEL $unlockedLevel", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MenuCard(
                    title = "LEVEL ROAD",
                    subtitle = "2,500 levels",
                    icon = Icons.Rounded.Map,
                    brush = Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFF4F46E5))),
                    onClick = onLevelSelect,
                    modifier = Modifier.weight(1f)
                )
                MenuCard(
                    title = "POWER SHOP",
                    subtitle = "Boosters",
                    icon = Icons.Rounded.ShoppingCart,
                    brush = Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF2563EB))),
                    onClick = onShop,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            val adShape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(adShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF059669), Color(0xFF10B981))))
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), adShape)
                    .clickable { onWatchRewardedCoins() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Watch Ad  +50 Coins", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DailyHardCard(wins: Int) {
    val shape = RoundedCornerShape(20.dp)
    val complete = wins >= 5
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        if (complete) Color(0xFF047857) else Color(0xFF7C2D12),
                        if (complete) Color(0xFF10B981) else Color(0xFFEA580C)
                    )
                )
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.42f), shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "DAILY HARD CHALLENGE",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black
            )
            Text(
                if (complete) "5/5 complete — 1000 coins claimed!" else "$wins/5 wins in a row",
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 1..5) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(if (i <= wins) Color(0xFFFDE047) else Color.Black.copy(alpha = 0.28f))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Color.White)
    }
}

@Composable
private fun StatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.25f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text(label, color = Color(0xFFBAE6FD), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MenuCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    brush: Brush,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .height(84.dp)
            .clip(shape)
            .background(brush)
            .border(1.5.dp, Color.White.copy(alpha = 0.4f), shape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun WinterCard(giftAvailable: Boolean, onClaimGift: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }
    val arrived = WinterEvent.hasWinterHighlightArrived(now)
    val ms = WinterEvent.remainingMs(now)
    val days = ms / 86_400_000L
    val hours = (ms / 3_600_000L) % 24L
    val mins = (ms / 60_000L) % 60L
    val secs = (ms / 1000L) % 60L

    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF0B1A4F), Color(0xFF4C1D95))))
            .border(
                BorderStroke(2.dp, Brush.horizontalGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFFDE047)))),
                shape
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "WINTER UPDATE 2027",
                color = Color(0xFFFDE047),
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                letterSpacing = 0.5.sp
            )
            Text(
                text = if (arrived) {
                    "Winter is live!"
                } else {
                    String.format("%dd %02dh %02dm %02ds to 2027", days, hours, mins, secs)
                },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = "Double coins on every win",
                color = Color(0xFFBAE6FD),
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        if (giftAvailable) {
            Button(
                onClick = onClaimGift,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFACC15), contentColor = Color(0xFF3B2A06)),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("FREE GIFT", fontWeight = FontWeight.Black, fontSize = 12.sp)
            }
        } else {
            Text(
                text = "Gift claimed\ncome back tomorrow",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

// =====================================================================
//  LEVEL ROAD
// =====================================================================

private const val ROAD_LEVELS = 2500

/** Level ka road par horizontal center (0..width). Wavy path banata hai. */
private fun roadCenterX(level: Int, width: Float): Float =
    width * (0.5f + 0.30f * sin(level * 0.72f))

@Composable
internal fun LevelRoadScreen(
    coins: Int,
    unlockedLevel: Int,
    store: ProgressStore,
    soundEngine: SoundEngine,
    eventActive: Boolean,
    onSelectLevel: (Int) -> Unit,
    onBack: () -> Unit
) {
    val targetIndex = (unlockedLevel - 3).coerceIn(0, ROAD_LEVELS - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = targetIndex)
    val scope = rememberCoroutineScope()
    val world by remember { derivedStateOf { listState.firstVisibleItemIndex / 100 + 1 } }
    val showJump by remember {
        derivedStateOf { abs(listState.firstVisibleItemIndex - targetIndex) > 5 }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        FestiveBackground(festive = eventActive)

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("LEVEL ROAD", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(
                        "World $world  ·  Level $unlockedLevel / $ROAD_LEVELS",
                        color = Color(0xFFBAE6FD),
                        fontSize = 12.sp
                    )
                }
                CoinPill(coins = coins, compact = true, showX2 = eventActive)
                Spacer(Modifier.width(6.dp))
            }

            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 24.dp)
            ) {
                items(count = ROAD_LEVELS, key = { it }) { index ->
                    val levelId = index + 1
                    RoadRow(
                        levelId = levelId,
                        unlockedLevel = unlockedLevel,
                        stars = store.getStars(levelId),
                        festive = eventActive,
                        onClick = { onSelectLevel(levelId) }
                    )
                }
            }
        }

        if (showJump) {
            Button(
                onClick = {
                    soundEngine.playClick()
                    scope.launch { listState.animateScrollToItem(targetIndex) }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Level $unlockedLevel", fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun RoadRow(
    levelId: Int,
    unlockedLevel: Int,
    stars: Int,
    festive: Boolean,
    onClick: () -> Unit
) {
    val rowH = 108.dp
    val isBoss = levelId % 10 == 0
    val nodeDp = if (isBoss) 68.dp else 58.dp
    // 0 = locked, 1 = completed, 2 = current
    val state = when {
        levelId > unlockedLevel -> 0
        levelId == unlockedLevel -> 2
        else -> 1
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(rowH)) {
        val wPx = constraints.maxWidth.toFloat()

        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val x = roadCenterX(levelId, w)
            val xNext = if (levelId < ROAD_LEVELS) roadCenterX(levelId + 1, w) else x
            val xPrev = if (levelId > 1) roadCenterX(levelId - 1, w) else x
            val topX = (x + xNext) / 2f
            val botX = (x + xPrev) / 2f

            val top = Path().apply {
                moveTo(topX, -0.5f)
                cubicTo(topX, h * 0.28f, x, h * 0.22f, x, h * 0.5f)
            }
            val bottom = Path().apply {
                moveTo(x, h * 0.5f)
                cubicTo(x, h * 0.78f, botX, h * 0.72f, botX, h + 0.5f)
            }
            drawRoadHalf(top, active = levelId < unlockedLevel, festive = festive)
            drawRoadHalf(bottom, active = levelId <= unlockedLevel, festive = festive)
        }

        Column(
            modifier = Modifier.offset {
                val hPx = rowH.toPx()
                val nPx = nodeDp.toPx()
                val cx = roadCenterX(levelId, wPx)
                IntOffset((cx - nPx / 2f).roundToInt(), ((hPx - nPx) / 2f).roundToInt())
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RoadNode(
                levelId = levelId,
                nodeSize = nodeDp,
                state = state,
                isBoss = isBoss,
                onClick = onClick
            )
            if (state != 0) {
                Row {
                    for (s in 1..3) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = if (s <= stars) Color(0xFFFACC15) else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawRoadHalf(path: Path, active: Boolean, festive: Boolean) {
    val rw = 40.dp.toPx()
    val border = when {
        !active -> Color.White.copy(alpha = 0.16f)
        festive -> Color(0xFFFDE68A)
        else -> Color.White.copy(alpha = 0.9f)
    }
    val road = if (active) Color(0xFF5B21B6) else Color(0xFF16124A)
    val dash = if (active) Color(0xFFFDE047) else Color.White.copy(alpha = 0.14f)
    drawPath(path = path, color = border, style = Stroke(width = rw + 6.dp.toPx()))
    drawPath(path = path, color = road, style = Stroke(width = rw))
    drawPath(
        path = path,
        color = dash,
        style = Stroke(
            width = 3.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 12.dp.toPx()), 0f)
        )
    )
}

@Composable
private fun RoadNode(
    levelId: Int,
    nodeSize: Dp,
    state: Int,
    isBoss: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(nodeSize),
        contentAlignment = Alignment.Center
    ) {
        if (state == 2) PulseRing(nodeSize)

        Canvas(modifier = Modifier.size(nodeSize)) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f * 0.9f
            if (state == 0) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF6B6F9A), Color(0xFF2A2D52)),
                        center = Offset(c.x - r * 0.3f, c.y - r * 0.3f),
                        radius = r * 1.4f
                    ),
                    radius = r,
                    center = c
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = r,
                    center = c,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            } else {
                drawMenuBubble(c, r, BubbleColor.entries[(levelId - 1) % BubbleColor.entries.size])
            }
            if (isBoss) {
                drawCircle(
                    color = Color(0xFFFACC15),
                    radius = r + 2.dp.toPx(),
                    center = c,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }

        if (state == 0) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Locked",
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = "$levelId",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = if (levelId >= 1000) 14.sp else 19.sp,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 2f), 6f))
            )
        }

        if (state != 0) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .clickable { onClick() }
            )
        }
    }
}

@Composable
private fun PulseRing(nodeSize: Dp) {
    val transition = rememberInfiniteTransition(label = "nodePulse")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1400, easing = LinearEasing)),
        label = "ring"
    )
    Canvas(
        modifier = Modifier
            .size(nodeSize)
            .graphicsLayer {
                val s = 1f + p * 0.55f
                scaleX = s
                scaleY = s
                alpha = 0.8f * (1f - p)
            }
    ) {
        drawCircle(
            color = Color(0xFFF9A8D4),
            radius = size.minDimension / 2f * 0.9f,
            style = Stroke(width = 4.dp.toPx())
        )
    }
}
