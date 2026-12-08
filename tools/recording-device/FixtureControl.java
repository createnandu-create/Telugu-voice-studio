package studio.recorder.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

/** Only installed on the disposable test emulator. Operates the released app via accessibility. */
public final class FixtureControl extends Instrumentation {
    private Bundle args;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        args = arguments;
        start();
    }

    private boolean click(AccessibilityNodeInfo node) {
        if (node == null) return false;
        CharSequence value;
        switch (args.getString("attr", "text")) {
            case "class": value = node.getClassName(); break;
            case "content-desc": value = node.getContentDescription(); break;
            default: value = node.getText();
        }
        if (args.getString("label").contentEquals(value == null ? "" : value)) {
            AccessibilityNodeInfo target = node;
            while (target != null && !target.isClickable()) target = target.getParent();
            if (target != null && target.isEnabled() &&
                target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        }
        for (int n = 0; n < node.getChildCount(); n++) {
            if (click(node.getChild(n))) return true;
        }
        return false;
    }

    @Override public void onStart() {
        long end = SystemClock.elapsedRealtime() + 20000;
        do {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            if (root != null && "in.aitechapp.teluguoffline.fresh".contentEquals(root.getPackageName()) && click(root)) {
                finish(Activity.RESULT_OK, new Bundle());
                return;
            }
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < end);
        finish(Activity.RESULT_CANCELED, new Bundle());
    }
}
