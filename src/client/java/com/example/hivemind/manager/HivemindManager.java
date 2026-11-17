package com.example.hivemind.manager;

import com.example.hivemind.HivemindMod;
import com.example.hivemind.mixin.client.MinecraftAccessor;
import com.example.hivemind.network.HivemindClient;
import com.example.hivemind.network.HivemindNetworkManager;
import com.example.hivemind.network.InputData;
import com.example.hivemind.network.StateData;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;

import java.util.UUID;

public class HivemindManager {
	private static final HivemindManager INSTANCE = new HivemindManager();

	private final String localClientId = UUID.randomUUID().toString();
	private boolean server = false;

	private volatile boolean active = false;
	private volatile String currentControllerId = "";
	private volatile String currentControllerName = "";

	private volatile InputData latestFollowerInput = null;
	private volatile boolean pendingAttackClick = false;
	private volatile boolean pendingUseClick = false;

	private boolean wasAttacking = false;
	private long lastToggleTime = 0;

	public static HivemindManager getInstance() {
		return INSTANCE;
	}

	private HivemindManager() {
	}

	public String getLocalClientId() {
		return localClientId;
	}

	public boolean isServer() {
		return server;
	}

	public void setServer(boolean server) {
		this.server = server;
	}

	public boolean isActive() {
		return active;
	}

	public boolean isController() {
		return active && localClientId.equals(currentControllerId);
	}

	public boolean isFollower() {
		return active && !localClientId.equals(currentControllerId);
	}

	public InputData getLatestFollowerInput() {
		return latestFollowerInput;
	}

	public synchronized void toggleHivemind() {
		long now = System.currentTimeMillis();
		if (now - lastToggleTime < 300) {
			return;
		}
		lastToggleTime = now;

		HivemindClient client = HivemindNetworkManager.getInstance().getClient();
		if (client == null || !client.isConnected()) {
			notifyPlayer("§c[Hivemind] Cannot toggle: Not connected to Hivemind network on localhost!");
			return;
		}

		if (active) {
			// Stop Hivemind mode across all clients
			HivemindMod.LOGGER.info("[Hivemind] Player requested to stop Hivemind mode.");
			client.sendState(new StateData(false, "", ""));
		} else {
			// Start Hivemind mode with THIS client as controller
			String playerName = getPlayerName();
			HivemindMod.LOGGER.info("[Hivemind] Player {} ({}) started Hivemind mode.", playerName, localClientId);
			client.sendState(new StateData(true, localClientId, playerName));
		}
	}

	public void onStateChange(StateData state) {
		boolean wasActive = this.active;
		this.active = state.active;
		this.currentControllerId = state.controllerId;
		this.currentControllerName = state.controllerName;

		if (state.active) {
			if (isController()) {
				notifyPlayer("§a§l[Hivemind] Mode ENABLED§r§a - You are the CONTROLLER! Inputs cloned to others. (Press F12 to stop)");
			} else {
				notifyPlayer("§b§l[Hivemind] Mode ENABLED§r§b - Controlled by §f" + state.controllerName + "§b! (Press F12 to stop)");
			}
		} else {
			if (wasActive) {
				notifyPlayer("§c§l[Hivemind] Mode DISABLED§r§c - Independent controls restored.");
			}
			resetFollowerInputs();
		}
	}

	public void onInputReceived(InputData input) {
		if (isFollower()) {
			this.latestFollowerInput = input;
		}
	}

	public void recordAttackClick() {
		if (isController()) {
			this.pendingAttackClick = true;
		}
	}

	public void recordUseClick() {
		if (isController()) {
			this.pendingUseClick = true;
		}
	}

	public void onClientTick(Minecraft mc) {
		if (mc.player == null) return;

		if (isController()) {
			tickController(mc);
		} else if (isFollower()) {
			tickFollower(mc);
		}
	}

	private void tickController(Minecraft mc) {
		boolean forward = mc.options.keyUp.isDown();
		boolean backward = mc.options.keyDown.isDown();
		boolean left = mc.options.keyLeft.isDown();
		boolean right = mc.options.keyRight.isDown();
		boolean jump = mc.options.keyJump.isDown();
		boolean shift = mc.options.keyShift.isDown();
		boolean sprint = mc.options.keySprint.isDown();

		boolean attackDown = mc.options.keyAttack.isDown();
		boolean useDown = mc.options.keyUse.isDown();

		boolean attackClick = pendingAttackClick;
		pendingAttackClick = false;

		boolean useClick = pendingUseClick;
		pendingUseClick = false;

		float yaw = mc.player.getYRot();
		float pitch = mc.player.getXRot();
		int slot = mc.player.getInventory().getSelectedSlot();

		InputData input = new InputData(
				localClientId,
				forward,
				backward,
				left,
				right,
				jump,
				shift,
				sprint,
				yaw,
				pitch,
				attackDown,
				attackClick,
				useDown,
				useClick,
				slot
		);

		HivemindClient client = HivemindNetworkManager.getInstance().getClient();
		if (client != null && client.isConnected()) {
			client.sendInput(input);
		}
	}

	private void tickFollower(Minecraft mc) {
		InputData data = this.latestFollowerInput;
		if (data == null) return;

		// 1. Sync KeyMappings so vanilla ticks work properly
		mc.options.keyUp.setDown(data.forward);
		mc.options.keyDown.setDown(data.backward);
		mc.options.keyLeft.setDown(data.left);
		mc.options.keyRight.setDown(data.right);
		mc.options.keyJump.setDown(data.jump);
		mc.options.keyShift.setDown(data.shift);
		mc.options.keySprint.setDown(data.sprint);
		mc.options.keyAttack.setDown(data.attackDown);
		mc.options.keyUse.setDown(data.useDown);

		// 2. Sync look rotation
		mc.player.setYRot(data.yaw);
		mc.player.setXRot(data.pitch);
		mc.player.yRotO = data.yaw;
		mc.player.xRotO = data.pitch;
		mc.player.yHeadRot = data.yaw;
		mc.player.yBodyRot = data.yaw;

		// 3. Sync hotbar slot
		if (data.selectedSlot >= 0 && data.selectedSlot < 9) {
			if (mc.player.getInventory().getSelectedSlot() != data.selectedSlot) {
				mc.player.getInventory().setSelectedSlot(data.selectedSlot);
				if (mc.player.connection != null) {
					mc.player.connection.send(new ServerboundSetCarriedItemPacket(data.selectedSlot));
				}
			}
		}

		// 4. Attack and Break inputs
		MinecraftAccessor mcAccessor = (MinecraftAccessor) mc;
		if (data.attackClick) {
			mcAccessor.setMissTime(0);
			mcAccessor.invokeStartAttack();
		}

		if (data.attackDown) {
			mcAccessor.invokeContinueAttack(true);
			wasAttacking = true;
		} else {
			if (wasAttacking) {
				wasAttacking = false;
				if (mc.gameMode != null) {
					mc.gameMode.stopDestroyBlock();
				}
			}
		}

		// 5. Place and Use inputs
		if (data.useClick) {
			mcAccessor.setRightClickDelay(0);
			mcAccessor.invokeStartUseItem();
		} else if (data.useDown) {
			if (mcAccessor.getRightClickDelay() == 0 && !mc.player.isUsingItem()) {
				mcAccessor.invokeStartUseItem();
			}
		} else {
			if (mc.player.isUsingItem() && mc.gameMode != null) {
				mc.gameMode.releaseUsingItem(mc.player);
			}
		}
	}

	public void resetFollowerInputs() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			mc.options.keyUp.setDown(false);
			mc.options.keyDown.setDown(false);
			mc.options.keyLeft.setDown(false);
			mc.options.keyRight.setDown(false);
			mc.options.keyJump.setDown(false);
			mc.options.keyShift.setDown(false);
			mc.options.keySprint.setDown(false);
			mc.options.keyAttack.setDown(false);
			mc.options.keyUse.setDown(false);

			if (mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
			if (mc.player != null && mc.player.isUsingItem() && mc.gameMode != null) {
				mc.gameMode.releaseUsingItem(mc.player);
			}
			latestFollowerInput = null;
			wasAttacking = false;
		});
	}

	public void notifyPlayer(String message) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) {
				mc.player.sendSystemMessage(Component.literal(message));
			} else {
				HivemindMod.LOGGER.info(message);
			}
		});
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
}
