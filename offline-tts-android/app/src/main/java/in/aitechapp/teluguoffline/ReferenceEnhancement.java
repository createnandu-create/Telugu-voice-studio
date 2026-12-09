package in.aitechapp.teluguoffline;

import android.content.Context;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/**
 * Non-destructive, foreground enrollment cleanup. Publication happens only after complete output.
 */
public final class ReferenceEnhancement {
  public static String run(
      Context context,
      String id,
      boolean roomTail,
      AtomicBoolean cancel,
      VoiceModelStore.Progress progress)
      throws Exception {
    VoiceProfiles profiles = new VoiceProfiles(context);
    JSONObject original = profiles.get(id);
    File input = profiles.wave(id).isFile() ? profiles.wave(id) : profiles.audio(id);
    File capture = new File(profiles.root(), id + "-capture.wav");
    if (capture.isFile()) input = capture;
    boolean longTake = LongReference.needed(input);
    long space = longTake ? input.length() * 2 + 1_000_000 : 20_000_000;
    if (profiles.root().getUsableSpace() < space)
      throw new IOException("Free " + ((space + 999999) / 1000000) + " MB to enhance this recording.");
    String next = id;
    File output = new File(profiles.root(), id + "-cleaned-" + UUID.randomUUID() + ".wav");
    File journal = new File(profiles.root(), "enhancement-state.txt");
    FileIntegrity.write(
        journal, "Processing reference; original kept. If interrupted, tap Enhance to retry.");
    try {
      progress.update("Enhancing · decoding reference…");
      if (longTake) enhanceLong(input, output, roomTail, cancel, progress);
      else {
        float[] audio = ReferenceAudio.read(input, cancel);
        // Bring a quiet microphone into the denoiser's working range before estimating noise.
        ReferenceLevel.normalize(audio, false, cancel);
        audio = OfflineDenoiser.process(audio, 24000, cancel,
            p -> progress.update("Enhancing · noise reduction " + p + "%"));
        if (roomTail)
          audio = LateReverb.process(audio, cancel,
              p -> progress.update("Enhancing · room tail " + p + "%"));
        ReferenceLevel.normalize(audio, true, cancel);
        PcmWave.write(output, audio, 24000);
      }
      OfflineDenoiser.check(cancel);
      ReferencePauses.shorten(output, cancel);
      int count = original.optInt("cleanCount", 0) + 1;
      long now = System.currentTimeMillis();
      original
          .put("activeAudio", output.getName())
          .put("cleanCount", count)
          .put("cleanedAt", now)
          .put("durationMs", VoiceProfiles.duration(output))
          .put("enhancer", OfflineDenoiser.VERSION)
          .put("wpe", roomTail)
          .put("inputSha256", FileIntegrity.sha256(input))
          .put("status", "✓ Cleaned (" + count + "x)")
          .put("displayStem", AudioNames.stem(original.getString("name"), "Cleaned", now));
      // Atomic sidecar promotion updates one card only after its new audio is complete.
      FileIntegrity.write(new File(profiles.root(), id + ".json"), original.toString());
      try {
        FileIntegrity.write(journal, "Completed · recording updated. Original kept.");
      } catch (IOException ignored) {
      }
      return next;
    } catch (Exception | LinkageError e) {
      // Only our newly created copy is rolled back. Never delete or rename the source.
      output.delete();
      new File(output.getPath() + ".part").delete();
      // Existing profile sidecar and original recording are never deleted.
      FileIntegrity.write(journal, "Cleanup stopped. Original kept; tap Enhance to retry.");
      throw e;
    }
  }

  private static void enhanceLong(File input, File output, boolean roomTail, AtomicBoolean cancel,
      VoiceModelStore.Progress progress) throws IOException {
    final int rate = LongReference.RATE;
    int frames = LongReference.frames(input);
    File leveled = new File(output + ".input");
    File wet = new File(output + ".wet");
    try {
      LongReference.level(input, leveled, true, cancel);
      try (RandomAccessFile source = new RandomAccessFile(leveled, "r");
           RandomAccessFile dest = new RandomAccessFile(wet, "rw")) {
        dest.setLength(0);
        PcmWave.header(dest, 2L * frames, rate);
        byte[] bytes = new byte[2 * 10 * rate];
        for (int at = 0; at < frames; at += 10 * rate) {
          int count = Math.min(10 * rate, frames - at);
          // Give each block one second of context on either side for the filter and noise estimate.
          int begin = Math.max(0, at - rate), end = Math.min(frames, at + count + rate);
          float[] audio = LongReference.read(source, begin, end - begin);
          audio = OfflineDenoiser.process(audio, rate, cancel, ignored -> {});
          if (roomTail) audio = LateReverb.process(audio, cancel, ignored -> {});
          for (int i = 0; i < count; i++) {
            int v = Math.round(Math.max(-1f, Math.min(1f, audio[at - begin + i])) * 32767);
            bytes[2*i] = (byte)v;
            bytes[2*i+1] = (byte)(v >> 8);
          }
          dest.write(bytes, 0, 2 * count);
          progress.update("Enhancing recording · " + (100L * (at + count) / frames) + "%");
        }
      }
      leveled.delete();
      LongReference.level(wet, output, false, cancel);
    } finally {
      leveled.delete();
      wet.delete();
    }
  }

  private ReferenceEnhancement() {}
}
