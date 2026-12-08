"""Capture the selected 20-minute limit through the UI on a disposable Android emulator."""
import json
import re
import subprocess
import time
from xml.etree import ElementTree

PACKAGE = "in.aitechapp.teluguoffline.fresh"


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=30, text=True).strip()


def press(label, attr="text"):
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
        try:
            root = ElementTree.fromstring(adb("exec-out", "cat", "/sdcard/window.xml"))
        except ElementTree.ParseError:
            time.sleep(1)
            continue
        for node in root.iter("node"):
            if node.get(attr) == label and node.get("enabled") == "true":
                left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                adb("shell", "input", "tap", str((left + right)//2), str((top + bottom)//2))
                return
        time.sleep(1)
    raise RuntimeError("Missing recording control: " + label)


def private(*args):
    return adb("shell", "run-as", PACKAGE, *args)


if adb("shell", "getprop", "ro.kernel.qemu") != "1":
    raise RuntimeError("Requires a disposable emulator")
adb("shell", "wm", "size", "1080x2400")
adb("shell", "wm", "density", "320")
for permission in ["RECORD_AUDIO", "POST_NOTIFICATIONS"]:
    adb("shell", "pm", "grant", PACKAGE, "android.permission." + permission)
adb("shell", "am", "start", "-W", "-n", PACKAGE + "/in.aitechapp.teluguoffline.StudioActivity")
press("Voices tab", "content-desc")
press("20 min")
press("New voice recording")
press("android.widget.CheckBox", "class")
press("Start recording")
folder = "files/voice-profiles/"
for _ in range(30):
    if "pending-recording.json" in private("ls", folder).splitlines():
        break
    time.sleep(1)
pending = json.loads(private("cat", folder + "pending-recording.json"))
capture = folder + pending["id"] + "-capture.wav"
press("Pause")
time.sleep(1)
paused = int(private("stat", "-c", "%s", capture))
time.sleep(3)
assert int(private("stat", "-c", "%s", capture)) == paused
press("Resume")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
previous = paused
deadline = time.monotonic() + 25*60
while time.monotonic() < deadline:
    size = int(private("stat", "-c", "%s", capture))
    if size >= 57600044:
        break
    time.sleep(40)
    size = int(private("stat", "-c", "%s", capture))
    if size <= previous:
        raise RuntimeError("Capture stopped growing after %d bytes" % size)
    previous = size
    print("Captured seconds:", (size-44)//48000, flush=True)
else:
    raise RuntimeError("Capture did not finish")
profile = pending["id"] + ".json"
for _ in range(60):
    if profile in private("ls", folder).splitlines():
        break
    time.sleep(2)
sidecar = json.loads(private("cat", folder + profile))
assert sidecar["durationMs"] == 1200000 and not sidecar["interrupted"], sidecar
for wave in [capture, folder + pending["id"] + ".wav"]:
    assert int(private("stat", "-c", "%s", wave)) == 57600044
print("20:00 recorded, paused/resumed, screen off, auto-saved full original and reference.", flush=True)
