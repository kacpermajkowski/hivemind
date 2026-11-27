## Input prompt 0

create a minecraft fabric 26.2 mod, that works like this:

1) Checks whether a Hivemind server is running on localhost if not, it becomes the Hivemind server. Otherwise it connects to the existing one.

2) When player presses F12 on any client running this mod (including the server client) all user movement ,attack, place and break inputs should be cloned onto other clients, regardless of which one started the hivemind mode. pressing F12 on any other client can stop the hivemind mode.

## 1

make it so that mod auto deploys into `C:\...\26.2 RPG REFERENCE\minecraft\mods`

## 2

add a feature that makes a beep sound if it find a gold block in 50 block radius

## 3

there is quite a bit of desync between clients, latency is not as important as sync

## 4

make sure the hivemind can recognize server version and inform the user that it found a server but the version is newer/older