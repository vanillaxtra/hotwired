"""Turns quick.py results into verdicts, and writes the README table.

Usage: python -I report.py <results-dir> [--details] [--write README.md]
"""
import argparse, collections, glob, json, os, re

WORKS, STAYS, ERRORS, LIVE, HERE, UNTESTED = "works", "old code stays", "errors", "restart", "not here", "untested"
LABEL = {WORKS: "✅ Works", STAYS: "🟡 Works, old code stays", ERRORS: "🟡 Works, logs errors", LIVE: "🔴 Needs a restart",
         HERE: "⚪ Doesn't run on the test server", UNTESTED: "⚪ Not tested"}
# Said by the harness's own setup, by stalls of an overloaded machine, or by a command typed mid-swap.
NOISE = re.compile(r"Watchdog|Couldn't load file/|Couldn't parse data file|Failed to check for latest release|ConnectException|Failed to load function|Whilst parsing command|CompletionException|Status: 429|response code: (403|429)|Failed to parse packetevents version|Command exception: /|EULA|eula|agreement flag|moved too quickly|Can't keep up|CommandException: Cannot execute")


TESTED = set()  # Lower-case names of every plugin with a result.


def ascii_only(text):
    return re.sub(r"[^ -~\n]", "", text)


def errors(log, name=""):
    # Servers are shared: an error naming another plugin came from an earlier test.
    other = lambda l: any(m.lower() != name.lower() for m in re.findall(r"classloader for (\S+) has thrown|^\[[^\]]*\] \[[^\]]*\]: \[([\w-]+)\]", l)
                          for m in m if m and m.lower() in TESTED) if name else False
    return [l for l in log.splitlines()
            if ("/ERROR]" in l or re.match(r"(Caused by: )?[\w.$]+(Exception|Error)\b", l)) and not NOISE.search(l) and not other(l)]


def shape(line):
    line = re.sub(r"^\[[\d:]+\] ", "", line)
    return re.sub(r"[0-9a-f]{6,}|\d+", "0", line)


def verdict(hot, normal):
    """(status, reason). Normal is a plain server start with the plugin, when that was run."""
    steps = {s["step"]: s for s in hot["steps"]}
    said = lambda name: ascii_only(steps[name]["reply"]) if name in steps else ""
    boot = next((s for s in normal["steps"] if s["step"] == "info"), None) if normal else None
    runs_normally = None if boot is None else "State: enabled" in ascii_only(boot["reply"])
    if boot and "No plugin called" in ascii_only(boot["reply"]):  # Stopped along with one tested before it in the group.
        start = next(s["log"] for s in normal["steps"] if s["step"] == "startup")
        runs_normally = "Enabling " + hot["name"] + " v" in start and "enabling " + hot["name"] + " v" not in start
    first = said("load")
    missing = [m for m in hot["missing"] if re.search(r"\w", m)]
    if missing:
        return HERE, "needs " + ", ".join(missing)
    if "which isn't running" in first:
        if runs_normally:
            return LIVE, re.sub(r".*? needs (.*), which.*", r"uses \1, which needs a restart", first.splitlines()[-1])[:120]
        return HERE, re.sub(r".*?Failed: ", "", first.splitlines()[-1])[:120]
    if "next restart" in first:
        return LIVE, re.sub(r".*?Hotwired\s+", "", first.splitlines()[-1])[:120]
    if not re.search(r"Loaded \S", first):
        why = next((l for l in errors(steps["load"]["log"]) if "Operation failed" not in l and "IllegalStateException" not in l), "") if "load" in steps else ""
        why = re.sub(r"^\[[^\]]*\] \[[^\]]*\]: ", "", why)[:140]
        if runs_normally:
            return LIVE, "starts with the server but not live. " + why
        if hot["harness_error"] and not first:
            return UNTESTED, hot["harness_error"][:100]
        return (HERE if runs_normally is False else UNTESTED), ("fails on a normal start too. " if runs_normally is False else "didn't start; normal start not checked. ") + why
    if hot["harness_error"]:
        return LIVE, hot["harness_error"][:120]
    for name, want in (("reload", "Reloaded "), ("unload", "Stopped "), ("load again", "Loaded ")):
        if want not in said(name):
            last = said(name).splitlines()[-1:] or [""]
            return LIVE, f"{name} failed: " + re.sub(r".*?Hotwired\s+", "", last[0])[:140]
    known = {shape(l) for l in errors(steps["load"]["log"])}
    if normal:
        known |= {shape(l) for s in normal["steps"] if s["step"] == "startup" for l in errors(s["log"])}
    fresh = [l for n in ("reload", "unload", "load again") for l in errors(steps[n]["log"], hot["name"]) if shape(l) not in known]
    if not normal:
        fresh += errors(steps["load"]["log"], hot["name"])
    command, after = said("command"), said("command after unload")
    if command and after == command and "Unknown" not in after:
        return ERRORS, "its command still answers after unloading"
    if fresh:
        return ERRORS, re.sub(r"^\[[^\]]*\] \[[^\]]*\]: ", "", ascii_only(fresh[0]))[:160]
    if any("old code of " + hot["name"] in s["log"] for s in hot["steps"] if s["step"] in ("reload", "unload", "command after reload", "command after unload")):
        return STAYS, "memory is freed later or at the next restart"
    return WORKS, ""


def plain(name, why):
    """A note a server owner can read. Raw log lines are left out."""
    if name in NOTES:
        return NOTES[name]
    why = re.sub(r"^\S+ needs (.*), which isn't running\.$", r"needs \1", why)
    if why.startswith(("uses ", "needs ")):
        return why[0].upper() + why[1:]
    if "registries" in why:
        return "Adds to the game's registries, which only works while the server starts"
    if "generates the world" in why:
        return "Generates its own worlds"
    return ""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("results")
    ap.add_argument("--details", action="store_true")
    ap.add_argument("--write", help="README to put the table in")
    ap.add_argument("--data", help="JSON file for the plugin's menu")
    args = ap.parse_args()
    runs = collections.defaultdict(dict)
    for path in glob.glob(os.path.join(args.results, "*.json")):
        with open(path, encoding="utf-8") as f:
            r = json.load(f)
        runs[r["name"]][r["mode"]] = r
    TESTED.update(n.lower() for n in runs)
    rows = []
    for name, modes in runs.items():
        if "hot" in modes:
            rows.append((name, modes["hot"], *verdict(modes["hot"], modes.get("normal"))))
    count = collections.Counter(r[2] for r in rows)
    print(len(rows), "plugins:", ", ".join(f"{n} {k}" for k, n in count.most_common()))
    print("by source:", dict(collections.Counter(r[1]["source"] for r in rows)))
    if args.details:
        for name, run, status, why in sorted(rows, key=lambda r: (r[2], r[0].lower())):
            if status != WORKS:
                print(f"{status:15} {name} | {why}")
    if args.data:
        code = {WORKS: "WORKS", STAYS: "MEMORY", ERRORS: "ERRORS", LIVE: "RESTART"}
        data = {}
        for name, run, status, why in sorted(rows, key=lambda r: r[0].lower()):
            if status in code:
                data[name] = {"result": code[status], "note": "" if status in (WORKS, STAYS) else plain(name, why)}
                if run["source"] == "modrinth" and run.get("slug"):
                    data[name]["slug"] = run["slug"]
        with open(args.data, "w", encoding="utf-8", newline="\n") as f:
            f.write("{\n" + ",\n".join(json.dumps(k) + ": " + json.dumps(v, ensure_ascii=False) for k, v in data.items()) + "\n}\n")
    if args.write:
        order = [WORKS, STAYS, ERRORS, LIVE, HERE]
        shown = sorted((r for r in rows if r[2] in order), key=lambda r: r[0].lower())
        source = {"modrinth": "Modrinth", "spigotmc": "SpigotMC", "hangar": "Hangar", "github": "GitHub", "builtbybit": "BuiltByBit"}
        lines = ["| Plugin | From | Result | Note |", "|---|---|---|---|"]
        for name, run, status, why in shown:
            note = "" if status in (WORKS, STAYS) else plain(name, why)
            lines.append(f"| {name} | {source.get(run['source'], run['source'])} | {LABEL[status]} | {note.replace('|', '/').strip()} |")
        with open(args.write, encoding="utf-8") as f:
            text = f.read()
        start, end = "<!-- plugins:start -->", "<!-- plugins:end -->"
        head, rest = text.split(start)
        total = ", ".join(f"{LABEL[k]}: {count[k]}" for k in order if count[k])
        text = head + start + f"\n{len(shown)} plugins. {total}.\n\n" + "\n".join(lines) + "\n" + end + rest.split(end)[1]
        with open(args.write, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)


# Plain words for plugins whose cause is known, in place of the raw log line.
NOTES_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "notes.json")
NOTES = json.load(open(NOTES_FILE, encoding="utf-8")) if os.path.exists(NOTES_FILE) else {}

if __name__ == "__main__":
    main()
