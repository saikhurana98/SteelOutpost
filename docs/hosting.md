# Host Steel Outpost

[README](../README.md) · [Build instructions](build.md) · [Network protocol](architecture.md#room-protocol)

See the [measured four-room capacity report](architecture-audit.md) for CPU, RAM, network limits and the replay benchmark.

The server serves the game and relays binary WebSocket frames. The LAN and WAN listeners share one persistent room directory. Compose mounts the named volume `rooms` at `/app/rooms`. A standalone server uses `.rooms/` unless you set `ROOM_DIR`. Keep this directory private and writable by the relay user. Run a single relay process per directory. No database is required.

Restart or recreate the game container with the same volume. Avoid removing the volume during an update. Keep downtime well under 60 seconds, allowing time for detection and client retries. The relay stores ticket digests, seat assignments, setup and a recent simulation checkpoint. It removes closed rooms and discards expired reservations at startup. A storage failure returns HTTP 503 on the health check. The first upgrade from a memory-only relay still needs an empty server.

## Docker setup

Use Docker Compose with [compose.yaml](../compose.yaml). First [build the WebAssembly client](build.md#webassembly), then run the following from the repository root.

```sh
docker compose up -d --build
curl -fsS http://127.0.0.1:8088/healthz
```

The default configuration serves the WAN client on loopback. For a host with a reverse proxy on another machine, set `LISTEN_HOST` to the Docker host's private address. Use your own values in a local, untracked `.env` file.

```dotenv
LISTEN_HOST=192.168.1.20
PUBLIC_ORIGIN=https://game.example.org
TRUSTED_PROXY=192.168.1.10
```

| Service | Listen address | Role |
| --- | --- | --- |
| `game` | `LISTEN_HOST:8088` | WAN rooms behind your HTTPS proxy |
| `game` | `LISTEN_HOST:8089` | LAN listener sharing the same room registry |
| `discovery` | UDP 5353 on the host | Optional multicast DNS responder for `steeloutpost.local` |

The game service runs as a non-root user with a read-only root filesystem and a writable room volume. The optional discovery helper uses the host network to answer multicast on the configured IPv4 interface. Run one responder per multicast domain.

## WAN

Forward HTTPS and WebSocket upgrades for the same hostname to the game service. Set `PUBLIC_ORIGIN` to that HTTPS origin with no path or trailing slash. The relay checks the browser origin when opening `/ws`. Keep the LAN listener private. Set `TRUSTED_PROXY` to the exact proxy address seen by the relay and have it append the actual client address to `X-Forwarded-For`. Without that setting, HTTPS connections from a private proxy cannot browse rooms. Room IDs still work.

For example, a Caddy proxy on the same machine can use this configuration with the loopback bind address.

```caddyfile
game.example.org {
    reverse_proxy 127.0.0.1:8088
}
```

The browser uses the current site's WebSocket endpoint. For a fork, change the iOS endpoint in [BundleServer.swift](../ios/App/BundleServer.swift) and the Android endpoint in [RoomNet.java](../android/com/steeloutpost/core/RoomNet.java) to your own domain.

## LAN

Use `WAN_PORT` to override the default port 8088. Set `LISTEN_HOST` to the server's LAN IPv4 address. Both listeners start together. On Linux with multicast, enable the discovery profile to advertise the LAN hostname.

```sh
docker compose --profile discovery up -d --build
docker compose --profile discovery ps
```

On another device on the same network, open [steeloutpost.local:8089](http://steeloutpost.local:8089/?lan) or open the server’s private IP with port 8089 in a browser. The in-game LAN keypad takes a host device address. The LAN and WAN listeners share room IDs.

- Use LAN mode only on a trusted network. It uses HTTP and WebSockets without TLS.
- Restrict TCP 8089 to the local network. Keep it off the public reverse proxy.
- Multicast discovery needs UDP 5353 on the same link. Guest Wi-Fi isolation, separate VLANs and VPNs may block it.
- Android combines direct Wi-Fi results with nearby relay listings. See [visibility and network limits](multiplayer.md#lan).

## Verify and update

```sh
curl -fsS https://game.example.org/healthz
curl -fsS https://game.example.org/network.js
curl -fsS http://192.168.1.20:8089/network.js
docker compose --profile discovery logs --tail 30
```

The health endpoint returns `ok`. The WAN configuration reports `localGames=false` and the LAN configuration reports `localGames=true`. Verify a real WebSocket session with the [browser tests](build.md#browser-tests).

After updating source, run `npm ci --ignore-scripts`, rebuild with Maven and repeat the Compose command for your enabled profiles. The GitHub workflow creates build artifacts and runs tests. It does not deploy to a home server.
