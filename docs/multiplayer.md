# Playing and spectating

[Back to the README](../README.md) · [Play online](https://steeloutpost.makesomething.in/) · [Watch online](https://steeloutpost.makesomething.in/?watch)

![Team Battle with the WAN option selected, Watch Live, Watch AI and Rename device](images/network.jpg)

## Create once, join either way

Choose **Team Battle → New Battle**. The host runs the simulation and the lobby shows the room ID and LAN address. **LAN** and **WAN** select how you find a game. Players using each method can share the same match. **Watch AI** also creates a room.

### WAN

Choose **WAN → Join a Friend** or **Watch Live → Watch WAN**, enter the six digits and press **Join** or **Watch**. All three clients stay in the game. Join before the host presses **Start** to play. Spectators can arrive after the match starts. The host can read the code under the ping during play.

### LAN

1. Connect to the same Wi-Fi or hotspot. Select **LAN → Join a Friend** or **Watch Live → Watch LAN**.
2. Choose the host from the automatically refreshed list, or enter the host’s IPv4 address on the keypad. For multiple games at one address, choose by name.
3. On Android, direct discovery uses UDP 47812 and play uses TCP 47811. Android peers can play directly without internet. Online IDs require a connection to the relay.
4. Browsers and iOS use a shared relay for nearby games. If a browser hides the host’s address, the host can press **Set LAN IP** and enter their own private Wi-Fi address. The relay uses this address to look up the room. It does not open a socket to the browser. For a local deployment, open [steeloutpost.local:8089](http://steeloutpost.local:8089/?lan) on the trusted network.

**Visibility** — The relay lists games to clients on its private network or sharing a public IPv4 address or IPv6 /64. This is an estimate of proximity. Shared internet gateways can include other households. VPNs and different network routes can hide nearby games. Names, advertised LAN addresses and room IDs are visible to that group. Anyone with the ID can join a waiting game or watch.

## Set up a match

The host can cycle seats between computer players, open seats and closed seats. Players take open seats first and can replace computer players. A guest can choose an unoccupied seat on either team. The left team has up to three bases and the right team has up to five.

Choose Green Land, Desert or Snow. Difficulty changes how computer players build, defend and attack. Boss tanks are available when the opposing team consists entirely of computer players. **3 People vs 5 PC** sets up a cooperative game with two seats for friends.

The host runs the simulation. When another player leaves a larger match, a computer player takes over. Leaving a duel awards the other player the win. Closing the host ends the room. The pause menu leaves a connected game running.

## Reconnecting

Stay in the same app or browser tab if the connection drops. The game retries automatically for up to 60 seconds after detecting the interruption. The room keeps your seat or spectator role. A match can advance during the outage. The next snapshot restores the current battlefield. Commands sent while disconnected may be lost.

The host must keep the simulation open. While the host is unreachable, the relay temporarily hides the room from discovery. It restores the listing when the host reconnects. Leaving voluntarily releases a seat immediately. A room ID alone cannot reclaim a seat. Restarting the relay, reloading the page or killing the app loses the in-memory session.

## Tips for spectators

- **Watch LAN** and **Watch WAN** switch networks from the viewing screen. Pick a listed game, type the host IP or enter a WAN code.
- **Map** fits the battlefield on screen. **Blue Base** and **Red Base** move to a surviving base. Use **+** and **−** to inspect a fight.
- **Watch AI** creates a battle with a computer in the host's seat. Playback returns to real time when someone joins.
- **Leave** disconnects a viewer. If you hosted the AI match, leaving closes the room.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| No local games appear | Check Wi-Fi isolation and the host IP. If clients use different gateways, try the room ID. A running match only appears under Watch Live. |
| Code rejected | Confirm both clients use the same relay and the host is still connected. Players must join before the start. |
| Name or progress looks different | Browser storage is separate for each site, including a LAN hostname, a numerical IP and the WAN site. |
| Low ping but a match stutters | Ping measures only the relay round trip. Check the host connection and keep the host in the foreground. |
| The browser cannot load the game | Use a browser with WebAssembly GC. Reload after a server update and check that the server serves the Wasm file with its correct MIME type. |
