# Steel Outpost

**[Play in your browser](https://steeloutpost.makesomething.in/) · [Download Android APK](https://github.com/saikhurana98/SteelOutpost/releases/download/v5.5.0/SteelOutpost-5.5.0.apk) · [Watch a live match](https://steeloutpost.makesomething.in/?watch) · [Build the game](docs/build.md) · [Host a server](docs/hosting.md) · [Changelog](CHANGELOG.md)**

Three paths connect your base to the enemy. Get the steel mill running, feed your army, then decide where to push. Commit everyone to the middle and a flanking force can walk straight into your base.

Play ten campaign missions, organize teams from **1 vs 1 to 3 vs 5**, or watch two computer armies fight. The browser, iPhone and iPad clients share a WebAssembly build of the original Java simulation.

[![A team battle on the desert map, with all three routes and both teams visible](docs/images/spectator.jpg)](https://steeloutpost.makesomething.in/)

[Architecture review and sizing for four simultaneous games](docs/architecture-audit.md)

## Start playing

| Goal | Where to go |
| --- | --- |
| Learn the game | **Levels → First Post**. Follow the prompts to build your economy and send out your first squad. |
| Host a match | **Team Battle → New Battle**. Share the six-digit room ID or your local IP. Wait for players before pressing **Start**. |
| Join online | **Team Battle → WAN → Join a Friend**. Enter the code and choose your seat. |
| Play locally | **Team Battle → LAN → Join a Friend**. Choose a nearby game or type the host’s Wi-Fi IP. |
| Watch a friend | **Team Battle → Watch Live**. Choose **Watch LAN** for nearby games or **Watch WAN** for an online code. |
| Watch the computer play | **Team Battle → Watch AI**. Choose a map, difficulty, team sizes and boss tanks, then press **Start**. |

Choose **Rename device** in Team Battle to change the name people see in the lobby. Each player slot has a fixed color across all screens. A player who switches seats takes the new seat’s color.

The main menu shows the renderer in use. **Quit** closes the Android activity. On Apple devices and in the browser, it stops the game and audio. Select **Play again** to restart. During a match use **Leave** or **Give up** from the pause menu.

### Reconnect after an interruption

Keep the match open. After a connection drops, the game retries for up to **60 seconds**. A returning player keeps their seat and a returning spectator stays read-only. During a live match, another connected 5.5 player can take over automatically if the host disconnects. The relay remembers rooms across restarts. Leaving, force-quitting or reloading discards your own session. [How recovery works](docs/multiplayer.md#reconnecting).

### Watch without taking a seat

Spectators can join an open lobby or a battle already in progress. Drag the map, tap the minimap, or jump to either team's base. The score shows surviving bases, population and kills. Spectators cannot build or give orders. Solo AI games can run at 1×, 2× or 4×.

| Local discovery | Online room code |
| --- | --- |
| ![LAN spectator screen listing an active game and a lobby](docs/images/lan.jpg) | ![WAN spectator screen with the six-digit keypad](docs/images/wan.jpg) |

**Ping** measures a round trip from your device to the room server every two seconds. Green is below 100 ms, yellow is 100–500 ms inclusive, and red is above 500 ms. The host runs the match, so keep that tab or app open and in the foreground.

### Full screen

Choose **Full screen** on the main menu or pause screen, or press **F** during play. Press **F** again to return. On iPhones without a browser fullscreen control, use **Safari → Share → Add to Home Screen**, launch the new icon, and rotate to landscape.

## Your first battle

Start with a **steel mill**, **farm**, **bank** and **barracks**. Workers staff resource buildings automatically, up to three per building. Hire five workers in total and build a squad of eight riflemen. Select **Army** and choose **Top**, **Middle** or **Bottom**.

| Resource | How to use it |
| --- | --- |
| Steel | Construct and upgrade buildings. An army that cannot pay upkeep deals half damage. |
| Food | Keep troops moving and recruiting. Running out slows movement and stops hiring. |
| Gold | Hire workers, infantry and vehicles. |

Tap a soldier to select it, double-tap to select nearby units of that type, then tap a destination. Drag to pan and pinch or scroll to zoom. Destroy every opposing base to win. In the two survival missions, you can also win by holding out until time expires.

| Building a base | Defending against an assault |
| --- | --- |
| ![Construction controls and three paths from the blue base](docs/images/play.jpg) | ![A mixed force attacking a base in close-up](docs/images/siege.jpg) |

## Platforms

| Client | Campaign and AI | Local multiplayer | Online multiplayer |
| --- | --- | --- | --- |
| Browser | WebAssembly GC | Nearby games or host IP via relay | Secure WebSockets |
| iPhone and iPad | Bundled game in WKWebView | Nearby games or host IP via relay | Secure WebSockets |
| Android app | Original Java game | Direct Wi-Fi or hotspot | In-app room ID |

The [Android release](https://github.com/saikhurana98/SteelOutpost/releases/latest) includes a signed universal APK and its SHA-256 checksum. Version 5.5.0 installs alongside the original Android game and keeps its progress separately.

**Sideloaded updates** start with version 5.3. Install this version once. Android downloads a verified APK and asks you to install it from the main menu. The local iPhone and iPad builds check for signed game files at startup and use them on the next full launch. Apple signing and native app changes still require a new install. [Update details](docs/updates.md)

Android, browser and iOS clients can play together. Android hosts also accept direct Wi-Fi connections without internet. A browser may hide the host’s private address. In that case, choose **Set LAN IP** in the host lobby to enable joining by IP. Discovery still works without typing an address.

See the **[multiplayer guide](docs/multiplayer.md)** for room discovery, IP addresses and troubleshooting.

## For developers

With JDK 21, Maven 3.9 and Node.js 24 installed, run these commands from the repository root.

```sh
npm ci --ignore-scripts
mvn -B -ntp clean package
npm start
```

Open [the local game](http://127.0.0.1:8080). The same process serves the client and relays room traffic.

- [Contributing](CONTRIBUTING.md) covers setup, test-first development, reviews and [AI agent rules](AGENTS.md).
- [Build and test](docs/build.md) covers browser tests, the desktop simulation, Xcode and Android packaging.
- [Hosting](docs/hosting.md) covers Docker, LAN discovery, HTTPS, WebSocket routing and health checks.
- [Architecture](docs/architecture.md) maps the game loop, AI, graphics and networking to the source.
- [GitHub Actions](https://github.com/saikhurana98/SteelOutpost/actions/workflows/build.yml) checks Android and web builds. [Delivery](docs/ci.md) covers the home test service, local Apple queue and release staging.
