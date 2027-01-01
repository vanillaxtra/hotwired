"""Tests many plugins fast: servers stay up and plugins pass through one after another.

Usage: python -u -I quick.py <results-dir> <hotwired-jar> <jars-dir>... [--workers 4] [--minutes 60] [--mode hot|normal] [--only a,b]

hot:    load, use, reload, unload, load again, unload, on a running server.
normal: start a server with a group of plugins, then unload, load and unload each.
Results are one JSON file per plugin and mode. report.py turns them into a table. Slower but deeper: sweep.py.
"""
import argparse, collections, importlib.util, json, os, queue, re, shutil, socket, struct, subprocess, threading, time

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("sweep", os.path.join(HERE, "sweep.py"))
sweep = importlib.util.module_from_spec(spec)
spec.loader.exec_module(sweep)

PER_SERVER = 30  # Restart after this many, so one plugin's leftovers can't pile up on the rest.
GROUP = 8
FINISHED = r"Loaded {0}\.|Reloaded {0} |Stopped {0}|Failed: |did not start|next restart|Restart the server instead|No plugin called|No jar for|already loaded|nothing changed"


class Rcon:
    def __init__(self, server):
        with open(os.path.join(server.dir, "server.properties"), encoding="utf-8") as f:
            props = dict(l.strip().split("=", 1) for l in f if "=" in l)
        self.sock = socket.create_connection(("127.0.0.1", int(props["rcon.port"])), timeout=10)
        self.sock.settimeout(75)
        self.send(3, props["rcon.password"])

    def send(self, kind, text):
        body = struct.pack("<ii", 7, kind) + text.encode() + b"\0\0"
        self.sock.sendall(struct.pack("<i", len(body)) + body)
        return self.read()

    def read(self):
        size = struct.unpack("<i", self.exact(4))[0]
        return self.exact(size)[8:-2].decode("utf-8", "replace")

    def exact(self, n):
        data = b""
        while len(data) < n:
            part = self.sock.recv(n - len(data))
            if not part:
                raise ConnectionError("server closed the connection")
            data += part
        return data


class Runner:
    def __init__(self, server, plugins, args):
        self.s, self.plugins, self.args = server, plugins, args
        self.rcon = self.bot = None
        self.loaded, self.used = set(), 0

    def start(self, keys=()):
        self.stop()
        self.s.clean()
        for key in keys:
            self.place(key)
        self.s.tool("start")
        _, code = self.s.tool("wait", "--timeout", "240", timeout=260)
        if code:
            raise RuntimeError("server did not start")
        self.rcon = Rcon(self.s)
        self.bot = subprocess.Popen(["node", os.path.join(HERE, "bot.js"), str(self.s.port)],
                                    stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        self.loaded, self.used = set(keys), 0
        time.sleep(4)

    def stop(self):
        if self.bot:
            self.bot.kill()
        if self.rcon:
            self.s.tool("stop", timeout=120)
        self.bot = self.rcon = None

    def place(self, key):
        p = self.plugins[key]
        shutil.copy(os.path.join(p["dir"], p["file"]), os.path.join(self.s.plugins, p["file"]))

    def command(self, text, name=None, limit=100):
        """Runs a command. With a name, waits until Hotwired has said how it went."""
        offset = self.s.size()
        began = time.time()
        reply = re.sub("§.", "", self.rcon.send(2, text)).strip()
        said = reply
        if name:
            done = re.compile(FINISHED.format(re.escape(name)))
            while not done.search(said) and time.time() - began < limit:
                time.sleep(0.3)
                said = reply + "\n" + "\n".join(l for l in self.s.since(offset).splitlines() if "Hotwired »" in l or "Hotwired \ufffd" in l)
            if not done.search(said):
                said += "\nTIMEOUT"
        return offset, said, round(time.time() - began, 1)

    def step(self, steps, label, text, name=None, settle=0.5):
        offset, reply, took = self.command(text, name)
        time.sleep(settle)
        self.rcon.send(2, "list")  # Answered on the main thread, so anything queued for the next ticks is done.
        steps.append({"step": label, "reply": reply, "seconds": took, "log": self.s.since(offset)[-60000:]})
        return steps[-1]

    def needs(self, key):
        base = [b for k in self.args.base for b in sweep_order(k, self.plugins)]
        return [k for k in dict.fromkeys(base + sweep_order(key, self.plugins)) if k != key]

    def record(self, key, mode, steps, error=None):
        p = self.plugins[key]
        out = {k: p.get(k) for k in ("name", "title", "source", "slug", "downloads", "paper")}
        out.update(mode=mode, needs=[self.plugins[k]["name"] for k in self.needs(key)], steps=steps, harness_error=error,
                   missing=[d for d in p["depend"] if d.lower() not in self.plugins])
        with open(os.path.join(self.args.results, f"{safe(p['name'])}.{mode}.json"), "w", encoding="utf-8") as f:
            json.dump(out, f, indent=1)
        print(f"{time.strftime('%T')} {self.s.project[-1]} {mode} {p['name']}{' HARNESS ' + error if error else ''}", flush=True)

    def hot(self, key):
        p, name = self.plugins[key], self.plugins[key]["name"]
        if self.rcon is None or self.used >= PER_SERVER:
            self.start()
        self.used += 1
        steps, error = [], None
        command = p["commands"][0] if p["commands"] else None
        try:
            for dep in self.needs(key):
                if dep not in self.loaded:
                    self.place(dep)
                    self.step(steps, "load needed " + self.plugins[dep]["name"], "hw load " + self.plugins[dep]["name"], self.plugins[dep]["name"])
                    self.loaded.add(dep)
            if key in self.loaded:  # It was loaded for an earlier plugin that needs it.
                self.step(steps, "set aside", "hw unload " + name, name)
            self.place(key)
            self.step(steps, "load", "hw load " + name, name, 1)
            if command:
                self.step(steps, "command", command)
            self.step(steps, "reload", "hw reload " + name, name, 3.8)
            if command:
                self.step(steps, "command after reload", command)
            self.step(steps, "unload", "hw unload " + name, name, 3.8)
            if command:
                self.step(steps, "command after unload", command)
            self.step(steps, "load again", "hw load " + name, name, 1)
            if not any(key in self.needs(k) for k in self.loaded):
                self.step(steps, "last unload", "hw unload " + name, name)
                self.loaded.discard(key)
                try:
                    os.remove(os.path.join(self.s.plugins, p["file"]))
                except OSError:
                    error = None  # Windows still has it open; the next start cleans it.
        except (OSError, struct.error) as e:
            error = "server stopped answering: " + repr(e)[:120]
            steps.append({"step": "crash", "reply": "", "log": self.s.since(max(0, self.s.size() - 400000))})
            self.kill()
        self.record(key, "hot", steps, error)

    def kill(self):
        try:
            self.stop()
        except Exception:
            pass
        self.rcon = None

    def normal(self, keys):
        every = []
        for key in keys:
            every += [k for k in self.needs(key) + [key] if k not in every]
        try:
            self.start(every)
        except Exception as e:
            self.kill()
            if len(keys) > 1:  # One of them breaks the start; find out which.
                for half in (keys[:len(keys) // 2], keys[len(keys) // 2:]):
                    self.normal(half)
            else:
                self.record(keys[0], "normal", [{"step": "startup", "reply": "", "log": self.s.since(0)[-60000:]}], repr(e)[:150])
            return
        boot = self.s.since(0)
        for key in keys:
            p, name = self.plugins[key], self.plugins[key]["name"]
            steps = [{"step": "startup", "reply": "", "log": "\n".join(l for l in boot.splitlines() if name in l)[-20000:]}]
            error = None
            try:
                if self.rcon is None:
                    raise ConnectionError("an earlier plugin in the group stopped the server")
                self.step(steps, "info", "hw info " + name)
                self.step(steps, "unload", "hw unload " + name, name, 3.8)
                if p["commands"]:
                    self.step(steps, "command after unload", p["commands"][0])
                self.step(steps, "load again", "hw load " + name, name, 1)
            except (OSError, struct.error) as e:
                error = repr(e)[:150]
                self.kill()
            self.record(key, "normal", steps, error)
        self.kill()


def sweep_order(key, plugins):
    return [p["key"] for p in sweep.with_dependencies(key, plugins)]


def safe(name):
    return re.sub(r'[<>:"/\\|?*]', "_", name)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("results")
    ap.add_argument("hotwired")
    ap.add_argument("jars", nargs="+")
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--minutes", type=float, default=60)
    ap.add_argument("--mode", choices=["hot", "normal"], default="hot")
    ap.add_argument("--only")
    ap.add_argument("--base", type=lambda s: s.lower().split(","), default=[], help="plugins to keep loaded, such as vault,essentials")
    args = ap.parse_args()
    os.makedirs(args.results, exist_ok=True)
    plugins = {}
    for folder in args.jars:
        with open(os.path.join(folder, "manifest.json"), encoding="utf-8") as f:
            for key, p in json.load(f)["plugins"].items():
                plugins.setdefault(key, dict(p, dir=folder, key=key))
    for p in plugins.values():
        p["requires"] = [r for r in p.get("requires", []) if r in plugins]
    wanted = args.only.lower().split(",") if args.only else None
    done = lambda p: os.path.exists(os.path.join(args.results, f"{safe(p['name'])}.{args.mode}.json"))
    keys = [k for k, p in plugins.items() if k != "hotwired" and (k in wanted if wanted else not done(p))]
    # The source with the fewest done goes next, so a run cut short still covers them all.
    have = collections.Counter(p["source"] for p in plugins.values() if done(p))
    place = {}
    for k in keys:
        source = plugins[k]["source"]
        have[source] += 1
        place[k] = have[source]
    keys.sort(key=place.get)
    # These bind fixed ports, so one worker takes them all.
    ported, general = queue.Queue(), queue.Queue()
    for k in keys:
        (ported if sweep.PORT_USERS.search(k) else general).put(k)
    print(len(keys), "plugins to test", flush=True)
    end = time.time() + args.minutes * 60

    def take(queues):
        for q in queues:
            try:
                return q.get_nowait()
            except queue.Empty:
                pass
        return None

    def run(i):
        server = sweep.Server(i)
        server.prepare(args.hotwired)
        runner = Runner(server, plugins, args)
        queues = [ported, general] if i == 0 else [general]
        try:
            while time.time() < end:
                group = [k for k in (take(queues) for _ in range(GROUP if args.mode == "normal" else 1)) if k]
                if not group:
                    break
                try:
                    runner.hot(group[0]) if args.mode == "hot" else runner.normal(group)
                except Exception as e:
                    print("HARNESS", group, repr(e)[:300], flush=True)
                    runner.kill()
        finally:
            runner.kill()

    threads = [threading.Thread(target=run, args=(i,)) for i in range(args.workers)]
    for n, t in enumerate(threads):
        t.start()
        time.sleep(3 if n else 0)
    for t in threads:
        t.join()
    print("quick finished", flush=True)


if __name__ == "__main__":
    main()
