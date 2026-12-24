"""Walks through the installed app on an emulator the way a person does, checks what each screen says, and keeps pictures of them.
   walk.py <out dir>   (scripts/walk.sh runs it on the machine that built the app)"""
import datetime as dt, re, subprocess, sys, time, xml.etree.ElementTree as ET

OUT = sys.argv[1]
APP = "com.menocost.app"


def adb(*args, binary=False, wait=60):
    out = subprocess.run(["adb", *args], capture_output=True, timeout=wait).stdout
    return out if binary else out.decode(errors="replace")


def tree():
    for _ in range(6):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml")).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    sys.exit("the screen could not be read")


def box(n): return [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]


def nodes(): return [(words, box(n)) for n in tree() for words in {n.get("text"), n.get("content-desc")} - {"", None}]


def hits(words, seen):
    return [b for w, b in seen if (words.search(w) if isinstance(words, re.Pattern) else w == words) and b[3] > b[1]]


def find(words, seconds=15, last=False):
    until = time.time() + seconds
    while True:
        seen = nodes()
        found = hits(words, seen)
        if found:
            return found[-1 if last else 0]
        if time.time() > until:
            shot("missing")
            sys.exit(f"not on the screen: {words}\n" + "\n".join(w for w, _ in seen))
        time.sleep(0.6)


def gone(words):
    assert not hits(words, nodes()), f"still on the screen: {words}"


def tap(words, times=1, **how):
    box = find(words, **how)
    for _ in range(times):
        adb("shell", "input", "tap", str((box[0] + box[2]) // 2), str((box[1] + box[3]) // 2))
        time.sleep(0.4)
    time.sleep(0.8)
    print("tapped", words if isinstance(words, str) else words.pattern)


def shot(name):
    time.sleep(1)
    open(f"{OUT}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    print("picture", name)


def size():
    return map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])


def scroll(up=False):
    w, h = size()
    a, b = int(h * 0.7), int(h * 0.35)
    if up: a, b = b, a
    adb("shell", "input", "swipe", str(w // 2), str(a), str(w // 2), str(b), "400")
    time.sleep(1)


def scroll_to(words):
    """Until it stands clear of the bar at the foot."""
    _, h = size()
    for _ in range(12):
        found = hits(words, nodes())
        if found and found[0][3] < h * 0.86:
            return
        scroll()
    find(words, 1)


def to_top():
    for _ in range(5): scroll(up=True)


def type_in(which, words):
    """Into the page's first (0) or last (-1) field."""
    b = [box(n) for n in tree() if n.get("class") == "android.widget.EditText"][which]
    adb("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(1.5)
    adb("shell", "input", "text", words.replace(" ", "%s"))
    time.sleep(1)
    # The keyboard covers half of the page.
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"): back()


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(1)


def start(first):
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    find(first, 40)


def notes():
    return adb("shell", "dumpsys", "notification", "--noredact")


demo = ["shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command"]
adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
def quiet_bar():
    adb(*demo, "enter")
    adb(*demo, "clock", "-e", "hhmm", "0941")
    adb(*demo, "battery", "-e", "level", "100", "-e", "plugged", "false")
    adb(*demo, "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "fully", "true")
    adb(*demo, "notifications", "-e", "visible", "false")


quiet_bar()
adb("logcat", "-c")
MODE = sys.argv[2] if len(sys.argv) > 2 else "flow"

if MODE == "flow":
    # A first medicine, its reminder, a change of patch, a day's symptoms, the refill price, the report.
    start("Your patch days, symptoms and refills in one place")
    shot("welcome")
    tap("Add my first medicine")
    type_in(0, "vivelle")
    gone("Climara")
    tap("Vivelle-Dot")
    find("Choose")
    tap("Save")
    find("Choose")  # no strength, no medicine
    tap("Strength")
    tap("0.05 mg")
    scroll_to("Count what I have left")
    tap("Count what I have left")
    find("Patches left")
    scroll_to("Price")
    type_in(-1, "95")
    find("For how many days")
    shot("edit")
    tap("Save")
    tap(re.compile("^Allow$"))
    find("Next spot")
    shot("first-today")
    tap("Changed")
    find(re.compile("^Changed at .*lower belly, left"))
    tap("Undo")
    find("Next spot")
    tap("Next spot")
    tap("Upper buttock, left")
    tap("Changed")
    find(re.compile("upper buttock, left$"))
    tap("Vivelle-Dot 0.05 mg", last=True)
    find("Left")
    find("7 patches")
    find("What the labels say")
    shot("medicine")
    scroll_to("From the patches' FDA labels. See the sources")
    tap("From the patches' FDA labels. See the sources")
    find("dailymed.nlm.nih.gov")
    shot("sources")
    back(); back()

    tap("Symptoms")
    tap("One more: Moderate", times=3)
    tap("One more: Night sweats", times=2)
    shot("log")
    scroll_to("Poor sleep: moderate")
    tap("Poor sleep: moderate")
    scroll_to("Heavy")
    tap("Heavy")
    find(re.compile("^Very heavy bleeding"))
    shot("log-rest")
    to_top()
    tap("History")
    scroll_to("Days with each symptom")
    tap("Today", last=True)
    find("3 hot flashes, 2 night sweats, poor sleep")

    tap("Refills")
    find(re.compile(r"^In stock|^Out of stock"), 40)
    find(re.compile("at Mark Cuban Cost Plus Drugs, plus"))
    find(re.compile("less than you pay for 30 days|already pay about"))
    shot("first-refills")
    tap("I got a refill")
    tap("Add to what I have")
    find(re.compile(r"^15 patches left"))
    scroll_to("Compare all prices")
    adb("logcat", "-c")
    tap("Compare all prices")
    time.sleep(3)
    opened = re.findall(r"START u0 .*?dat=(\S+)", adb("logcat", "-d", "ActivityTaskManager:I", "*:S"))
    print("opened", opened)
    assert any("menocost.com" in o for o in opened), "the prices opened nothing"
    adb("shell", "am", "force-stop", "com.android.chrome")
    start("Compare all prices")

    tap("More")
    tap("Report for my visit")
    find("Page 1 of the report")
    shot("first-report")
    tap("Share or print")
    time.sleep(2)
    back(); back()
    tap("Private wording")
    scroll_to("Privacy policy")
    shot("more")

    # The next patch day: an alarm is set for its hour, the reminder that comes names nothing, and Done on it is kept.
    tap("Today")
    tap("Undo")
    find("Next spot")
    adb("shell", "input", "keyevent", "HOME")
    day = adb("shell", "date", "+%Y-%m-%d").strip()
    adb("root"); time.sleep(3); adb("wait-for-device")
    adb("shell", "settings", "put", "global", "auto_time", "0")
    due = dt.date.fromisoformat(day) + dt.timedelta(days=3)
    def clock(hour, minute, second): print("clock", adb("shell", "date", f"{due:%m%d}{hour:02}{minute:02}{due:%Y}.{second:02}").strip()); time.sleep(5)
    clock(8, 57, 0)
    set_for = [l.strip() for l in adb("shell", "dumpsys", "alarm").splitlines() if "origWhen=" in l]
    assert any(f"origWhen={due} 09:00:00" in l for l in set_for), "the alarm is not set for nine:\n" + "\n".join(set_for[:20])
    clock(9, 0, 20)
    adb(*demo, "exit")
    adb("shell", "cmd", "statusbar", "expand-notifications")
    find("Open to see what is due.", 20)
    gone(re.compile("Vivelle|patch"))
    shot("reminder")
    if not hits("Done", nodes()): tap(re.compile("^Expand"))
    tap("Done")
    adb("shell", "cmd", "statusbar", "collapse")
    start(re.compile("^Changed at"))
    print("the reminder rang and Done was kept")

    # The lock: her records open with the phone's own PIN and nothing else.
    adb("shell", "locksettings", "set-pin", "1234")
    tap("More")
    tap("Lock with the phone's screen lock")
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(2)
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    time.sleep(3)
    gone("Report for my visit")
    find(re.compile("PIN|Open your records"))
    back(); time.sleep(1)
    find("Unlock")
    gone("Report for my visit")
    tap("Unlock")
    find(re.compile("PIN|Open your records"))
    adb("shell", "input", "text", "1234")
    adb("shell", "input", "keyevent", "ENTER")
    find("Report for my visit")
    adb("shell", "locksettings", "clear", "--old", "1234")
    print("the lock held until the PIN")
    quiet_bar()

if MODE == "screens":
    # Ten weeks of a made-up woman, the same the iPhone pictures show (app/src/test/resources/screens.json).
    # Records that came back from a backup: no welcome, and the phone is asked about reminders again.
    start("Reminders are not on yet")
    tap("Allow reminders")
    tap(re.compile("^Allow$"))
    find("Next spot")
    gone("Reminders are not on yet")
    for tab, name in (("Today", "today"), ("Symptoms", "symptoms"), ("Refills", "refills")):
        tap(tab)
        if tab == "Refills": find(re.compile(r"^In stock|^Out of stock"), 40)
        if tab == "Symptoms":
            # A day being logged, for the store: here the phone's own bar is quiet, which the other walk's is not.
            tap("One more: Moderate", 3); tap("One more: Night sweats", 2)
            to_top(); shot("log-store")
            tap("History"); tap("90 days"); find("in the last two weeks")
        shot(name)
    tap("More")
    tap("Report for my visit")
    find("Page 1 of the report")
    shot("report")
    back()
    tap("Today")
    tap("Vivelle-Dot 0.025 mg", last=True)
    find("Next spot")
    find("History")
    shot("medicine-store")
    back()
    adb("shell", "cmd", "uimode", "night", "yes")
    time.sleep(2)
    for tab in ("Today", "Symptoms", "Refills", "More"):
        tap(tab)
        shot("dark-" + tab.lower())
    adb("shell", "cmd", "uimode", "night", "no")
    adb("shell", "settings", "put", "system", "font_scale", "1.5")
    time.sleep(3)
    quiet_bar()
    for tab in ("Today", "Symptoms", "Refills"):
        tap(tab)
        shot("large-" + tab.lower())
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    for name, size_, density in (("tablet7", "1200x1920", "320"), ("tablet10", "1600x2560", "320")):
        adb("shell", "wm", "size", size_)
        adb("shell", "wm", "density", density)
        time.sleep(4)
        quiet_bar()
        adb("shell", "am", "force-stop", APP)
        start("Next spot")
        shot(name + "-today")
        tap("Symptoms"); tap("History"); tap("90 days"); find("in the last two weeks")
        shot(name + "-symptoms")
        tap("Refills")
        find(re.compile(r"^In stock|^Out of stock"), 40)
        shot(name + "-refills")
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")

crashes = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if APP in l]
assert not crashes, "\n".join(crashes[:20])
print("walked", MODE)
