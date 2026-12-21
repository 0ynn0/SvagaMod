import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import releases as r
from overlay import merge, MOD


def upstream(name):
    return dict(tag_name="v" + name, prerelease=False, draft=False, assets=[
        dict(name=f"ReTwitch_{name}.apk", size=110, digest="sha256:" + "a"*64, browser_download_url=r.apk_url(name))
    ])


def fork(name):
    return dict(tag_name="svagamod-" + name, draft=False, body="Android versionCode: 3200009")


class TestRelease(unittest.TestCase):
    def run_check(self, target, prior):
        with patch.dict(os.environ, GITHUB_OUTPUT=""), patch.object(r, "api", side_effect=[upstream(target), prior]):
            return r.check()

    def test_hotfix_and_repeat(self):
        installed = fork(r.BASE + "-svaga7")
        installed["body"] = "Android versionCode: 3200010\r\n"
        self.assertEqual(self.run_check(r.BASE, [installed])["minimum"],3200010)
        self.assertEqual(self.run_check(r.BASE, [installed])["newer"],"true")
        old = fork(r.BASE + "-svaga")
        new = fork(r.BASE + r.SUFFIX)
        self.assertEqual(self.run_check(r.BASE, [old])["newer"], "true")
        self.assertEqual(self.run_check(r.BASE, [old, new])["newer"], "false")
        self.assertEqual(self.run_check(r.BASE, [fork("0.5.66-svaga1")])["newer"], "false")
        self.assertEqual(self.run_check("0.5.67-beta", [new])["minimum"], 3200009)
        self.assertEqual(self.run_check("0.5.67-beta", [new])["newer"], "true")

    def test_invalid_asset(self):
        for key, bad in [("digest", ""), ("browser_download_url", "https://example.org/a.apk"), ("size", -1)]:
            data = upstream(r.BASE)
            data["assets"][0][key] = bad
            with self.assertRaises(ValueError):
                r.metadata(data)
        for key in ("draft","prerelease"):
            with self.assertRaises(ValueError):
                r.metadata(dict(upstream(r.BASE), **{key: True}))
        with self.assertRaises(ValueError):
            r.version("../../test")

    def test_merge_and_conflict(self):
        with self.assertRaises(ValueError):
            merge("file", b"before\n", b"ours\n", b"changed\n", "0.5.67-beta")
        result = merge(MOD+"BuildInfo.java", b"", b"", b'VERSION_NAME = "0.5.67-beta";', "0.5.67-beta")
        self.assertIn(("0.5.67-beta"+r.SUFFIX).encode(), result)
        marker = b"private static final String[][] ENTRIES = {\n"
        theirs = marker+b'            {"0.5.67-beta", "changed"},\n            {"0.5.66-beta",'
        ours = marker+b'            {"0.5.66-beta-svaga4", "fork"},\n            {"0.5.66-beta",'
        result = merge(MOD+"Changelog.java", b"", ours, theirs, "0.5.67-beta")
        self.assertIn(b"changed", result)
        self.assertIn(b"fork", result)
        self.assertNotIn(b"olesha", result.split(b"changed")[0].lower())

    def test_publish_only_verified_assets(self):
        target = "0.5.67-beta"
        env = dict(GITHUB_REPOSITORY=r.FORK, GITHUB_REF="refs/heads/svagamod",
                   GITHUB_SHA="a"*40, VERSION=target, DIGEST="b"*64)
        current = dict(version=target, digest=env["DIGEST"], newer="true", minimum=3200007)
        with tempfile.TemporaryDirectory() as tmp, patch.dict(os.environ, **env), patch.object(r,"gh") as gh, \
                patch.object(r,"check",return_value=current), patch.object(r,"api") as api:
            original = Path.cwd()
            try:
                os.chdir(tmp)
                Path("versionCode.txt").write_text("3200007")
                assets = []
                for file in ("SvagaMod.apk","SvagaMod-source.zip","SHA256SUMS.txt"):
                    Path(file).write_text(file)
                    assets.append(dict(name=file, digest="sha256:"+r.sha(file)))
                draft = dict(id=134, draft=True, tag_name="svagamod-"+target+r.SUFFIX, assets=assets)
                api.return_value = [dict(draft, assets=assets[1:])]
                with self.assertRaises(ValueError):
                    r.publish()
                self.assertEqual(gh.call_count,1)
                self.assertIn("--draft", gh.call_args.args)
                notes = gh.call_args.args[gh.call_args.args.index("--notes") + 1]
                self.assertEqual(notes.splitlines()[0], f"SvagaMod {target}{r.SUFFIX} · Свага+")
                self.assertNotIn("olesha", notes.lower())
                api.return_value = [draft]
                r.publish()
                self.assertIn("draft=false", gh.call_args.args)
                self.assertIn("make_latest=true", gh.call_args.args)
                gh.reset_mock()
                current["newer"]="false"
                with self.assertRaises(ValueError):
                    r.publish()
                gh.assert_not_called()
            finally:
                os.chdir(original)
