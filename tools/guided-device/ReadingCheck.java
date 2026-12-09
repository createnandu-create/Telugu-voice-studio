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
            // Stage the exact verified pack for the separate UI/microphone smoke test.
            String rev = "78f9e2ce6fc3a508e4d68a67146579adfd7add42";
            File pack = new File(app.getFilesDir(), "neural-v1/indic-check-" + rev.substring(0, 12));
            if (!pack.mkdirs() && !pack.isDirectory()) throw new AssertionError("Pack folder");
            Method verify = loader.loadClass(PREFIX + "InstallReceipt").getMethod("verify",
                    File.class, File.class, String.class, String.class);
            String[][] assets = {{"indicconformer_int8.onnx", "cb60980a93a6ed8fdcd875a4be1dfa5fd050eee95a6db94bfd461feb45cabdfc"},
                    {"vocab.json", "69fb197067f139f7961e70fed986274f366c7d1c26f777aada635f6237b75d43"}};
            for (String[] asset : assets) {
                File dest = new File(pack, asset[0]);
                java.nio.file.Files.copy(new File(fixtures, asset[0]).toPath(), dest.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                if (!(Boolean)verify.invoke(null, dest, new File(pack, asset[0] + ".receipt"), asset[1], rev))
                    throw new AssertionError("Speech model checksum");
            }
            result.putString("result", "Verified ordered lines and saved accepted frames only");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("failure", android.util.Log.getStackTraceString(e));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
