# Architecture review and server sizing · 5.4

[Architecture](architecture.md) · [Hosting](hosting.md) · [Update delivery](updates.md)

## Recommended capacity for up to four matches

Keep one Node relay with **1 vCPU, 256 MiB for the game container and 10 Mbps of available symmetric bandwidth** for updated clients. The optional discovery container has its own 64 MiB limit. For a dedicated Linux VM, start with 1 GiB RAM to allow for the OS, Docker and reverse proxy. Allow **25–30 Mbps in each direction** for rooms full of older clients, unusually busy battles or simultaneous site downloads. These are operating targets, not hard limits. Static file downloads can be served separately if they contend with active games.

The game host simulates each battle. The server handles membership, discovery and binary WebSocket routing. Adding server cores cannot compensate for a host that stops running the game.

### What was measured

A temporary container on the deployment host ran Node 24.24 with one CPU and 256 MiB, disconnected from the production network. Four simultaneous rooms replayed the busiest 30-second intervals from four seeded eight-army AI battles. The generator searched up to ten minutes per battle. Peak unit counts ranged from 162 to 184 and mean full snapshots from 3,834 to 3,938 bytes. We deliberately sent ten updates per second. Each room had one host plus the guests shown. Every received snapshot was compared byte for byte with the trace.

| Four rooms combined | Clients | Inbound Mbps | Outbound Mbps | CPU, one core | Peak relay RSS | Verified deliveries |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Legacy transport, 7 guests each | 32 | 8.682 | 8.677 | 1.98% | 84.3 MiB | 8,400 |
| 5.4 transport, 7 guests each | 32 | 1.240 | 1.917 | 1.13% | 83.5 MiB | 8,400 |
| 5.4 transport, 15 guests each | 64 | 1.240 | 4.108 | 1.42% | 83.6 MiB | 18,000 |

With seven guests per host, the measured reduction was **86% inbound and 78% outbound**. At 15 guests per room this works out to about 1.85 GB of relay egress per hour at sustained load. For a similar battle, estimate inbound Mbps as rooms × 10 × 3,875 × 8 ÷ 1,000,000. Multiply by the guests per room and the measured patch ratio of 0.22 for outbound. With legacy guests, use a ratio of 1. Direct Android Wi-Fi traffic bypasses the server.

The benchmark counts encoded Protobuf frames and the relay process's CPU and resident memory. It excludes TLS, TCP and WebSocket headers, WAN loss, commands, pings, asset delivery, proxy and OS usage. It measures a burst, not a long-duration soak or a theoretical maximum. Bandwidth increases with entity counts and spectator counts. Validate a busier deployment using actual interface counters.

### Reproduce

Build the web client first. Run on an isolated machine with loopback port 19877 free. The load driver starts a separate relay process.

```sh
mkdir -p build/bench
javac -d build/bench core/*.java desktop/Traffic.java
java -cp build/bench Traffic build/bench/traffic.bin
node tools/relay-load.mjs build/bench/traffic.bin --legacy
node tools/relay-load.mjs build/bench/traffic.bin
GUESTS=15 node tools/relay-load.mjs build/bench/traffic.bin
```

## Decisions and remaining risks

| Area | Finding and action |
| --- | --- |
| Network | Keep WebSockets and Protobuf. Previously each peer received a duplicate host upload. Now the relay advertises fanout and a host sends one full world per tick. The relay constructs at most one incremental version and one complete version for all recipients. No new service or codec dependency is needed. |
| Recovery | Patches depend on ordered delivery. The relay sends a full world at least every ten snapshots and after join, resume, or a skipped send. A patch with bad bounds discards its baseline. Clients recover on a full update. Old hosts and guests keep the original protocol. Direct Android sockets keep full worlds for compatibility. |
| Resilience | Version 5.5 adds persistent reservations and host migration. The figures above measure 5.4 and exclude recovery traffic. At 14.6 KB per checkpoint per second, allow about 0.47 Mbps extra inbound for four similar matches. Multiple active relays would require coordinated authority and storage. |
| Trust | The host controls game outcomes. Room codes enable entry and the private resume ticket reclaims an existing seat. Public IP grouping can group unrelated users behind shared NAT. Treat discovery as a convenience. Before competitive play, prioritize authoritative game validation and private-room controls. |
| GPU | WebKit and browsers batch sprites, terrain and effects into instanced WebGL 2 draws. A transparent Canvas 2D layer renders text and controls. Context loss falls back to Canvas 2D. Android uses the hardware-accelerated view canvas. The menu shows the active API. WebGL can run on software drivers, so check the driver when comparing performance. Simulation and network serialization remain CPU work. |
| Memory | GPU textures and decoded sprite sheets coexist. Profile on older phones before increasing texture resolution. The tint cache remains available for the Canvas fallback. Guests still allocate objects when applying a world, even when a patch reduces network bytes. |
| Release delivery | Signed game data activates between launches. Android verifies a native APK. Apple icons, Swift code and profile renewal require a new signed install. Back up the signing keys separately. Track failures to download updates locally if support reports stale clients. |
| Maintenance | Java owns the simulation and UI. Keep the Java and TeaVM transport implementations aligned using mixed-client tests. The Apple project and YAML settings must stay in sync. Test the release manifest and bundle round trip with each wrapper update. |
