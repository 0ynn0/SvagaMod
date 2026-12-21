"""Public release checks and authenticated publication. No credentials in build jobs."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import urllib.request

UPSTREAM = "reyohoho/ReTwitch-src"
FORK = "0ynn0/SvagaMod"
BASE = "0.5.66-beta"
MIN_CODE = 3200007
REVISION = 6
SUFFIX = f"-svaga{REVISION}"


def version(value):
    m = re.fullmatch(r"([0-9]+)\.([0-9]+)\.([0-9]+)(?:-(alpha|beta|rc)(?:[.-]?([0-9]+))?)?", value)
    if not m:
        raise ValueError(f"Unknown ReTwitch version: {value!r}")
    return (*map(int, m.groups()[:3]), ("alpha", "beta", "rc", None).index(m[4]), int(m[5] or 0))


def apk_url(name):
    version(name)
    return f"https://github.com/{UPSTREAM}/releases/download/v{name}/ReTwitch_{name}.apk"


def metadata(release):
    name = release["tag_name"].removeprefix("v")
    if release["draft"] or release["prerelease"] or release["tag_name"] != "v" + name:
        raise ValueError("Not a public ReTwitch release")
    asset, = [a for a in release["assets"] if a["name"] == f"ReTwitch_{name}.apk"]
    if asset["browser_download_url"] != apk_url(name) or not 0 < asset["size"] < 1024**3:
        raise ValueError("Unrecognised APK")
    digest = asset.get("digest") or ""
    if not re.fullmatch("sha256:[a-f0-9]{64}", digest):
        raise ValueError("Missing or invalid SHA-256")
    return name, digest[7:]


def gh(*args):
    return subprocess.check_output(["gh", *args], text=True)


def api(path):
    if os.getenv("GH_TOKEN"):
        return json.loads(gh("api", "repos/" + path))
    with urllib.request.urlopen("https://api.github.com/repos/" + path, timeout=30) as f:
        return json.load(f)


def previous(releases):
    latest, revision, code = BASE, 3, MIN_CODE
    for release in releases:
        if release["draft"]:
            continue
        match = re.fullmatch(r"svagamod-(.+)-svaga([0-9]*)", release["tag_name"])
        if not match:
            continue
        name = match[1]
        number = int(match[2] or 3)
        if (version(name), number) > (version(latest), revision):
            latest, revision = name, number
        found = re.search(r"^Android versionCode: ([0-9]+)\r?$", release.get("body") or "", re.M)
        if found:
            code = max(code, int(found[1]))
    return latest, revision, code


def check():
    name, digest = metadata(api(UPSTREAM + "/releases/latest"))
    prior, revision, code = previous(api(FORK + "/releases?per_page=100"))
    if version(name) < version(BASE):
        raise ValueError("Unexpected upstream rollback")
    newer = (version(name), REVISION) > (version(prior), revision)
    print(f"ReTwitch {name}, SvagaMod {prior}-svaga{revision}, newer={newer}")
    result = dict(version=name, digest=digest, minimum=code, newer=str(newer).lower())
    if os.getenv("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as out:
            for k, v in result.items():
                print(f"{k}={v}", file=out)
    return result


def sha(path):
    with open(path, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def publish():
    if os.environ["GITHUB_REPOSITORY"] != FORK or os.environ["GITHUB_REF"] != "refs/heads/svagamod":
        raise ValueError("Wrong publication target")
    name = os.environ["VERSION"]
    current = check()
    if name != current["version"] or os.environ["DIGEST"] != current["digest"] or current["newer"] != "true":
        raise ValueError("Release changed while building. Run the new check.")
    tag = "svagamod-" + name + SUFFIX
    assets = ["SvagaMod.apk", "SvagaMod-source.zip", "SHA256SUMS.txt"]
    code = int(Path("versionCode.txt").read_text())
    if code < current["minimum"]:
        raise ValueError("Android downgrade")
    changes = ""
    if name + SUFFIX == "0.5.66-beta-svaga6":
        changes = ("- В Центре зрителя ник отображается выбранным шрифтом. Стили и шрифты видны в списках до выбора.\n"
                   "- Нажмите на образец рядом с HEX, чтобы открыть палитру. В конструкторе ник меняется прямо во время настройки.\n"
                   "- Поддержаны градиенты RGB и RGBA до 128 точек, включая резкие переходы. Точки можно добавлять, дублировать и перемещать.\n"
                   "- В «Оформление ника → Сохранённые оформления» доступны 10 слотов Сваги+ для цветов, градиентов и эффектов. "
                   "Ещё 10 слотов на устройстве сохраняют полный стиль со шрифтом и пресетом. Загрузка меняет только черновик.\n\n")
    notes = (f"SvagaMod {name}{SUFFIX} · Свага+\n\n{changes}"
             f"На базе ReTwitch {name}. Обновления SvagaMod загружаются только из 0ynn0/SvagaMod на GitHub. "
             "Для установки скачайте SvagaMod.apk. Исходники именно этой сборки находятся в SvagaMod-source.zip.\n\n"
             f"Android versionCode: {code}\n\nSHA-256 APK — `{sha(assets[0])}`")
    gh("release", "create", tag, *assets, "--repo", FORK, "--draft", "--target", os.environ["GITHUB_SHA"],
       "--title", "SvagaMod " + name + SUFFIX, "--notes", notes)
    drafts = api(FORK + "/releases?per_page=100")
    draft, = [d for d in drafts if d["tag_name"] == tag and d["draft"]]
    if {a["name"]: a["digest"] for a in draft["assets"]} != {a: "sha256:" + sha(a) for a in assets}:
        raise ValueError("Uploaded assets differ. Inspect the unpublished draft.")
    print(gh("api", "--method", "PATCH", f"repos/{FORK}/releases/{draft['id']}",
             "-F", "draft=false", "-F", "prerelease=false", "-f", "make_latest=true", "--jq", ".html_url"))


if __name__ == "__main__":
    {"check": check, "publish": publish}[sys.argv[1]]()
