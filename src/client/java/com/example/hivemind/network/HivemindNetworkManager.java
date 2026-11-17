package com.example.hivemind.network;

import com.example.hivemind.HivemindMod;
import com.example.hivemind.manager.HivemindManager;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

public class HivemindNetworkManager {
	private static final HivemindNetworkManager INSTANCE = new HivemindNetworkManager();

	private HivemindServer server;
	private HivemindClient client;
	private boolean hostingServer = false;
	private final AtomicBoolean reconnecting = new AtomicBoolean(false);

	public static HivemindNetworkManager getInstance() {
		return INSTANCE;
	}

	private HivemindNetworkManager() {
	}

	public synchronized void init() {
		reconnecting.set(false);
		String clientId = HivemindManager.getInstance().getLocalClientId();
		String playerName = getPlayerName();

		// Step 1: Check whether a Hivemind server is running on localhost
		boolean existingServerRunning = probeLocalhostServer();

		if (!existingServerRunning) {
			// Not running: Attempt to become the Hivemind server
			try {
				ServerSocket serverSocket = new ServerSocket();
				serverSocket.setReuseAddress(true);
				serverSocket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), HivemindProtocol.DEFAULT_PORT));
				
				server = new HivemindServer(serverSocket);
				server.start();
				hostingServer = true;
				HivemindManager.getInstance().setServer(true);
				HivemindMod.LOGGER.info("[Hivemind] Successfully became the Hivemind server on localhost:{}", HivemindProtocol.DEFAULT_PORT);
			} catch (IOException e) {
				// Port already taken in a race, another client became server
				HivemindMod.LOGGER.info("[Hivemind] Could not bind server port (another instance just took it): {}", e.getMessage());
				hostingServer = false;
				HivemindManager.getInstance().setServer(false);
			}
		} else {
			HivemindMod.LOGGER.info("[Hivemind] Existing Hivemind server detected on localhost:{}", HivemindProtocol.DEFAULT_PORT);
			hostingServer = false;
			HivemindManager.getInstance().setServer(false);
		}

		// Step 2: Connect to the server on localhost
		client = new HivemindClient("127.0.0.1", HivemindProtocol.DEFAULT_PORT, clientId, playerName);
		boolean connected = client.connect();
		if (!connected) {
			// If connect failed (e.g. server was just booting), retry in background
			scheduleReconnect();
		}
	}

	private boolean probeLocalhostServer() {
		try (Socket testSocket = new Socket()) {
			testSocket.connect(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), HivemindProtocol.DEFAULT_PORT), 200);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	private String getPlayerName() {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc.getUser() != null) {
				return mc.getUser().getName();
			}
		} catch (Throwable ignored) {
		}
		return "Player";
	}

	public boolean isHostingServer() {
		return hostingServer;
	}

	public HivemindClient getClient() {
		return client;
	}

	public synchronized void onClientDisconnected() {
		if (reconnecting.compareAndSet(false, true)) {
			scheduleReconnect();
		}
	}

	private void scheduleReconnect() {
		Thread thread = new Thread(() -> {
			try {
				Thread.sleep(1000);
			} catch (InterruptedException ignored) {
			}
			HivemindMod.LOGGER.info("[Hivemind] Re-evaluating Hivemind server role and reconnecting...");
			init();
		}, "Hivemind-Reconnect");
		thread.setDaemon(true);
		thread.start();
	}

	public void shutdown() {
		if (client != null) {
			client.disconnect();
		}
		if (server != null) {
			server.stop();
		}
	}
}
