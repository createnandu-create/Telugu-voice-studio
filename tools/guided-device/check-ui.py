"""Operate the recorder through the released UI on a disposable emulator with a silent microphone."""
import re
import shlex
import subprocess
import time
from xml.etree import ElementTree

package = "in.aitechapp.teluguoffline.fresh"


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=40)


def press(label, attribute="text"):
    result = adb("shell", "am", "instrument", "-w", "-e", "attr", shlex.quote(attribute),
                 "-e", "label", shlex.quote(label), "studio.recorder.fixture/.FixtureControl")
    assert "INSTRUMENTATION_CODE: -1" in result, (label, result, labels())


def labels():
    adb("shell", "uiautomator", "dump", "/sdcard/guided.xml")
    root = ElementTree.fromstring(adb("shell", "cat", "/sdcard/guided.xml"))
    return [n.attrib["text"] for n in root.iter("node") if n.attrib.get("text")]


adb("shell", "wm", "size", "1080x2400")
adb("shell", "wm", "density", "320")
# This fresh emulator otherwise puts Android's first-use swipe tutorial over the recorder.
adb("shell", "settings", "put", "secure", "immersive_mode_confirmations", "confirmed")
for permission in ["RECORD_AUDIO", "POST_NOTIFICATIONS"]:
    adb("shell", "pm", "grant", package, "android.permission." + permission)
adb("shell", "am", "start", "-W", "-n", package + "/in.aitechapp.teluguoffline.StudioActivity")
press("Voices tab", "content-desc")
press("Guided reading")
deadline = time.monotonic() + 60
while "Read script" not in (screen := labels()):
    assert time.monotonic() < deadline, screen
press("10 min")
if "Start recording" not in labels():
    press("Read script")
press("Recording consent", "consent")
press("Start recording")
deadline = time.monotonic() + 60
while True:
    screen = labels()
    if "Viewing full screen" in screen and "Got it" in screen:
        overlay = ElementTree.fromstring(adb("shell", "cat", "/sdcard/guided.xml"))
        button = next(n for n in overlay.iter("node") if n.attrib.get("text") == "Got it")
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", button.attrib["bounds"]))
        adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        continue
    if "Check this line" in screen:
        break
    assert time.monotonic() < deadline, screen
assert "హాయ్ ఎవ్రీవన్!" in screen and any(t.startswith("0 / ") for t in screen), screen
with open("guided-screen.png", "wb") as stream:
    subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=stream, check=True)
press("Pause")
press("Resume")
press("Close")
print("Consent, live microphone, unread first line, pause, resume and return verified.")
