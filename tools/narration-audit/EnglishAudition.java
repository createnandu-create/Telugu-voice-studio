package in.aitechapp.teluguoffline;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public final class EnglishAudition {
  public static void main(String[] args) throws Exception {
    File models = new File(args[0]), out = new File(args[1]);
    AtomicBoolean cancel = new AtomicBoolean();
    String script = "No laptop. No PC. Just your phone. Meet Voice Studio. "
        + "Turn your next idea into a story. Ready to record? Try it today.";
    var plan = EnglishPromo.phrases(EnglishPromo.plan(script, true), true);
    File male = new File(out, "English-Presenter.wav"), female = new File(out, "English-Presenter-Female.wav");
    for (var voice : ModelCatalog.VOICES) {
      if (!voice.english()) continue;
      var chunks = new ArrayList<File>();
      try (var engine = new SupertonicVoice(models, voice.englishPreset(), cancel)) {
        for (var segment : plan) {
          String input = SupertonicVoice.directedText(segment, true);
          float[] pcm = engine.render(input, segment.rate);
          double power = 0;
          for (float v : pcm) power += (double)v * v;
          if (!Double.isFinite(power) || power < pcm.length * 1e-8)
            throw new AssertionError("Invalid " + voice.name + " audio for " + input);
          File chunk = new File(models, voice.id + "-" + chunks.size() + ".wav");
          PcmWave.write(chunk, pcm, SupertonicVoice.RATE);
          chunks.add(chunk);
          System.out.println(voice.name + " | " + input + " | " + pcm.length + " samples");
        }
      }
      File raw = new File(models, voice.id + "-raw.wav");
      PcmWave.mergeRaw(chunks, plan, raw, cancel);
      StudioMastering.process(raw, voice.englishPreset() == ModelCatalog.EnglishPreset.M1 ? male : female,
          cancel, message -> {}, false);
    }
    if (Arrays.equals(java.nio.file.Files.readAllBytes(male.toPath()), java.nio.file.Files.readAllBytes(female.toPath())))
      throw new AssertionError("English presenter tracks are identical");
  }
}
