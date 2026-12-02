package `in`.aitechapp.teluguoffline

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun LanguageOptions(vm: StudioViewModel) {
    val source = vm.script
    val telugu = vm.teluguNarrator
    val presenters = vm.models.filter { it.ready && ModelCatalog.VOICES[it.index].english() }
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf<Boolean?>(null) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var english by rememberSaveable(source) { mutableStateOf("") }
    var machineTranslated by rememberSaveable(source) { mutableStateOf(false) }
    var presenter by rememberSaveable { mutableIntStateOf(if (vm.englishVoice) vm.voice else -1) }
    val selected = presenters.firstOrNull { it.index == presenter } ?: presenters.firstOrNull()
    val usable = english.isNotBlank() && english.length <= 60000 && BilingualScript.unsupportedLine(english) == null
    val canQueue = vm.canSubmit && !vm.recording && !vm.loading && vm.verifying < 0
    val teluguVoice = telugu?.let { it.index to if (it.index == vm.voice) vm.activeClone else "" }
    var check by remember { mutableIntStateOf(0) }
    LaunchedEffect(check) {
        if (vm.hasTelugu) try {
            installed = OfflineEnglishTranslation.installed()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            error = "Could not check the language pack. ${e.localizedMessage.orEmpty()}"
        }
    }
    fun models() {
        vm.languageOptions = false
        vm.navigate("Settings")
        vm.page = "models"
    }
    AlertDialog(
        onDismissRequest = { vm.languageOptions = false },
        title = { Text("Narration language") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Original script", style = MaterialTheme.typography.titleSmall)
                Text(vm.unsupportedEnglishLine?.take(120) ?: source.take(120), maxLines = 3)
                if (vm.hasTelugu) {
                    if (teluguVoice != null) {
                        val name = vm.profiles.firstOrNull { it.id == teluguVoice.second }?.name ?: telugu.name
                        OutlinedButton(enabled = canQueue, onClick = { vm.generateBatch(listOf(teluguVoice)) }) {
                            Text("Read in Telugu · " + name)
                        }
                    } else TextButton(onClick = ::models) { Text("Install a Telugu narrator") }
                }
                HorizontalDivider()
                Text("US English", style = MaterialTheme.typography.titleSmall)
                if (presenters.isEmpty()) TextButton(onClick = ::models) { Text("Install English Presenters") }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presenters.forEach { row ->
                        FilterChip(selected = selected == row, onClick = { presenter = row.index }, label = { Text(row.gender) })
                    }
                }
                if (vm.hasTelugu && english.isBlank()) {
                    val verb = "Translate with Google"
                    if (installed == false) Text("First tap downloads the Telugu pack (about 30 MB). Translation runs on this device.")
                    OutlinedButton(enabled = installed != null && progress.isEmpty(), onClick = {
                        val download = installed == false
                        scope.launch {
                            error = ""
                            try {
                                progress = if (download) "Downloading language pack…" else "Translating…"
                                english = OfflineEnglishTranslation.draft(source, download) {
                                    installed = true
                                    progress = "Translating…"
                                }
                                machineTranslated = true
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                error = "Translation could not finish. ${e.localizedMessage.orEmpty()}"
                                check++
                            } finally {
                                progress = ""
                            }
                        }
                    }) { Text(progress.ifEmpty { verb }) }
                    if (installed == null && error.isNotBlank())
                        TextButton(onClick = { error = ""; check++ }) { Text("Check pack again") }
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                OutlinedTextField(value = english, onValueChange = { english = it }, enabled = progress.isEmpty(),
                    label = { Text("Review or enter English") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 6)
                if (machineTranslated) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.google_translate_attribution),
                        contentDescription = "Powered by Google Translate")
                    Text("Check names and numbers before rendering.", style = MaterialTheme.typography.bodySmall)
                }
                if (english.isNotBlank() && !usable) Text("Use English text under 60,001 characters.", color = MaterialTheme.colorScheme.error)
                Button(enabled = canQueue && usable && selected != null, onClick = {
                    selected?.let { vm.generateBatch(listOf(it.index to ""), english.trim()) }
                }) { Text("Render English") }
                if (vm.hasTelugu) OutlinedButton(enabled = canQueue && usable && selected != null && teluguVoice != null, onClick = {
                    if (teluguVoice != null && selected != null)
                        vm.generateBatch(listOf(teluguVoice, selected.index to ""), english.trim())
                }) { Text("Render both languages") }
            }
        },
        confirmButton = { TextButton(onClick = { vm.languageOptions = false }) { Text("Close") } }
    )
}
