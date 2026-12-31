# Build and test

[README](../README.md) · [Hosting](hosting.md) · [Architecture](architecture.md)

## First checkout

Follow [Contributing](../CONTRIBUTING.md) to install the linters and development tools. Run `npm ci --ignore-scripts` and `npm run check`. Use `npm test` for fast tests without a server. After installing Playwright browsers, `npm run verify` builds the web game and starts disposable integration servers. See [Delivery](ci.md) for release checks.

## WebAssembly

Use JDK 21, Maven 3.9 and Node.js 24. Run commands from the repository root. Install the locked Node dependencies before packaging so Maven can copy the Protocol Buffers browser runtime.

```sh
npm ci --ignore-scripts
mvn -B -ntp clean package
npm start
```

Open [127.0.0.1:8080](http://127.0.0.1:8080). The default bind address is loopback. Maven writes the deployable game to `target/web/`. The relay loads assets into memory on startup, so restart it after rebuilding. Opening the HTML file directly bypasses the server and will not work.

For local LAN development, replace the npm start command with the following to enable both listeners on one relay.

```sh
LAN_PORT=8089 node web/server.mjs
```

Open [127.0.0.1:8089](http://127.0.0.1:8089) for the LAN directory. See [Hosting](hosting.md) to serve other devices.

## Browser tests

With both listeners running, use a separate terminal.

```sh
npx playwright install chromium webkit
npm run test:browser
WEBKIT=1 npm run test:browser
LAN=1 GAME_URL=http://127.0.0.1:8089 npm run test:browser
```

Run `node web/recovery.test.mjs` to kill and restart a disposable relay during real browser matches on LAN and WAN. The test also interrupts the original host and checks that the replacement runs the match, the viewer follows and the original host returns as a player. Use `node web/leases.test.mjs` for the one-minute restart boundary test.

Run `FULL_GRACE=1 node web/rooms.test.mjs` to check seat recovery at 58 seconds and rejection after expiry. The browser tests disconnect a player, spectator and host in turn and confirm live play resumes. They operate the canvas controls. They start a campaign, save a device name, create a room, move a guest to the opposing team, join a live match as a spectator and check the ping colors at 99, 100, 500 and 501 ms. The LAN run also checks IP validation and discovers both a waiting lobby and an active game.

Set `CHANNEL=chrome` to run the Chromium test with an installed Chrome browser. Set `GAME_URL` to test a specific deployment. The test opens real, temporary rooms on that server.

## Desktop simulation

The Java simulation has no Android dependency. Run the map and campaign checks without starting a network server.

```sh
mkdir -p target/desktop
javac -d target/desktop core/*.java desktop/*.java
java -cp target/desktop com.steeloutpost.core.CheckpointTest
java -ea -Djava.awt.headless=true -cp target/desktop DirectRecovery
java -cp target/desktop Sim
```

`Sim` checks all three lanes across 6,000 generated maps. It then runs automated campaign battles and reports wins and match lengths. The win rates describe balance, so a loss in those simulations is expected. Pass `extreme` as an argument to run the harder campaign.

To render screenshots and exercise the first mission, install the WebP command-line tools and decode the bundled atlases for the desktop renderer.

```sh
mkdir -p art/png
for file in assets/*.webp
do
  dwebp -quiet "$file" -o "art/png/$(basename "$file" .webp).png"
done
java -Djava.awt.headless=true -cp target/desktop Shot
```

Screenshots appear in `shots/`. The existing `TeamTest` exercises the Android-style TCP and UDP transport and needs local networking. The art and audio generators replace game assets when run. Neither is required for a normal build.

## iOS

Run `ios/ci/build.sh` from the repository root on a Mac with Xcode and iOS support. This builds the game from source, including WebAssembly, a simulator ZIP and an unsigned arm64 device ZIP. Use `ios/ci/build.sh --offline` with cached dependencies. See [local builds and the Mac build service](../ios/ci/README.md) for prerequisites, paths and verification.

To develop interactively, open [SteelOutpost.xcodeproj](../ios/SteelOutpost.xcodeproj) after building the web client. Select the **SteelOutpost** scheme and choose an iPhone simulator. The deployment target is iOS 18.4. The project includes `target/web` as a folder resource. Rebuild that folder when changing Java or browser code.

The SwiftUI app uses WKWebView to load bundled resources through `outpost://game/`. The campaign and local computer battles can run without a server. Online play uses the endpoint in [BundleServer.swift](../ios/App/BundleServer.swift). LAN games require access to the local network.

Select your own signing team and an available bundle identifier for a physical device. A simulator build is not an App Store or TestFlight package. The checked-in Xcode project can be regenerated with XcodeGen using `xcodegen generate --spec ios/project.yml` after the web build.

## Android

For a ready-to-install build, download the APK from [GitHub Releases](https://github.com/saikhurana98/SteelOutpost/releases/latest). The universal APK supports Android 6.0 and later. Its package name is `in.makesomething.steeloutpost`. The original `com.steeloutpost.game` installation and its saved data remain separate.

### Build an unsigned APK

Use JDK 21, Android SDK Platform 35, Build Tools 35.0.0 and the `zip` utility. Set `ANDROID_HOME` to the SDK directory. The Android build uses the Java game directly, so it runs independently of Maven and Node.

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.0"
./build.sh
```

The script downloads checksum-pinned protoc, protobuf-javalite and nv-websocket-client from Maven Central, generates bindings from the shared schema and runs AAPT2, javac, D8 and zipalign. Run `android/test/mixed.sh` with a local relay running to test an Android host with an online guest and a direct LAN viewer. It produces `build/SteelOutpost-unsigned.apk`. GitHub Actions performs the same build and uploads the unsigned artifact for inspection.

### Sign a release

The release maintainer signs locally. Keep the private key and password outside the repository and back them up securely. Use the same signing identity for every update to an existing app. A fork should have its own application ID and signing identity.

1. Set `OUTPOST_KEYS` to a private directory containing `release.p12` with the alias `steeloutpost` and a protected single-line `password` file. The key and store must use the same password.
2. Increase `versionCode` and set a three-part `versionName` in [AndroidManifest.xml](../AndroidManifest.xml).
3. Run `./sign-android.sh`. It rebuilds the app, signs it, checks the signatures and alignment, and writes a matching SHA-256 checksum.
4. [Create the signed update files](updates.md) and attach them with the APK and checksum to the matching GitHub release. Exclude signing material and the unsigned CI build.

### Verify a download

Download both release files into one directory. For version 5.5.0, run the following there.

```sh
shasum -a 256 -c SteelOutpost-5.5.0.apk.sha256
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs SteelOutpost-5.5.0.apk
```

The release certificate's SHA-256 fingerprint is `469b49e59e5737951c5ed2403a2c147a002d195527b9b689f8f445d9090cd180`.
