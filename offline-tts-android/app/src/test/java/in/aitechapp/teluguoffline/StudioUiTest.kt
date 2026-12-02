package `in`.aitechapp.teluguoffline

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StudioUiTest {
    @get:Rule val compose = createAndroidComposeRule<StudioActivity>()

    @Test
    fun bilingualBatchSnapshotsEachScriptWithItsNarrator() {
        val source = "చేతిలో ఉన్నది ఒక్క ఫోన్ మాత్రమే."
        val reviewed = "All I have is a phone."
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
        val english = ModelCatalog.VOICES.indexOfFirst { it.english() && it.gender == "Female" }
        val telugu = ModelCatalog.VOICES.indexOfFirst { it.hima() }
        val dir = compose.activity.filesDir
        fun batches() = dir.listFiles().orEmpty().filter { it.name.startsWith("batch-") && it.extension == "json" }
        val existing = batches().toSet()
        compose.waitUntil(15000) { !vm.loading && vm.models.isNotEmpty() }
        compose.runOnIdle {
            vm.edit(source)
            vm.generateBatch(listOf(telugu to "", english to ""), reviewed)
        }
        compose.waitUntil(15000) { batches().any { it !in existing } }
        val file = batches().first { it !in existing }
        val plans = org.json.JSONObject(file.readText()).getJSONArray("plans")
        org.junit.Assert.assertEquals(2, plans.length())
        for ((i, pair) in listOf(telugu to source, english to reviewed).withIndex()) {
            val plan = PlanStorage.parse(plans.getJSONObject(i).toString())
            org.junit.Assert.assertEquals(pair.first, plan.voice)
            org.junit.Assert.assertEquals(pair.second, plan.script)
            DirectionContract.validate(plan.script, plan.segments)
        }
        compose.runOnIdle { org.junit.Assert.assertEquals(source, vm.script) }
    }

    @Test
    fun teluguScriptWithEnglishPresenterOffersBothBeforeRendering() {
        val source = "చేతిలో ఉన్నది ఒక్క ఫోన్ మాత్రమే."
        val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
        compose.runOnIdle {
            vm.edit(source)
            val male = ModelCatalog.VOICES.indexOfFirst { it.english() }
            vm.choose(male)
            vm.direct()
        }
        compose.onNodeWithText("Narration language").assertExists()
        compose.onNodeWithText("Render English").assertIsNotEnabled()
        compose.onNodeWithText("Render both languages").assertIsNotEnabled()
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle {
            org.junit.Assert.assertEquals(source, vm.script)
            org.junit.Assert.assertNull(vm.latest)
        }
    }

    @Test
    fun scriptPromptCopiesCurrentEditorContentAndPlaceholder() {
        verifyPromptClipboard("సంక్రాంతి ముగ్గులు")
    }

    @Test
    fun emptyEditorCopiesPromptWithTopicPlaceholder() {
        verifyPromptClipboard("")
    }

    private fun verifyPromptClipboard(topic: String) {
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val editor = compose.onNode(hasSetTextAction())
        editor.performTextReplacement(topic)
        val label = "✨ Copy AI Script Prompt"
        compose.onNodeWithTag("studio-list").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
        compose.runOnIdle {
            val value = clipboard.primaryClip!!.getItemAt(0).text.toString()
            org.junit.Assert.assertEquals(scriptWritingPrompt(topic), value)
        }
    }

    @Test
    fun rawAndMasterSelectionKeepsOriginalAudio() {
        val directory = File(compose.activity.filesDir, "fixture-master").apply { mkdirs() }
        val raw = File(directory, "narration.wav")
        compose.activity.assets.open("comparison/piper-venkatesh-2.wav").use { input ->
            raw.outputStream().use { input.copyTo(it) }
        }
        val hash = FileIntegrity.sha256(raw)
        val master = File(directory, "narration-studio.wav")
        StudioMastering.process(raw, master, java.util.concurrent.atomic.AtomicBoolean(), {})
        try {
            compose.runOnIdle {
                val vm =
                    androidx.lifecycle
                        .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                StudioJobService.result = master
                vm.navigate("Studio")
                vm.step = 3
                vm.latest = master
            }
            compose.onNodeWithTag("studio-list").performScrollToNode(hasText("Audio options"))
            compose.onNodeWithText("Audio options").performClick()
            compose
                .onNodeWithTag("studio-list")
                .performScrollToNode(hasText("Original · no sound processing"))
            compose
                .onNodeWithText("Original · no sound processing")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            compose.runOnIdle {
                org.junit.Assert.assertEquals(
                    raw,
                    androidx.lifecycle
                        .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                        .latest,
                )
            }
            compose
                .onNodeWithTag("studio-list")
                .performScrollToNode(hasText("Original engine audio selected"))
            compose.onNodeWithText("Original engine audio selected").assertExists()
            compose
                .onNodeWithTag("studio-list")
                .performScrollToNode(hasText("Processed · balanced volume"))
            compose
                .onNodeWithText("Processed · balanced volume")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            compose
                .onNodeWithTag("studio-list")
                .performScrollToNode(hasText("Processed audio selected"))
            compose.onNodeWithText("Processed audio selected", substring = true).assertExists()
            org.junit.Assert.assertEquals(hash, FileIntegrity.sha256(raw))
        } finally {
            StudioJobService.result = null
        }
    }

    @Test(timeout = 60000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun saveControlsAndNamedProgressRemainVisibleOnNarrowPhone() {
        val file = File(compose.activity.filesDir, "export-fixture.wav")
        compose.activity.assets.open("comparison/indic-tiny-male-2.wav").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        try {
            compose.runOnIdle {
                val vm =
                    androidx.lifecycle
                        .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                StudioJobService.result = file
                vm.latest = file
                vm.step = 3
            }
            compose
                .onNodeWithContentDescription("Download WAV")
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNodeWithContentDescription("Download MP3").assertIsDisplayed()
            compose.onNodeWithContentDescription("Play / Pause").assertIsDisplayed()
            capture("07-narrow-inline-player")
            compose.runOnIdle {
                val vm =
                    androidx.lifecycle
                        .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                vm.inlineExport = true
                vm.exportBusy = true
                vm.exportProgress = .42f
                vm.exportMessage = "Encoding MP3…"
            }
            compose.onNodeWithText("Cancel download").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("42% · Encoding MP3…").assertIsDisplayed()
            capture("08-inline-progress")
            compose.runOnIdle {
                val vm =
                    androidx.lifecycle
                        .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                vm.exportBusy = false
                vm.savedFormats = setOf(file.path + ":" + file.lastModified() + ":MP3")
                vm.exportMessage = "Completed · Downloads / Telugu Voice Studio"
            }
            compose
                .onNodeWithContentDescription("MP3 Downloaded")
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNodeWithText("Got it").assertDoesNotExist()
            capture("09-inline-completed")
        } finally {
            StudioJobService.result = null
        }
    }

    @Test
    fun switchLoadsRecommendedControlsEvenAfterManualOverrides() {
        compose.runOnIdle {
            // Saving and restoring controls works before an optional voice pack is installed.
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
            vm.edit("")
            vm.choose(3)
            vm.setDelivery("youtuber", false)
            vm.setDelivery("question", true)
            vm.toggleWarmthEq(true)
            vm.choose(1)
            org.junit.Assert.assertTrue(vm.youtuber)
            org.junit.Assert.assertFalse(vm.questionLift)
            org.junit.Assert.assertFalse(vm.femaleSoftening)
            org.junit.Assert.assertFalse(vm.warmthEq)
            vm.choose(3)
            org.junit.Assert.assertTrue(vm.youtuber)
            org.junit.Assert.assertFalse(vm.femaleSoftening)
            org.junit.Assert.assertFalse(vm.synthesisCleanup)
            org.junit.Assert.assertFalse(vm.carefulDiction)
            org.junit.Assert.assertFalse(vm.questionLift)
            vm.choose(2)
            org.junit.Assert.assertFalse(vm.femaleSoftening)
            org.junit.Assert.assertTrue(vm.plan.isEmpty())
            org.junit.Assert.assertNull(vm.latest)
        }
    }

    @Test
    fun resetReturnsToScriptAndDiscardsOnlyTheActiveTake() {
        compose.runOnIdle {
            val vm = androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
            val saved = File(compose.activity.filesDir, "saved-take.wav").apply { writeBytes(byteArrayOf(1)) }
            vm.edit("నా తెలుగు స్క్రిప్ట్")
            vm.choose(9)
            vm.latest = saved
            vm.playbackRequest = saved
            vm.step = 3
            vm.resetToScript()
            org.junit.Assert.assertEquals(0, vm.step)
            org.junit.Assert.assertEquals("నా తెలుగు స్క్రిప్ట్", vm.script)
            org.junit.Assert.assertNull(vm.latest)
            org.junit.Assert.assertNull(vm.playbackRequest)
            org.junit.Assert.assertTrue(saved.isFile)
            vm.choose(10)
            org.junit.Assert.assertEquals("Karthik", ModelCatalog.VOICES[vm.voice].name)
        }
    }

    @Test
    fun voiceSwitchClearsPlaybackAndColdWorkspaceKeepsSavedProjects() {
        val file =
            File(compose.activity.filesDir, "old-result.wav").apply { writeBytes(byteArrayOf(1)) }
        File(compose.activity.filesDir, "last-result.txt").writeText(file.path)
        compose.runOnIdle {
            val vm =
                androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
            vm.edit("") // No model invocation needed to test the reset boundary.
            vm.latest = file
            vm.playbackRequest = file
            val epoch = vm.playbackEpoch
            vm.choose((vm.voice + 1) % 4)
            org.junit.Assert.assertNull(vm.latest)
            org.junit.Assert.assertNull(vm.playbackRequest)
            org.junit.Assert.assertTrue(vm.playbackEpoch > epoch)
            org.junit.Assert.assertTrue(file.isFile)
            val fresh = StudioViewModel(compose.activity.application)
            org.junit.Assert.assertEquals(0, fresh.step)
            org.junit.Assert.assertNull(fresh.latest)
            org.junit.Assert.assertTrue(
                fresh.youtuber &&
                    !fresh.durationGuard &&
                    !fresh.questionLift &&
                    fresh.commaBuffer &&
                    (fresh.carefulDiction == !ModelCatalog.VOICES[fresh.voice].tiny())
            )
            org.junit.Assert.assertFalse(fresh.femaleSoftening)
            org.junit.Assert.assertTrue(file.isFile)
            androidx.lifecycle.ViewModelStore().apply {
                put("fresh", fresh)
                clear()
            }
        }
    }

    @Test(timeout = 60000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun compactProjectsShowAllFiveActionsAndSingleLineName() {
        // AndroidViewModelFactory may retain an earlier Application in a Robolectric sandbox.
        // Place the fixture in the actual ViewModel storage used by the production loader.
        val storage =
            androidx.lifecycle
                .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                .getApplication<android.app.Application>()
                .filesDir
        val directory = File(storage, "renders/ui-project").apply { mkdirs() }
        val audio = File(directory, "narration.wav")
        compose.activity.assets.open("comparison/piper-padmavathi-2.wav").use { input ->
            audio.outputStream().use { input.copyTo(it) }
        }
        File(directory, "project-name.txt").writeText("Padmavathi_17Nov2026_1038AM")
        compose.waitUntil(10000) {
            !androidx.lifecycle
                .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                .loading
        }
        compose.runOnIdle {
            val vm =
                androidx.lifecycle.ViewModelProvider(compose.activity)[StudioViewModel::class.java]
            vm.refresh()
            vm.navigate("Projects")
        }
        compose.waitUntil(10000) {
            !androidx.lifecycle
                .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                .loading
        }
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        compose
            .onNodeWithTag("projects-list")
            .performScrollToNode(hasText("Padmavathi_17Nov2026_1038AM"))
        compose.onNodeWithText("Padmavathi_17Nov2026_1038AM").assertIsDisplayed()
        for (label in listOf("Play", "Export", "Open script", "Rename", "Delete")) compose
            .onNodeWithContentDescription(label)
            .assertIsDisplayed()
        capture("10-compact-projects")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val folder = File("build/reports/studio-screenshots").apply { mkdirs() }
        compose.runOnIdle {
            val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
            val view =
                if (dialog?.isShowing == true) dialog.window!!.decorView
                else compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File(folder, "$name.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test(timeout = 60000)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
    fun nativeScreensAndCompactPlayerAreVisible() {
        compose.onNodeWithContentDescription("Studio tab").performClick()
        capture("01-studio")
        compose.onNodeWithText("Continue to voices →").performScrollTo().performClick()
        capture("02-narrators")
        compose.onNodeWithText("Continue to direction →").assertIsDisplayed()
        compose.onNodeWithText("Continue to direction →").performClick()
        capture("03-direction")
        compose.runOnIdle {
            androidx.lifecycle
                .ViewModelProvider(compose.activity)[StudioViewModel::class.java]
                .step = 3
        }
        compose.onNodeWithText("Generate narration", substring = false).assertIsDisplayed()
        compose.onNodeWithContentDescription("Download WAV").assertDoesNotExist()
        compose.onNodeWithContentDescription("Play / Pause").assertDoesNotExist()
        capture("04-audio")
        compose.onNodeWithContentDescription("Voices tab").performClick()
        capture("05-voices")
        compose.onNodeWithContentDescription("Settings tab").performClick()
        capture("06-settings")
    }

    @Test
    fun modelsAreUnderSettingsAndNavigationPreservesScript() {
        compose.onNodeWithContentDescription("Settings tab").performClick()
        compose.onNodeWithText("Offline models").assertIsDisplayed().performClick()
        compose.onNodeWithText("Download once. Keep creating without a connection.").assertExists()
        compose.onNodeWithContentDescription("Models tab").assertDoesNotExist()
        compose.onNodeWithContentDescription("Studio tab").performClick()
        compose.onNodeWithText("SCRIPT EDITOR").assertExists()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w393dp-h873dp-xhdpi")
    fun voicesExposeConsentAndNoCloneClaim() {
        compose.onNodeWithContentDescription("Voices tab").performClick()
        compose.onNodeWithText("New voice recording").performClick()
        compose.onNodeWithText("Start recording").assertIsNotEnabled()
        compose
            .onNodeWithText(
                "Recording alone is not a clone. Create a local voice preview after saving."
            )
            .assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithContentDescription("Projects tab").performClick()
        compose.onNodeWithText("Your projects").assertExists()
    }
}
