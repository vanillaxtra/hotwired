"""Hot-loads and hot-unloads every downloaded plugin on real servers and records what goes wrong.

Usage: python -I sweep.py <jars-dir> <results-dir> <hotwired-jar> [--workers 4] [--only a,b]
"""
import argparse, glob, json, os, queue, re, shutil, subprocess, threading, time

TOOL = r"C:\Users\Admin\.claude\skills\minecraft-test-server\tools\testserver.py"
ROOT = r"C:\Users\Admin\Documents\servers\claude"
SEED = os.path.join(ROOT, "Hotwired")
HERE = os.path.dirname(os.path.abspath(__file__))
CONFIG = "config_version: 1.0.0\nrestart-only: []\nreload-data: true\nleak-check: true\nstop-leftover-threads: true\nmodrinth:\n  enabled: false\n"
# These bind fixed ports, so only one worker may run them.
PORT_USERS = re.compile(r"(?i)bluemap|squaremap|dynmap|voice|geyser|discord|imageframe|votifier")


class Server:
    def __init__(self, index):
        self.project = f"Hotwired-sweep-{index}"
        self.dir = os.path.join(ROOT, self.project)
        self.plugins = os.path.join(self.dir, "plugins")
        self.log = os.path.join(self.dir, "logs", "latest.log")
        self.port = 25600 + index

    def tool(self, *args, timeout=240):
        try:
            r = subprocess.run(["python", "-I", TOOL, "--project", self.project, *args],
                               capture_output=True, text=True, errors="replace", timeout=timeout)
            return "\n".join(l for l in r.stdout.splitlines() if not l.startswith(("server folder", "rcon:"))), r.returncode
        except subprocess.TimeoutExpired:
            return "TIMEOUT", 1

    def prepare(self, hotwired):
        os.makedirs(self.dir, exist_ok=True)
        for part in ("libraries", "versions", "cache"):
            if not os.path.isdir(os.path.join(self.dir, part)):
                shutil.copytree(os.path.join(SEED, part), os.path.join(self.dir, part))
        if not os.path.exists(os.path.join(self.dir, "paper.jar")):
            shutil.copy(os.path.join(SEED, "paper.jar"), self.dir)
        self.tool("init", "--mc", "1.21.11", "--flat", "--memory", "1536M", "--port", str(self.port),
                  "--rcon-port", str(25700 + self.port - 25600))
        self.hotwired = hotwired

    def clean(self):
        for name in os.listdir(self.dir):
            if name.startswith("world") or name == "logs":
                shutil.rmtree(os.path.join(self.dir, name), ignore_errors=True)
        shutil.rmtree(self.plugins, ignore_errors=True)
        os.makedirs(os.path.join(self.plugins, "Hotwired"))
        shutil.copy(self.hotwired, os.path.join(self.plugins, "Hotwired.jar"))
        with open(os.path.join(self.plugins, "Hotwired", "config.yml"), "w") as f:
            f.write(CONFIG)

    def size(self):
        return os.path.getsize(self.log) if os.path.exists(self.log) else 0

    def since(self, offset):
        if not os.path.exists(self.log):
            return ""
        with open(self.log, "rb") as f:
            f.seek(offset)
            return f.read().decode("utf-8", "replace")


def leak_path(server, name):
    """Heap dump plus LeakPath: which reference is keeping the unloaded plugin alive."""
    status, _ = server.tool("status")
    pid = re.search(r"pid (\d+)", status)
    if not pid:
        return "no server pid"
    dump = os.path.join(server.dir, "leak.hprof")
    subprocess.run(["jcmd", pid.group(1), "GC.heap_dump", dump], capture_output=True, timeout=120)
    try:
        r = subprocess.run(["java", "-Xmx4G", os.path.join(HERE, "LeakPath.java"), dump, name],
                           capture_output=True, text=True, errors="replace", timeout=300)
        return r.stdout + r.stderr[-500:]
    finally:
        if os.path.exists(dump):
            os.remove(dump)


def problems(result):
    """Everything worth stopping for. Errors the plugin also throws on a normal start are ignored."""
    noise = re.compile(r"key layers|EULA|eula|agreement flag")
    def lines(log):
        # A stall inside a plugin's own onEnable is its first-run work, which a normal start does too.
        if "JavaPlugin.setEnabled" in log:
            log = "\n".join(l for l in log.splitlines() if "Watchdog Thread" not in l)
        return [l for l in log.splitlines() if ("/ERROR]" in l or "Exception" in l) and not l.startswith("\t") and not noise.search(l)]
    def shape(line):
        return re.sub(r"\d+", "0", re.sub(r"^\[[\d:]+\] ", "", line))
    normal = result.get("normal", [])
    baseline = {shape(l) for s in normal[:1] for l in lines(s["log"])}
    # A loader held only by weak or soft references is a cache, not a leak.
    # After a reload the running copy is always held too, so only a second held one is a leak.
    leaks = [s for ph in ("hot", "normal") for s in result.get(ph, []) if "leak" in s]
    real_leak = any(s["leak"].count("PATH\n") > (s["step"] == "reload") for s in leaks) or not leaks
    found = []
    if "harness_error" in result:
        found.append("harness: " + result["harness_error"])
    for phase in ("hot", "normal"):
        for s in result.get(phase, []):
            reply = re.sub("[^ -~]", "", s["reply"])
            where = f"{phase}/{s['step']}"
            if s["step"] == "startup" and reply != "ok":
                found.append(where + ": server did not start")
            if re.search(r"TIMEOUT|Failed:|did not start|failed to enable|unexpected error|at the next restart|[Rr]estart only|needs a restart|Restart the server instead|waits for the next restart|No plugin called", reply):
                found.append(where + ": " + reply[:200])
            if s["step"] == "command after unload" and "Unknown" not in reply:
                found.append(where + ": command still answers: " + reply[:100])
            if "old code of" in s["log"] and real_leak:
                found.append(where + ": old code stayed")
            if s["step"] not in ("startup", "stop"):
                new = [l for l in lines(s["log"]) if shape(l) not in baseline]
                if new:
                    found.append(where + f": {len(new)} new error lines, first: " + new[0][:220])
    return found


def step(server, steps, label, command=None, settle=5):
    offset = server.size()
    reply = ""
    if command:
        reply, _ = server.tool("cmd", command, timeout=90)
    if "Preparing" in reply:
        deadline = time.time() + 90
        while time.time() < deadline and not re.search(r"Loaded \S+\.\s|Operation failed|at the next restart", server.since(offset)):
            time.sleep(1)
    time.sleep(settle)
    text = server.since(offset)
    steps.append({"step": label, "reply": re.sub("§.", "", reply).strip(), "log": text})
    if label in ("unload", "reload") and "old code of" in text:
        steps[-1]["leak"] = leak_path(server, command.split()[-1])
    return reply


def run_phase(server, phase, target, order, jars, commands):
    steps = []
    server.clean()
    bot = None
    try:
        if phase == "normal":
            for p in order:
                shutil.copy(os.path.join(jars, p["file"]), server.plugins)
        server.tool("start")
        out, code = server.tool("wait", "--timeout", "150", timeout=170)
        steps.append({"step": "startup", "reply": "ok" if code == 0 else "FAILED " + out[-300:], "log": server.since(0)})
        if code:
            return steps
        bot = subprocess.Popen(["node", os.path.join(HERE, "bot.js"), str(server.port)],
                               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        time.sleep(5)
        name = target["name"]

        def probe(label):
            if commands:
                step(server, steps, label, commands[0], 1)

        if phase == "hot":
            for p in order:
                shutil.copy(os.path.join(jars, p["file"]), server.plugins)
                step(server, steps, "load " + p["name"], "hw load " + p["name"], 6)
            probe("command after load")
            step(server, steps, "reload", "hw reload " + name, 8)
            probe("command after reload")
            step(server, steps, "unload", "hw unload " + name, 7)
            probe("command after unload")
            step(server, steps, "load again", "hw load " + name, 6)
        else:
            probe("command after startup")
            step(server, steps, "unload", "hw unload " + name, 7)
            probe("command after unload")
            step(server, steps, "load again", "hw load " + name, 6)
            step(server, steps, "reload", "hw reload " + name, 8)
            probe("command after reload")
        step(server, steps, "info", "hw info " + name, 1)
    finally:
        if bot:
            bot.kill()
        offset = server.size()
        server.tool("stop", timeout=100)
        steps.append({"step": "stop", "reply": "", "log": server.since(offset)})
    return steps


def with_dependencies(key, plugins, seen=None):
    """Dependencies first, the target last."""
    seen = seen if seen is not None else []
    p = plugins.get(key)
    if not p or p in seen:
        return seen
    for dep in [*p["requires"], *(d.lower() for d in p["depend"])]:
        with_dependencies(dep, plugins, seen)
    if p not in seen:
        seen.append(p)
    return seen


def worker(server, work, plugins, args):
    while True:
        try:
            key = work.get_nowait()
        except queue.Empty:
            return
        target = plugins[key]
        order = with_dependencies(key, plugins)
        missing = [d for d in target["depend"] if d.lower() not in plugins]
        result = {"name": target["name"], "rank": target["rank"], "paper": target["paper"],
                  "needs": [p["name"] for p in order[:-1]], "missing": missing}
        try:
            for phase in ("hot", "normal"):
                result[phase] = run_phase(server, phase, target, order, args.jars, target["commands"])
        except Exception as e:
            result["harness_error"] = repr(e)
        with open(os.path.join(args.results, target["name"] + ".json"), "w", encoding="utf-8") as f:
            json.dump(result, f, indent=1)
        found = problems(result)
        print(f"== {target['name']} ({work.qsize()} left): {len(found)} problem(s)", flush=True)
        for line in found:
            print("  " + line, flush=True)
        for phase in ("hot", "normal"):
            for s in result.get(phase, []):
                if "leak" in s:
                    print(f"  leak path ({phase}):\n" + s["leak"].strip(), flush=True)
        if found and args.stop_on_problem:
            args.stopped = True
            return


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("jars")
    ap.add_argument("results")
    ap.add_argument("hotwired")
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--only")
    ap.add_argument("--stop-on-problem", action="store_true", help="sequential: halt at the first plugin with findings")
    ap.add_argument("--skip-done", action="store_true", help="skip plugins that already have a result file")
    args = ap.parse_args()
    os.makedirs(args.results, exist_ok=True)
    with open(os.path.join(args.jars, "manifest.json"), encoding="utf-8") as f:
        plugins = json.load(f)["plugins"]
    keys = [k for k in plugins if k != "hotwired"]
    if args.only:
        wanted = args.only.lower().split(",")
        keys = [k for k in keys if k in wanted]
    if args.skip_done:
        keys = [k for k in keys if not os.path.exists(os.path.join(args.results, plugins[k]["name"] + ".json"))]
    ported, general = queue.Queue(), queue.Queue()
    for k in keys:
        (ported if PORT_USERS.search(k) else general).put(k)

    servers = [Server(i) for i in range(args.workers)]
    for s in servers:
        s.prepare(args.hotwired)

    def run(i, s):
        if i == 0:
            worker(s, ported, plugins, args)
        if not getattr(args, "stopped", False):
            worker(s, general, plugins, args)

    threads = [threading.Thread(target=run, args=(i, s)) for i, s in enumerate(servers)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    print("sweep finished")


if __name__ == "__main__":
    main()
