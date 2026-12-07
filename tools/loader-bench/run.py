#!/usr/bin/env python3
"""Forge vs Legacy Fabric FPS bench for 1.8.9 on native arm64.

Both runs use the same Java, JVM flags, arm64 LWJGL, natives, window size and options.txt; only the loader
(and the libraries it needs) differ. Each instance holds just its bench mod (tools/loader-bench/forge|fabric).
Usage: run.py <forge-cmd.txt> <rounds>   (forge-cmd.txt = a captured `ps` line of a launcher-started Forge game)
"""
import json, os, re, shlex, subprocess, sys, time, urllib.request

DATA = os.path.expanduser("~/Library/Application Support/SunClient")
LIBS = os.path.join(DATA, "libraries")
ARM_JAVA = "/Library/Java/JavaVirtualMachines/zulu-8.jdk/Contents/Home/bin/java"
ARM_NATIVES = os.path.join(DATA, "natives-arm64")
ARM_LWJGL = [os.path.join(ARM_NATIVES, "java", "lwjgl.jar"), os.path.join(ARM_NATIVES, "java", "lwjgl_util.jar")]
FABRIC_PROFILE = "https://meta.legacyfabric.net/v2/versions/loader/1.8.9/0.20.1/profile/json"
FABRIC_LIBS = os.path.join(DATA, "cache", "loader-bench-libs")


def parse_forge(path):
    s = open(path).read().strip()
    pre, rest = s.split(" -cp ", 1)
    cp, tail = rest.split(" net.minecraft.launchwrapper.Launch ", 1)
    # JVM flags (paths contain spaces, so split on " -" before each flag)
    flags = re.split(r" (?=-)", pre)
    java, flags = flags[0], flags[1:]
    return flags, cp.split(":"), tail


def game_args(tail, gamedir, version):
    a = re.split(r" (?=--)", tail)
    out = []
    for item in a:
        k, _, v = item.partition(" ")
        if k == "--tweakClass":
            continue
        if k == "--gameDir":
            v = gamedir
        if k == "--version":
            v = version
        out += [k, v]
    return out


def jvm(flags):
    out = []
    for f in flags:
        if f.startswith("-Djava.library.path="):
            f = "-Djava.library.path=" + ARM_NATIVES
        out.append(f)
    return [ARM_JAVA] + out


def arm_cp(cp):
    out = []
    for e in cp:
        if "/org/lwjgl/lwjgl/lwjgl/" in e: e = ARM_LWJGL[0]
        elif "/org/lwjgl/lwjgl/lwjgl_util/" in e: e = ARM_LWJGL[1]
        out.append(e)
    return out


FORGE_ONLY = ("/net/minecraftforge/", "/net/minecraft/launchwrapper/", "/org/ow2/asm/asm-all/", "/com/typesafe/",
              "/org/scala-lang/", "/lzma/lzma/", "/java3d/vecmath/", "/net/sf/trove4j/", "/jline/jline/")


def fabric_cp(forge_cp):
    vanilla = [e for e in arm_cp(forge_cp) if not any(x in e for x in FORGE_ONLY)]
    prof = json.load(urllib.request.urlopen(FABRIC_PROFILE, timeout=30))
    extra = []
    for lib in prof["libraries"]:
        g, a, v = lib["name"].split(":")
        if g.startswith("org.lwjgl"):
            continue                                  # same arm64 LWJGL as Forge
        rel = "%s/%s/%s/%s-%s.jar" % (g.replace(".", "/"), a, v, a, v)
        dest = os.path.join(FABRIC_LIBS, rel)
        if not os.path.isfile(dest):
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            urllib.request.urlretrieve(lib["url"].rstrip("/") + "/" + rel, dest)
        extra.append(dest)
    return extra + vanilla, prof["mainClass"]


ORNITHE_PROFILE = "https://meta.ornithemc.net/v3/versions/fabric-loader/1.8.9/0.20.1/profile/json"
JAVA25 = "/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home/bin/java"


def ornithe_cmd(flags, forge_cp, tail, gamedir):
    """The OneClient Performance setup: Ornithe (Calamus gen 2) on Java 25, Pylon brings LWJGL 3."""
    vanilla = [e for e in arm_cp(forge_cp) if not any(x in e for x in FORGE_ONLY)]
    prof = json.load(urllib.request.urlopen(ORNITHE_PROFILE, timeout=30))
    extra = []
    for lib in prof["libraries"]:
        g, a, v = lib["name"].split(":")
        rel = "%s/%s/%s/%s-%s.jar" % (g.replace(".", "/"), a, v, a, v)
        dest = os.path.join(FABRIC_LIBS, rel)
        if not os.path.isfile(dest):
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            urllib.request.urlretrieve(lib["url"].rstrip("/") + "/" + rel, dest)
        extra.append(dest)
    jflags = [f for f in jvm(flags)[1:]]
    # 1.8.9's log4j 2.0-beta9 is too old for the Ornithe mods: use 2.17.1 like newer Minecraft versions
    l4j = os.path.join(FABRIC_LIBS, "org/apache/logging/log4j")
    vanilla = [os.path.join(l4j, "log4j-api/2.17.1/log4j-api-2.17.1.jar") if "/log4j-api/" in e
               else os.path.join(l4j, "log4j-core/2.17.1/log4j-core-2.17.1.jar") if "/log4j-core/" in e
               else os.path.join(FABRIC_LIBS, "com/google/code/gson/gson/2.11.0/gson-2.11.0.jar") if "/gson/" in e else e for e in vanilla]
    # newer libraries the Ornithe mods expect (modern Minecraft ships them)
    for rel in ("it/unimi/dsi/fastutil/8.5.15/fastutil-8.5.15.jar", "org/slf4j/slf4j-api/2.0.16/slf4j-api-2.0.16.jar"):
        extra.append(os.path.join(FABRIC_LIBS, rel))
    return [JAVA25, "-XstartOnFirstThread", "--enable-native-access=ALL-UNNAMED"] + prof["arguments"]["jvm"] + jflags \
        + ["-cp", ":".join(extra + vanilla), prof["mainClass"]] + game_args(tail, gamedir, "1.8.9")


def run(name, cmd, gamedir):
    bench = os.path.join(gamedir, "bench.txt")
    if os.path.exists(bench): os.remove(bench)
    opts = os.path.join(gamedir, "options.txt")          # bench games stay silent
    if os.path.exists(opts):
        o = re.sub(r"(?m)^soundCategory_master:.*$", "soundCategory_master:0.0", open(opts).read())
        open(opts, "w").write(o)
    log = open(os.path.join(gamedir, "bench-run.log"), "w")
    t = time.time()
    p = subprocess.Popen(cmd, cwd=gamedir, stdout=log, stderr=subprocess.STDOUT)
    try:
        p.wait(timeout=240)
    except subprocess.TimeoutExpired:
        p.kill()
    res = open(bench).read() if os.path.exists(bench) else "FAILED (see %s)\n" % log.name
    print("== %s (%.0f s)\n%s" % (name, time.time() - t, res), flush=True)
    return res


def main():
    flags, cp, tail = parse_forge(sys.argv[1])
    rounds = int(sys.argv[2]) if len(sys.argv) > 2 else 3
    fdir = os.path.join(DATA, "instances", "bench-forge")
    bdir = os.path.join(DATA, "instances", "bench-fabric")
    forge = jvm(flags) + ["-cp", ":".join(arm_cp(cp)), "net.minecraft.launchwrapper.Launch"] \
        + game_args(tail, fdir, "1.8.9-forge") + ["--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker"]
    fcp, main_class = fabric_cp(cp)
    fabric = jvm(flags) + ["-cp", ":".join(fcp), main_class] + game_args(tail, bdir, "1.8.9")
    odir = os.path.join(DATA, "instances", "bench-oneclient")
    ornithe = ornithe_cmd(flags, cp, tail, odir)
    only = os.environ.get("BENCH_ONLY", "forge,fabric,ornithe").split(",")
    results = {k: [] for k in only}
    for r in range(rounds):
        order = [x for x in [("forge", forge, fdir), ("fabric", fabric, bdir), ("ornithe", ornithe, odir)] if x[0] in only]
        order = order[r % len(order):] + order[:r % len(order)]   # rotate who goes first
        for name, cmd, d in order:
            results[name].append(run("%s round %d" % (name, r + 1), cmd, d))
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "results.txt")
    with open(out, "w") as w:
        for k, v in results.items():
            w.write("## %s\n%s\n" % (k, "\n".join(v)))
    print("saved", out)


if __name__ == "__main__":
    main()
