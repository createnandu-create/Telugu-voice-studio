package in.aitechapp.teluguoffline;

import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shorten only extended, extremely quiet gaps on an enhanced copy. Keep attack/release context. */
final class ReferencePauses {
  static void shorten(File file, AtomicBoolean cancel) throws IOException {
    long bytes = PcmWave.validate(file);
    int rate = PcmWave.sampleRate(file);
    byte[] frame = new byte[(rate / 100) * 2];
    File part = new File(file + ".pauses");
    try {
      try (RandomAccessFile in = new RandomAccessFile(file, "r");
           RandomAccessFile out = new RandomAccessFile(part, "rw")) {
        out.setLength(0);
        PcmWave.header(out, 0, rate);
        in.seek(44);
        long quietStart = -1;
        while (in.getFilePointer() < 44 + bytes) {
          if (cancel.get() || Thread.currentThread().isInterrupted())
            throw new java.util.concurrent.CancellationException();
          long at = in.getFilePointer();
          int n = (int)Math.min(frame.length, 44 + bytes - at);
          in.readFully(frame, 0, n);
          boolean quiet = true;
          for (int i = 0; i < n; i += 2) {
            int v = (short)((frame[i] & 255) | frame[i + 1] << 8);
            if (Math.abs(v) > 32) { quiet = false; break; }
          }
          if (quiet) {
            if (quietStart < 0) quietStart = at;
          } else {
            if (quietStart >= 0) copyGap(in, out, quietStart, at, rate);
            quietStart = -1;
            out.write(frame, 0, n);
          }
        }
        if (quietStart >= 0) copyGap(in, out, quietStart, 44 + bytes, rate);
        PcmWave.header(out, out.length() - 44, rate);
        out.getFD().sync();
      }
      PcmWave.validate(part);
      FileIntegrity.promote(part, file);
    } finally { part.delete(); }
  }

  private static void copyGap(RandomAccessFile in, RandomAccessFile out, long start,
      long end, int rate) throws IOException {
    long next = in.getFilePointer();
    int keep = rate / 2; // bytes of PCM16 per 250 ms
    if (end - start > 3L * rate) { // over 1.5 seconds below approximately -60 dBFS
      copy(in, out, start, keep);
      copy(in, out, end - keep, keep);
    } else copy(in, out, start, (int)(end - start));
    in.seek(next);
  }

  private static void copy(RandomAccessFile in, RandomAccessFile out, long start, int count)
      throws IOException {
    byte[] buffer = new byte[Math.min(8192, count)];
    in.seek(start);
    while (count > 0) {
      int n = Math.min(count, buffer.length);
      in.readFully(buffer, 0, n);
      out.write(buffer, 0, n);
      count -= n;
    }
  }
}
