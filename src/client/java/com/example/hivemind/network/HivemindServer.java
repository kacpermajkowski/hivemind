package com.example.hivemind.network;

import com.example.hivemind.HivemindMod;
import com.example.hivemind.manager.HivemindManager;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class HivemindServer {
	private final ServerSocket serverSocket;
	private final List<ClientHandler> clients = new CopyOnWriteArrayList<>();
	private volatile boolean running = true;

	private volatile boolean hivemindActive = false;
	private volatile String currentControllerId = "";
	private volatile String currentControllerName = "";

	public HivemindServer(ServerSocket serverSocket) {
		this.serverSocket = serverSocket;
	}

	public void start() {
		Thread acceptThread = new Thread(this::runAcceptLoop, "Hivemind-Server-Accept");
		acceptThread.setDaemon(true);
		acceptThread.start();
		HivemindMod.LOGGER.info("[Hivemind] Server listening on localhost:{} (v{})", serverSocket.getLocalPort(), HivemindProtocol.getModVersion());
	}

	private void runAcceptLoop() {
		while (running && !serverSocket.isClosed()) {
			try {
				Socket socket = serverSocket.accept();
				socket.setTcpNoDelay(true);
				ClientHandler handler = new ClientHandler(socket);
				clients.add(handler);
				handler.start();
				HivemindMod.LOGGER.info("[Hivemind] Server accepted client connection from {}", socket.getRemoteSocketAddress());
			} catch (IOException e) {
				if (running) {
					HivemindMod.LOGGER.warn("[Hivemind] Server accept error: {}", e.getMessage());
				}
			}
		}
	}

	public synchronized void broadcastState(StateData state) {
		this.hivemindActive = state.active;
		this.currentControllerId = state.controllerId;
		this.currentControllerName = state.controllerName;

		for (ClientHandler client : clients) {
			client.sendState(state);
		}
	}

	public void relayInput(ClientHandler sender, InputData input) {
		if (!hivemindActive) return;
		for (ClientHandler client : clients) {
			if (client != sender) {
				client.sendInput(input);
			}
		}
	}

	public void removeClient(ClientHandler client) {
		clients.remove(client);
		HivemindMod.LOGGER.info("[Hivemind] Client disconnected. Active clients: {}", clients.size());

		// If the controller disconnected, deactivate Hivemind mode
		if (hivemindActive && client.getClientId() != null && client.getClientId().equals(currentControllerId)) {
			HivemindMod.LOGGER.info("[Hivemind] Controller disconnected! Stopping Hivemind mode.");
			broadcastState(new StateData(false, "", ""));
		}
	}

	public void stop() {
		running = false;
		try {
			if (!serverSocket.isClosed()) {
				serverSocket.close();
			}
		} catch (IOException ignored) {
		}
		for (ClientHandler client : clients) {
			client.close();
		}
		clients.clear();
	}

	public class ClientHandler {
		private final Socket socket;
		private DataInputStream in;
		private DataOutputStream out;
		private String clientId = "";
		private String playerName = "";
		private volatile boolean connected = true;

		public ClientHandler(Socket socket) {
			this.socket = socket;
		}

		public void start() {
			Thread thread = new Thread(this::runReadLoop, "Hivemind-Server-Client-" + socket.getPort());
			thread.setDaemon(true);
			thread.start();
		}

		public String getClientId() {
			return clientId;
		}

		public synchronized void sendState(StateData state) {
			if (!connected) return;
			try {
				out.writeByte(HivemindProtocol.PACKET_STATE_CHANGE);
				state.write(out);
				out.flush();
			} catch (IOException e) {
				close();
			}
		}

		public synchronized void sendInput(InputData input) {
			if (!connected) return;
			try {
				out.writeByte(HivemindProtocol.PACKET_INPUT);
				input.write(out);
				out.flush();
			} catch (IOException e) {
				close();
			}
		}

		private void runReadLoop() {
			try {
				in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
				out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

				// 1. Send Server Hello with version info as the very first packet
				out.writeByte(HivemindProtocol.PACKET_SERVER_HELLO);
				out.writeInt(HivemindProtocol.CURRENT_PROTOCOL_VERSION);
				out.writeUTF(HivemindProtocol.getModVersion());
				out.flush();

				// 2. Send initial current state upon connecting
				sendState(new StateData(hivemindActive, currentControllerId, currentControllerName));

				while (connected && running) {
					byte opcode = in.readByte();
					switch (opcode) {
						case HivemindProtocol.PACKET_CLIENT_HELLO -> {
							int clientProtocol = in.readInt();
							String clientVersion = in.readUTF();
							this.clientId = in.readUTF();
							this.playerName = in.readUTF();

							String serverVersion = HivemindProtocol.getModVersion();
							HivemindProtocol.VersionRelation relation = HivemindProtocol.compareVersions(clientVersion, serverVersion);

							if (relation == HivemindProtocol.VersionRelation.OLDER) {
								HivemindMod.LOGGER.warn("[Hivemind] Client '{}' connected, but their version ({}) is OLDER than server ({})!", playerName, clientVersion, serverVersion);
								HivemindManager.getInstance().notifyPlayer("§e[Hivemind] Client '§f" + playerName + "§e' connected, but their mod version is §6OLDER §e(Client: v" + clientVersion + ", Server: v" + serverVersion + ").");
							} else if (relation == HivemindProtocol.VersionRelation.NEWER) {
								HivemindMod.LOGGER.warn("[Hivemind] Client '{}' connected, but their version ({}) is NEWER than server ({})!", playerName, clientVersion, serverVersion);
								HivemindManager.getInstance().notifyPlayer("§e[Hivemind] Client '§f" + playerName + "§e' connected, but their mod version is §cNEWER §e(Client: v" + clientVersion + ", Server: v" + serverVersion + ").");
							} else {
								HivemindMod.LOGGER.info("[Hivemind] Registered client: {} ({}) with matching version v{}", playerName, clientId, clientVersion);
							}
						}
						case HivemindProtocol.PACKET_STATE_CHANGE -> {
							StateData state = StateData.read(in);
							broadcastState(state);
						}
						case HivemindProtocol.PACKET_INPUT -> {
							InputData input = InputData.read(in);
							relayInput(this, input);
						}
						case HivemindProtocol.PACKET_HEARTBEAT -> {
							// keepalive ping
						}
						default -> {
							HivemindMod.LOGGER.warn("[Hivemind] Unknown opcode from client: {}", opcode);
						}
					}
				}
			} catch (IOException e) {
				// Client disconnected
			} finally {
				close();
			}
		}

		public synchronized void close() {
			if (!connected) return;
			connected = false;
			try {
				socket.close();
			} catch (IOException ignored) {
			}
			removeClient(this);
		}
	}
}
