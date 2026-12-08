package in.aitechapp.teluguoffline;

import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;

/** The full take is larger than the test JVM heap. Only the last 15 seconds contain a tone. */
public final class LongRecordingTest {
  public static void main(String[] args) throws Exception {
    File dir = Files.createTempDirectory("long-microphone").toFile();
    File input = new File(dir, "original.wav"), saved = new File(dir, "saved.wav");
    int rate = LongReference.RATE, frames = 1200 * rate;
    try {
      try (RandomAccessFile file = new RandomAccessFile(input, "rw")) {
        PcmWave.header(file, 2L * frames, rate);
        file.seek(44L + 2L * (frames - 15 * rate));
        byte[] tone = new byte[rate * 2];
        for (int i = 0; i < rate; i++) {
          int v = (int)(1000 * Math.sin(2 * Math.PI * 200 * i / rate));
          tone[2*i] = (byte)v;
          tone[2*i+1] = (byte)(v >> 8);
        }
        for (int i = 0; i < 15; i++) file.write(tone);
      }
      String original = FileIntegrity.sha256(input);
      if (RecordingCleanup.save(input, saved) != 1200000 || PcmWave.validate(saved) != 57600000)
        throw new AssertionError("Incomplete 20-minute recording");
      try (RandomAccessFile file = new RandomAccessFile(saved, "r")) {
        int start = LongReference.excerptStart(file, frames, new AtomicBoolean());
        if (start != 1185 * rate) throw new AssertionError("Missed speech at " + start);
        float[] excerpt = LongReference.read(file, start, rate * 15);
        if (Math.abs(ReferenceLevel.loudness(excerpt) + 16) > .5)
          throw new AssertionError("Unexpected excerpt level");
      }
      if (!FileIntegrity.sha256(input).equals(original)) throw new AssertionError("Original changed");
      System.out.println("PASS: 20:00 saved (57,600,000 PCM bytes), speech selected at 19:45, original intact.");
    } finally {
      saved.delete(); input.delete(); dir.delete();
    }
  }
}
