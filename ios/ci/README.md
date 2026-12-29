# Local iOS Simulator builds

The maintainer’s Mac runs a per-user launchd job. A local post-commit hook queues a snapshot of the game sources on `main` when build inputs change. The worker reads only the newest queued commit. It has no inbound port, GitHub token or public Actions runner. Review code before merging it locally.

| Action | Command in a local checkout |
| --- | --- |
| Queue the current commit | `ios/ci/queue.sh --force` |
| See the latest result | `cat "$HOME/Library/Application Support/SteelOutpostBuilder/status"` |
| View the worker | `launchctl print "gui/$(id -u)/in.makesomething.steeloutpost.builder"` |
| Show the latest ZIP | `open -R "$HOME/Library/Application Support/SteelOutpostBuilder/out/latest.zip"` |

The worker builds WebAssembly with Maven and type-checks the Swift bundle loader. With Xcode installed in Applications and first launch complete, it runs xcodebuild. Without Xcode it can reuse a locally approved simulator executable only when the Swift sources, project and XcodeGen specification match the template. It adds the new game resources, applies an ad hoc signature and checks the resulting bundle. Changed native files stay queued until Xcode is ready or a matching template is supplied. Check the commit in the status file before distributing a ZIP.

## Running on another Mac

For a single build, use the [Xcode instructions](../../docs/build.md#ios). The scripts here are for a persistent build machine.

1. Install Xcode with iOS support, Homebrew OpenJDK 21, Node.js and Maven 3.9. Open Xcode once to finish setup.
2. Create a private directory at `~/Library/Application Support/SteelOutpostBuilder` with `work`, `logs`, `queue` and `out` subdirectories. Copy `worker.sh` there. The script also looks in `maven/bin` under that directory for a private Maven installation.
3. Install a user LaunchAgent named `in.makesomething.steeloutpost.builder` that runs `/bin/bash` with the absolute worker path. Set RunAtLoad to true and StartInterval to 120. Load it with `launchctl bootstrap` in your GUI session.
4. Install `queue.sh` as the executable post-commit hook in the trusted checkout, preserving any existing hooks. Run `ios/ci/queue.sh --force` on main and inspect the status and per-commit logs.

For a new simulator template, run **Game builds → Run workflow** on a trusted commit. Download the iOS-simulator artifact and extract its app into `template/SteelOutpost.app` under the build directory. Exclude its web folder. Place the same commit’s `App`, `SteelOutpost.xcodeproj` and `project.yml` alongside it. Use the matching commit to keep the native checks valid.

To disable the worker, remove its post-commit hook and unload the LaunchAgent with `launchctl bootout "gui/$(id -u)/in.makesomething.steeloutpost.builder"`. Remove its plist from LaunchAgents to keep it disabled on login. The build archives stay in Application Support.
