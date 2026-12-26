"""Rebase SvagaMod's adaptations against a pinned common ancestor in a clean clone."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile

from releases import mod_version, BASE, UPSTREAM as SLUG, version as parse_version

ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = f"https://github.com/{SLUG}.git"
ANCESTOR = "46823922540c14bd5b69690226ad324b50d26439"
MOD = "kitchen/mod/src/tv/retwitch/mod/"
PATHS = ("kitchen/kitchen/deps.py", "kitchen/kitchen/mod_builder.py", "kitchen/mod", "kitchen/retwitch-patches/src/PackageNamePatch.kt",
         "kitchen/ChatPreferencesPatch.java", "kitchen/svaga_release.py", "SVAGAMOD.md", "README.md")


def git(*args, cwd=ROOT):
    return subprocess.check_output(["git", *args], cwd=cwd)


def merge(path, base, ours, theirs, version):
    if path == MOD + "BuildInfo.java":
        literal = f'VERSION_NAME = "{version}";'.encode()
        if theirs.count(literal) != 1:
            raise ValueError("Wrong release version")
        return theirs.replace(literal, f'VERSION_NAME = "{mod_version()}";'.encode())
    if path == MOD + "Changelog.java":
        marker = b"private static final String[][] ENTRIES = {\n"
        if theirs.count(marker) != 1 or ours.count(marker) != 1:
            raise ValueError("Review changelog layout")
        history = ours.split(marker)[1].split(f'            {{"{BASE}",'.encode())[0]
        if version == BASE:
            return ours
        entry = (f'            {{"{mod_version()}",\n'
                 f'                    "Свага+ на базе ReTwitch {version}",\n'
                 f'                    "Svaga+ on ReTwitch {version}"}},\n')
        original = f'            {{"{BASE}",'.encode()
        return theirs.replace(marker, marker + entry.encode()).replace(original, history + original, 1)
    if base == theirs:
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


def prepare(dest, version, digest):
    parse_version(version)
    tag = "v" + version
    git("init", "--quiet", str(dest))
    git("fetch", "--no-tags", "--depth=1", UPSTREAM, "refs/tags/" + tag, cwd=dest)
    git("checkout", "--quiet", "--detach", "FETCH_HEAD", cwd=dest)
    git("fetch", "--no-tags", "--depth=1", UPSTREAM, "refs/tags/v" + BASE)
    if git("rev-parse", "FETCH_HEAD").decode().strip() != ANCESTOR:
        raise ValueError("Unexpected baseline")
    commit = git("rev-parse", "HEAD", cwd=dest).decode().strip()
    if git("rev-parse", "HEAD:kitchen/kitchen", cwd=dest) != git("rev-parse", ANCESTOR + ":kitchen/kitchen"):
        raise ValueError("ReTwitch build tools changed. Review before publishing.")
    if any(p.is_symlink() for p in dest.rglob("*")):
        raise ValueError("Unexpected symlink in source tree")
    changed = git("diff", "--no-renames", "--name-only", "-z", ANCESTOR, "HEAD", "--", *PATHS)
    for path in changed.decode().strip("\0").split("\0"):
        source, out = ROOT / path, dest / path
        if not source.is_file() or source.is_symlink():
            raise ValueError("Review removed or linked file: " + path)
        out.parent.mkdir(parents=True, exist_ok=True)
        ours = source.read_bytes()
        if git("ls-tree", ANCESTOR, "--", path):
            base = git("show", ANCESTOR + ":" + path)
            ours = merge(path, base, ours, out.read_bytes(), version)
        elif out.exists():
            # A feature contributed upstream can now be present on both sides.
            if out.is_file() and out.read_bytes() == ours:
                continue
            raise ValueError("New file exists upstream: " + path)
        out.write_bytes(ours)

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
    script = dest / "kitchen/svaga_release.py"
    script.write_text(script.read_text().replace(BASE, version).replace(
        "08d7b1f341733d65c8d19e98bdd48bae85c2b760b82aa38ba293a1f51e59cbbe", digest))
    doc = dest / "SVAGAMOD.md"
    doc.write_text(doc.read_text().replace(BASE, version).replace(ANCESTOR, commit))
    git("add", "-f", "--", *PATHS, cwd=dest)
    tree = git("write-tree", cwd=dest).decode().strip()
    git("archive", "--format=zip", "--prefix=SvagaMod/", "-o", str(dest.parent / "SvagaMod-source.zip"), tree, cwd=dest)
    print("Upstream", commit, "source tree", tree)


if __name__ == "__main__":
    prepare(Path(sys.argv[1]).resolve(), os.environ["VERSION"], os.environ["DIGEST"])
