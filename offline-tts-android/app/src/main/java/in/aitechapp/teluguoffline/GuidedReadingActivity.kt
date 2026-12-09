package `in`.aitechapp.teluguoffline

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlin.math.sin
import java.util.Locale

class GuidedReadingActivity : ComponentActivity() {
    private val model: GuidedReadingModel by viewModels()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.listen() else model.state.updatePermissionMessage()
    }
    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) model.listen()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private lateinit var sessionId: String
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("guidedSession", sessionId)
        super.onSaveInstanceState(outState)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        sessionId = savedInstanceState?.getString("guidedSession") ?: java.util.UUID.randomUUID().toString()
        model.open(intent.getStringExtra("name") ?: "My voice", intent.getStringExtra("label") ?: "Custom",
            intent.getIntExtra("minutes", RecordingClock.DEFAULT_MINUTES), sessionId)
        setContent {
            val state by model.state.collectAsState()
            var firstStart by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(savedInstanceState == null) }
            LaunchedEffect(state.lines.isNotEmpty()) {
                if (firstStart && state.lines.isNotEmpty() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    firstStart = false
                    listen()
                }
            }
            LaunchedEffect(state.done) { if (state.done) { setResult(RESULT_OK); finish() } }
            BackHandler { model.save() }
            StudioTheme { ReadingScreen(state, { if (state.running) model.pause() else listen() }, model::checkLine, model::save) }
        }
    }
    override fun onStop() { model.pause(); super.onStop() }
}

private fun kotlinx.coroutines.flow.MutableStateFlow<ReadingState>.updatePermissionMessage() {
    value = value.copy(message = "Microphone permission is required. Tap Resume to try again.")
}

@Composable
private fun ReadingScreen(s: ReadingState, toggle: () -> Unit, checkLine: () -> Unit, save: () -> Unit) {
    val accent = Color(0xFF95E8B0)
    val list = rememberLazyListState()
    LaunchedEffect(s.index, s.lines.size) { if (s.index in s.lines.indices) list.animateScrollToItem(maxOf(0, s.index - 1)) }
    Box(Modifier.fillMaxSize().background(Color(0xFF17221D)).displayCutoutPadding()) {
        Canvas(Modifier.matchParentSize()) {
            val pad = 6.dp.toPx()
            val w = size.width - 2 * pad
            val h = size.height - 2 * pad
            val perimeter = 2 * (w + h)
            if (w <= 0 || h <= 0) return@Canvas
            val path = Path()
            for (i in 0..480) {
                val d = perimeter * i / 480f
                val wave = sin(2 * Math.PI * (i / 16.0 - (s.elapsed % 1200) / 1200.0)).toFloat() * s.level * pad * .85f
                val pt = when {
                    d < w -> Offset(pad + d, pad + wave)
                    d < w + h -> Offset(pad + w - wave, pad + d - w)
                    d < 2*w + h -> Offset(pad + 2*w + h - d, pad + h - wave)
                    else -> Offset(pad + wave, pad + perimeter - d)
                }
                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            path.close()
            drawPath(path, if (s.live) accent else Color(0xFF526259), style = Stroke(2.dp.toPx()))
        }
        Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Mic, if (s.live) "Microphone on" else "Microphone idle", tint = accent)
                Spacer(Modifier.width(8.dp))
                Text("Guided reading", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold)
                Text(String.format(Locale.US, "%02d:%02d / %02d:00", s.elapsed/60000, s.elapsed/1000%60, s.minutes), color = Color.White)
            }
            Text("${s.index} / ${s.lines.size} lines verified", color = accent)
            LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(s.lines) { i, line ->
                    val accepted = i < s.index
                    val current = i == s.index
                    Column(Modifier.fillMaxWidth().background(if (accepted) Color(0xFF254838) else Color.Transparent,
                        RoundedCornerShape(10.dp)).padding(8.dp).semantics { stateDescription =
                        if (accepted) "Verified" else if (current) "Read next" else "Unread" }) {
                        if (current) Text("READ NOW", color = Color(0xFFF5D06D), fontSize = 12.sp)
                        Text(if (accepted) "✓  $line" else line, fontSize = if (current) 25.sp else 19.sp,
                            lineHeight = if (current) 37.sp else 29.sp,
                            color = if (accepted) accent else if (current) Color.White else Color(0xFFA4B1AA))
                    }
                }
            }
            if (s.heard.isNotEmpty()) Text("Heard: ${s.heard}", color = Color(0xFFF5D06D), maxLines = 3)
            if (s.live) TextButton(onClick = checkLine) { Text("Check this line", color = accent) }
            Text(s.message, color = Color.White, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = toggle, enabled = !s.saving && s.lines.isNotEmpty()) {
                    Text(if (s.running) "Pause" else "Resume")
                }
                Button(onClick = save, enabled = !s.saving) { Text(if (s.index > 0) "Save verified lines" else "Close") }
            }
        }
    }
}
