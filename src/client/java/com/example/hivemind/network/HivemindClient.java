package com.example.hivemind.network;

import com.example.hivemind.HivemindMod;
import com.example.hivemind.manager.HivemindManager;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;

public class HivemindClient {
	private final String host;
	private final int port;
	private final String clientId;
	private final String playerName;

	private Socket socket;
	private DataInputStream in;
	private DataOutputStream out;
	private volatile boolean connected = false;

	public HivemindClient(String host, int port, String clientId, String playerName) {
		this.host = host;
		this.port = port;
		this.clientId = clientId;
		this.playerName = playerName;
	}

	public boolean connect() {
		try {
			socket = new Socket(InetAddress.getByName(host), port);
			socket.setTcpNoDelay(true);
			in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
			out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
			connected = true;

			// Send Hello handshake with version info
			out.writeByte(HivemindProtocol.PACKET_CLIENT_HELLO);
			out.writeInt(HivemindProtocol.CURRENT_PROTOCOL_VERSION);
			out.writeUTF(HivemindProtocol.getModVersion());
			out.writeUTF(clientId);
			out.writeUTF(playerName != null ? playerName : "Player");
			out.flush();

			Thread readThread = new Thread(this::runReadLoop, "Hivemind-Client-Reader");
			readThread.setDaemon(true);
			readThread.start();

			HivemindMod.LOGGER.info("[Hivemind] Client connected to Hivemind Server on {}:{}", host, port);
			return true;
		} catch (IOException e) {
			connected = false;
			return false;
		}
	}

	public boolean isConnected() {
		return connected && socket != null && !socket.isClosed();
	}

	public synchronized void sendState(StateData state) {
		if (!isConnected()) return;
		try {
			out.writeByte(HivemindProtocol.PACKET_STATE_CHANGE);
			state.write(out);
			out.flush();
		} catch (IOException e) {
			disconnect();
		}
	}

	public synchronized void sendInput(InputData input) {
		if (!isConnected()) return;
		try {
			out.writeByte(HivemindProtocol.PACKET_INPUT);
			input.write(out);
			out.flush();
		} catch (IOException e) {
			disconnect();
		}
	}

	private void runReadLoop() {
		try {
			while (connected && !socket.isClosed()) {
				byte opcode = in.readByte();
				switch (opcode) {
					case HivemindProtocol.PACKET_SERVER_HELLO -> {
						int serverProtocol = in.readInt();
						String serverVersion = in.readUTF();
						handleServerVersion(serverProtocol, serverVersion);
					}
					case HivemindProtocol.PACKET_STATE_CHANGE -> {
						StateData state = StateData.read(in);
						HivemindManager.getInstance().onStateChange(state);
					}
					case HivemindProtocol.PACKET_INPUT -> {
						InputData input = InputData.read(in);
						HivemindManager.getInstance().onInputReceived(input);
					}
					case HivemindProtocol.PACKET_HEARTBEAT -> {
						// Heartbeat response if needed
					}
					default -> {
						HivemindMod.LOGGER.warn("[Hivemind] Unknown packet from server: {}", opcode);
					}
				}
			}
		} catch (IOException e) {
			// Disconnected
		} finally {
			disconnect();
		}
	}

	private void handleServerVersion(int serverProtocol, String serverVersion) {
		String localVersion = HivemindProtocol.getModVersion();
		HivemindProtocol.VersionRelation relation = HivemindProtocol.compareVersions(serverVersion, localVersion);

		if (relation == HivemindProtocol.VersionRelation.NEWER) {
			HivemindMod.LOGGER.warn("[Hivemind] Found Hivemind server on localhost, but its version ({}) is NEWER than local version ({})!", serverVersion, localVersion);
			HivemindManager.getInstance().notifyPlayer("§e§l[Hivemind] Notice:§r§e Found a Hivemind server on localhost, but its version is §cNEWER §e(Server: v" + serverVersion + ", You: v" + localVersion + "). Please update your mod if you experience issues!");
		} else if (relation == HivemindProtocol.VersionRelation.OLDER) {
			HivemindMod.LOGGER.warn("[Hivemind] Found Hivemind server on localhost, but its version ({}) is OLDER than local version ({})!", serverVersion, localVersion);
			HivemindManager.getInstance().notifyPlayer("§e§l[Hivemind] Notice:§r§e Found a Hivemind server on localhost, but its version is §6OLDER §e(Server: v" + serverVersion + ", You: v" + localVersion + "). The other instance should be updated!");
		} else {
			HivemindMod.LOGGER.info("[Hivemind] Connected to Hivemind server on localhost with matching version (v{}).", serverVersion);
			HivemindManager.getInstance().notifyPlayer("§7[Hivemind] Connected to existing Hivemind server (v" + serverVersion + ").");
		}
	}

	public synchronized void disconnect() {
		if (!connected) return;
		connected = false;
		try {
			if (socket != null && !socket.isClosed()) {
				socket.close();
			}
		} catch (IOException ignored) {
		}
		HivemindMod.LOGGER.warn("[Hivemind] Client disconnected from server.");
		HivemindNetworkManager.getInstance().onClientDisconnected();
	}
}
