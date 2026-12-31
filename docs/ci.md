# Continuous integration and delivery

[Contributing](../CONTRIBUTING.md) · [Build guide](build.md) · [Local Apple builds](../ios/ci/README.md)

## What runs where

| Trigger | Machine | Result |
| --- | --- | --- |
| Pull request, main push or manual dispatch | Standard GitHub-hosted Ubuntu | Lint and fast tests first. Android packaging and game integration follow. Playwright tests the compiled web artifact in Chromium and WebKit. |
| Successful push to current main | Home server, every 15 minutes | A disposable container checks the 58-second recovery and 61-second expiry boundaries, including relay crashes on both listeners. A passing SHA is recorded locally. |
| Local main commit or merge affecting Apple inputs | Maintainer’s Mac | The newest snapshot waits for external power and internet access, then builds simulator and unsigned device archives. |
| Maintainer requests a candidate | Trusted checkout | The staging script verifies main, the successful push run and the home result for the same SHA, then downloads the artifacts for inspection. |

Public pull requests never enter the private build queue. GitHub jobs have read-only repository access, use pinned action commits and cancel superseded runs. The web artifact and the unsigned APK expire after one day. APK uploads are limited to main pushes and manual runs. Release downloads are independent. No automatic signing, OTA publication, production deployment or paid runner is configured.

GitHub provides standard hosted runners for public repositories at no charge. Review [GitHub billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions) before changing visibility, storage retention or machine size. Keep [public pull requests isolated](https://docs.github.com/en/actions/reference/security/secure-use). The home and Mac jobs use existing hardware and electricity.

## Home verification

The installed systemd units and worker live under [tools/home](../tools/home). Install them inside the Docker host, separate from production game files. The service talks to Docker, so only a trusted administrator should install or replace the worker. It never self-updates.

```sh
install -d /usr/local/lib/steel-checks
install -m 644 tools/home/verify.py /usr/local/lib/steel-checks/
install -m 644 tools/home/steel-checks.* /etc/systemd/system/
docker image inspect --format '{{.Id}}' steel-live-game > /etc/steel-checks.image
systemctl daemon-reload
systemctl enable --now steel-checks.timer
systemctl start steel-checks.service
journalctl -u steel-checks -n 30
cat /var/lib/steel-checks/passed
```

Use a reviewed local image built from the game Dockerfile. The worker downloads five specific files at an exact commit over HTTPS. It compares the production lock with the image and fails on drift. Review and repin the runtime image after changing production dependencies. The test container has no external network, credentials, Docker socket or live room data. It runs unprivileged with a read-only root, temporary storage, 0.5 CPU and 256 MiB of memory. Failed checks retry on the next timer tick. To pause, run `systemctl disable --now steel-checks.timer`.

## Stage a release

Use a clean checkout at current main and authenticate GitHub CLI for artifact downloads. Set `STEEL_CHECK_CT` to the numeric Docker container ID on the Proxmox host reached through your private `pve-home` SSH alias.

```sh
tools/stage.sh
# For a combined candidate, run this instead after the Apple queue completes.
tools/stage.sh --apple
```

Inspect `build/candidate-<sha>-<run>/REVISION`, the web files and the unsigned APK. A combined candidate also requires both matching local Apple archives. A missing result, mismatched SHA or expired artifact blocks staging. Re-run the original main push workflow to regenerate expired files. Use `ios/ci/queue.sh --force` on local main if the Apple inputs were unchanged.

A maintainer reviews the candidate and follows [update signing](updates.md) and [hosting](hosting.md) separately. Preserve the previous signed release and deployment until checks finish. Never promote a test container or overwrite live room storage.
