> [!NOTE]
> 🤖 AI-generated prompt-first. Tested for my own use, not manually reviewed line by line. See [`PROMPTS.md`](./PROMPTS.md).

# Hivemind - Minecraft Fabric 26.2 Mod

A peer-to-peer localhost input cloning mod for **Minecraft 26.2** using **Fabric Loader (0.20.1+)** and **Fabric API (0.161.0+26.2)** on **Java 25**.

---

## Features

### 1. Automatic Localhost Server Discovery & Self-Healing
* When a Minecraft client with this mod starts up, it checks if a Hivemind communication server is already listening on `127.0.0.1:25542`.
* **If no server is found**: It automatically binds port `25542` and becomes the **Hivemind Server**.
* **If a server is already running**: It immediately connects to the existing server as a client.
* **Server Version Recognition & Compatibility Warnings**:
  * During handshake (`PACKET_SERVER_HELLO`), the client inspects the server's protocol and SemVer version.
  * **If the server is NEWER**: Informs the user immediately with a warning notice:
    `[Hivemind] Notice: Found a Hivemind server on localhost, but its version is NEWER (Server: vX, You: vY). Please update your mod if you experience issues!`
  * **If the server is OLDER**: Informs the user immediately:
    `[Hivemind] Notice: Found a Hivemind server on localhost, but its version is OLDER (Server: vX, You: vY). The other instance should be updated!`
  * Notifications queued while on the title or loading screens are automatically delivered as soon as the player enters a world.
* **Failover / Self-Healing**: If the client hosting the Hivemind server is closed, the surviving clients automatically detect the disconnect, elect a new server by binding port `25542`, and reconnect seamlessly without interrupting gameplay.

### 2. Multi-Client Input Cloning (F12)
* **Start Hivemind Mode**: Pressing **`F12`** on **any** client (including the server client) activates Hivemind mode.
  * The client where `F12` was pressed becomes the **Controller**.
  * All other connected clients immediately become **Followers**.
  * A clear visual notification is displayed in game (`[Hivemind] Mode ENABLED`).
* **Full Input Replication**:
  * **Movement**: Forward (`W`), Backward (`S`), Left (`A`), Right (`D`), Jump (`Space`), Sneak (`Shift`), and Sprint (`Ctrl`).
  * **Orientation**: Exact Camera Pitch & Yaw synchronization ensures all clients aim, target, and move in the same direction.
  * **Attack & Entity Combat**: Left-click attack inputs are replicated to attack mobs or players in front of followers.
  * **Continuous Block Breaking**: Holding attack (left click) continuously mines and breaks blocks across all followers.
  * **Place & Item Use**: Right-click place and use inputs (placing blocks, eating food, drawing bows, opening containers) are cloned in real-time.
  * **Hotbar Synchronization**: Switching active hotbar slots (0–8) synchronizes across followers so all instances hold corresponding tools or blocks.
* **Stop Hivemind Mode**: Pressing **`F12`** on **any** client (the controller, the server client, or any follower) immediately stops Hivemind mode for all clients, returning everyone to normal independent controls and safely releasing all keys.

### 3. Gold Block Proximity Detector (50-Block Radius)
* Continuously scans a **50-block spherical radius** around the player for `Blocks.GOLD_BLOCK`.
* **Zero Lag ($O(1)$ Palette Culling)**: Uses Minecraft's chunk section palette (`section.maybeHas(...)`) to instantly skip chunks/sections without gold blocks, introducing zero frame drops.
* **Proximity Beep**:
  * Emits an audible "beep" (`NOTE_BLOCK_PLING`) whenever a gold block is within 50 blocks.
  * Beep frequency and pitch scale with proximity (higher pitch and faster beeps the closer you get).
* **Toggleable**: Press **`G`** (rebindable in Controls) to enable or disable the Gold Detector on demand.

---

## Architecture Overview

```
                      +-----------------------------+
                      |   Hivemind Server (P2P)     |
                      |      127.0.0.1:25542        |
                      +--------------+--------------+
                                     |
           +-------------------------+-------------------------+
           |                                                   |
+----------v-----------+                             +---------v------------+
|  Minecraft Client 1  |                             |  Minecraft Client 2  |
|  (Server & Player)   |                             |   (Worker Client)    |
+----------+-----------+                             +---------+------------+
           |                                                   |
           +============ Low-Latency TCP Socket ===============+
                      (Input & State Streaming)
```

* **Zero Polling & Sub-millisecond Latency**: Uses TCP sockets with `TCP_NODELAY` enabled over localhost loopback for instantaneous input replication.
* **Deterministic Lockstep Tick Queue & Jitter Buffer**:
  * Eliminates packet bursts and skipped ticks caused by Windows timer jitter.
  * Every input tick is tagged with a monotonic sequence number. Followers buffer 4 ticks (~200ms) to guarantee every jump, attack click, place action, and movement impulse executes deterministically in exact order without loss.
  * Adaptive catch-up ensures followers never lag behind during micro-stutters.
* **Proportional Position & Velocity Alignment**:
  * Dynamically tracks relative offsets and counteracts physics/friction drift with gentle velocity corrections.
  * Automatically snaps position if distance error exceeds 1.5 blocks, preventing followers from getting stuck.
* **Background Window Unpausing & Cursor Isolation**: Injects via Mixins into Minecraft's `pauseGame` and `MouseHandler` so background/unfocused follower instances never pause, drop mouse grab, or suffer cursor-induced head rotation.

---

## Building the Mod

### Requirements
* **JDK 25** (Java 25 LTS)
* Internet connection for the initial Gradle run to resolve dependencies.

### Build Command
Run the Gradle wrapper from the root directory:

```bash
# Windows
.\gradlew.bat build

# Linux / macOS
./gradlew build
```

The compiled mod JAR is placed in:
```
build/libs/hivemind-1.0.0.jar
```

### Auto-Deployment
Every time you run `.\gradlew.bat build` or `.\gradlew.bat jar` (or explicitly `.\gradlew.bat deployMod`), the built JAR is automatically copied into:
```
C:\Users\user\AppData\Roaming\PrismLauncher\instances\26.2 RPG REFERENCE\minecraft\mods
```
Any older versions of `hivemind-*.jar` in the target directory are automatically cleaned up first.
The target path can be configured in [gradle.properties](file:///c:/Users/user/Desktop/hivemind/gradle.properties) via `deploy_dir`.

---

## Testing / Usage

1. Copy `hivemind-1.0.0.jar` into the `mods/` directory of your Minecraft 26.2 Fabric profiles.
2. Launch two (or more) instances of Minecraft 26.2 on the same computer:
   * Instance 1 will automatically host the Hivemind server on localhost.
   * Instance 2 (and subsequent instances) will connect to Instance 1.
3. Join the same multiplayer server or LAN world with both players.
4. Press **`F12`** on either instance:
   * The instance where `F12` was pressed will become the leader.
   * Move around, jump, sprint, mine blocks, and place items: the other instance will mirror every input!
5. Press **`F12`** on any instance to stop input cloning at any time.
