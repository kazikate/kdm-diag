package com.kdm.wear

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// true yaparsan WhatsApp yeşili kullanılır, false ise saatin Material You rengi
private const val WHATSAPP_COLORS = false

private const val IDLE = 0
private const val TYPING = 1
private const val REVIEW = 2

private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
private val receivedBg = Color(0xFF26282B)
private val metaGray = Color(0xFF9AA0A6)
private val neutralBtn = Color(0xFF3A3D41)

@Composable
private fun sentBg(): Color =
    if (WHATSAPP_COLORS) Color(0xFF144D37) else MaterialTheme.colorScheme.primaryContainer

@Composable
private fun sentFg(): Color =
    if (WHATSAPP_COLORS) Color.White else MaterialTheme.colorScheme.onPrimaryContainer

@Composable
private fun dockColor(): Color =
    if (WHATSAPP_COLORS) Color(0xFF1F9D61) else MaterialTheme.colorScheme.primary

@Composable
private fun dockIcon(): Color =
    if (WHATSAPP_COLORS) Color.White else MaterialTheme.colorScheme.onPrimary

private fun smooth(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

class MainActivity : ComponentActivity() {

    private val msgListener = MessageClient.OnMessageReceivedListener { ev ->
        if (ev.path == "/reply_result") {
            val t = String(ev.data)
            WatchState.status = if (t == "OK") "" else t
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchState.appCtx = applicationContext
        setContent { KdmApp() }
    }

    override fun onResume() {
        super.onResume()
        Wearable.getDataClient(this).addListener(WatchState.dataListener)
        Wearable.getMessageClient(this).addListener(msgListener)
        WatchState.loadExisting(this)
        WatchState.requestSync(this)
    }

    override fun onPause() {
        super.onPause()
        Wearable.getDataClient(this).removeListener(WatchState.dataListener)
        Wearable.getMessageClient(this).removeListener(msgListener)
    }
}

@Composable
fun KdmApp() {
    val ctx = LocalContext.current
    val dyn = dynamicColorScheme(ctx)
    MaterialTheme(colorScheme = dyn ?: ColorScheme()) {
        AppScaffold {
            val open = WatchState.openThread
            val exists = WatchState.chats.any { it.thread == open }
            BackHandler(enabled = exists) { WatchState.openThread = null }
            AnimatedContent(
                targetState = if (exists) open else null,
                transitionSpec = {
                    if (targetState != null) {
                        (slideInHorizontally { it } + fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 4 } + fadeOut())
                    } else {
                        (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                            (slideOutHorizontally { it } + fadeOut())
                    }
                },
                label = "screen"
            ) { t ->
                val c = WatchState.chats.firstOrNull { it.thread == t }
                if (c == null) ChatListScreen() else ConversationScreen(c)
            }
        }
    }
}

// ---------- Avatar ----------

@Composable
fun Avatar(name: String, thread: String, size: Dp = 32.dp) {
    val img = WatchState.avatars[WatchState.key(thread)]
    if (img != null) {
        Image(
            bitmap = img,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

// ---------- Sohbet listesi ----------

@Composable
fun ChatListScreen() {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val chats = WatchState.chats
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenWpx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHpx = with(density) { config.screenHeightDp.dp.toPx() }

    ScreenScaffold(scrollState = state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec)
                ) {
                    Text("K-Direct", color = MaterialTheme.colorScheme.primary)
                }
            }
            if (WatchState.status.isNotEmpty()) {
                item {
                    Text(
                        WatchState.status,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (chats.isEmpty()) {
                item {
                    Text(
                        "Henüz mesaj yok. Telefonda K-Direct'e bildirim erişimi ver.",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
            items(chats, key = { it.thread }) { c ->
                ChatRow(
                    c = c,
                    screenWpx = screenWpx,
                    screenHpx = screenHpx,
                    onClick = { WatchState.openThread = c.thread }
                )
            }
        }
    }
}

@Composable
fun ChatRow(c: WChat, screenWpx: Float, screenHpx: Float, onClick: () -> Unit) {
    val edgeScale = remember { mutableFloatStateOf(1f) }
    val edgeAlpha = remember { mutableFloatStateOf(1f) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "row"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .onGloballyPositioned { cc ->
                val pos = cc.positionInRoot()
                val h = cc.size.height.toFloat()
                val mid = screenHpx / 2f
                val r = screenWpx / 2f
                val t = abs(pos.y + h / 2f - mid) / r
                edgeScale.floatValue = 1f - 0.14f * smooth(0.6f, 1.0f, t)
                edgeAlpha.floatValue = 1f - 0.5f * smooth(0.85f, 1.1f, t)
            }
            .graphicsLayer {
                val s = edgeScale.floatValue * pressScale
                scaleX = s
                scaleY = s
                alpha = edgeAlpha.floatValue
            }
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            // sol = üst = alt boşluk eşit: profil hapın sol ucuna eş merkezli oturur
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(c.name, c.thread, 48.dp)
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp)
        ) {
            Text(
                c.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                c.last,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

// ---------- Konuşma ----------

@Composable
fun ConversationScreen(chat: WChat) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenWpx = with(density) { config.screenWidthDp.dp.toPx() }
    val screenHpx = with(density) { config.screenHeightDp.dp.toPx() }
    val pillWidth = (config.screenWidthDp * 0.68f).dp

    val state = rememberTransformingLazyColumnState()
    var mode by remember { mutableIntStateOf(IDLE) }
    var text by remember { mutableStateOf("") }
    var focusOnOpen by remember { mutableStateOf(true) }
    var burstTick by remember { mutableIntStateOf(0) }
    val openedTs = remember { chat.msgs.lastOrNull()?.ts ?: 0L }
    val lastReceived = chat.msgs.lastOrNull { !it.mine }

    BackHandler(enabled = mode != IDLE) {
        mode = IDLE
        text = ""
        keyboard?.hide()
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val said = res.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!said.isNullOrBlank()) {
            text = said
            mode = REVIEW
        }
    }

    fun launchSpeech() {
        try {
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            }
            speechLauncher.launch(i)
        } catch (e: Exception) {
            WatchState.status = "Sesle yazma bu saatte açılamadı"
        }
    }

    fun send() {
        val t = text.trim()
        if (t.isNotEmpty()) {
            WatchState.sendReply(ctx, chat.thread, t)
            text = ""
            mode = IDLE
            keyboard?.hide()
        }
    }

    // Sohbeti ilk açılışta en alta getir
    LaunchedEffect(Unit) { state.scrollToItem(chat.msgs.size) }

    // Yeni mesajda sadece kullanıcı en alttaysa ya da kendi mesajıysa yumuşakça kaydır
    var prevLastTs by remember { mutableLongStateOf(chat.msgs.lastOrNull()?.ts ?: 0L) }
    var wasAtBottom by remember { mutableStateOf(true) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (!moving) wasAtBottom = !state.canScrollForward
        }
    }
    val lastTs = chat.msgs.lastOrNull()?.ts ?: 0L
    LaunchedEffect(lastTs) {
        if (lastTs > prevLastTs) {
            if (chat.msgs.last().mine || wasAtBottom) {
                state.animateScrollToItem(chat.msgs.size)
            }
            prevLastTs = lastTs
        }
    }
    // Ses önizlemesi açılınca sona git
    LaunchedEffect(mode) {
        if (mode == REVIEW) state.animateScrollToItem(chat.msgs.size + 1)
    }

    // Alttaki yuvarlak düğmeler: eski mesajlara doğru kaydırınca kaybolur,
    // yeni mesajlara doğru kaydırınca ya da en alta gelince geri gelir
    var barVisible by remember { mutableStateOf(true) }
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 6f) {
                    barVisible = false
                } else if (available.y < -6f) {
                    barVisible = true
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.canScrollForward }.collect { canForward ->
            barVisible = !canForward
        }
    }

    // Durum yazısı: bir süre sonra kaybolur
    val st = WatchState.status
    var shownStatus by remember { mutableStateOf("") }
    LaunchedEffect(st) {
        if (st.isNotEmpty()) {
            shownStatus = st
            if (!st.startsWith("Gönderiliyor")) {
                delay(2500)
                WatchState.status = ""
            }
        }
    }

    // Kalp patlaması
    val burst = remember { Animatable(0f) }
    LaunchedEffect(burstTick) {
        if (burstTick > 0) {
            burst.snapTo(0f)
            burst.animateTo(
                1f,
                spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium)
            )
            delay(220)
            burst.animateTo(0f, tween(220))
        }
    }

    ScreenScaffold(scrollState = state) { padding ->
        val dir = LocalLayoutDirection.current
        val listPadding = PaddingValues(
            start = padding.calculateStartPadding(dir),
            top = padding.calculateTopPadding(),
            end = padding.calculateEndPadding(dir),
            bottom = padding.calculateBottomPadding() + (if (mode == IDLE) 56.dp else 108.dp)
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .nestedScroll(nested)
        ) {
            TransformingLazyColumn(state = state, contentPadding = listPadding) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(chat.name, chat.thread, 24.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            chat.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp)
                        )
                    }
                }
                items(chat.msgs) { m ->
                    Bubble(
                        m = m,
                        isNew = m.ts > openedTs,
                        screenWpx = screenWpx,
                        screenHpx = screenHpx,
                        onDoubleTap = {
                            if (!m.mine) {
                                if (m !== lastReceived) {
                                    WatchState.status = "Sadece son mesaj beğenilebilir"
                                } else if (m.liked) {
                                    WatchState.status = "Zaten beğendin"
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    burstTick++
                                    WatchState.sendLike(ctx, chat.thread)
                                }
                            }
                        }
                    )
                }
                if (mode == REVIEW) {
                    item {
                        Box(Modifier.graphicsLayer { alpha = 0.7f }) {
                            Bubble(
                                m = WMsg("Ben", text, System.currentTimeMillis(), true, false),
                                isNew = true,
                                screenWpx = screenWpx,
                                screenHpx = screenHpx,
                                onDoubleTap = {}
                            )
                        }
                    }
                }
            }

            // Durum yazısı
            AnimatedVisibility(
                visible = st.isNotEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 70.dp),
                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(neutralBtn)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        shownStatus,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier.widthIn(max = 140.dp)
                    )
                }
            }

            // Boştayken: mikrofon + klavye, yan yana iki küçük yuvarlak düğme
            AnimatedVisibility(
                visible = mode == IDLE && barVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn() + scaleIn(initialScale = 0.6f) + slideInVertically { it },
                exit = fadeOut() + scaleOut(targetScale = 0.6f) + slideOutVertically { it }
            ) {
                Row(
                    modifier = Modifier.padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PressCircle(onClick = { launchSpeech() }, size = 44.dp) {
                        MicIcon(dockIcon())
                    }
                    PressCircle(
                        onClick = {
                            focusOnOpen = true
                            mode = TYPING
                        },
                        size = 44.dp
                    ) {
                        KeyboardIcon(dockIcon())
                    }
                }
            }

            // Yazarken / ses önizlemesinde: üstte kutu ya da düğmeler, altta Gönder edge button
            AnimatedVisibility(
                visible = mode != IDLE,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (mode == TYPING) {
                        TypingPill(
                            text = text,
                            onText = { text = it },
                            focusOnOpen = focusOnOpen,
                            onSend = { send() },
                            width = pillWidth
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PressCircle(
                                onClick = {
                                    text = ""
                                    mode = IDLE
                                },
                                color = neutralBtn
                            ) { CloseIcon(Color.White) }
                            Spacer(Modifier.width(12.dp))
                            PressCircle(
                                onClick = {
                                    focusOnOpen = true
                                    mode = TYPING
                                },
                                color = neutralBtn
                            ) { KeyboardIcon(Color.White) }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    EdgeButton(
                        onClick = { send() },
                        enabled = text.isNotBlank()
                    ) { Text("Gönder") }
                }
            }

            if (burst.value > 0.01f) {
                Text(
                    "❤️",
                    fontSize = 56.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .graphicsLayer {
                            scaleX = burst.value
                            scaleY = burst.value
                            alpha = burst.value.coerceIn(0f, 1f)
                        }
                )
            }
        }
    }
}

// ---------- Balon ----------

@Composable
fun Bubble(
    m: WMsg,
    isNew: Boolean,
    screenWpx: Float,
    screenHpx: Float,
    onDoubleTap: () -> Unit
) {
    val mine = m.mine
    val density = LocalDensity.current
    val marginPx = with(density) { 10.dp.toPx() }
    val maxInsetPx = with(density) { 20.dp.toPx() }
    val maxW = with(density) { (screenWpx * 0.76f).toDp() }

    val edgeScale = remember { mutableFloatStateOf(1f) }
    val edgeAlpha = remember { mutableFloatStateOf(1f) }
    val edgeInset = remember { mutableFloatStateOf(0f) }
    val appear = remember { Animatable(if (isNew) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (isNew) {
            appear.animateTo(
                1f,
                spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    var lastTap by remember { mutableLongStateOf(0L) }
    val tapSource = remember { MutableInteractionSource() }
    val pressed by tapSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "press"
    )

    val shape = if (mine) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            modifier = Modifier
                .widthIn(max = maxW)
                .onGloballyPositioned { c ->
                    val pos = c.positionInRoot()
                    val h = c.size.height.toFloat()
                    val mid = screenHpx / 2f
                    val r = screenWpx / 2f
                    if (h > screenHpx * 0.4f) {
                        // Uzun balonlarda efekt yok: yer değiştirme ve sönme olmasın
                        edgeInset.floatValue = 0f
                        edgeScale.floatValue = 1f
                        edgeAlpha.floatValue = 1f
                    } else {
                        val dyCenter = abs(pos.y + h / 2f - mid)
                        val dyEdge = max(abs(pos.y - mid), abs(pos.y + h - mid))
                        val cl = min(dyEdge, r * 0.97f)
                        val chord = sqrt(r * r - cl * cl)
                        edgeInset.floatValue = min(max(0f, r - chord - marginPx), maxInsetPx)
                        val t = dyCenter / r
                        edgeScale.floatValue = 1f - 0.12f * smooth(0.65f, 1.0f, t)
                        edgeAlpha.floatValue = 1f - 0.45f * smooth(0.9f, 1.1f, t)
                    }
                }
                .graphicsLayer {
                    val s = edgeScale.floatValue * (0.6f + 0.4f * appear.value) * pressScale
                    scaleX = s
                    scaleY = s
                    alpha = edgeAlpha.floatValue * appear.value.coerceIn(0f, 1f)
                    translationX = if (mine) -edgeInset.floatValue else edgeInset.floatValue
                    transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
                }
        ) {
            Box(
                modifier = Modifier
                    .clip(shape)
                    .background(if (mine) sentBg() else receivedBg)
                    .clickable(interactionSource = tapSource, indication = null) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTap < 420) {
                            lastTap = 0L
                            onDoubleTap()
                        } else {
                            lastTap = now
                        }
                    }
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    m.body,
                    color = if (mine) sentFg() else Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                if (m.liked) {
                    LikeChip(Modifier.offset(y = (-8).dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    timeFmt.format(Date(m.ts)),
                    color = metaGray,
                    style = MaterialTheme.typography.labelSmall
                )
                if (mine) {
                    Text(
                        " ✓",
                        color = metaGray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
fun LikeChip(modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            1f,
            spring(
                dampingRatio = Spring.DampingRatioHighBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2E3135))
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text("❤️", fontSize = 12.sp)
    }
}

// ---------- Yazma kutusu ----------

@Composable
fun TypingPill(
    text: String,
    onText: (String) -> Unit,
    focusOnOpen: Boolean,
    onSend: () -> Unit,
    width: Dp
) {
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (focusOnOpen) {
            delay(80)
            try {
                fr.requestFocus()
            } catch (e: Exception) {
                // odak alınamazsa kullanıcı kutuya dokunur
            }
            keyboard?.show()
        }
    }
    Box(
        modifier = Modifier
            .width(width)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(receivedBg)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = text,
            onValueChange = onText,
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fr),
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("Mesaj", color = metaGray)
                    inner()
                }
            }
        )
    }
}

// Expressive düğme: basınca yuvarlaktan yumuşak köşeli kareye geçer ve sekerek geri döner
@Composable
fun PressCircle(
    onClick: () -> Unit,
    color: Color = dockColor(),
    size: Dp = 40.dp,
    content: @Composable () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "circleScale"
    )
    val corner by animateFloatAsState(
        targetValue = if (pressed) 30f else 50f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "circleCorner"
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(corner.toInt().coerceIn(0, 50)))
            .background(color)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

// ---------- Çizilen ikonlar ----------

@Composable
fun MicIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.36f, h * 0.08f),
            size = Size(w * 0.28f, h * 0.5f),
            cornerRadius = CornerRadius(w * 0.14f)
        )
        drawArc(
            color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.28f),
            size = Size(w * 0.56f, h * 0.42f),
            style = Stroke(sw, cap = StrokeCap.Round)
        )
        drawLine(
            color,
            Offset(w * 0.5f, h * 0.70f),
            Offset(w * 0.5f, h * 0.90f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun KeyboardIcon(color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.08f
        drawRoundRect(
            color,
            topLeft = Offset(w * 0.06f, h * 0.22f),
            size = Size(w * 0.88f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.1f),
            style = Stroke(sw)
        )
        for (r in 0..1) {
            for (c in 0..3) {
                drawCircle(
                    color,
                    radius = w * 0.045f,
                    center = Offset(w * (0.24f + c * 0.17f), h * (0.40f + r * 0.14f))
                )
            }
        }
        drawLine(
            color,
            Offset(w * 0.3f, h * 0.66f),
            Offset(w * 0.7f, h * 0.66f),
            strokeWidth = sw * 0.8f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun CloseIcon(color: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.12f
        drawLine(
            color,
            Offset(w * 0.2f, h * 0.2f),
            Offset(w * 0.8f, h * 0.8f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color,
            Offset(w * 0.8f, h * 0.2f),
            Offset(w * 0.2f, h * 0.8f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}
