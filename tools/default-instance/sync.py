#!/usr/bin/env python3
"""Copies the owner's "Final" instance into the launcher as the default "Max FPS" instance template.

The launcher creates this instance on first start (see launcher Instances.createDefault). Run after changing
Final, or let the launcher build do it (it runs this script when the Final folder exists on this Mac):
    python3 tools/default-instance/sync.py [path to the Final instance]
Copied: options.txt (minus last server / language), optionsof.txt, config/sun.json, sun-client.json (minus personal data),
entityculling.json, phosphor.json, and mods.json = the Modrinth projects whose jars are enabled in Final.
OptiFine can't be redistributed, so it is listed as "optifine" and the launcher offers its one-click install.
"""
import json, os, re, sys
here = os.path.dirname(os.path.abspath(__file__))
if len(sys.argv) > 1:
    src = sys.argv[1]
else:   # Sun Client's data folder (VortexClient before v0.4)
    src = os.path.expanduser("~/Library/Application Support/SunClient/instances/final")
    if not os.path.isdir(src): src = os.path.expanduser("~/Library/Application Support/VortexClient/instances/final")
out = os.path.join(here, "..", "..", "launcher", "src", "main", "resources", "defaults", "maxfps")
if not os.path.isdir(src):
    print("sync.py: no Final instance at", src, "- keeping the existing template"); sys.exit(0)
os.makedirs(os.path.join(out, "config"), exist_ok=True)

def copy(rel, transform=None):
    p = os.path.join(src, rel)
    if not os.path.isfile(p): return
    data = open(p, encoding="utf-8", errors="replace").read()
    if transform: data = transform(data)
    with open(os.path.join(out, rel), "w", encoding="utf-8") as f: f.write(data)

def options(text):
    # key binds, mouse and packs are the owner's own: without these lines the game uses its defaults
    lines = [l for l in text.splitlines()
             if not re.match(r"^(lastServer|lang|key_.*|mouseSensitivity|invertYMouse|resourcePacks|incompatibleResourcePacks):", l)]
    return "\n".join(lines) + "\n"

copy("options.txt", options)
copy("optionsof.txt")
# Solar settings minus the owner's own stuff: friends, party, minigame scores, unlocks, skin choice, packs asked about.
PERSONAL = {"friends": [], "party": [], "best": {}, "unlocked": [], "crosshairPacksAsked": [],
            "skinSource": "Online", "skinName": "", "youLead": True}

def client_settings(text):
    d = json.loads(text)
    d.update(PERSONAL)
    return json.dumps(d, indent=2) + "\n"

def solar_mods(text):
    d = json.loads(text)
    d.pop("crosshair", None)        # the owner's crosshair and saved crosshair library
    return json.dumps(d, indent=2) + "\n"

copy(os.path.join("config", "sun.json"), solar_mods)
for c in ("entityculling.json", "phosphor.json"):
    copy(os.path.join("config", c))
copy(os.path.join("config", "sun-client.json"), client_settings)

mods = []
meta = json.load(open(os.path.join(src, "instance.json")))
for pid, c in meta.get("content", {}).items():
    if c.get("type") == "mod" and os.path.isfile(os.path.join(src, c["file"])):   # enabled (not .jar.disabled)
        mods.append({"projectId": pid, "slug": c.get("slug"), "title": c.get("title")})
if any(f.lower().startswith("optifine") and f.endswith(".jar") for f in os.listdir(os.path.join(src, "mods"))):
    mods.insert(0, {"projectId": "optifine", "slug": "optifine", "title": "OptiFine"})
json.dump({"name": "Max FPS", "mods": mods}, open(os.path.join(out, "instance.json"), "w"), indent=2)
print("sync.py: default instance updated from", src, "->", [m["title"] for m in mods])
