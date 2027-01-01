"""Downloads popular plugins (Modrinth ranking + SpigotMC ranking) from official sources, hash-checked.

Usage: python -I fetch.py <out-dir> [modrinth-count] [spigot-count]
"""
import hashlib, io, json, os, re, sys, urllib.parse, urllib.request, zipfile

MC = "1.21.11"
LOADERS = ["paper", "spigot", "bukkit", "purpur"]
UA = {"User-Agent": "Hotwired-test"}
MAX_BYTES = 80 * 1024 * 1024


def raw(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=120) as r:
        data = r.read(MAX_BYTES + 1)
    if len(data) > MAX_BYTES:
        raise ValueError("over 80 MB")
    return data


def api(url):
    return json.loads(raw(url))


def q(value):
    return urllib.parse.quote(json.dumps(value))


def plugin_yml(data):
    """(name, depend, commands) from a jar, or None if it is not a plugin."""
    z = zipfile.ZipFile(io.BytesIO(data))
    names = z.namelist()
    paper = "paper-plugin.yml" in names
    entry = "plugin.yml" if "plugin.yml" in names else "paper-plugin.yml" if paper else None
    if not entry:
        return None
    text = z.read(entry).decode("utf-8", "replace").lstrip("\ufeff")
    name = re.search(r"(?m)^name:\s*['\"]?([A-Za-z0-9_.\- ]+)", text)
    depend = []
    block = re.search(r"(?m)^depend:[ \t]*(\[.*?\]|(?:\r?\n[ \t]*-[^\n]*)+)", text, re.S)
    if block:
        depend = [d for d in re.findall(r"[A-Za-z0-9_.\-]+", block.group(1)) if d]
    commands = []
    block = re.search(r"(?m)^commands:[ \t]*\r?\n((?:[ \t]+[^\n]*\n?|[ \t]*\r?\n)+)", text)
    if block:
        lines = [l for l in block.group(1).splitlines() if l.strip() and not l.strip().startswith("#")]
        if lines:
            indent = len(lines[0]) - len(lines[0].lstrip())
            commands = [l.strip().split(":")[0].strip("'\"") for l in lines
                        if len(l) - len(l.lstrip()) == indent and ":" in l]
    return {"name": name.group(1).strip().replace(" ", "_") if name else None, "depend": depend,
            "commands": commands, "paper": paper}


def modrinth_version(project):
    url = f"https://api.modrinth.com/v2/project/{project}/version?loaders={q(LOADERS)}&game_versions={q([MC])}"
    versions = api(url)
    if not versions:
        return None
    return next((v for v in versions if v["version_type"] == "release"), versions[0])


class Store:
    def __init__(self, out):
        self.out, self.plugins, self.skipped = out, {}, []

    def save(self, data, source, slug, rank):
        meta = plugin_yml(data)
        if not meta or not meta["name"]:
            self.skipped.append([slug, source, "jar has no plugin.yml"])
            return None
        key = meta["name"].lower()
        if key not in self.plugins:
            file = meta["name"] + ".jar"
            with open(os.path.join(self.out, file), "wb") as f:
                f.write(data)
            self.plugins[key] = dict(meta, file=file, source=source, slug=slug, rank=rank, requires=[])
        return key

    def modrinth(self, project, rank, seen=None):
        """Downloads a project and its required dependencies. Returns the plugin key."""
        seen = seen or {}
        if project in seen:
            return seen[project]
        seen[project] = None
        version = modrinth_version(project)
        if not version:
            self.skipped.append([project, "modrinth", "no build for " + MC])
            return None
        file = next((f for f in version["files"] if f["primary"]), version["files"][0])
        if not file["filename"].endswith(".jar"):
            self.skipped.append([project, "modrinth", "not a jar"])
            return None
        data = raw(file["url"])
        if hashlib.sha512(data).hexdigest() != file["hashes"]["sha512"]:
            raise ValueError("hash mismatch for " + project)
        key = self.save(data, "modrinth", project, rank)
        seen[project] = key
        for dep in version["dependencies"]:
            if key and dep["dependency_type"] == "required" and dep["project_id"]:
                other = self.modrinth(dep["project_id"], None, seen)
                if other:
                    self.plugins[key]["requires"].append(other)
        return key


def norm(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


GITHUB = {"essentialsx": ("EssentialsX/Essentials", r"EssentialsX-[\d.]+\.jar$"),
          "vault": ("MilkBowl/Vault", r"Vault\.jar$"),
          "protocollib": ("dmulloy2/ProtocolLib", r"ProtocolLib\.jar$")}


def spigot(store, count):
    listing = api(f"https://api.spiget.org/v2/resources/free?size={count}&sort=-downloads&fields=name,downloads")
    for rank, item in enumerate(listing, 1):
        title = re.split(r"[|\[\(\-–:⭐✨]", re.sub(r"^\W*\[[^\]]*\]", "", item["name"]))[0].strip() or item["name"]
        want = norm(title)
        if len(want) < 3:
            store.skipped.append([item["name"], "spigotmc", "unreadable title"])
            continue
        if any(norm(k) == want for k in store.plugins):
            continue
        try:
            github = next((v for k, v in GITHUB.items() if want.startswith(k)), None)
            if github:
                release = api(f"https://api.github.com/repos/{github[0]}/releases/latest")
                asset = next(a for a in release["assets"] if re.search(github[1], a["name"]))
                store.save(raw(asset["browser_download_url"]), "github", github[0], None)
                continue
            hits = api("https://api.modrinth.com/v2/search?limit=5&query=" + urllib.parse.quote(title)
                       + "&facets=" + q([["categories:paper", "categories:spigot", "categories:bukkit"]]))["hits"]
            hit = next((h for h in hits if norm(h["title"].split("|")[0]) == want or norm(h["slug"]) == want), None)
            if hit:
                store.modrinth(hit["slug"], None)
                continue
            found = api("https://hangar.papermc.io/api/v1/projects?limit=5&q=" + urllib.parse.quote(title))["result"]
            project = next((p for p in found if norm(p["name"]) == want), None)
            if project:
                slug = project["namespace"]["slug"]
                versions = api(f"https://hangar.papermc.io/api/v1/projects/{slug}/versions?limit=1&platform=PAPER")["result"]
                download = versions[0]["downloads"].get("PAPER") if versions else None
                if download and download.get("downloadUrl"):
                    data = raw(download["downloadUrl"])
                    if hashlib.sha256(data).hexdigest() == download["fileInfo"]["sha256Hash"]:
                        store.save(data, "hangar", slug, None)
                        continue
            store.skipped.append([item["name"], "spigotmc", "no official download found"])
        except Exception as e:
            store.skipped.append([item["name"], "spigotmc", str(e)[:80]])


def main():
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    count = int(sys.argv[2]) if len(sys.argv) > 2 else 100
    store = Store(out)
    facets = q([["project_type:plugin"], ["versions:" + MC],
                ["categories:paper", "categories:spigot", "categories:bukkit"]])
    hits = []
    for offset in range(0, count, 100):
        hits += api(f"https://api.modrinth.com/v2/search?index=downloads&offset={offset}"
                    f"&limit={min(100, count - offset)}&facets={facets}")["hits"]
    for rank, hit in enumerate(hits, 1):
        try:
            store.modrinth(hit["slug"], rank)
        except Exception as e:
            store.skipped.append([hit["slug"], "modrinth", str(e)[:80]])
    spigot(store, int(sys.argv[3]) if len(sys.argv) > 3 else 60)
    with open(os.path.join(out, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump({"plugins": store.plugins, "skipped": store.skipped}, f, indent=1)
    size = sum(os.path.getsize(os.path.join(out, p["file"])) for p in store.plugins.values())
    print(len(store.plugins), "plugins,", round(size / 1e6), "MB,", len(store.skipped), "skipped")


main()
