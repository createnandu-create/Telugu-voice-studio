package in.aitechapp.teluguoffline;

import static org.junit.Assert.*;

import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Lifecycle/state test with a shadow recorder; does not certify real microphone audio. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RecordingServiceTest {
  @Test(timeout = 120000)
  public void twentyMinutePcmStreamStopsAndPublishesOneCompleteProfile() throws Exception {
    VoiceRecordingService service = Robolectric.buildService(VoiceRecordingService.class).create().get();
    org.robolectric.Shadows.shadowOf(service.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    org.robolectric.shadows.ShadowAudioRecord.setSource(new org.robolectric.shadows.ShadowAudioRecord.AudioRecordSource() {
      public int readInByteArray(byte[] data, int offset, int size, boolean blocking) {
        return size; // Deliver synthetic PCM without waiting for a physical microphone.
      }
    });
    VoiceProfiles library = new VoiceProfiles(service);
    try {
      service.onStartCommand(new Intent().setAction("start").putExtra("minutes", 20)
          .putExtra("name", "Twenty minute fixture"), 0, 1);
      assertTrue(VoiceRecordingService.status, VoiceRecordingService.active);
      long deadline = System.nanoTime() + 100_000_000_000L;
      while (VoiceRecordingService.active && System.nanoTime() < deadline) {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        Thread.sleep(25);
      }
      assertFalse(VoiceRecordingService.status, VoiceRecordingService.active);
      String id = VoiceRecordingService.profileId;
      assertEquals(1200000, VoiceRecordingService.elapsedMs);
      assertEquals(1200000, library.get(id).getLong("durationMs"));
      assertEquals(57600000L, PcmWave.validate(library.audio(id)));
      assertTrue(new java.io.File(library.root(), id + "-capture.wav").isFile());
      library.delete(id);
    } finally {
      service.onDestroy();
      org.robolectric.shadows.ShadowAudioRecord.clearSource();
    }
  }

  @Test
  public void deniedMicrophoneDoesNotStartOrLoseActionableError() {
    VoiceRecordingService service =
        Robolectric.buildService(VoiceRecordingService.class).create().get();
    org.robolectric.Shadows.shadowOf(service.getApplication())
        .denyPermissions(android.Manifest.permission.RECORD_AUDIO);
    service.onStartCommand(new Intent().setAction("start"), 0, 1);
    assertFalse(VoiceRecordingService.active);
    assertTrue(VoiceRecordingService.status.contains("Allow microphone access"));
    service.onDestroy();
  }

  @Test
  public void repeatedPauseResumeCommandsDoNotEndRecording() throws Exception {
    VoiceRecordingService service =
        Robolectric.buildService(VoiceRecordingService.class).create().get();
    org.robolectric.Shadows.shadowOf((android.app.Application) service.getApplication())
        .grantPermissions(android.Manifest.permission.RECORD_AUDIO);
    try {
      service.onStartCommand(
          new Intent()
              .setAction("start")
              .putExtra("minutes", 20)
              .putExtra("name", "Lifecycle fixture")
              .putExtra("label", "Custom"),
          0,
          1);
      assertTrue(VoiceRecordingService.status, VoiceRecordingService.active);
      assertEquals(1200000L, VoiceRecordingService.clock.limitMs());
      service.onStartCommand(new Intent().setAction("pause"), 0, 2);
      service.onStartCommand(new Intent().setAction("pause"), 0, 3);
      assertTrue(VoiceRecordingService.active);
      assertEquals(RecordingClock.State.PAUSED, VoiceRecordingService.clock.state());
      service.onStartCommand(new Intent().setAction("resume"), 0, 4);
      service.onStartCommand(new Intent().setAction("resume"), 0, 5);
      assertTrue(VoiceRecordingService.active);
      assertEquals(RecordingClock.State.RECORDING, VoiceRecordingService.clock.state());
    } finally {
      service.onDestroy();
    }
    long deadline = System.nanoTime() + 6_000_000_000L;
    while (VoiceRecordingService.active && System.nanoTime() < deadline) Thread.sleep(10);
    assertFalse(VoiceRecordingService.status, VoiceRecordingService.active);
    assertEquals(RecordingClock.State.STOPPED, VoiceRecordingService.clock.state());
  }
}
