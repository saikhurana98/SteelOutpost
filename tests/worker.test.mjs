import { test } from "node:test";
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync, existsSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

function fixture(t) {
  const dir = mkdtempSync(join(tmpdir(), "steel builder "));
  t.after(() => rmSync(dir, { recursive: true, force: true }));
  const rev = "a".repeat(40);
  for (const name of ["queue", "work", "logs", "out", "src"]) mkdirSync(join(dir, name));
  const file = (name, text) => writeFileSync(join(dir, name), text, { mode: 0o700 });
  const run = (cmd, args) => execFileSync(cmd, args, { cwd: dir, timeout: 15000 });
  file("request", rev+"\n");
  run("tar", ["-cf", "queue/"+rev+".tar", "-C", "src", "."]);
  // Only this disposable copy can see fake power, network and compiler commands.
  file("worker.sh", readFileSync("ios/ci/worker.sh", "utf8")
    .replaceAll("/usr/bin/pmset", '"$base/pmset"')
    .replaceAll("/usr/bin/curl", '"$base/curl"'));
  file("build.sh", `#!/bin/bash
base=$(dirname "$0")
echo "invoked" >> "$base/calls"
[[ "$1" != --check ]] || exit 0
mkdir target
echo sim > target/SteelOutpost-simulator.zip
echo device > target/SteelOutpost-iphoneos-unsigned.zip
`);
  return {
    tick(power, online) {
      file("pmset", "#!/bin/bash\necho \"Now drawing from '"+power+" Power'\"\n");
      file("curl", "#!/bin/bash\nexit "+(online ? 0 : 1)+"\n");
      run("bash", ["worker.sh"]);
      return readFileSync(join(dir,"status"), "utf8");
    },
    calls: () => existsSync(join(dir,"calls")) ? readFileSync(join(dir,"calls"),"utf8").trim().split("\n").length : 0,
    dir, rev,
  };
}

test("battery, unknown power and offline leave the same request pending without running Xcode", t => {
  const job = fixture(t);
  assert.match(job.tick("Battery",true), /waiting for AC/);
  assert.match(job.tick("Unknown",true), /waiting for AC/);
  assert.match(job.tick("AC",false), /waiting for network/);
  assert.equal(job.calls(), 0);
  assert.equal(readFileSync(join(job.dir,"request"),"utf8").trim(), job.rev);
  assert.match(job.tick("AC",true), /built out/);
  job.tick("AC",true);
  assert.equal(job.calls(), 2, "one preflight, one build");
  for (const file of ["latest.zip","latest-iphoneos-unsigned.zip"]) {
    assert.ok(existsSync(join(job.dir,"out",file)));
  }
});

test("unplugging stops a running build and allows a clean retry", t => {
  const job = fixture(t);
  const compiler = join(job.dir, "build.sh");
  const original = readFileSync(compiler, "utf8");
  writeFileSync(compiler, original.replace("mkdir target", `
    echo '#!/bin/bash' > "$base/pmset"
    echo 'exit 1' >> "$base/pmset"
    sleep 30
    mkdir target`));
  assert.match(job.tick("AC", true), /waiting for AC/);
  assert.equal(existsSync(join(job.dir, "out/latest.zip")), false);
  assert.equal(existsSync(join(job.dir, "logs", job.rev+".failed")), false);
  writeFileSync(compiler, original);
  assert.match(job.tick("AC", true), /built out/);
});
