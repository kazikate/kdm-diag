package com.kdm.wear

import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.input.RemoteInputIntentHelper
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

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
            val chat = WatchState.chats.firstOrNull { it.thread == open }
            BackHandler(enabled = chat != null) { WatchState.openThread = null }
            if (chat == null) ChatListScreen() else ConversationScreen(chat)
        }
    }
}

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
            Text(
                name.take(1).uppercase(),
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
}

@Composable
fun ChatListScreen() {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val chats = WatchState.chats

    ScreenScaffold(scrollState = state) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec)
                ) {
                    Text("K-DM")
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
                        "Henüz mesaj yok. Telefonda K-DM'e bildirim erişimi ver.",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }
            items(chats, key = { it.thread }) { c ->
                Button(
                    onClick = { WatchState.openThread = c.thread },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    icon = { Avatar(c.name, c.thread) },
                    label = {
                        Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    secondaryLabel = {
                        Text(c.last, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                )
            }
        }
    }
}

@Composable
fun ConversationScreen(chat: WChat) {
    val ctx = LocalContext.current
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    var pending by remember { mutableStateOf<String?>(null) }
    val lastReceived = chat.msgs.lastOrNull { !it.mine }

    val typeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val data = res.data
        if (data != null) {
            val text = RemoteInput.getResultsFromIntent(data)
                ?.getCharSequence("reply")?.toString()
            if (!text.isNullOrBlank()) WatchState.sendReply(ctx, chat.thread, text)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val text = res.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!text.isNullOrBlank()) pending = text
    }

    fun launchType() {
        try {
            val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
            val ri = RemoteInput.Builder("reply").setLabel("Mesaj").build()
            RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(ri))
            typeLauncher.launch(intent)
        } catch (e: Exception) {
            WatchState.status = "Yazma ekranı açılamadı"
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

    val hasStatus = WatchState.status.isNotEmpty()
    val p = pending
    val total = 1 + chat.msgs.size + (if (hasStatus) 1 else 0) + (if (p != null) 3 else 1)

    LaunchedEffect(chat.msgs.size, hasStatus, p) {
        state.scrollToItem(total - 1)
    }

    ScreenScaffold(
        scrollState = state,
        edgeButton = {
            EdgeButton(onClick = { launchType() }) { Text("Yaz") }
        }
    ) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(
                    modifier = Modifier.transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec)
                ) {
                    Avatar(chat.name, chat.thread, 22.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(chat.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            items(chat.msgs) { m ->
                var lastTap by remember { mutableLongStateOf(0L) }
                val mine = m.mine
                val shape = if (mine) {
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp, bottomEnd = 4.dp, bottomStart = 18.dp
                    )
                } else {
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp
                    )
                }
                val bubbleModifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (mine) 24.dp else 0.dp, end = if (mine) 0.dp else 24.dp)
                    .wrapContentWidth(if (mine) Alignment.End else Alignment.Start)
                    .transformedHeight(this, spec)

                val onTap = {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastTap < 450) {
                        lastTap = 0L
                        if (!mine) {
                            if (m === lastReceived) {
                                WatchState.sendLike(ctx, chat.thread)
                            } else {
                                WatchState.status = "Sadece son mesaj beğenilebilir"
                            }
                        }
                    } else {
                        lastTap = now
                    }
                }

                val bubbleContent: @Composable () -> Unit = {
                    Column(
                        horizontalAlignment = if (mine) Alignment.End else Alignment.Start
                    ) {
                        Text(m.body)
                        Text(
                            timeFmt.format(Date(m.ts)) + if (m.liked) "  ❤️" else "",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                if (mine) {
                    Card(
                        onClick = onTap,
                        shape = shape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        transformation = SurfaceTransformation(spec),
                        modifier = bubbleModifier
                    ) { bubbleContent() }
                } else {
                    Card(
                        onClick = onTap,
                        shape = shape,
                        transformation = SurfaceTransformation(spec),
                        modifier = bubbleModifier
                    ) { bubbleContent() }
                }
            }

            if (hasStatus) {
                item {
                    Text(
                        WatchState.status,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (p == null) {
                item {
                    Button(
                        onClick = { launchSpeech() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        label = { Text("🎤 Sesle yaz") }
                    )
                }
            } else {
                item {
                    Card(
                        onClick = {},
                        transformation = SurfaceTransformation(spec),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, spec)
                    ) {
                        Text("Gönderilsin mi?\n$p")
                    }
                }
                item {
                    Button(
                        onClick = {
                            WatchState.sendReply(ctx, chat.thread, p)
                            pending = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        label = { Text("Gönder") }
                    )
                }
                item {
                    FilledTonalButton(
                        onClick = { pending = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        label = { Text("İptal") }
                    )
                }
            }
        }
    }
}
