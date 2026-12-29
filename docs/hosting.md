# Host Steel Outpost

[README](../README.md) · [Build instructions](build.md) · [Network protocol](architecture.md#room-protocol)

The server serves the game and relays binary WebSocket frames. Rooms live in memory. Restarting a relay ends its rooms, so check for active players before updating. No database is required.

## Docker setup

Use Docker Compose 2.24.4 or later for the `!override` tag in [compose.yaml](../compose.yaml). First [build the WebAssembly client](build.md#webassembly), then run the following from the repository root.

```sh
docker compose up -d --build
curl -fsS http://127.0.0.1:8088/healthz
```

The default configuration serves the WAN client on loopback. For a host with a reverse proxy on another machine, set `LISTEN_HOST` to the Docker host's private address. Use your own values in a local, untracked `.env` file.

```dotenv
LISTEN_HOST=192.168.1.20
PUBLIC_ORIGIN=https://game.example.org
```

| Service | Listen address | Role |
| --- | --- | --- |
| `game` | `LISTEN_HOST:8088` | WAN rooms behind your HTTPS proxy |
| `lan` | `LISTEN_HOST:8089` | Local client, room codes and LAN-only directory |
| `discovery` | UDP 5353 on the host | Optional multicast DNS responder for `steeloutpost.local` |

Each game service runs as a non-root user with a read-only container filesystem. The optional discovery helper uses the host network to answer multicast on the configured IPv4 interface. Run one responder per multicast domain.

## WAN

Forward HTTPS and WebSocket upgrades for the same hostname to the game service. Set `PUBLIC_ORIGIN` to that HTTPS origin with no path or trailing slash. The relay checks the browser origin when opening `/ws`. Keep the LAN service private.

For example, a Caddy proxy on the same machine can use this configuration with the loopback bind address.

```caddyfile
game.example.org {
    reverse_proxy 127.0.0.1:8088
}
```

The browser uses the current site's WebSocket endpoint. For a fork, change the WAN shortcut in [rooms.js](../web/static/rooms.js), the iOS endpoint in [BundleServer.swift](../ios/App/BundleServer.swift) and the Android browser link in [MainActivity.java](../android/com/steeloutpost/game/MainActivity.java) to your own domain.

## LAN

Set `LISTEN_HOST` to the server's LAN IPv4 address. Start the LAN profile and, on a Linux host where multicast is available, the optional discovery profile.

```sh
docker compose --profile lan --profile discovery up -d --build
docker compose --profile lan --profile discovery ps
```

On another device on the same network, open [steeloutpost.local:8089](http://steeloutpost.local:8089/?lan) or enter the server IP in the game's LAN dialog. The hostname locates the relay. A separate directory request lists games on that relay. Manual IP entry skips multicast and still provides the live game list.

- Use LAN mode only on a trusted network. It uses HTTP and WebSockets without TLS.
- Restrict TCP 8089 to the local network. Keep it off the public reverse proxy.
- Multicast discovery needs UDP 5353 on the same link. Guest Wi-Fi isolation, separate VLANs and VPNs may block it.
- The browser and iOS LAN directory is separate from Android's direct Wi-Fi lobby.

## Verify and update

```sh
curl -fsS https://game.example.org/healthz
curl -fsS https://game.example.org/network.js
curl -fsS http://192.168.1.20:8089/network.js
docker compose --profile lan --profile discovery logs --tail 30
```

The health endpoint returns `ok`. The WAN configuration reports `localGames=false` and the LAN configuration reports `localGames=true`. Verify a real WebSocket session with the [browser tests](build.md#browser-tests).

After updating source, run `npm ci --ignore-scripts`, rebuild with Maven and repeat the Compose command for your enabled profiles. The GitHub workflow creates build artifacts and runs tests. It does not deploy to a home server.
