import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import overlay as m


class TestOverlay(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.enterContext(patch.object(m, "ROOT", self.root))
        m.git("init", "-q", "-b", "main")
        m.git("config", "user.name", "Test")
        m.git("config", "user.email", "test@example.org")
        self.base = self.commit({"shared": "original"})
        self.adopted = self.commit({"shared": "same", "added": "same"})
        self.target = self.commit({"shared": "new fix", "added": "new fix"})
        m.git("checkout", "-q", "-b", "svagamod", self.base)
        self.parent = self.commit({"shared": "same", "added": "same", "local": "fork"})

    def commit(self, changes):
        for name, value in changes.items():
            (self.root / name).write_text(value + "\n")
        m.git("add", ".")
        m.git("commit", "-qm", "test")
        return m.rev("HEAD")

    def integrate(self):
        index = self.root / ".git" / "test-index"
        m.integrate(index, self.base, self.target, "0.5.67-beta")
        return m.git("write-tree", index=index).decode().strip()

    def test_adopted_then_fixed_and_repeat(self):
        tree = self.integrate()
        for path in ("added", "shared"):
            self.assertEqual(m.git("show", tree + ":" + path), b"new fix\n")
        self.assertEqual(m.git("show", tree + ":local"), b"fork\n")
        self.assertEqual(m.rev("HEAD"), self.parent)
        self.assertEqual(m.git("status", "--porcelain"), b"")
        self.assertEqual(self.integrate(), tree)

    def test_fork_edit_after_adoption_is_not_discarded(self):
        self.commit({"shared": "custom edit"})
        with self.assertRaisesRegex(ValueError, "Merge conflict"):
            self.integrate()
        self.commit({"added": "custom edit"})
        with self.assertRaisesRegex(ValueError, "conflicting creation"):
            self.integrate()

    def test_stale_branch_and_noop(self):
        m.git("remote", "add", "origin", str(self.root))
        self.assertEqual(m.push_tree(m.rev("HEAD^{tree}"), self.parent, "unused"), self.parent)
        self.commit({"local": "advanced"})
        with self.assertRaisesRegex(ValueError, "advanced"):
            m.push_tree(self.integrate(), self.parent, "unused")

    def test_mismatched_archive_stops_push(self):
        with patch.dict(os.environ, GITHUB_SHA=self.parent), patch.object(m, "prepare"), \
                patch.object(m, "sha", side_effect=["a", "b"]), patch.object(m, "push_tree") as push:
            with self.assertRaisesRegex(ValueError, "archive differs"):
                m.publish_sources("unused", "unused")
            push.assert_not_called()
