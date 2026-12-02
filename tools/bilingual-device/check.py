"""Exercise the released APK on a disposable adb emulator, including a cold offline translation."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "in.aitechapp.teluguoffline.fresh"


def adb(*args, data=None):
    return subprocess.check_output(["adb", *args], input=data, timeout=30).decode()


def screen():
    for _ in range(8):
        adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
        try:
            return ET.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
        except ET.ParseError:
            time.sleep(1)
    raise RuntimeError("Android accessibility window unavailable")


def tap(label, timeout=90):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        root = screen()
        for node in root.iter("node"):
            if node.get("text") == label and node.get("enabled") == "true":
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
                return
        time.sleep(1)
    raise RuntimeError("Missing control: " + label + " " + str([n.get("text") for n in root.iter("node")]))


def translate(script, expected):
    adb("shell", "am", "force-stop", PACKAGE)
    prefs = ET.Element("map")
    ET.SubElement(prefs, "string", name="script").text = script
    ET.SubElement(prefs, "int", name="voice", value="14")
    adb("shell", "run-as", PACKAGE, "mkdir", "-p", "shared_prefs")
    adb("shell", "run-as", PACKAGE, "sh", "-c",
        "'cat > shared_prefs/StudioActivity.xml'", data=ET.tostring(prefs, encoding="utf-8"))
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/in.aitechapp.teluguoffline.StudioActivity")
    tap("Narrate in Telugu or US English")
    tap("Translate with Google")
    deadline = time.monotonic() + 240
    while time.monotonic() < deadline:
        root = screen()
        if not any(n.get("package") == PACKAGE for n in root.iter("node")):
            print(adb("logcat", "-b", "crash", "-d"), flush=True)
            print(adb("logcat", "-d", "-s", "MlKit:*", "MLKit:*", "ActivityManager:I")[-5000:], flush=True)
            raise RuntimeError("App left the foreground during translation")
        for node in root.iter("node"):
            value = node.get("text", "")
            if node.get("class") == "android.widget.EditText" and expected in value.lower():
                print(script, "→", value, flush=True)
                return
            if "could not finish" in value:
                raise RuntimeError(value)
        time.sleep(1)
    raise RuntimeError("No English draft: " + str([n.get("text") for n in root.iter("node")]))


if adb("shell", "getprop", "ro.kernel.qemu").strip() != "1":
    raise SystemExit("This check requires a disposable emulator.")
adb("shell", "wm", "size", "1080x2400")
adb("shell", "wm", "density", "320")
translate("నా చేతిలో ఒక ఫోన్ ఉంది.", "phone")
adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
if adb("shell", "settings", "get", "global", "airplane_mode_on").strip() != "1":
    raise RuntimeError("Airplane mode did not engage")
adb("shell", "svc", "wifi", "disable")
adb("shell", "svc", "data", "disable")
translate("ఇది మంచి పుస్తకం.", "book")
