package in.aitechapp.teluguoffline;

import java.io.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Disk-backed operations for the recorder's 24 kHz mono PCM16 WAVs. */
final class LongReference {
  static final int RATE = 24000;
  static final int MAX_FRAMES = RATE * 60 * RecordingClock.MAX_MINUTES;

  static boolean needed(File source) throws IOException {
    return source.getName().endsWith(".wav") && source.length() > 44L + PcmWave.sampleRate(source) * 2L * 61;
  }

  static int frames(File wav) throws IOException {
    long frames = PcmWave.validate(wav) / 2;
    if (PcmWave.sampleRate(wav) != RATE || frames > MAX_FRAMES)
      throw new IOException("Expected up to 20 minutes of 24 kHz mono recording.");
    return (int)frames;
  }

  private static void check(AtomicBoolean cancel) {
    if (cancel.get() || Thread.currentThread().isInterrupted()) throw new CancellationException();
  }

  private static int pcm(byte[] bytes, int i) {
    return (bytes[2*i] & 255) | (bytes[2*i+1] << 8);
  }

  static float[] read(RandomAccessFile input, int start, int count) throws IOException {
    input.seek(44L + start * 2L);
    byte[] bytes = new byte[count * 2];
    input.readFully(bytes);
    float[] samples = new float[count];
    for (int i = 0; i < count; i++) samples[i] = pcm(bytes, i) / 32768f;
    return samples;
  }

  /** Scan the whole take in 10 ms frames. Prefer sustained speech over isolated loud peaks. */
  static int excerptStart(RandomAccessFile input, int frames, AtomicBoolean cancel) throws IOException {
    final int hop = RATE / 100, window = 15 * RATE / hop;
    double[] ring = new double[window];
    byte[] bytes = new byte[hop*2];
    double score = 0, best = -1;
    int bestStart = 0;
    input.seek(44);
    for (int i = 0; i < frames / hop; i++) {
      check(cancel);
      input.readFully(bytes);
      double power = 0;
      for (int j = 0; j < hop; j++) {
        double x = pcm(bytes, j) / 32768.0;
        power += x*x;
      }
      // Cap a frame's contribution at -18 dBFS so a short bump cannot dominate the window.
      double weight = Math.min(.126, Math.sqrt(power / hop));
      int slot = i % window;
      score += weight - ring[slot];
      ring[slot] = weight;
      if (i >= window-1 && score > best) {
        best = score;
        bestStart = (i+1-window)*hop;
      }
    }
    return bestStart;
  }

  /** Two streamed passes use one gain for the entire take, retaining silence and headroom. */
  static void level(File source, File dest, boolean capture, AtomicBoolean cancel) throws IOException {
    int count = frames(source);
    StudioMastering.Meter meter = new StudioMastering.Meter(RATE, 1);
    double peak = 0, gain = 1;
    File part = new File(dest.getPath() + ".part");
    try {
      try (RandomAccessFile input = new RandomAccessFile(source, "r");
           RandomAccessFile out = new RandomAccessFile(part, "rw")) {
        out.setLength(0);
        PcmWave.header(out, 2L*count, RATE);
        double w = 2*Math.PI*80/RATE, c = Math.cos(w), a = Math.sin(w)/Math.sqrt(2);
        byte[] bytes = new byte[16384];
        for (int pass = 0; pass < 2; pass++) {
          StudioMastering.Biquad highpass = new StudioMastering.Biquad((1+c)/2, -(1+c), (1+c)/2, 1+a, -2*c, 1-a);
          WarmthEq.Biquad shelf = new WarmthEq.Biquad(RATE, 3500, 2.5, true);
          input.seek(44);
          for (int at = 0; at < count;) {
            check(cancel);
            int n = Math.min(bytes.length/2, count-at);
            input.readFully(bytes, 0, n*2);
            for (int j = 0; j < n; j++) {
              double sample = pcm(bytes, j) / 32768.0;
              sample = capture ? highpass.next(sample) : shelf.filter(sample);
              if (pass == 0) {
                peak = Math.max(peak, Math.abs(sample));
                meter.add(sample);
              } else {
                int v = (int)Math.round(Math.max(-1, Math.min(1, sample*gain))*32767);
                bytes[j*2] = (byte)v;
                bytes[j*2+1] = (byte)(v >> 8);
              }
            }
            if (pass == 1) out.write(bytes, 0, n*2);
            at += n;
          }
          if (pass == 0 && peak >= .0005) {
            double measured = meter.result();
            if (Double.isFinite(measured))
              gain = Math.min(Math.pow(10, (-16-measured)/20), Math.pow(10, -1.5/20)/peak);
          }
        }
        out.getFD().sync();
      }
      check(cancel);
      FileIntegrity.promote(part, dest);
    } finally {
      part.delete();
    }
  }

  private LongReference() {}
}
