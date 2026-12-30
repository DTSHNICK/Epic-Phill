"""Перевірка на емуляторі: файл, велика кнопка, віджет і керування YouTube Music (несправжнім)."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "ua.epicmoment"
PASSAGE = 16  # типовий уривок, секунди


def adb(*args, check=True):
    done = subprocess.run(["adb", *args], capture_output=True, text=True)
    if check and done.returncode:
        raise SystemExit(f"adb {args}: {done.stdout}{done.stderr}")
    return done.stdout


def shot(name):
    os.makedirs("shots", exist_ok=True)
    with open(f"shots/{name}.png", "wb") as out:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=out, check=True)


def find(pattern):
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    text = adb("exec-out", "cat", "/sdcard/ui.xml", check=False)
    try:
        nodes = ET.fromstring(text).iter("node")
    except ET.ParseError:
        return None
    for node in nodes:
        if re.search(pattern, node.get("text", "")) or re.search(pattern, node.get("content-desc", "")):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap(pattern, wait=20, required=True):
    until = time.time() + wait
    while time.time() < until:
        spot = find(pattern)
        if spot:
            adb("shell", "input", "tap", *map(str, spot))
            print("натиснуто:", pattern)
            return True
        time.sleep(1)
    if required:
        shot("not-found")
        raise SystemExit(f"не знайдено на екрані: {pattern}")
    return False


def playing():
    return "isForeground=true" in adb("shell", "dumpsys", "activity", "services", f"{APP}/.EpicService")


def expect_youtube(what, opens):
    """YouTube Music має перейти на 3:40 і стати на паузу в кінці уривка."""
    until = time.time() + PASSAGE + 25
    log = ""
    while time.time() < until and "pause" not in log:
        time.sleep(1)
        log = adb("logcat", "-d", "-s", "FakeMusic:I")
    shot(f"youtube-{what}")
    print(log)
    assert ("search" in log) == opens, f"{what}: YouTube Music {'не відкрився' if opens else 'відкрився даремно'}"
    assert re.findall(r"seek (\d+)", log) == ["220000"], f"{what}: перемотка не та"
    paused = int(re.search(r"pause (\d+)", log).group(1))
    assert 236_000 <= paused < 236_800, f"{what}: пауза на {paused}"
    time.sleep(1)
    assert not playing(), f"{what}: служба не завершилася"
    adb("logcat", "-c")


def expect_passage(what):
    """Уривок має почати грати і сам зупинитися приблизно через PASSAGE секунд."""
    began = time.time()
    while not playing():
        if time.time() - began > 8:
            shot("not-playing")
            raise SystemExit(f"{what}: уривок не заграв")
        time.sleep(0.2)
    began = time.time()
    time.sleep(1)
    players = adb("shell", "dumpsys", "audio")
    assert re.search(r"state:started", players), f"{what}: звук не йде"
    shot(f"playing-{what}")
    while playing():
        if time.time() - began > PASSAGE + 10:
            raise SystemExit(f"{what}: уривок не зупинився")
        time.sleep(0.2)
    took = time.time() - began
    print(f"{what}: грало {took:.1f} с")
    assert abs(took - PASSAGE) < 4, f"{what}: тривалість {took:.1f} с замість {PASSAGE}"


apk, with_youtube, song, fake = sys.argv[1:5]
adb("install", "-r", apk)
assert "SessionAccess" not in adb("shell", "dumpsys", "package", APP), "звичайний APK просить доступ до сповіщень"
adb("push", song, "/sdcard/Download/tone.mp3")
adb("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary", check=False)
adb("logcat", "-c")

adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
time.sleep(3)
shot("1-empty")
assert not find("^YouTube Music$"), "у звичайному APK видно YouTube Music"

tap("^Вибрати файл$")
time.sleep(4)
shot("2-picker")
if not tap("^tone", wait=10, required=False):
    tap("Show roots|roots")
    tap("^Downloads?$")
    tap("^tone")
time.sleep(4)
shot("3-ready")
if not find("^3:40,0$"):
    raise SystemExit("після вибору файла немає уривка з 3:40")

tap("^Зіграти епічний уривок$")
expect_passage("button")

adb("shell", "input", "swipe", "500", "1800", "500", "500")
time.sleep(1)
tap("^Почати тут$|^Початок тут$", required=False)
shot("4-tuning")
adb("shell", "input", "swipe", "500", "1800", "500", "200")
time.sleep(1)
tap("^Додати віджет на головний екран$")
time.sleep(3)
shot("5-pin")
tap("(?i)add to home screen|add automatically|^add$")
time.sleep(2)
adb("shell", "input", "keyevent", "HOME")
time.sleep(3)
shot("6-home")
tap("^Зіграти епічний уривок$")
expect_passage("widget")

tap("^Зіграти епічний уривок$")
time.sleep(3)
assert playing(), "віджет не запустив уривок удруге"
tap("^СТОП$")
time.sleep(2)
assert not playing(), "другий дотик не зупинив уривок"

# Збірка з YouTube Music стає поверх звичайної і зберігає пісню та віджет
adb("install", "-r", with_youtube)
YTM = "com.google.android.apps.youtube.music"
real = "package:" in adb("shell", "pm", "path", YTM, check=False)
print("YouTube Music:", "справжній" if real else "несправжній")
if not real:
    adb("install", "-r", fake)
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
time.sleep(2)
adb("shell", "input", "swipe", "500", "600", "500", "2200")
tap("^YouTube Music$")
time.sleep(1)
shot("7-youtube-access")
if not find("^Дати доступ$"):
    raise SystemExit("немає кнопки доступу")
adb("shell", "input", "keyevent", "HOME")
adb("shell", "cmd", "notification", "allow_listener", f"{APP}/{APP}.SessionAccess")
adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
time.sleep(2)
shot("8-youtube-ready")
adb("logcat", "-c")
if real:
    # Без облікового запису пісня може не заграти, тож тут лише дивимося, що відбувається
    tap("^Зіграти епічний уривок$")
    time.sleep(20)
    print(adb("shell", "dumpsys", "media_session"))
    print(adb("logcat", "-d", "-s", "ActivityTaskManager:I"))
else:
    tap("^Зіграти епічний уривок$")
    expect_youtube("button", opens=True)
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(2)
    tap("^Зіграти епічний уривок$")
    expect_youtube("widget", opens=False)

crashes = adb("logcat", "-d", "-b", "crash")
assert APP not in crashes, crashes
print("УСЕ ПРАЦЮЄ")
