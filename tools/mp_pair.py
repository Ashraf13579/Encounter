"""Two real players in one test (client/DevMpPair). Adapted from Fantasia's tools/mp_pair.py.

Usage (from the repo root, with no other Gradle or game running):  python tools/mp_pair.py [out dir]
1. Starts player "Dev" through Gradle (runs/client) with tools/mp_pair.init.gradle. Dev makes a flat world and opens it to LAN on
   port 25599 (no dedicated server, so no Minecraft EULA to accept).
2. Copies Dev's java command line from the running process and starts "Dev2" (runs/mp_b) as a plain java process joining
   localhost:25599: two Gradle runClient at once are not safe. NeoGradle passes the mod's classes in MOD_CLASSES, so that is set here.
3. Waits for both to quit, then copies both logs and the encounter_mp_*.png shots to the out dir and prints the [MP] RESULT lines.
"""
import os
import shutil
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 else os.path.join(ROOT, "runs", "mp_pair_out")
GRADLEW = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
B_DIR = os.path.join(ROOT, "runs", "mp_b")
A_LOG = os.path.join(ROOT, "runs", "client", "logs", "latest.log")
B_LOG = os.path.join(B_DIR, "logs", "latest.log")
MAX_SECONDS = 900
# RESULT lines a full run writes: 14 by the host (Dev), 4 by the guest (Dev2), who checks its own party screen data (0.3) and,
# in 0.4, its own grip bar while it climbs the boss Dev fights. 0.5 adds 6 host lines: the Hollow King, Dev2 on his crown (DevMpKing).
# 0.8 adds 4 host lines and 1 guest line: a party quest accepted at a board, in Dev2's own log, done by both (DevMpQuest); and
# 3 host lines and 1 guest line: both talk to the Hollow Herald, who knows what the party took (DevMpHerald).
EXPECTED = 49  # 0.9: +8 for the PvP step (C252: a kit duel and a team match), +8 (C256: a boss brawl, GUI scale 4, a queued box duel)


def say(msg):
    print(time.strftime("%H:%M:%S"), msg, flush=True)


def java_processes():
    ps = ("Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | "
          "ForEach-Object { [string]$_.ProcessId + '|' + $_.CommandLine }")
    out = subprocess.run(["powershell", "-NoProfile", "-Command", ps], capture_output=True, text=True).stdout
    return [tuple(line.split("|", 1)) for line in out.splitlines() if "|" in line]


def parse(cmdline):
    args, cur, quoted = [], "", False
    for ch in cmdline:
        if ch == '"':
            quoted = not quoted
        elif ch == " " and not quoted:
            if cur:
                args.append(cur)
            cur = ""
        else:
            cur += ch
    if cur:
        args.append(cur)
    return args


def wait_for(test, seconds, what):
    t0 = time.time()
    while time.time() - t0 < seconds:
        v = test()
        if v:
            return v
        time.sleep(2)
    raise SystemExit("gave up waiting for " + what)


def log_has(path, text):
    return os.path.exists(path) and text in open(path, encoding="utf-8", errors="replace").read()


def start_b(a_cmdline):
    os.makedirs(B_DIR, exist_ok=True)
    opts = os.path.join(ROOT, "runs", "client", "options.txt")
    if os.path.exists(opts):
        shutil.copy(opts, B_DIR)
    args = parse(a_cmdline)
    java, rest = args[0], [x.replace("-Dencounter.mp=host", "-Dencounter.mp=guest") for x in args[1:]]
    if "--username" in rest:
        rest[rest.index("--username") + 1] = "Dev2"
    else:
        rest += ["--username", "Dev2"]
    if "--gameDir" in rest:
        rest[rest.index("--gameDir") + 1] = B_DIR
    else:
        rest += ["--gameDir", B_DIR]
    rest += ["--quickPlayMultiplayer", "localhost:25599"]
    argfile = os.path.join(OUT, "b.args")
    with open(argfile, "w", encoding="utf-8") as f:
        for a in rest:
            f.write('"' + a.replace("\\", "/") + '"\n')
    env = os.environ.copy()
    env["MOD_CLASSES"] = ";".join("encounter%%" + os.path.join(ROOT, *d)
                                  for d in (("build", "resources", "main"), ("build", "classes", "java", "main")))
    log = open(os.path.join(OUT, "b.out"), "w", encoding="utf-8", errors="replace")
    return subprocess.Popen([java, "@" + argfile], cwd=B_DIR, stdout=log, stderr=subprocess.STDOUT, env=env)


def main():
    os.makedirs(OUT, exist_ok=True)
    for path in (A_LOG, B_LOG):
        if os.path.exists(path):
            os.remove(path)
    procs = []
    try:
        say("starting Dev (host)")
        a = subprocess.Popen([GRADLEW, "runClient", "-I", os.path.join(ROOT, "tools", "mp_pair.init.gradle"), "--console=plain"], cwd=ROOT,
                             stdout=open(os.path.join(OUT, "a.out"), "w"), stderr=subprocess.STDOUT)
        procs.append(a)
        a_line = wait_for(lambda: next((c for _, c in java_processes() if "encounter.mp=host" in c), None), 600, "Dev's game")
        wait_for(lambda: log_has(A_LOG, "[MP] lan open"), 600, "Dev's LAN world")
        say("LAN world open; starting Dev2 (guest)")
        b = start_b(a_line)
        procs.append(b)
        t0 = time.time()
        while time.time() - t0 < MAX_SECONDS:
            if not [c for _, c in java_processes() if "encounter.mp=" in c] and b.poll() is not None:
                break
            time.sleep(3)
        say("both games ended after %.0f s" % (time.time() - t0))
    finally:
        for p in procs:
            if p.poll() is None:
                subprocess.run(["taskkill", "/T", "/F", "/PID", str(p.pid)], capture_output=True)
        for pid, c in java_processes():
            if "encounter.mp=" in c:
                subprocess.run(["taskkill", "/F", "/PID", pid], capture_output=True)
        time.sleep(2)
        for name, path in (("a", A_LOG), ("b", B_LOG)):
            if os.path.exists(path):
                shutil.copy(path, os.path.join(OUT, name + "_latest.log"))
        for d in (os.path.join(ROOT, "runs", "client", "screenshots"), os.path.join(B_DIR, "screenshots")):
            if os.path.isdir(d):
                for f in os.listdir(d):
                    if f.startswith("encounter_mp_"):
                        shutil.move(os.path.join(d, f), os.path.join(OUT, f))
        passed = failed = 0
        for name in ("a", "b"):
            p = os.path.join(OUT, name + "_latest.log")
            if os.path.exists(p):
                for line in open(p, encoding="utf-8", errors="replace"):
                    if "[MP]" in line and ("RESULT" in line or "guest got" in line or "joined" in line):
                        print(name, line.strip()[-220:])
                    if "[MP] RESULT" in line:
                        if " PASS" in line:
                            passed += 1
                        else:
                            failed += 1
        say("logs and shots in " + OUT)
        ok = failed == 0 and passed == EXPECTED
        say("SUMMARY %d PASS, %d FAIL, %d expected: %s" % (passed, failed, EXPECTED, "ALL PASS" if ok else "NOT OK"))
        if not ok:
            sys.exit(1)


if __name__ == "__main__":
    main()
