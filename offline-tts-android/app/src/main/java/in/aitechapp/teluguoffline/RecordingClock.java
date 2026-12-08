package in.aitechapp.teluguoffline;

/** Monotonic active-recording clock; navigation and wall-clock changes have no effect. */
public final class RecordingClock {
  public enum State {
    IDLE,
    RECORDING,
    PAUSED,
    STOPPED
  }

  public static final int DEFAULT_MINUTES = 3;
  public static final int MAX_MINUTES = 20;

  public static int minutes(int requested) {
    switch (requested) {
      case 3: case 10: case 15: case MAX_MINUTES: return requested;
      default: return DEFAULT_MINUTES;
    }
  }

  private long limitMs = DEFAULT_MINUTES * 60000L;
  public synchronized long limitMs() { return limitMs; }

  private State state = State.IDLE;
  private long accumulated, start;

  public synchronized void start(long now, int minutes) {
    if (state == State.RECORDING || state == State.PAUSED)
      throw new IllegalStateException("Recording already active.");
    limitMs = minutes(minutes) * 60000L;
    accumulated = 0;
    start = now;
    state = State.RECORDING;
  }

  public synchronized void pause(long now) {
    if (state != State.RECORDING) throw new IllegalStateException("Not recording.");
    accumulated = elapsed(now);
    state = State.PAUSED;
  }

  public synchronized void resume(long now) {
    if (state != State.PAUSED) throw new IllegalStateException("Not paused.");
    start = now;
    state = State.RECORDING;
  }

  public synchronized long elapsed(long now) {
    return Math.min(limitMs, accumulated + (state == State.RECORDING ? Math.max(0, now - start) : 0));
  }

  public synchronized void stop(long now) {
    accumulated = elapsed(now);
    state = State.STOPPED;
  }

  public synchronized State state() {
    return state;
  }

  public synchronized boolean limit(long now) {
    return elapsed(now) >= limitMs;
  }
}
