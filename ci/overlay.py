"""Apply the upstream delta to the fork in a temporary Git index."""
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

from releases import mod_version, UPSTREAM as SLUG, version as parse_version, sha

ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = f"https://github.com/{SLUG}.git"
MOD = "kitchen/mod/src/tv/retwitch/mod/"
PIN = "ci/upstream.json"
BRANCH = "refs/heads/svagamod"


def git(*args, data=None, index=None):
    env = dict(os.environ)
    if index:
        env["GIT_INDEX_FILE"] = str(index)
    return subprocess.check_output(["git", *args], cwd=ROOT, env=env, input=data)


def rev(ref):
    return git("rev-parse", "--verify", ref).decode().strip()


def fetch(version, depth=1):
    parse_version(version)
    git("fetch", "--no-tags", f"--depth={depth}", UPSTREAM, "refs/tags/v" + version)
    return rev("FETCH_HEAD^{commit}")


def merge(path, base, ours, theirs, version):
    if path == MOD + "BuildInfo.java":
        literal = f'VERSION_NAME = "{version}";'.encode()
        if theirs.count(literal) != 1:
            raise ValueError("Wrong release version")
        pattern = rb'VERSION_NAME = "[^"]+";'
        ours = re.sub(pattern, literal, ours)
        base = re.sub(pattern, literal, base)
        merged = merge_text(path, base, ours, theirs)
        return merged.replace(literal, f'VERSION_NAME = "{mod_version()}";'.encode())
    if path == MOD + "Changelog.java":
        marker = b"private static final String[][] ENTRIES = {\n"
        if any(s.count(marker) != 1 for s in (base, ours, theirs)):
            raise ValueError("Review changelog layout")
        # Strip only the newly prepended upstream entries before the three-way merge.
        # All prior upstream and fork entries must survive subsequent updates.
        first = base.split(marker)[1].splitlines()[0]
        prefix, entries = theirs.split(marker)
        if entries.count(first) != 1 or first not in ours:
            raise ValueError("Review upstream changelog history")
        additions, rest = entries.split(first)
        combined = merge_text(path, base, ours, prefix + marker + first + rest)
        entry = (f'            {{"{mod_version()}",\n'
                 f'                    "Свага+ на базе ReTwitch {version}",\n'
                 f'                    "Svaga+ on ReTwitch {version}"}},\n')
        return combined.replace(marker, marker + entry.encode() + additions, 1)
    return merge_text(path, base, ours, theirs)


def merge_text(path, base, ours, theirs):
    if ours == base:
        return theirs
    if base == theirs or ours == theirs:
        return ours
    with tempfile.TemporaryDirectory() as temp:
        files = []
        for name, value in (("current", theirs), ("base", base), ("svaga", ours)):
            f = Path(temp) / name
            f.write_bytes(value)
            files.append(str(f))
        result = subprocess.run(["git", "merge-file", "-p", *files], capture_output=True)
        if result.returncode:
            raise ValueError(f"Merge conflict in {path}. Review the integration before publishing.")
        return result.stdout


def files(ref):
    result = {}
    for entry in git("ls-tree", "-rz", ref).split(b"\0"):
        if not entry:
            continue
        meta, name = entry.decode().split("\t", 1)
        mode, kind, oid = meta.split()
        if kind != "blob" or mode not in ("100644", "100755"):
            raise ValueError("Unsupported Git entry: " + name)
        result[name] = (mode, oid)
    return result


def blob(value):
    return git("hash-object", "-w", "--stdin", data=value).decode().strip()


def accepted_upstream(path, local, ancestor, target):
    # A fork contribution may have been merged, then revised, between two tags.
    # Only exact matches on the upstream mainline prove the local file was adopted.
    commits = git("log", "--first-parent", "--format=%H", ancestor + ".." + target,
                  "--", path).decode().splitlines()
    for commit in commits:
        entry = git("ls-tree", "-z", commit, "--", path).split(b"\t")[0].decode()
        if entry == f"{local[0]} blob {local[1]}":
            print("Matched upstream history", path, commit)
            return True
    return False


def integrate(index, ancestor, target, version):
    base, ours, upstream = map(files, (ancestor, "HEAD", target))
    git("read-tree", "HEAD", index=index)
    for path in sorted(base.keys() | upstream.keys()):
        old, local, new = base.get(path), ours.get(path), upstream.get(path)
        if old == new or local == new or path.startswith((".github/", "ci/")):
            continue
        if path.startswith((".", "kitchen/kitchen/")) or path in ("kitchen/svaga_release.py", "kitchen/ChatPreferencesPatch.java"):
            raise ValueError("Review build or repository configuration: " + path)
        if local != old and not (local and new and local[0] == new[0] and
                                 accepted_upstream(path, local, ancestor, target)):
            if not (old and local and new) or old[0] != new[0]:
                raise ValueError("Review conflicting creation, removal or mode change: " + path)
            values = [git("cat-file", "blob", item[1]) for item in (old, local, new)]
            new = (local[0], blob(merge(path, *values, version)))
        if new:
            git("update-index", "--add", "--cacheinfo", *new, path, index=index)
        else:
            git("update-index", "--force-remove", "--", path, index=index)


def prepare(dest, version, digest):
    if not re.fullmatch("[a-f0-9]{64}", digest):
        raise ValueError("Invalid upstream digest")
    pin = json.loads(git("show", "HEAD:" + PIN))
    previous = pin["version"]
    if parse_version(version) < parse_version(previous):
        raise ValueError("Unexpected upstream rollback")
    ancestor = fetch(previous)
    if ancestor != pin["commit"]:
        raise ValueError("Unexpected baseline")
    target = ancestor if version == previous else fetch(version, depth=64)
    if target != ancestor:
        # Refuse unrelated or truncated histories before matching an accepted PR.
        if ancestor not in git("rev-list", "--first-parent", target).decode().splitlines():
            raise ValueError("Pinned release is not in the fetched ReTwitch mainline")
    if target == ancestor and digest != pin["sha256"]:
        raise ValueError("APK replaced under the same tag")
    dest.mkdir(parents=True, exist_ok=False)
    with tempfile.TemporaryDirectory() as temp:
        index = Path(temp) / "index"
        integrate(index, ancestor, target, version)
        if version != previous:
            for path, replacements in (
                ("kitchen/svaga_release.py", [(previous, version), (pin["sha256"], digest)]),
                ("SVAGAMOD.md", [(previous, version), (ancestor, target)]),
            ):
                text = git("show", ":" + path, index=index).decode()
                for old, new in replacements:
                    if old not in text:
                        raise ValueError("Missing version reference in " + path)
                    text = text.replace(old, new)
                git("update-index", "--cacheinfo", "100644", blob(text.encode()), path, index=index)
            pin = dict(version=version, commit=target, sha256=digest)
            content = (json.dumps(pin, indent=2) + "\n").encode()
            git("update-index", "--cacheinfo", "100644", blob(content), PIN, index=index)
        tree = git("write-tree", index=index).decode().strip()
        git("checkout-index", "-a", "--prefix=" + str(dest) + "/", index=index)
    validate(dest)
    # Identical ZIP across fresh build and publish runners, including file times.
    timestamp = git("show", "-s", "--format=%ct", "HEAD").decode().strip()
    git("archive", "--format=zip", "--mtime=@" + timestamp, "--prefix=SvagaMod/",
        "-o", str(dest.parent / "SvagaMod-source.zip"), tree)
    print("Upstream", target, "source tree", tree)
    return tree


def validate(dest):
    if f'VERSION_NAME = "{mod_version()}";' not in (dest / MOD / "BuildInfo.java").read_text():
        raise ValueError("Source version mismatch")
    settings = (dest / MOD / "SettingsHook.java").read_text()
    for toggle in ("VOD_UNMUTE", "VOD_MUTED_MARKS"):
        if settings.count(f"s.toggle(Toggles.{toggle});") != 1:
            raise ValueError("Missing or repeated player setting: " + toggle)
    for path, hook in (("SettingsHook", "TributeGifts.settingsRow"), ("ChatPreference", "TributeGifts.setEnabled"),
                       ("ChannelDrops", "nativeTitle"), ("ChannelDrops", "nativeAction"),
                       ("ModLogs", "TributeClaims.onMessage"), ("UiHider", "TributeGifts.resume"),
                       ("SettingsHook", "SvagaHub.open"), ("SettingsHook", "PersonalStats::show"),
                       ("SettingsHook", "Toggles.VOD_UNMUTE"), ("UsherHook", "Toggles.VOD_UNMUTE"),
                       ("LiveRecord", "VodUnmute.preferOriginal"), ("VodDownload", "VodUnmute.open"),
                       ("ads/VaftServer", "VodUnmute.media"), ("ads/VaftServer", "VodUnmute.serve"),
                       ("UiHider", "VodSeekMarks.bind"), ("VodTimeline", "VodUnmute.available"),
                       ("SettingsPreview", "vodAudioBar()"), ("Toggles", "SettingsPreview.P_VOD_UNMUTE"),
                       ("SettingsHook", "Toggles.VOD_MUTED_MARKS"), ("UsherHook", "Toggles.VOD_MUTED_MARKS"),
                       ("UiHider", "SvagaRewards.bindSheet"), ("UiHider", "RewardStreak.bind"),
                       ("RewardMenu", "RewardStreak.fromSheet"), ("RewardMenu", "new RewardInput("),
                       ("RewardMenu", "syncEarnBalance()"), ("RewardMenu", "addView(balanceLabel()"),
                       ("PlayerHook", "PersonalStats.theatre"), ("RewardStatus", "SvagaRewards.bind"),
                       ("SvagaRating", "SvagaHub.copy"), ("SvagaEditor", "randomize("), ("ChannelTracker", "SvagaChat.update"),
                       ("ViewerCardDetails", "SvagaRating.attach"), ("emotes/RteBadgeSpan", "SvagaChat.badges"),
                       ("emotes/NickPaint", "combine(viewer"), ("emotes/SvagaChat", "RteBadgeStore.getSevenTvPaint"),
                       ("emotes/SvagaChat", "TwitchColors.find"), ("emotes/CardCosmetics", "TwitchColors.find"),
                       ("emotes/ChatDecor", "SvagaChat.markMention"), ("emotes/CardCosmetics", "SvagaChat.resolveName"),
                       ("emotes/EmoteChatHook", "SvagaChat.refresh"), ("emotes/ChatCosmetics", "SvagaChat.mark"),
                       ("SvagaSession", "viewerToken(response)"), ("ModUpdate", "SvagaReleases.LATEST")):
        if hook not in (dest / MOD / (path + ".java")).read_text():
            raise ValueError("Missing integration: " + hook)
    for filename in ("ModUpdate", "UpdateDownloadJob", "UpdateApk", "SvagaReleases"):
        text = (dest / MOD / (filename + ".java")).read_text().lower()
        if any(s in text for s in ("yandex", "reyohoho/retwitch-src", "emoteproxy")):
            raise ValueError(f"Unexpected update provider in {filename}")


def push_tree(tree, parent, version):
    # checkout runs with persist-credentials disabled. Only this job has contents:write.
    auth = ("-c", "credential.helper=", "-c", "credential.helper=!gh auth git-credential")
    remote = git(*auth, "ls-remote", "--exit-code", "origin", BRANCH).decode().split()[0]
    if remote != parent:
        raise ValueError("svagamod advanced during build. Run the new check.")
    if tree == rev("HEAD^{tree}"):
        return parent
    commit = git("-c", "user.name=github-actions[bot]",
                 "-c", "user.email=41898282+github-actions[bot]@users.noreply.github.com",
                 "commit-tree", tree, "-p", parent, "-m",
                 f"Sync ReTwitch {version} for SvagaMod {mod_version()}").decode().strip()
    git(*auth, "push", "origin", commit + ":" + BRANCH)
    return commit


def publish_sources(version, digest):
    parent = os.environ["GITHUB_SHA"]
    if rev("HEAD") != parent:
        raise ValueError("Wrong publication checkout")
    # Rebuild from trusted Git objects. Never run or commit code from the artifact.
    with tempfile.TemporaryDirectory() as work:
        tree = prepare(Path(work) / "src", version, digest)
        if sha(Path(work) / "SvagaMod-source.zip") != sha("SvagaMod-source.zip"):
            raise ValueError("Source archive differs from the release tree")
    return push_tree(tree, parent, version)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve(), os.environ["VERSION"], os.environ["DIGEST"])
