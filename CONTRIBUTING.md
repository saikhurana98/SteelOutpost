# Contributing to Steel Outpost

## Start a change

Use Node.js 24, npm, JDK 21, Maven 3.9, Bash, ShellCheck and Ruff 0.17.8. On Apple Silicon, `tools/dev.sh` finds the Homebrew JDK and Node 24 and can use the local builder’s Maven. On Linux, put the tools on PATH. Install the Android SDK or Xcode only for the relevant platform. See [platform setup](docs/build.md).

```sh
npm ci --ignore-scripts
npm run check
npx playwright install chromium webkit
npm run verify
```

`npm run check` runs ESLint with zero warnings, Ruff, ShellCheck, strict Java compilation and fast tests. The web and native builds check their own Java adapters with warnings as errors. The local Apple builder treats Swift warnings as errors. `npm run verify` also packages WebAssembly and runs the integration suite. It cleans `target/`. Each worktree needs its own dependencies.

After reviewing the hook, install it in a trusted clone with no existing pre-commit hook.

```sh
hook=$(git rev-parse --git-path hooks/pre-commit)
test ! -e "$hook" && install -m 755 tools/pre-commit.sh "$hook"
```

Preserve existing hooks and any custom hooks path. The hook checks staged whitespace and credential filenames, then checks the working tree. Review partially staged changes separately. CI repeats checks from a clean checkout.

## Test first

1. Write the smallest failing test for a bug or behavioral change. Verify it fails for the intended reason. Record the failure in the pull request.
2. Make the minimal implementation pass. Refactor while keeping the test green. Include tests and implementation in the same review.
3. Run `npm run check`, the affected integrations below and `git diff --check`. Explain any missing platform coverage. Changes limited to docs or tooling should verify the relevant links or execute the tool with disposable inputs.

| Scope | Where to add coverage | Run |
| --- | --- | --- |
| Simulation, team logic, serialization and deltas | `tests/java/CoreTest.java` | `npm test` |
| Client and queue behavior | `tests/*.test.mjs` | `npm test` |
| Desktop, direct TCP, protobuf relay and mixed Android peers | `desktop/`, `web/rooms.test.mjs`, `android/test/` | `tools/dev.sh tools/integration.sh game` |
| Browser networking, rendering and host recovery | `web/test.mjs`, `web/recovery.test.mjs` | `tools/dev.sh tools/integration.sh browser` |
| Real 60-second expiry and restart boundaries | `web/rooms.test.mjs`, `web/leases.test.mjs` | `npm run test:slow` |
| Android or Apple packaging | Native build scripts and smoke tests | `tools/dev.sh ./build.sh` or [local queue](ios/ci/README.md) |

Package the web client first for integration or slow tests. Use fixed seeds for simulation tests, disposable state for network tests and bounded waits for asynchronous behavior. Never use live rooms, production keys or public servers for automated tests. A browser run needs the Playwright binaries. Set `CHANNEL=chrome` to use installed Chrome for the Chromium portion.

## Collaborate

- Assign one human owner to each issue. Record the acceptance criteria, affected platforms and shared files before coding. Give each contributor or agent a separate branch and worktree based on current main. Coordinate changes to shared wire formats, build tools, version files and generated assets.
- Keep fixes focused. Preserve unrelated edits. Regenerate generated files from their source. Pin new dependencies, commit lockfiles and explain any new permission, dependency or lint exception.
- Open a pull request. Require a human reviewer other than the author before merging. An agent cannot approve its own work. Review the actual diff, test results and compatibility with the last release. Re-request review after substantive edits.
- Merge only after `checks`, `android`, `game` and `browser` pass. Do not force-push shared branches. Roll back a regression with a reviewed revert and a reproducing test.
- Keep signing, publishing, deployments and changes to runner access with the maintainer. See [delivery and recovery checks](docs/ci.md) and [agent rules](AGENTS.md).
