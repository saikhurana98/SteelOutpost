# Local iOS builds

The Mac compiles the game from source. npm installs the locked JavaScript dependencies, Maven and TeaVM compile the game to WebAssembly, and Xcode compiles the Swift app twice. Both builds include the same game assets. No GitHub account, hosted runner or prebuilt Swift executable is required.

## Build once

Install Xcode with iOS support, JDK 21, Maven 3.9 and Node.js. Open Xcode once to finish setup. To use a specific Xcode installation, set `DEVELOPER_DIR` to its `Contents/Developer` directory. The script also checks the selected developer directory and `/Applications/Xcode.app`.

Run these commands from the repository root.

```sh
ios/ci/build.sh --check
ios/ci/build.sh
```

The build replaces `node_modules` and cleans `target`. Once the dependencies are cached, use `ios/ci/build.sh --offline` to disable dependency downloads. This mode fails if a dependency is missing.

| Output | Purpose |
| --- | --- |
| `target/SteelOutpost-simulator.zip` | Debug app for iOS Simulator, signed ad hoc |
| `target/SteelOutpost-iphoneos-unsigned.zip` | Release app compiled for an arm64 iPhone or iPad, without provisioning or signing |

Both builds check for an arm64 executable and compare the bundled WebAssembly with the fresh compiler output. To run on a physical device, choose a development team and sign in Xcode. To run the simulator build, install an iOS Simulator runtime in Xcode, boot a compatible simulator, then run the following from the project root.

```sh
ditto -xk target/SteelOutpost-simulator.zip target/launch
xcrun simctl install booted target/launch/SteelOutpost.app
xcrun simctl launch booted in.makesomething.steeloutpost
```

## Automatic builds on the maintainer’s Mac

Local post-commit and post-merge hooks on `main` queue a source snapshot when build inputs change. After reviewing a remote merge, fast-forward local main to enqueue it. The worker never fetches remote branches. A per-user LaunchAgent builds the latest request in a fresh directory when the user is logged in. It checks for a pending job every two minutes and has no inbound network port. The worker requires AC power (including fully charged) and a successful HTTPS probe to the npm registry. It checks power every two seconds and connectivity about every 30 seconds during compilation. A loss of either stops the build and leaves the request pending. A new request supersedes a pending snapshot. Direct manual builds are separate from the queue.

```sh
base="$HOME/Library/Application Support/SteelOutpostBuilder"
ios/ci/queue.sh --force
cat "$base/status"
tail -f "$base/logs/$(cat "$base/request").log"
```

Successful builds update `out/latest.zip` and `out/latest-iphoneos-unsigned.zip` in the builder directory. Check the commit in `status` before distributing a build. Missing Xcode components leave a job queued. After correcting a build error, use `ios/ci/queue.sh --force` to retry the same commit.

## Service maintenance

The job runs installed copies of `worker.sh` and `build.sh` in the builder directory. Its private Maven installation lives in `maven/bin`. After reviewing a change to the scripts, update those copies and both checkout hooks together. Preserve any unrelated hooks. The directories `work`, `logs`, `queue` and `out` should be writable only by the build user.

Inspect the service with `launchctl print "gui/$(id -u)/in.makesomething.steeloutpost.builder"`. To disable it, remove its post-commit hook, run `launchctl bootout "gui/$(id -u)/in.makesomething.steeloutpost.builder"` and remove its plist from LaunchAgents. Build archives stay in Application Support.
