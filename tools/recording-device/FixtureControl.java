package studio.recorder.fixture;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Rect;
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

    private AccessibilityNodeInfo consentLabel(AccessibilityNodeInfo node) {
        if (node == null) return null;
        if ("This is my voice, or I have the speaker's permission.".contentEquals(
                node.getText() == null ? "" : node.getText())) return node;
        for (int n = 0; n < node.getChildCount(); n++) {
            AccessibilityNodeInfo found = consentLabel(node.getChild(n));
            if (found != null) return found;
        }
        return null;
    }

    private boolean checkOnRow(AccessibilityNodeInfo node, Rect label) {
        if (node == null) return false;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (node.isEnabled() && node.isClickable() && node.isCheckable() &&
                bounds.contains(bounds.centerX(), label.centerY()) && bounds.right <= label.left) {
            return node.isChecked() || node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        for (int n = 0; n < node.getChildCount(); n++) {
            if (checkOnRow(node.getChild(n), label)) return true;
        }
        return false;
    }

    private boolean activate(AccessibilityNodeInfo root) {
        if (!"consent".equals(args.getString("attr"))) return click(root);
        AccessibilityNodeInfo label = consentLabel(root);
        if (label == null) return false;
        Rect bounds = new Rect();
        label.getBoundsInScreen(bounds);
        return checkOnRow(root, bounds);
    }

    @Override public void onStart() {
        long end = SystemClock.elapsedRealtime() + 20000;
        do {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            if (root != null && "in.aitechapp.teluguoffline.fresh".contentEquals(root.getPackageName()) && activate(root)) {
                finish(Activity.RESULT_OK, new Bundle());
                return;
            }
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < end);
        finish(Activity.RESULT_CANCELED, new Bundle());
    }
}
