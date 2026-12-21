"""Build SvagaMod from the exact published 0.5.66-beta host, without reapplying patches."""
import hashlib
import os
from pathlib import Path
import re
import struct
import subprocess
import sys
import zipfile

from kitchen.config import WORK_DIR, load_env
from kitchen.mod_builder import build_mod_dex

RELEASE_SHA = "08d7b1f341733d65c8d19e98bdd48bae85c2b760b82aa38ba293a1f51e59cbbe"
PACKAGE = "ru.chatmods.SvagaMod"


def dex_api(dex):
    """Read class definitions and the method/field references of the DEX header tables."""
    def num(at):
        return struct.unpack_from("<I", dex, at)[0]

    def rows(header, width):
        start = num(header + 4)
        return range(start, start + num(header) * width, width)

    def string(pos):
        while dex[pos] >= 128:
            pos += 1
        return dex[pos+1:dex.index(b'\0', pos+1)]

    strings = [string(num(i)) for i in rows(56, 4)]
    types = [strings[num(i)] for i in rows(64, 4)]
    protos = []
    for i in rows(72, 12):
        pos = num(i+8)
        args = struct.unpack_from(f"<{num(pos)}H", dex, pos+4) if pos else ()
        protos.append((types[num(i+4)], tuple(types[j] for j in args)))
    refs = []
    for header, signatures in [(80, types), (88, protos)]:
        members = []
        for i in rows(header, 8):
            owner, signature, name = struct.unpack_from("<HHI", dex, i)
            members.append((types[owner], strings[name], signatures[signature]))
        refs.append(members)

    def leb():
        nonlocal offset
        value = shift = 0
        while True:
            byte = dex[offset]
            offset += 1
            value |= (byte & 127) << shift
            if byte < 128:
                return value
            shift += 7

    defined, classes = set(), set()
    for i in rows(96, 32):
        classes.add(types[num(i)])
        offset = num(i + 24)
        if offset:
            counts = [leb() for _ in range(4)]
            for kind, count in enumerate(counts):
                index = 0
                for _ in range(count):
                    index += leb()
                    flags = leb()
                    if kind >= 2:
                        leb()
                    if flags & 1:
                        defined.add(refs[kind // 2][index])
    return classes, defined, {ref for table in refs for ref in table if ref[0].startswith(b"Ltv/retwitch/mod/")}


def check(host, extension):
    original = dex_api(host.read("classes8.dex"))[0]
    classes, public, _ = dex_api(extension)
    missing = {c for c in original - classes if not re.search(rb"\$[0-9]+;", c)}
    if missing:
        raise ValueError(f"Missing original classes: {sorted(missing)[:10]}")
    refs = set()
    for name in host.namelist():
        if re.fullmatch(r"classes[2-7]?\.dex", name):
            code = host.read(name)
            if b"Ltv/retwitch/mod/" in code:
                refs.update(dex_api(code)[2])
    if not refs or refs - public:
        raise ValueError(f"Unresolved host calls: {refs - public}")
    print(f"Verified {len(refs)} host references, {len(classes)} extension classes")


def align(apk, dex, tools):
    if hashlib.sha256(apk.read_bytes()).hexdigest() != RELEASE_SHA:
        raise ValueError("Expected ReTwitch_0.5.66-beta.apk from reyohoho/ReTwitch-src")
    unsigned = WORK_DIR / "svaga-unsigned.apk"
    aligned = WORK_DIR / "svaga-aligned.apk"
    with zipfile.ZipFile(apk) as src, zipfile.ZipFile(unsigned, "w") as dst:
        check(src, dex)
        for info in src.infolist():
            name = info.filename
            if re.fullmatch(r"META-INF/[^/]+\.(SF|RSA|MF|DSA|EC)", name):
                continue
            data = src.read(info)
            if name == "classes8.dex":
                data = dex
            if name in ("AndroidManifest.xml", "resources.arsc"):
                # This pinned build has UTF-16 package strings and a single UTF-8 app label.
                # Equal byte lengths preserve string-pool offsets and resource IDs.
                data = data.replace("ru.reyohoho.ReTwitch".encode("utf-16le"), PACKAGE.encode("utf-16le"))
                if name == "resources.arsc":
                    if data.count(b"ReTwitch") != 1:
                        raise ValueError("Unexpected app label")
                    data = data.replace(b"ReTwitch", b"SvagaMod")
            info.extra = b""
            dst.writestr(info, data)
    subprocess.run([tools / "zipalign", "-P", "16", "-f", "4", unsigned, aligned], check=True)
    return aligned


def sign(apk, aligned, tools, output):
    subprocess.run([tools / "apksigner", "sign", "--ks", os.environ["SVAGA_KEYSTORE"],
                    "--ks-pass", "env:SVAGA_PASSWORD", "--out", output, aligned], check=True)
    subprocess.run([tools / "apksigner", "verify", "--verbose", output], check=True)
    subprocess.run([tools / "zipalign", "-P", "16", "-c", "4", output], check=True)
    with zipfile.ZipFile(apk) as src, zipfile.ZipFile(output) as dst:
        for i in range(1, 8):
            name = "classes" + (str(i) if i > 1 else "") + ".dex"
            if src.read(name) != dst.read(name):
                raise ValueError(f"Host changed: {name}")
    print(output)


def assemble(apk, dex, tools, output):
    sign(apk, align(apk, dex, tools), tools, output)


if __name__ == "__main__":
    env = load_env()
    info = Path(__file__).parent / "mod/src/tv/retwitch/mod/BuildInfo.java"
    version = re.search(r'VERSION_NAME = "([0-9]+\.[0-9]+\.[0-9]+)";', info.read_text())
    if not version:
        raise ValueError("Missing SvagaMod version")
    assemble(Path(sys.argv[1]), build_mod_dex(env).read_bytes(), env.d8.parent, WORK_DIR / f"SvagaMod-{version[1]}.apk")
