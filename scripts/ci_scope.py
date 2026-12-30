"""Choose additional Fabric checks. The build and GameTests always run."""

import os
import re
import subprocess

# A new module, a rename out of server code, or an unrecognised build change
# must still run the save/reopen audit.
INDEPENDENT = (
    "docs/", "dust-client/src/", "dust-fabric/src/client/", "dust-benchmark/src/",
    "dust-paper/", "dust-forge/",
)
OTHER_FILES = {
    "README.md", "README.ja.md", ".gitignore", ".github/workflows/ci.yml",
    "scripts/check_fabric.py", "scripts/check_monitor.py", "scripts/ci_scope.py",
    "scripts/test_ci_scope.py",
    "dust-fabric/src/main/resources/oz_coden_dust.client.mixins.json",
}
VERSION = {
    "build.gradle.kts": rb'^    version = "[0-9]+\.[0-9]+\.[0-9]+-alpha\.[0-9]+"$',
    "dust-fabric/src/main/resources/fabric.mod.json":
        rb'^  "version": "[0-9]+\.[0-9]+\.[0-9]+-alpha\.[0-9]+",$',
}


def version_only(path, base, head):
    def read(ref):
        return subprocess.check_output(["git", "show", f"{ref}:{path}"])

    old, new = (re.subn(VERSION[path], b"", read(ref), flags=re.MULTILINE) for ref in (base, head))
    return old == new and old[1] == 1


def scope(event, ref, base, head="HEAD"):
    if event not in ("push", "pull_request") or ref.startswith("refs/tags/"):
        return "full"
    if not re.fullmatch("[0-9a-f]{40}", base) or base == "0" * 40:
        return "full"
    try:
        # The checkout on pull_request is the test merge. Compare it to the
        # target SHA and keep both sides of renames, including deletions.
        names = subprocess.check_output(["git", "diff", "--name-only", "-z", "--no-renames",
                                         base, head, "--"])
        paths = {os.fsdecode(name) for name in names.split(b"\0") if name}
        if any(p.startswith("dust-fabric/src/comparison/") or p in {
                "scripts/compare_fabric.py", "scripts/test_compare_fabric.py"} for p in paths):
            return "full"
        for path in paths:
            if path.startswith(INDEPENDENT) or path in OTHER_FILES:
                continue
            if path in VERSION and version_only(path, base, head):
                continue
            return "saves"
        return "build"
    except subprocess.CalledProcessError:
        return "full"


if __name__ == "__main__":
    result = scope(os.environ["GITHUB_EVENT_NAME"], os.environ["GITHUB_REF"],
                   os.environ.get("BASE_SHA", ""))
    print("Fabric checks:", result)
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"scope={result}", file=output)
