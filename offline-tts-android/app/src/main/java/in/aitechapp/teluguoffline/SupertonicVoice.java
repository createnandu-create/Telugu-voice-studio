package in.aitechapp.teluguoffline;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Supertonic 3 English presets, using the four pinned CPU inference graphs. */
final class SupertonicVoice extends AlternativeVoice {
  static final int RATE = 44100;
  private static final int STEPS = 8;
  private final OrtSession duration, encoder, estimator, vocoder;
  private final IntBuffer index;
  private final float[] ttl = new float[50 * 256], dp = new float[8 * 16];

  SupertonicVoice(File dir, ModelCatalog.EnglishPreset preset, AtomicBoolean cancel) throws Exception {
    super(cancel);
    index = binary(dir, "unicode_indexer.bin").asIntBuffer();
    ByteBuffer styles = binary(dir, "voice.bin");
    for (long expected : new long[]{10, 50, 256, 10, 8, 16})
      if (styles.getLong() != expected) throw new IOException("Invalid Supertonic voice bank");
    FloatBuffer bank = styles.slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    // F1–F5 then M1–M5, with all text embeddings followed by all duration embeddings.
    bank.position(preset.bankIndex * ttl.length); bank.get(ttl);
    bank.position(10 * ttl.length + preset.bankIndex * dp.length); bank.get(dp);
    try {
      duration = graph(dir, "duration_predictor");
      encoder = graph(dir, "text_encoder");
      estimator = graph(dir, "vector_estimator");
      vocoder = graph(dir, "vocoder");
    } catch (Exception e) { close(); throw e; }
  }

  private static ByteBuffer binary(File dir, String name) throws IOException {
    return ByteBuffer.wrap(Files.readAllBytes(new File(dir, name).toPath())).order(ByteOrder.LITTLE_ENDIAN);
  }

  private OrtSession graph(File dir, String name) throws OrtException {
    return session(new File(dir, name + ".int8.onnx"), 4);
  }

  static String spokenText(String text) {
    return UsAdPronunciation.apply(text);
  }

  static String directedText(NarrationDirector.Segment s, boolean directed) {
    String text = spokenText(s.text);
    if (!directed || text.contains("<laugh>") || text.contains("<breath>") || text.contains("<sigh>")) return text;
    switch (s.emotion) {
      // Cue the acoustic model at the reveal and CTA; preserve questions and author-supplied cues.
      case WELCOME:
      case CALL_TO_ACTION:
        return text.endsWith(".") && !text.endsWith("...") ? text.substring(0, text.length() - 1) + "!" : text;
      case PLAYFUL: return text + " <laugh>";
      case EMPATHY: return "<sigh> " + text;
      default: return text;
    }
  }

  private long[] tokens(String text) throws IOException {
    String clean = Normalizer.normalize(text, Normalizer.Form.NFKD)
        .replace('’', '\'').replace('‘', '\'').replace('“', '"').replace('”', '"')
        .replace('—', ',').replace('–', '-').replaceAll("\\s+", " ").trim();
    if (clean.isEmpty()) throw new IOException("Enter an English sentence");
    if (!clean.matches("(?s).*[.!?,;:\"'>]$")) clean += ".";
    int[] chars = ("<en>" + clean + "</en>").codePoints().toArray();
    long[] ids = new long[chars.length];
    for (int i = 0; i < chars.length; i++) {
      int c = chars[i];
      if (Character.isLetter(c) && Character.UnicodeScript.of(c) != Character.UnicodeScript.LATIN)
        throw new IOException("Supertonic English needs an English script. Choose a Telugu voice for Telugu text.");
      if (c >= index.limit() || index.get(c) < 0)
        throw new IOException("Supertonic cannot read " + new String(Character.toChars(c)) + ". Spell out the symbol in English.");
      ids[i] = index.get(c);
    }
    return ids;
  }

  @Override float[] render(String text, float rate) throws Exception {
    OfflineDenoiser.check(cancel);
    long[] ids = tokens(text);
    float[] mask = new float[ids.length]; Arrays.fill(mask, 1f);
    try (OnnxTensor words = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), new long[]{1, ids.length});
         OnnxTensor textMask = floats(mask, 1, 1, ids.length);
         OnnxTensor styleDp = floats(dp, 1, 8, 16);
         OnnxTensor styleTtl = floats(ttl, 1, 50, 256);
         OrtSession.Result timing = duration.run(Map.of("text_ids", words, "text_mask", textMask, "style_dp", styleDp));
         OrtSession.Result encoding = encoder.run(Map.of("text_ids", words, "text_mask", textMask, "style_ttl", styleTtl))) {
      float seconds = array(timing.get(0))[0] / rate;
      if (!Float.isFinite(seconds) || seconds <= 0 || seconds > 60)
        throw new IOException("Unexpected English phrase duration. Split the phrase and retry.");
      int samples = Math.max(1, (int)(seconds * RATE));
      int frames = (samples + 3071) / 3072;
      float[] latent = new float[144 * frames], valid = new float[frames];
      Random noise = new Random(text.hashCode());
      for (int n = 0; n < latent.length; n++) latent[n] = (float)noise.nextGaussian();
      Arrays.fill(valid, 1f);
      try (OnnxTensor latentMask = floats(valid, 1, 1, frames);
           OnnxTensor steps = floats(new float[]{STEPS}, 1)) {
        for (int n = 0; n < STEPS; n++) {
          OfflineDenoiser.check(cancel);
          try (OnnxTensor x = floats(latent, 1, 144, frames);
               OnnxTensor step = floats(new float[]{n}, 1);
               OrtSession.Result next = estimator.run(Map.of("noisy_latent", x, "text_emb", (OnnxTensor)encoding.get(0),
                   "style_ttl", styleTtl, "latent_mask", latentMask, "text_mask", textMask,
                   "current_step", step, "total_step", steps))) {
            latent = array(next.get(0));
          }
        }
      }
      OfflineDenoiser.check(cancel);
      try (OnnxTensor x = floats(latent, 1, 144, frames);
           OrtSession.Result result = vocoder.run(Map.of("latent", x))) {
        float[] pcm = array(result.get(0));
        if (pcm.length < samples) throw new IOException("English vocoder returned incomplete audio");
        return Arrays.copyOf(pcm, samples);
      }
    }
  }
}
