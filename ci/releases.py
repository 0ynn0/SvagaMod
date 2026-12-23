"""Public release checks and authenticated publication. No credentials in build jobs."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import urllib.request

UPSTREAM = "reyohoho/ReTwitch-src"
FORK = "0ynn0/SvagaMod"
BASE = "0.5.66-beta"
MIN_CODE = 3200007
REVISION = (16, 5)  # minor, patch
PATCH = r"(0|[1-9][0-9]{0,8})"


def mod_number(revision):
    return f"0.{revision[0]}.{revision[1]}"


def mod_version():
    value = os.environ["MOD_VERSION"]
    if not re.fullmatch(r"0\.[1-9][0-9]{0,8}\." + PATCH, value):
        raise ValueError("Invalid SvagaMod version")
    return value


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
    latest, revision, code = BASE, (3, 0), MIN_CODE
    for release in releases:
        if release["draft"]:
            continue
        tag = release["tag_name"]
        # GitHub orders same-day tags as text. Only archives 5–9 use a leading zero.
        match = re.fullmatch(r"svaga-0\.(0[5-9]|[1-9][0-9]{0,8})\." + PATCH, tag)
        body = release.get("body") or ""
        if match:
            number = (int(match[1]), int(match[2]))
            if number <= (10, 0):
                name = BASE
            else:
                found = re.search(r"^ReTwitch: ([0-9A-Za-z.-]+)\r?$", body, re.M)
                if not found:
                    raise ValueError(f"No upstream version in {tag}")
                name = found[1]
        else:
            legacy = re.fullmatch(r"svagamod-(.+)-svaga([0-9]*)", tag)
            if not legacy:
                continue
            name, number = legacy[1], (int(legacy[2] or 3), 0)
        version(name)
        if number > revision:
            latest, revision = name, number
        found = re.search(r"^Android versionCode: ([0-9]+)\r?$", release.get("body") or "", re.M)
        if found:
            code = max(code, int(found[1]))
    return latest, revision, code


def check():
    name, digest = metadata(api(UPSTREAM + "/releases/latest"))
    releases = api(FORK + "/releases?per_page=100")
    prior, revision, code = previous(releases)
    if version(name) < version(BASE):
        raise ValueError("Unexpected upstream rollback")
    newer = version(name) > version(prior) or (version(name) == version(prior) and REVISION > revision)
    # Preserve the downgrade check without exposing Android build metadata in release notes.
    if newer and revision >= (16, 0):
        tag = "svaga-" + mod_number(revision)
        last = next(r for r in releases if r["tag_name"] == tag and not r["draft"])
        if "Android versionCode:" not in (last.get("body") or ""):
            sums = gh("release", "download", tag, "--repo", FORK, "--pattern", "SHA256SUMS.txt", "--output", "-")
            found = re.search(r"^# Android versionCode: ([0-9]+)\r?$", sums, re.M)
            if found:
                code = max(code, int(found[1]))
    # Automatic upstream upgrades start a new minor. Local fixes can bump just the patch.
    number = revision
    if version(name) > version(prior):
        number = max(REVISION, (revision[0] + 1, 0))
    elif newer:
        number = REVISION
    print(f"ReTwitch {name}, SvagaMod {mod_number(revision)} -> {mod_number(number)}, newer={newer}")
    result = dict(version=name, mod_version=mod_number(number), digest=digest, minimum=code, newer=str(newer).lower())
    if os.getenv("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a") as out:
            for k, v in result.items():
                print(f"{k}={v}", file=out)
    return result


def sha(path):
    with open(path, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def verify_order(tag):
    # The Latest badge and the first public entry are independent on GitHub.
    # Retry while a newly published draft is propagating.
    for delay in (0, 3, 10, 20):
        if delay:
            time.sleep(delay)
        releases = api(FORK + "/releases?per_page=100")
        top = next((r["tag_name"] for r in releases if not r["draft"]), None)
        latest = api(FORK + "/releases/latest")["tag_name"]
        if top == latest == tag:
            print("First public release and Latest:", tag)
            return
    raise RuntimeError(f"Published {tag} but first release is {top} and Latest is {latest}. Check GitHub release ordering.")


def publish():
    if os.environ["GITHUB_REPOSITORY"] != FORK or os.environ["GITHUB_REF"] != "refs/heads/svagamod":
        raise ValueError("Wrong publication target")
    name = os.environ["VERSION"]
    current = check()
    if name != current["version"] or os.environ["DIGEST"] != current["digest"] or current["newer"] != "true":
        raise ValueError("Release changed while building. Run the new check.")
    mod = mod_version()
    if current["mod_version"] != mod:
        raise ValueError("SvagaMod version changed during build")
    tag = "svaga-" + mod
    apk = f"SvagaMod-{mod}.apk"
    assets = [apk, "SvagaMod-source.zip", "SHA256SUMS.txt"]
    code = int(Path("versionCode.txt").read_text())
    if code < current["minimum"]:
        raise ValueError("Android downgrade")
    changes = ("- Если в настройках включён пункт «Избранное и очередь наград», вкладки видны сразу. При повторном открытии меню на том же стриме список наград обновляется в фоне.\n"
               "- Исправлена ошибка, из-за которой на панели серии просмотров не появлялся крестик. Нажмите его, чтобы скрыть панель до следующего открытия стрима.\n"
               "- Из карточки награды убрано подробное описание повторных попыток. Отложенная отправка работает по-прежнему.\n"
               "\n" if mod == "0.16.5" else "")
    notes = f"SvagaMod {mod} · Свага+\n\n{changes}ReTwitch: {name}"
    gh("release", "create", tag, *assets, "--repo", FORK, "--draft", "--target", os.environ["GITHUB_SHA"],
       "--title", tag, "--notes", notes)
    drafts = api(FORK + "/releases?per_page=100")
    draft, = [d for d in drafts if d["tag_name"] == tag and d["draft"]]
    if {a["name"]: a["digest"] for a in draft["assets"]} != {a: "sha256:" + sha(a) for a in assets}:
        raise ValueError("Uploaded assets differ. Inspect the unpublished draft.")
    print(gh("api", "--method", "PATCH", f"repos/{FORK}/releases/{draft['id']}",
             "-F", "draft=false", "-F", "prerelease=false", "-f", "make_latest=true", "--jq", ".html_url"))
    verify_order(tag)


if __name__ == "__main__":
    {"check": check, "publish": publish}[sys.argv[1]]()
