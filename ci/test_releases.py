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

    @patch.object(r, "REVISION", (10, 0))
    def test_hotfix_and_repeat(self):
        old = fork(r.BASE + "-svaga9")
        old["body"] = "Android versionCode: 3200010\r\n"
        self.assertEqual(self.run_check(r.BASE, [old])["minimum"], 3200010)
        self.assertEqual(self.run_check(r.BASE, [old])["newer"], "true")
        last = dict(tag_name="svaga-0.10.0", draft=False)
        self.assertEqual(self.run_check(r.BASE, [old, last])["newer"], "false")
        with patch.object(r, "REVISION", (11, 0)):
            planned = self.run_check(r.BASE, [last])
            self.assertEqual(planned["mod_version"], "0.11.0")
            self.assertEqual(planned["newer"], "true")
            released = dict(tag_name="svaga-0.11.0", draft=False, body=f"ReTwitch: {r.BASE}\n")
            self.assertEqual(self.run_check(r.BASE, [last, released])["newer"], "false")
            self.assertEqual(self.run_check("0.5.67-beta", [released])["mod_version"], "0.12.0")

    @patch.object(r, "REVISION", (10, 0))
    def test_archive_tags(self):
        tags = [f"svaga-0.{i:02d}.0" for i in range(5, 12)]
        self.assertEqual(tags, sorted(tags))
        releases = [dict(tag_name=t, draft=False) for t in tags[:5]]
        self.assertEqual(r.previous(releases)[:2], (r.BASE, (9, 0)))
        releases.append(dict(tag_name=tags[5], draft=False))
        self.assertEqual(self.run_check(r.BASE, releases)["newer"], "false")

    @patch.object(r, "REVISION", (11, 0))
    @patch.object(r, "gh", return_value="# Android versionCode: 3200007\n")
    def test_versions_follow_latest_public_release(self, gh):
        last = dict(tag_name="svaga-0.10.0", draft=False)
        new = dict(tag_name="svaga-0.11.0", draft=False, body="ReTwitch: 0.5.67-beta\r\n")
        self.assertEqual(self.run_check("0.5.67-beta", [last])["mod_version"], "0.11.0")
        self.assertEqual(self.run_check("0.5.67-beta", [last,new])["newer"], "false")
        self.assertEqual(self.run_check("0.5.68-beta", [new,last])["mod_version"], "0.12.0")
        self.assertEqual(self.run_check("0.5.67-beta", [dict(new,draft=True),last])["newer"], "true")
        high = dict(new, tag_name="svaga-0.99.0")
        self.assertEqual(self.run_check("0.5.68", [high, new])["mod_version"], "0.100.0")
        with self.assertRaises(ValueError):
            r.previous([dict(new, body="")])

    @patch.object(r, "REVISION", (12, 0))
    def test_viewer_card_release(self):
        prev = dict(tag_name="svaga-0.11.0", draft=False, body=f"ReTwitch: {r.BASE}")
        plan = self.run_check(r.BASE, [prev])
        self.assertEqual((plan["newer"], plan["mod_version"]), ("true", "0.12.0"))
        released = dict(prev, tag_name="svaga-0.12.0")
        self.assertEqual(self.run_check(r.BASE, [prev, released])["newer"], "false")
        self.assertEqual(self.run_check("0.5.67-beta", [released])["mod_version"], "0.13.0")

    @patch.object(r.time, "sleep")
    def test_first_public_release_independent_of_latest(self, sleep):
        old = dict(tag_name="svaga-0.09.0", draft=False)
        new = dict(tag_name="svaga-0.10.0", draft=False)
        draft = dict(new, draft=True)
        with patch.object(r, "api", side_effect=[[old, new], new, [draft, new, old], new]):
            r.verify_order(new["tag_name"])
            sleep.assert_called_once_with(3)
        with patch.object(r, "api", side_effect=[[old, new], new] * 4):
            with self.assertRaisesRegex(RuntimeError, "first release"):
                r.verify_order(new["tag_name"])

    @patch.object(r, "REVISION", (17, 0))
    @patch.object(r, "gh")
    def test_notes_without_build_metadata(self, gh):
        last = dict(tag_name="svaga-0.17.0", draft=False, body=f"ReTwitch: {r.BASE}")
        self.assertEqual(self.run_check(r.BASE, [last])["newer"], "false")
        gh.assert_not_called()
        gh.return_value = "a"*64 + "  SvagaMod-0.17.0.apk\n# Android versionCode: 3300012\n"
        self.assertEqual(self.run_check("0.5.67-beta", [last])["minimum"], 3300012)
        gh.return_value = "b"*64 + "  SvagaMod-0.16.0.apk\n"
        self.assertEqual(self.run_check(r.BASE, [dict(last,tag_name="svaga-0.16.0")])["minimum"], r.MIN_CODE)

    @patch.object(r, "REVISION", (16, 3))
    @patch.object(r, "gh", return_value="# Android versionCode: 3300012\n")
    def test_patch_release_and_next_upstream(self, gh):
        old = dict(tag_name="svaga-0.16.0", draft=False, body=f"ReTwitch: {r.BASE}")
        new = dict(old, tag_name="svaga-0.16.3")
        plan = self.run_check(r.BASE, [old])
        self.assertEqual((plan["newer"], plan["mod_version"]), ("true", "0.16.3"))
        self.assertEqual(self.run_check(r.BASE, [new, old])["newer"], "false")
        plan = self.run_check("0.5.67-beta", [old, new])
        self.assertEqual((plan["mod_version"], plan["minimum"]), ("0.17.0", 3300012))
        self.assertIn("svaga-0.16.3", gh.call_args.args)
        later = dict(new, tag_name="svaga-0.16.10")
        self.assertEqual(self.run_check(r.BASE, [later, new])["mod_version"], "0.16.10")
        with patch.dict(os.environ, MOD_VERSION="0.16.3"):
            self.assertEqual(r.mod_version(), "0.16.3")
        with patch.dict(os.environ, MOD_VERSION="0.16.03"), self.assertRaises(ValueError):
            r.mod_version()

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

    @patch.dict(os.environ, MOD_VERSION="0.11.0")
    def test_merge_and_conflict(self):
        with self.assertRaises(ValueError):
            merge("file", b"before\n", b"ours\n", b"changed\n", "0.5.67-beta")
        result = merge(MOD+"BuildInfo.java", b"", b"", b'VERSION_NAME = "0.5.67-beta";', "0.5.67-beta")
        self.assertIn(b'VERSION_NAME = "0.11.0"', result)
        marker = b"private static final String[][] ENTRIES = {\n"
        theirs = marker+b'            {"0.5.67-beta", "changed"},\n            {"0.5.66-beta",'
        ours = marker+b'            {"0.5.66-beta-svaga4", "fork"},\n            {"0.5.66-beta",'
        base = marker+b'            {"0.5.66-beta",'
        result = merge(MOD+"Changelog.java", base, ours, theirs, "0.5.67-beta")
        self.assertIn(b"changed", result)
        self.assertIn(b"fork", result)
        self.assertNotIn(b"olesha", result.split(b"changed")[0].lower())

        updated = theirs.replace(marker, marker+b'            {"0.5.68-beta", "changed again"},\n')
        with patch.dict(os.environ, MOD_VERSION="0.12.0"):
            merged = merge(MOD+"Changelog.java", theirs, result, updated, "0.5.68-beta")
        for entry in (b"0.11.0", b"0.12.0", b"fork", b'"0.5.66-beta"', b"changed again"):
            self.assertEqual(merged.count(entry), 1)

    @patch("overlay.publish_sources", return_value="c"*40)
    def test_publish_only_verified_assets(self, sync):
        target = "0.5.67-beta"
        env = dict(GITHUB_REPOSITORY=r.FORK, GITHUB_REF="refs/heads/svagamod",
                   GITHUB_SHA="a"*40, MOD_VERSION="0.11.0", VERSION=target, DIGEST="b"*64)
        current = dict(version=target, mod_version="0.11.0", digest=env["DIGEST"], newer="true", minimum=3200007)
        with tempfile.TemporaryDirectory() as tmp, patch.dict(os.environ, **env), patch.object(r,"gh") as gh, \
                patch.object(r,"check",return_value=current), patch.object(r,"api") as api:
            original = Path.cwd()
            try:
                os.chdir(tmp)
                Path("versionCode.txt").write_text("3200007")
                assets = []
                for file in ("SvagaMod-0.11.0.apk","SvagaMod-source.zip","SHA256SUMS.txt"):
                    Path(file).write_text(file)
                    assets.append(dict(name=file, digest="sha256:"+r.sha(file)))
                draft = dict(id=134, draft=True, tag_name="svaga-0.11.0", assets=assets)
                api.return_value = [dict(draft, assets=assets[1:])]
                with self.assertRaises(ValueError):
                    r.publish()
                self.assertEqual(gh.call_count,1)
                self.assertIn("--draft", gh.call_args.args)
                sync.assert_called_once_with(target, current["digest"])
                self.assertEqual(gh.call_args.args[gh.call_args.args.index("--target")+1], sync.return_value)
                notes = gh.call_args.args[gh.call_args.args.index("--notes") + 1]
                self.assertEqual(notes.splitlines()[0], "SvagaMod 0.11.0 · Свага+")
                self.assertEqual(notes, f"SvagaMod 0.11.0 · Свага+\n\nReTwitch: {target}")
                self.assertEqual(r.previous([dict(tag_name="svaga-0.11.0",draft=False,body=notes)])[:2],
                                 (target, (11, 0)))
                self.assertIn("SvagaMod-0.11.0.apk", gh.call_args.args)
                self.assertIn("SHA256SUMS.txt", gh.call_args.args)
                self.assertNotRegex(notes, r"(?i)[a-f0-9]{64}")
                self.assertNotIn("SvagaMod.apk", gh.call_args.args)
                self.assertEqual(gh.call_args.args[2], "svaga-0.11.0")
                self.assertNotIn("olesha", notes.lower())
                released = dict(draft, draft=False)
                api.side_effect = [[draft], [released], released]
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
