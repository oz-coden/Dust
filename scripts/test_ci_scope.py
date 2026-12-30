"""Exercise the CI decision with real Git trees, including moves and deletions."""

import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from ci_scope import scope


class ScopeTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(temp.name)
        env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        clean = patch.dict(os.environ, env, clear=True)
        clean.start()
        self.addCleanup(clean.stop)
        self.git("init", "-q")
        self.gradle = Path("build.gradle.kts")
        self.metadata = Path("dust-fabric/src/main/resources/fabric.mod.json")
        self.metadata.parent.mkdir(parents=True)
        self.gradle.write_text('    version = "0.1.0-alpha.26"\n')
        self.metadata.write_text('  "version": "0.1.0-alpha.26",\n  "environment": "*"\n')
        self.server = self.metadata.with_name("server.json")
        self.server.write_text("server")
        self.base = self.tree()

    def git(self, *args):
        return subprocess.check_output(["git", *args], text=True).strip()

    def tree(self):
        self.git("add", "-A")
        return self.git("write-tree")

    def check(self, expected):
        for event in ("pull_request", "push"):
            self.assertEqual(scope(event, "refs/heads/main", self.base, self.tree()), expected)

    def test_client_release(self):
        for path in (self.gradle, self.metadata):
            path.write_text(path.read_text().replace("alpha.26", "alpha.27"))
        for name in ("dust-fabric/src/client/Foo.java", "dust-client/src/Test.java", "docs/client.md"):
            path = Path(name)
            path.parent.mkdir(parents=True)
            path.touch()
        self.check("build")
        self.metadata.write_text(self.metadata.read_text().replace("*", "server"))
        self.check("saves")

    def test_build_logic(self):
        self.gradle.write_text('    version = "0.1.0-alpha.27"\napply(plugin = "java")\n')
        self.check("saves")

    def test_rename_and_delete(self):
        Path("docs").mkdir()
        self.server.rename("docs/example.json")
        self.check("saves")
        Path("docs/example.json").unlink()
        self.check("saves")

    def test_unknown_and_comparison(self):
        Path("new-module").touch()
        self.check("saves")
        Path("scripts").mkdir()
        Path("scripts/compare_fabric.py").touch()
        self.check("full")

    def test_full_events_and_missing_base(self):
        for event, ref, base in (("workflow_dispatch", "", self.base), ("schedule", "", self.base),
                                 ("push", "refs/tags/v1", self.base), ("push", "", "0" * 40),
                                 ("pull_request", "", "")):
            self.assertEqual(scope(event, ref, base, self.base), "full")


if __name__ == "__main__":
    unittest.main()
