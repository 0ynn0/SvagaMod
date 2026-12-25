"""Package a tested DEX on a separate runner. Only the sign step receives the key."""
import base64
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile

from releases import MIN_CODE, apk_url, sha, mod_version

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "kitchen"))
import svaga_release as pack

UPSTREAM = "9995fdf9fbec4d0003fd1cb031a60fa0675fe162fcb6cf4e68a2e33d92837721"
SVAGA = "b03b1cf626ab9ed0111c20f169f050d06db6580414008e9d5510eedca2034f77"
TOOLS = Path(os.environ["RETWITCH_D8"]).parent
ORIGINAL = Path("upstream.apk")
OUTPUT = Path(f"SvagaMod-{mod_version()}.apk")
pack.WORK_DIR = Path.cwd()


def verify(path, cert, package):
    output = subprocess.check_output([TOOLS / "apksigner", "verify", "--print-certs", path], text=True)
    found = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-f]{64})$", output, re.M)
    if found != [cert]:
        raise ValueError("Unexpected signing certificate")
    header = subprocess.check_output([TOOLS / "aapt", "dump", "badging", path], text=True).splitlines()[0]
    m = re.match(r"package: name='([^']+)' versionCode='([0-9]+)'", header)
    if not m or m[1] != package or int(m[2]) < int(os.environ["MINIMUM"]):
        raise ValueError("Wrong package or Android downgrade")
    return int(m[2])


def prepare():
    name = os.environ["VERSION"]
    url = apk_url(name)
    if not ORIGINAL.exists():
        subprocess.run(["curl", "--proto", "=https", "-fsSL", "--retry", "3", "--max-time", "300",
                        "-o", str(ORIGINAL), url], check=True)
    pack.RELEASE_SHA = os.environ["DIGEST"]
    if sha(ORIGINAL) != pack.RELEASE_SHA:
        raise ValueError("GitHub digest mismatch")
    code = verify(ORIGINAL, UPSTREAM, "ru.reyohoho.ReTwitch")
    Path("versionCode.txt").write_text(str(code))
    dex = Path("classes.dex").read_bytes()
    classes = pack.dex_api(dex)[0]
    for cls in ("ChatPreference", "TributeGifts", "TributeSession", "TributeMiniApp", "SvagaApi", "SvagaHub", "SvagaSession", "SvagaSession$Login", "SvagaEditor",
                "RewardCatalog", "RewardMenu", "RewardFavoriteDrag", "RewardOrders", "SvagaRewards", "PersonalStats",
                "VodUnmute", "VodTimeline", "VodSeekMarks",
                "SvagaRating", "SvagaReleases", "SvagaGradientPage", "SvagaGradient", "SvagaColor", "SvagaSlots", "emotes/SvagaChat", "emotes/SvagaStyle"):
        if f"Ltv/retwitch/mod/{cls};".encode() not in classes:
            raise ValueError("Missing feature: " + cls)
    if mod_version().encode() not in dex:
        raise ValueError("Wrong mod version")
    with zipfile.ZipFile("SvagaMod-source.zip") as src:
        if src.testzip() or any("/keystore/" in p or p.endswith((".p12", ".pass", ".jks", ".apk"))
                               for p in src.namelist()):
            raise ValueError("Invalid source archive")
        info = src.read("SvagaMod/kitchen/mod/src/tv/retwitch/mod/BuildInfo.java")
        if f'VERSION_NAME = "{mod_version()}";'.encode() not in info:
            raise ValueError("Source version mismatch")
    pack.align(ORIGINAL, dex, TOOLS)


def sign():
    with tempfile.TemporaryDirectory() as tmp:
        key = Path(tmp) / "signing.p12"
        key.write_bytes(base64.b64decode(os.environ.pop("SVAGA_KEYSTORE_B64"), validate=True))
        key.chmod(0o600)
        os.environ["SVAGA_KEYSTORE"] = str(key)
        if not key.stat().st_size or not os.environ.get("SVAGA_PASSWORD"):
            raise ValueError("Missing signing secrets")
        pack.sign(ORIGINAL, Path("svaga-aligned.apk"), TOOLS, OUTPUT)


def check():
    code = verify(OUTPUT, SVAGA, pack.PACKAGE)
    if code != int(Path("versionCode.txt").read_text()):
        raise ValueError("Android versionCode changed")
    with zipfile.ZipFile(OUTPUT) as apk:
        if apk.testzip() or apk.read("classes8.dex") != Path("classes.dex").read_bytes():
            raise ValueError("Archive verification failed")
    sums = "".join(f"{sha(p)}  {p}\n" for p in (OUTPUT, "SvagaMod-source.zip"))
    if code > MIN_CODE:
        sums += f"# Android versionCode: {code}\n"
    Path("SHA256SUMS.txt").write_text(sums)
    print(sums)


if __name__ == "__main__":
    {"prepare": prepare, "sign": sign, "check": check}[sys.argv[1]]()
