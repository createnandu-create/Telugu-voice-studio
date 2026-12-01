package in.aitechapp.teluguoffline;

import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

public final class EnglishAudition {
  public static void main(String[] args) throws Exception {
    File models = new File(args[0]), output = new File(args[1]);
    AtomicBoolean cancel = new AtomicBoolean();
    String script = "Guess what! My smart speaker finally learned a joke. "
        + "Just kidding, it still laughs at its own punchline! On a serious note, keep a backup of your work.";
    var plan = NarrationDirector.planExact(script, NarrationDirector.Style.AUTO);
    var chunks = new ArrayList<File>();
    try (var engine = new SupertonicVoice(models, cancel)) {
      for (var segment : plan) {
        String input = SupertonicVoice.directedText(segment, true);
        float[] pcm = engine.render(input, segment.rate);
        double power = 0;
        for (float v : pcm) power += (double)v * v;
        if (!Double.isFinite(power) || power < pcm.length * 1e-8)
          throw new AssertionError("Invalid English audio for " + input);
        File chunk = new File(models, "test-" + chunks.size() + ".wav");
        PcmWave.write(chunk, pcm, SupertonicVoice.RATE);
        chunks.add(chunk);
        System.out.println(segment.emotion + " | " + input + " | " + pcm.length + " samples");
      }
    }
    File raw = new File(models, "english-raw.wav");
    PcmWave.mergeRaw(chunks, plan, raw, cancel);
    StudioMastering.process(raw, output, cancel, message -> {}, false);
  }
}
