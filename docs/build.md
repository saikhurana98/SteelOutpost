# Build and test

[README](../README.md) · [Hosting](hosting.md) · [Architecture](architecture.md)

## WebAssembly

Use JDK 21, Maven 3.9 and Node.js 24. Run commands from the repository root. Install the locked Node dependencies before packaging so Maven can copy the Protocol Buffers browser runtime.

```sh
npm ci --ignore-scripts
mvn -B -ntp clean package
npm start
```

Open [127.0.0.1:8080](http://127.0.0.1:8080). The default bind address is loopback. Maven writes the deployable game to `target/web/`. The relay loads assets into memory on startup, so restart it after rebuilding. Opening the HTML file directly bypasses the server and will not work.

For local LAN development, start a separate process in another terminal.

```sh
NETWORK_MODE=lan PORT=8089 node web/server.mjs
```

Open [127.0.0.1:8089](http://127.0.0.1:8089) for the LAN directory. See [Hosting](hosting.md) to serve other devices.

## Browser tests

With both processes running, use a separate terminal.

```sh
npx playwright install chromium webkit
npm test
WEBKIT=1 npm test
LAN=1 GAME_URL=http://127.0.0.1:8089 npm test
```

The tests operate the canvas controls. They start a campaign, save a device name, create a room, move a guest to the opposing team, join a live match as a spectator and check the ping colors at 99, 100, 500 and 501 ms. The LAN run also checks IP validation and discovers both a waiting lobby and an active game.

Set `CHANNEL=chrome` to run the Chromium test with an installed Chrome browser. Set `GAME_URL` to test a specific deployment. The test opens real, temporary rooms on that server.

## Desktop simulation

The Java simulation has no Android dependency. Run the map and campaign checks without starting a network server.

```sh
mkdir -p target/desktop
javac -d target/desktop core/*.java desktop/*.java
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

Build the web client first. Open [SteelOutpost.xcodeproj](../ios/SteelOutpost.xcodeproj) in Xcode, select the **SteelOutpost** scheme and choose an iPhone simulator. The deployment target is iOS 18.4. The project includes `target/web` as a folder resource. Rebuild that folder when changing Java or browser code.

```sh
xcodebuild -project ios/SteelOutpost.xcodeproj -scheme SteelOutpost \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath target/ios CODE_SIGNING_ALLOWED=NO build
```

The SwiftUI app uses WKWebView to load bundled resources through `outpost://game/`. The campaign and local computer battles can run without a server. Online play uses the endpoint in [BundleServer.swift](../ios/App/BundleServer.swift). LAN games require access to the local network.

Select your own signing team and an available bundle identifier for a physical device. A simulator build is not an App Store or TestFlight package. The checked-in Xcode project can be regenerated with XcodeGen using `xcodegen generate --spec ios/project.yml` after the web build.

## Android

The Android source retains the original shell build. [build.sh](../build.sh) expects the Android 23 platform JAR at the path defined by `J`, a Java compiler, `aapt`, `dalvik-exchange` and `zipalign`. It recreates the local `build/` directory and produces an unsigned APK at `build/a.apk`.

Sign the APK with your own Android signing material outside the repository. No keystore or signing password is distributed here.
