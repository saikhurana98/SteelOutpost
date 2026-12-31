"""Pull only this project's green main revision. Never execute downloaded code on the host."""
import json
import re
import subprocess
import tempfile
import urllib.request
from pathlib import Path

REPO = "saikhurana98/SteelOutpost"
API = f"https://api.github.com/repos/{REPO}"
STATE = Path("/var/lib/steel-checks")
IMAGE = Path("/etc/steel-checks.image")
FILES = {
    "web/server.mjs": "web/server.mjs",
    "web/leases.test.mjs": "web/leases.test.mjs",
    "web/rooms.test.mjs": "web/rooms.test.mjs",
    "web/static/relay.proto": "target/web/relay.proto",
    "package-lock.json": "package-lock.json",
}


def fetch(url):
    with urllib.request.urlopen(url, timeout=20) as response:
        data = response.read(1024 * 1024)
        if not data or len(data) >= 1024 * 1024:
            raise ValueError("Unexpected response size")
        return data


def eligible():
    sha = json.loads(fetch(f"{API}/commits/main"))["sha"]
    if not re.fullmatch("[0-9a-f]{40}", sha):
        raise ValueError("Invalid main SHA")
    query = f"branch=main&event=push&head_sha={sha}&per_page=1"
    runs = json.loads(fetch(f"{API}/actions/workflows/build.yml/runs?{query}"))["workflow_runs"]
    if not runs:
        return None
    run = runs[0]
    if (run["head_sha"] == sha and run["head_branch"] == "main"
            and run["event"] == "push" and run["head_repository"]["full_name"] == REPO
            and run["conclusion"] == "success"):
        return sha
    return None


def check():
    revision = eligible()
    passed = STATE / "passed"
    if not revision or (passed.exists() and passed.read_text().strip() == revision):
        return
    image = IMAGE.read_text().strip()
    if not re.fullmatch("sha256:[0-9a-f]{64}", image):
        raise ValueError("Pin a reviewed local Docker image ID")
    print("Checking", revision, flush=True)
    with tempfile.TemporaryDirectory(dir=STATE) as tmp:
        root = Path(tmp)
        root.chmod(0o755)
        for source, target in FILES.items():
            path = root / target
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(fetch(f"https://raw.githubusercontent.com/{REPO}/{revision}/{source}"))
            path.chmod(0o644)
        # The existing relay image supplies Node and locked production dependencies.
        # Compare the actual runtime lock before running tests. No npm install or host hooks.
        command = [
            "docker", "run", "--rm", "--init", "--pull=never", "--network=none",
            "--user=1000:1000", "--read-only", "--cap-drop=ALL",
            "--security-opt=no-new-privileges", "--pids-limit=64", "--cpus=0.5",
            "--memory=256m", "--tmpfs=/tmp:rw,noexec,nosuid,size=32m,mode=1777",
            "--volume", f"{tmp}:/app/check:ro", "--workdir=/app/check",
            "--env=FULL_GRACE=1", "--entrypoint=/usr/bin/timeout", image,
        ]
        script = """set -eu
node -e '
const runtime = path => Object.entries(require(path).packages)
  .filter(([name, entry]) => name && !entry.dev)
  .map(([name, entry]) => [name, entry.version, entry.integrity]).sort();
require("node:assert/strict").deepEqual(runtime("./package-lock.json"),runtime("../package-lock.json"));
'
node web/rooms.test.mjs
node web/leases.test.mjs
"""
        subprocess.run(command + ["-k", "5", "300", "/bin/sh", "-ec", script],
                       check=True, timeout=330)
    pending = STATE / "passed.tmp"
    pending.write_text(revision + "\n")
    pending.replace(passed)
    print("Verified", revision, flush=True)


if __name__ == "__main__":
    check()
