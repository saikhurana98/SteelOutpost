# Sideloaded game updates

[README](../README.md) · [Build and test](build.md) · [Local Apple builds](../ios/ci/README.md)

Install a 5.3 or newer build once. Older apps have no updater. Each cold launch checks the latest stable [GitHub release](https://github.com/saikhurana98/SteelOutpost/releases/latest) in the background. The game remains playable when offline. A download never replaces a running match.

| Platform | What happens after download |
| --- | --- |
| Android APK | The main menu offers **Install** or **Later**. Android can ask for permission to install apps from this source and requires confirmation. Declining leaves the current game installed. |
| Sideloaded iPhone and iPad | The next full launch tries the new WebKit game. A successful startup promotes it. If startup fails, close and reopen the app to use the previous game or the bundled copy. |
| Browser | Reload after the server has been deployed. Avoid reloading during a match. |

The Apple updater covers the game served to WKWebView, including its Wasm, JavaScript, artwork and sound. It cannot replace native Swift code, renew a provisioning profile or sign an app. The local [build script](../ios/ci/build.sh) enables `SIDELOAD_UPDATES`. For a development install from Xcode, add that condition to **Active Compilation Conditions** for the configuration you sign. Standard project builds keep it off. These instructions cover private sideloads. Review distribution requirements separately before any store submission.

## Publish a release

1. Set a new three-part Android version and a strictly increasing version code. Use that code as the Apple build number in the project and its YAML source. Keep the format compatible with installed wrappers. Change the format number when an update requires a new wrapper.
2. Run `ios/ci/build.sh` and `./sign-android.sh` from a clean checkout of the release commit. Test both clients against the compatible server.
3. Run `node tools/mobile-release.mjs` with Node 24. The signing directory used by the Android script also holds a separate P-256 private key named `updates.pem`. Keep keys outside source control and back them up securely. The script checks that the matching public key is pinned in both clients.
4. Create a draft release tagged `vX.Y.Z`. Attach `build/mobile.json`, `build/game.json`, `build/SteelOutpost-X.Y.Z.apk` and its checksum. Publish it as the latest stable release only after all assets are present. Keep the files for earlier versions available. Deploy the browser and relay separately.

The app verifies an ECDSA signature over the exact manifest bytes, then compares each download with the signed SHA-256 digest. The Android client also checks the application ID, version and installed signer before opening the system installer. On Apple devices the app checks the signature and digest again when it reads the cached snapshot.

Forks need their own release URL, app identifiers, Android signer and update key. Generate a new key outside the repository with `openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:prime256v1 -out updates.pem` in a private directory with restrictive permissions. Replace both pinned public keys with the Base64-encoded DER SubjectPublicKeyInfo. Changing the trusted key requires a new native installation.
