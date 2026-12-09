package studio.guided.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/** Exercise the installed APK in airplane mode using synthetic speech instead of a real person's mic. */
public final class ReadingCheck extends Instrumentation {
    private static final String PREFIX = "in.aitechapp.teluguoffline.";

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context app = getTargetContext();
            ClassLoader loader = app.getClassLoader();
            File fixtures = new File(app.getFilesDir(), "guided-test-fixtures");
            Class<?> checkerType = loader.loadClass(PREFIX + "PronunciationCheck");
            Constructor<?> constructor = checkerType.getDeclaredConstructor(File.class, AtomicBoolean.class);
            constructor.setAccessible(true);
            Method recognize = checkerType.getDeclaredMethod("recognize", float[].class, int.class);
            recognize.setAccessible(true);
            Class<?> takesType = loader.loadClass(PREFIX + "GuidedTakes");
            Object takes = takesType.getConstructor(Context.class, String.class, String.class, int.class, String.class)
                    .newInstance(app, "Guided device fixture", "Custom", 3, "guided-test");
            Method consider = takesType.getMethod("consider", String.class, float[].class);
            Method read = loader.loadClass(PREFIX + "OpenVoiceEngine").getMethod("read", File.class);
            int[] order = {0, 2, 3, 1};
            boolean[] expected = {true, false, false, true};
            long acceptedSamples = 0;
            try (AutoCloseable checker = (AutoCloseable)constructor.newInstance(fixtures, new AtomicBoolean())) {
                for (int n = 0; n < order.length; n++) {
                    float[] pcm = (float[])read.invoke(null, new File(fixtures, "line-" + order[n] + ".wav"));
                    String heard = (String)recognize.invoke(checker, pcm, 24000);
                    boolean ok = (Boolean)consider.invoke(takes, heard, pcm);
                    result.putString("line_" + n, heard + " => " + ok);
                    if (ok != expected[n]) throw new AssertionError("Unexpected match for " + heard);
                    if (ok) acceptedSamples += pcm.length;
                }
            }
            takesType.getMethod("finish").invoke(takes);
            File saved = new File(app.getFilesDir(), "voice-profiles/guided-test-capture.wav");
            if (saved.length() != 44 + acceptedSamples * 2)
                throw new AssertionError("Saved capture length differs from accepted takes");
            result.putString("result", "Verified ordered lines and saved accepted frames only");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("failure", android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
