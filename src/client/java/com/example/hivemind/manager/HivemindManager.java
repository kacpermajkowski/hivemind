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
import net.minecraft.world.phys.Vec3;

import java.util.UUID;
import java.util.concurrent.ConcurrentSkipListMap;

public class HivemindManager {
	private static final HivemindManager INSTANCE = new HivemindManager();

	private final String localClientId = UUID.randomUUID().toString();
	private boolean server = false;

	private volatile boolean active = false;
	private volatile String currentControllerId = "";
	private volatile String currentControllerName = "";

	// Controller state
	private long controllerSequence = 0;
	private volatile boolean pendingAttackClick = false;
	private volatile boolean pendingUseClick = false;

	// Follower lockstep jitter-buffer & sync state
	public static final int TARGET_BUFFER_TICKS = 4; // 4 ticks = ~200ms of jitter buffer for rock-solid sync
	private final ConcurrentSkipListMap<Long, InputData> tickBuffer = new ConcurrentSkipListMap<>();
	private long lastExecutedSequence = -1;
	private boolean buffering = true;
	private Vec3 initialOffset = null;
	private volatile InputData currentTickInput = null;

	private boolean wasAttacking = false;
	private long lastToggleTime = 0;
	private final java.util.Queue<String> pendingNotifications = new java.util.concurrent.ConcurrentLinkedQueue<>();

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

	public InputData getCurrentTickInput() {
		return currentTickInput;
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

		// Reset follower buffers and sequencing on any state transition
		resetFollowerState();

		if (state.active) {
			if (isController()) {
				controllerSequence = 0;
				notifyPlayer("§a§l[Hivemind] Mode ENABLED§r§a - You are the CONTROLLER! Inputs cloned to others. (Press F12 to stop)");
			} else {
				notifyPlayer("§b§l[Hivemind] Mode ENABLED§r§b - Controlled by §f" + state.controllerName + "§b (Synchronized lockstep)! (Press F12 to stop)");
			}
		} else {
			if (wasActive) {
				notifyPlayer("§c§l[Hivemind] Mode DISABLED§r§c - Independent controls restored.");
			}
		}
	}

	public void onInputReceived(InputData input) {
		if (isFollower()) {
			tickBuffer.put(input.sequence, input);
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
		if (mc.player == null || mc.level == null) return;

		// Flush any pending notifications queued prior to world load
		if (!pendingNotifications.isEmpty()) {
			while (!pendingNotifications.isEmpty()) {
				String msg = pendingNotifications.poll();
				mc.player.sendSystemMessage(Component.literal(msg));
			}
		}

		if (isController()) {
			tickController(mc);
		} else if (isFollower()) {
			tickFollower(mc);
		}
	}

	private void tickController(Minecraft mc) {
		long seq = controllerSequence++;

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

		double posX = mc.player.getX();
		double posY = mc.player.getY();
		double posZ = mc.player.getZ();

		Vec3 deltaMove = mc.player.getDeltaMovement();
		double motionX = deltaMove.x;
		double motionY = deltaMove.y;
		double motionZ = deltaMove.z;
		boolean onGround = mc.player.onGround();

		InputData input = new InputData(
				seq,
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
				slot,
				posX,
				posY,
				posZ,
				motionX,
				motionY,
				motionZ,
				onGround
		);

		HivemindClient client = HivemindNetworkManager.getInstance().getClient();
		if (client != null && client.isConnected()) {
			client.sendInput(input);
		}
	}

	private void tickFollower(Minecraft mc) {
		// 1. Initial Jitter Buffer accumulation
		if (buffering) {
			if (tickBuffer.size() >= TARGET_BUFFER_TICKS) {
				buffering = false;
				if (initialOffset == null && !tickBuffer.isEmpty()) {
					InputData first = tickBuffer.firstEntry().getValue();
					initialOffset = mc.player.position().subtract(first.posX, first.posY, first.posZ);
					HivemindMod.LOGGER.info("[Hivemind] Lockstep follower synced with initial offset: {}", initialOffset);
				}
			} else {
				currentTickInput = null;
				return;
			}
		}

		// 2. Determine next tick sequence to execute
		long nextSeq = (lastExecutedSequence == -1) ? tickBuffer.firstKey() : (lastExecutedSequence + 1);

		// Handle missing sequence or sequence reset
		if (!tickBuffer.containsKey(nextSeq)) {
			if (tickBuffer.isEmpty()) {
				// Buffer underrun: wait to accumulate buffer
				buffering = true;
				currentTickInput = null;
				return;
			} else if (tickBuffer.firstKey() > nextSeq + 5) {
				// Sequence jumped forward (e.g. controller reconnected)
				lastExecutedSequence = tickBuffer.firstKey() - 1;
				nextSeq = tickBuffer.firstKey();
			} else {
				// Gap in packets: wait 1 tick for the packet to arrive
				currentTickInput = null;
				return;
			}
		}

		// 3. Retrieve and execute the sequenced tick
		InputData data = tickBuffer.remove(nextSeq);
		lastExecutedSequence = nextSeq;
		currentTickInput = data;

		// 4. Update KeyMappings
		mc.options.keyUp.setDown(data.forward);
		mc.options.keyDown.setDown(data.backward);
		mc.options.keyLeft.setDown(data.left);
		mc.options.keyRight.setDown(data.right);
		mc.options.keyJump.setDown(data.jump);
		mc.options.keyShift.setDown(data.shift);
		mc.options.keySprint.setDown(data.sprint);
		mc.options.keyAttack.setDown(data.attackDown);
		mc.options.keyUse.setDown(data.useDown);

		// 5. Update exact orientation
		mc.player.setYRot(data.yaw);
		mc.player.setXRot(data.pitch);
		mc.player.yRotO = data.yaw;
		mc.player.xRotO = data.pitch;
		mc.player.yHeadRot = data.yaw;
		mc.player.yBodyRot = data.yaw;

		// 6. Update hotbar slot
		if (data.selectedSlot >= 0 && data.selectedSlot < 9) {
			if (mc.player.getInventory().getSelectedSlot() != data.selectedSlot) {
				mc.player.getInventory().setSelectedSlot(data.selectedSlot);
				if (mc.player.connection != null) {
					mc.player.connection.send(new ServerboundSetCarriedItemPacket(data.selectedSlot));
				}
			}
		}

		// 7. Actions: Attack & Break
		MinecraftAccessor mcAccessor = (MinecraftAccessor) mc;
		if (data.attackClick) {
			mcAccessor.setMissTime(0);
			mcAccessor.invokeStartAttack();
		}

		if (data.attackDown) {
			mcAccessor.invokeContinueAttack(true);
			wasAttacking = true;
		} else if (wasAttacking) {
			wasAttacking = false;
			if (mc.gameMode != null) {
				mc.gameMode.stopDestroyBlock();
			}
		}

		// 8. Actions: Place & Use
		if (data.useClick) {
			mcAccessor.setRightClickDelay(0);
			mcAccessor.invokeStartUseItem();
		} else if (data.useDown) {
			if (mcAccessor.getRightClickDelay() == 0 && !mc.player.isUsingItem()) {
				mcAccessor.invokeStartUseItem();
			}
		} else if (mc.player.isUsingItem() && mc.gameMode != null) {
			mc.gameMode.releaseUsingItem(mc.player);
		}

		// 9. Precision Position & Velocity Sync
		if (initialOffset != null) {
			double targetX = data.posX + initialOffset.x;
			double targetY = data.posY + initialOffset.y;
			double targetZ = data.posZ + initialOffset.z;

			double actualX = mc.player.getX();
			double actualY = mc.player.getY();
			double actualZ = mc.player.getZ();

			double errX = targetX - actualX;
			double errY = targetY - actualY;
			double errZ = targetZ - actualZ;
			double distSq = errX * errX + errY * errY + errZ * errZ;

			if (distSq > 1.5 * 1.5) {
				// Significant desync: hard snap to target position & velocity
				mc.player.setPos(targetX, targetY, targetZ);
				mc.player.setDeltaMovement(data.motionX, data.motionY, data.motionZ);
				mc.player.setOnGround(data.onGround);
			} else if (distSq > 0.0004) { // > 2cm drift
				// Gentle proportional correction applied to velocity
				Vec3 vel = mc.player.getDeltaMovement();
				double k = 0.35;
				double newVx = vel.x + errX * k;
				double newVz = vel.z + errZ * k;
				double newVy = (Math.abs(errY) > 0.05) ? (vel.y + errY * k) : vel.y;
				mc.player.setDeltaMovement(newVx, newVy, newVz);
			}
		}

		// 10. Catch-up mechanism if queue grows too large (e.g. follower tick lagged)
		if (tickBuffer.size() > TARGET_BUFFER_TICKS + 4) {
			long catchUpSeq = nextSeq + 1;
			if (tickBuffer.containsKey(catchUpSeq)) {
				InputData catchUp = tickBuffer.remove(catchUpSeq);
				lastExecutedSequence = catchUpSeq;
				currentTickInput = catchUp;
				if (catchUp.attackClick) {
					mcAccessor.setMissTime(0);
					mcAccessor.invokeStartAttack();
				}
				if (catchUp.useClick) {
					mcAccessor.setRightClickDelay(0);
					mcAccessor.invokeStartUseItem();
				}
			}
		}
	}

	public void resetFollowerState() {
		initialOffset = null;
		lastExecutedSequence = -1;
		tickBuffer.clear();
		buffering = true;
		currentTickInput = null;
		controllerSequence = 0;
		resetFollowerInputs();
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
			wasAttacking = false;
		});
	}

	public void notifyPlayer(String message) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) {
				mc.player.sendSystemMessage(Component.literal(message));
			} else {
				pendingNotifications.add(message);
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
