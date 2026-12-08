#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
src=app/src/main/java/in/aitechapp/teluguoffline
javac -encoding UTF-8 -d "$out" "$src/OfflineDenoiser.java" "$src/LateReverb.java" "$src/EnglishNotation.java" "$src/TechnicalTelugu.java" "$src/MathScienceNormalizer.java" "$src/DynamicEnglishPhonetizer.java" "$src/SpeechMarkup.java" "$src/TinyDurationGuard.java" "$src/RecordingCleanup.java" "$src/ReferenceLevel.java" "$src/RenderCleanup.java" "$src/WaveformEnvelope.java" "$src/AudioPolish.java" "$src/VoiceDeliveryDsp.java" "$src/DeliveryControls.java" "$src/ConversationTiming.java" "$src/StudioMastering.java" "$src/WarmthEq.java" "$src/NarrationDirector.java" "$src/SemanticNarrationPrompt.java" "$src/DirectionContract.java" "$src/ModelCatalog.java" "$src/FileIntegrity.java" "$src/PcmWave.java" "$src/PiperInputRepair.java" "$src/RenderJournal.java" "$src/PronunciationLexicon.java" "$src/LongReference.java" "$src/RecordingClock.java" "$src/InstallReceipt.java" "$src/ResumableDownload.java" tests/*.java
java -cp "$out" in.aitechapp.teluguoffline.NarrationDirectorTest
java -cp "$out" in.aitechapp.teluguoffline.OfflinePipelineTest
java -cp "$out" in.aitechapp.teluguoffline.AudioPolishTest
java -cp "$out" in.aitechapp.teluguoffline.WarmthEqTest
java -cp "$out" in.aitechapp.teluguoffline.LifecycleTest
java -Xmx48m -cp "$out" in.aitechapp.teluguoffline.LongRecordingTest

java -cp "$out" in.aitechapp.teluguoffline.MasteringTest

java -cp "$out" in.aitechapp.teluguoffline.DeliveryTest
java -cp "$out" in.aitechapp.teluguoffline.TargetedAudioTest

java -cp "$out" in.aitechapp.teluguoffline.ConversationTimingTest

java -cp "$out" in.aitechapp.teluguoffline.TechnicalTeluguTest
