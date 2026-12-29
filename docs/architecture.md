# How Steel Outpost works

[README](../README.md) · [Build and test](build.md) · [Hosting](hosting.md)

## Game loop

[Game.java](../core/Game.java) translates taps, gestures and buttons into orders. In single-player and on the hosting device it advances [World.java](../core/World.java) at 20 ticks per simulated second. Each tick updates income and upkeep, finishes construction and training, moves units, resolves combat and checks whether either side still has a base. [Scene.java](../core/Scene.java) interpolates positions and draws the battlefield.

[Level.java](../core/Level.java) defines the campaign, including the seven- and nine-minute survival missions. [Setup.java](../core/Setup.java) stores the map seed, terrain, difficulty and seats. Slots 0–2 are on the left and 3–7 on the right. All clients use the same slot palette regardless of which player is local.

The original bots manage construction and recruitment. [Brain.java](../core/Brain.java) coordinates the stronger computer teams. It identifies threatened bases, sends defenders, chooses an opposing base, gathers attackers and decides when to retreat. It adjusts recruitment to the opposing army and can attack down two lanes.

## Clients

| Layer | Source |
| --- | --- |
| Platform and graphics interfaces | [Plat.java](../core/Plat.java), [Gfx.java](../core/Gfx.java) |
| Android lifecycle, touch input, sound and Canvas | [MainActivity.java](../android/com/steeloutpost/game/MainActivity.java) |
| Direct Android network transport | [core/Net.java](../core/Net.java) |
| WebAssembly exports and JavaScript bindings | [Web.java](../web/java/Web.java), [game.js](../web/static/game.js) |
| Browser and iOS network transport | [web/java/Net.java](../web/java/Net.java), [rooms.js](../web/static/rooms.js) |
| iOS app and resource loading | [SteelOutpostApp.swift](../ios/App/SteelOutpostApp.swift), [BundleServer.swift](../ios/App/BundleServer.swift) |
| Generated sprite metadata and artwork | [Art.java](../core/Art.java), [assets](../assets), [art tools](../art) |

The [Maven build](../pom.xml) compiles the core through TeaVM. It replaces the Java socket implementation with the browser transport. Both provide the same interface to the shared game code.

## Room protocol

```mermaid
sequenceDiagram
    participant H as Host
    participant R as Room relay
    participant P as Player
    participant V as Spectator
    H->>R: CREATE
    R-->>H: CREATED with six-digit code
    P->>R: JOIN with code
    R-->>H: CONNECTED with peer ID
    P->>R: Player registration
    R->>H: Forward registration
    H-->>R: Lobby and match setup
    R-->>P: Setup with assigned slot
    V->>R: JOIN and viewer registration
    R->>H: Forward viewer registration
    H-->>R: Setup with spectator slot
    R-->>V: Setup
    loop During the match
        P->>R: Orders
        R->>H: Orders with sender ID
        H-->>R: World snapshot
        R-->>P: World snapshot
        R-->>V: World snapshot
    end
```

[relay.proto](../web/static/relay.proto) defines the Protocol Buffers envelope for each binary WebSocket message. It carries room creation, discovery, membership, ping and routing information. The payload retains the compact Java encoding for game commands, lobby state and snapshots. [server.mjs](../web/server.mjs) assigns peer IDs, forwards commands to the host and routes snapshots back to clients.

The host decides which seat belongs to each connection. Spectators use a reserved slot outside the eight playable slots. Both the relay and host reject spectator orders. The host sends updates about every 100 ms, or 150 ms for worlds with more than 300 units. Camera position and zoom stay local.

Both listeners share a single room map. Discovery filters by network before returning names, private addresses and room IDs. Android [RoomNet](../android/com/steeloutpost/core/RoomNet.java) merges direct TCP and WebSocket peers into the same host queue. The browser refreshes listings every two seconds. [discovery.mjs](../web/discovery.mjs) optionally advertises the relay's address through multicast DNS. Ping probes go to the relay directly, so the number excludes the hop to the host and time spent simulating a tick.

## Snapshot delivery

A relay that supports single-upload snapshots advertises `fanout` when creating or resuming a room. The host sends a single `SNAPSHOT` containing the complete world. A guest opts into `PATCH` with `patches` on join. The relay compares the current world with its previous full copy. An unsigned 16-bit big-endian length is followed by runs. The low seven bits of each run header encode the count minus one. The high bit means copy from the same position in the previous world. Otherwise the next bytes are literals. Patches are sent only when smaller than the whole world. Setup and commands stay per peer.

See the [architecture audit](architecture-audit.md) for compatibility, recovery, GPU paths and measured capacity.

## Host migration and room recovery

A display snapshot lacks the state required to simulate the next tick. [Checkpoint.java](../core/Checkpoint.java) extends a complete snapshot with the battle setup, orders, queues, precise entity values, AI state and random generator position. A 5.5 host uploads this roughly once per second. Only the elected player receives a copy on takeover. Normal snapshot traffic keeps its existing patch encoding.

The relay atomically replaces one file per resumable room. It stores ticket digests and absolute deadlines. After a crash, previously connected seats use the last successful save time as the start of their grace period. Restarting again cannot reset a disconnected seat's deadline. A surviving host resumes its live simulation. If the host is still away four seconds after loss, the relay selects one connected, migration-capable player with a game seat. It persists the role swap before sending the checkpoint and peer assignments. Until the new host produces a checkpoint the relay can replay the handoff. The old host returns as a guest. A full world resets the patch baseline.

Direct TCP games nominate a player in advance. Other devices receive that player's address and individual handoff credentials. A mixed Android host registers standby seats for direct participants with the relay so there is a single election. Direct-only play has no independent arbiter, so a partition that isolates the backup or simultaneous loss of both devices can prevent recovery. Direct-only takeover can change the LAN address and any separately advertised room ID. All recovery requires a surviving client session. No credentials are stored in the browser after reload.
