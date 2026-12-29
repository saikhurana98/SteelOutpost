# Changelog

## 5.5.0

- Added automatic host migration during battles and 60-second seat recovery across relay restarts.
- Saved player orders, production queues, resources, AI state and the simulation clock in versioned checkpoints.
- Added direct Wi-Fi failover and mixed LAN/WAN recovery on Android. Spectators remain read-only.
- Added browser crash tests and native transport and simulation checks.

## 5.4.0

- Added the red tank icon to iPhone and iPad builds, a main-menu Quit button and a renderer label.
- Batched terrain, units, effects and team colors in WebGL 2 with a Canvas fallback. Android reports whether its drawing canvas is hardware accelerated.
- Reduced host uploads and spectator bandwidth using one snapshot per room and incremental updates for capable guests. Existing clients remain compatible.
- Added a repeatable four-room benchmark and [architecture audit](docs/architecture-audit.md).

## 5.3.0

- Recover the same player, host or spectator session after a network interruption of up to 60 seconds. The relay keeps private reconnect credentials separate from public room IDs. Direct Android Wi-Fi connections also reserve seats.
- Check for signed updates when sideloaded apps start. Android downloads a new APK for confirmation. Local iPhone and iPad builds stage verified WebKit game files for the next launch and keep the bundled game available offline.
- Build the iPhone and iPad app on a local Mac from source. Verify the simulator app and an unsigned arm64 device build with Xcode.

## 5.2.0

- Fixed missing host rooms. Every connected host registers one six-digit room ID on the shared relay, including Android hosts and AI battles. The host sees the ID even when a join notification appears.
- Restored automatic LAN discovery alongside optional host IPv4 entry. Players see open lobbies. Spectators can also see live games.
- Join or watch WAN rooms inside the Android app using WebSockets and Protocol Buffers. Direct Android Wi-Fi connections can share a match with online players.
- Added a local Mac build queue for the iOS simulator and a manual Xcode workflow for native changes.
- Toggle fullscreen from the main menu, the pause screen or the F key. Added a landscape Home Screen shortcut for mobile browsers.

## 5.1.0

- Play the ten-mission campaign and team battles in a browser using WebAssembly. The iOS app bundles the same game and artwork.
- Host or join a WAN match by six-digit code. The relay uses binary Protocol Buffers over WebSockets. Android retains direct Wi-Fi multiplayer and opens the web client for WAN games.
- Separate LAN and WAN rooms. Discover a local server through multicast DNS or enter its private IPv4 address. Browse waiting games and live matches on the selected LAN server.
- Switch between **Watch LAN** and **Watch WAN** directly from the spectator screen.
- Choose **Watch Live** to spectate a lobby or an active battle without occupying a player slot. Pan, zoom, switch between bases and follow the score.
- Choose **Watch AI** to configure an automated battle. When playing alone, switch between 1×, 2× and 4×.
- Choose **Rename device** in Team Battle to set a local display name of up to 14 characters.
- Use the same eight player colors on every device. A slot keeps its color in the lobby, on the battlefield and on the minimap.
- Show server round-trip time in the lobby and in battle. Green means below 100 ms, yellow means 100–500 ms inclusive, and red means above 500 ms.
- Keep Android signing keys and credentials out of source control. CI builds an unsigned APK. The release includes a locally signed universal APK and checksum under a new application ID.

## 5.0

Original Android game with a Java simulation, campaign, team AI, Wi-Fi play, desktop testing tools and sprite and sound generators.
