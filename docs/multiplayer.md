# Playing and spectating

[Back to the README](../README.md) · [Play online](https://steeloutpost.makesomething.in/) · [Watch online](https://steeloutpost.makesomething.in/?watch)

![Team Battle with the WAN option selected, Watch Live, Watch AI and Rename device](images/network.jpg)

## Pick a network

### WAN

Use WAN when players are on different networks. The host selects **New Battle** and shares the six digits displayed in the lobby. Players enter them under **Join a Friend** before the host starts. Spectators can enter them under **Watch Live → Watch WAN** at any time during the match.

The host can also find the code below the ping indicator during play. Anyone with the code can request a place or watch the match. Share it only with people you want to invite.

### LAN in a browser or the iOS app

A [LAN server](hosting.md#lan) must be running on the network. All participants should choose the same server.

1. Open **Team Battle → LAN**.
2. Choose **Auto discover** to use [steeloutpost.local](http://steeloutpost.local:8089/?lan). If multicast is unavailable, enter the LAN server's private IPv4 address and choose **Use IP**. Enter only the address, without a port or URL prefix.
3. Host with **New Battle** or use **Join a Friend** to see waiting games. The list refreshes every two seconds. If your game is outside the four visible results, use its room code.
4. To watch, choose **Watch Live → Watch LAN**. The directory includes both **Lobby** and **Live** entries. You can also type the local room code.

The browser opens the LAN server on port 8089. Local games stay on that server. A WAN code cannot open a LAN room. On networks that block multicast or route through a VPN, use the IP option. If a browser blocks a switch from HTTPS to local HTTP, open the LAN address directly on the trusted network.

### Android direct Wi-Fi

The native Android client searches the local network for another Android host. Connect the devices to the same Wi-Fi or hotspot. Choose the advertised host or enter the **host phone's IP** manually. Discovery uses UDP 47812 and matches use TCP 47811. Use matching builds for live spectators.

For a browser-hosted match, choose **WAN** to open the web client. Within the web client, select **LAN** if the others are using a LAN server.

## Set up a match

The host can cycle seats between computer players, open seats and closed seats. Players take open seats first and can replace computer players. A guest can choose an unoccupied seat on either team. The left team has up to three bases and the right team has up to five.

Choose Green Land, Desert or Snow. Difficulty changes how computer players build, defend and attack. Boss tanks are available when the opposing team consists entirely of computer players. **3 People vs 5 PC** sets up a cooperative game with two seats for friends.

The host runs the simulation. When another player leaves a larger match, a computer player takes over. Leaving a duel awards the other player the win. Closing the host ends the room. The pause menu leaves a connected game running.

## Tips for spectators

- **Watch LAN** and **Watch WAN** switch networks from the viewing screen. Select the desired local server or enter a WAN code.
- **Map** fits the battlefield on screen. **Blue Base** and **Red Base** move to a surviving base. Use **+** and **−** to inspect a fight.
- **Watch AI** creates a battle with a computer in the host's seat. Choose the network before starting to make the room available to other spectators. Playback returns to real time when someone joins.
- **Leave** disconnects a viewer. If you hosted the AI match, leaving closes the room.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| No local games appear | Verify that the host chose LAN, then enter the relay IP manually. A running match only appears under Watch Live. |
| Code rejected | Confirm both clients use the same relay and the host is still connected. Players must join before the start. |
| Name or progress looks different | Browser storage is separate for each site, including a LAN hostname, a numerical IP and the WAN site. |
| Low ping but a match stutters | Ping measures only the relay round trip. Check the host connection and keep the host in the foreground. |
| The browser cannot load the game | Use a browser with WebAssembly GC. Reload after a server update and check that the server serves the Wasm file with its correct MIME type. |
