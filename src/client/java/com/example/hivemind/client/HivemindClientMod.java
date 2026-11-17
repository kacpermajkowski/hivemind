package com.example.hivemind.client;

import com.example.hivemind.HivemindMod;
import com.example.hivemind.manager.HivemindManager;
import com.example.hivemind.network.HivemindNetworkManager;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class HivemindClientMod implements ClientModInitializer {
	public static KeyMapping TOGGLE_HIVEMIND_KEY;

	@Override
	public void onInitializeClient() {
		HivemindMod.LOGGER.info("[Hivemind] Initializing Hivemind client mod...");

		// Register F12 Keybinding (visible in Controls menu and triggers toggle)
		TOGGLE_HIVEMIND_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.hivemind.toggle",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_F12,
				KeyMapping.Category.MISC
		));

		// Tick event: controller broadcasts inputs, follower applies inputs
		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			HivemindManager.getInstance().onClientTick(client);
		});

		// End tick: check KeyMapping consumption as well
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (TOGGLE_HIVEMIND_KEY.consumeClick()) {
				HivemindManager.getInstance().toggleHivemind();
			}
		});

		// Initialize local network server discovery / election and connect
		HivemindNetworkManager.getInstance().init();

		// Add shutdown hook to close sockets cleanly on client exit
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			HivemindMod.LOGGER.info("[Hivemind] Cleaning up network connections on shutdown...");
			HivemindNetworkManager.getInstance().shutdown();
		}, "Hivemind-Shutdown"));

		HivemindMod.LOGGER.info("[Hivemind] Client initialization complete.");
	}
}
