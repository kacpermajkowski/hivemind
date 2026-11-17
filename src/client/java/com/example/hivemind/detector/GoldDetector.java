package com.example.hivemind.detector;

import com.example.hivemind.HivemindMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

public class GoldDetector {
	private static final GoldDetector INSTANCE = new GoldDetector();
	public static final double RADIUS = 50.0;
	public static final double RADIUS_SQ = RADIUS * RADIUS;

	private boolean enabled = true;
	private int ticksSinceLastScan = 0;
	private int ticksSinceLastBeep = 0;
	private double lastFoundDistance = -1.0;
	private BlockPos lastFoundPos = null;

	public static GoldDetector getInstance() {
		return INSTANCE;
	}

	private GoldDetector() {
	}

	public boolean isEnabled() {
		return enabled;
	}

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public void toggle() {
		enabled = !enabled;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			if (enabled) {
				mc.player.sendSystemMessage(Component.literal("§6[Gold Detector] §aENABLED§r§7 (50-block radius)"));
			} else {
				mc.player.sendSystemMessage(Component.literal("§6[Gold Detector] §cDISABLED"));
			}
		}
		if (!enabled) {
			lastFoundDistance = -1.0;
			lastFoundPos = null;
			ticksSinceLastScan = 0;
			ticksSinceLastBeep = 0;
		}
	}

	public void tick(Minecraft mc) {
		if (!enabled || mc.player == null || mc.level == null) {
			return;
		}

		ticksSinceLastScan++;
		ticksSinceLastBeep++;

		// Scan every 10 ticks (0.5s) to keep CPU overhead negligible
		if (ticksSinceLastScan >= 10) {
			ticksSinceLastScan = 0;
			scanForGold(mc);
		}

		// If a gold block is within 50 blocks, manage beep timing
		if (lastFoundDistance >= 0 && lastFoundDistance <= RADIUS) {
			// Interval scales with distance:
			// 50 blocks away -> every 35 ticks (~1.75s)
			// 25 blocks away -> every 22 ticks (~1.1s)
			// 5 blocks away  -> every 8 ticks (~0.4s)
			int targetInterval = (int) (8 + (lastFoundDistance / RADIUS) * 27);

			if (ticksSinceLastBeep >= targetInterval) {
				playBeep(mc, lastFoundDistance);
				ticksSinceLastBeep = 0;
			}
		}
	}

	private void scanForGold(Minecraft mc) {
		ClientLevel level = mc.level;
		Vec3 playerPos = mc.player.position();
		int playerBlockX = mc.player.getBlockX();
		int playerBlockY = mc.player.getBlockY();
		int playerBlockZ = mc.player.getBlockZ();

		int minChunkX = (playerBlockX - (int) RADIUS) >> 4;
		int maxChunkX = (playerBlockX + (int) RADIUS) >> 4;
		int minChunkZ = (playerBlockZ - (int) RADIUS) >> 4;
		int maxChunkZ = (playerBlockZ + (int) RADIUS) >> 4;

		int minY = Math.max(level.getMinY(), playerBlockY - (int) RADIUS);
		int maxY = Math.min(level.getMaxY(), playerBlockY + (int) RADIUS);

		int minSectionIdx = level.getSectionIndex(minY);
		int maxSectionIdx = level.getSectionIndex(maxY);

		double closestDistSq = Double.MAX_VALUE;
		BlockPos closestPos = null;

		for (int cx = minChunkX; cx <= maxChunkX; cx++) {
			for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
				LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
				if (chunk == null) continue;

				int actualMaxSection = Math.min(maxSectionIdx, chunk.getSections().length - 1);
				for (int secIdx = Math.max(0, minSectionIdx); secIdx <= actualMaxSection; secIdx++) {
					LevelChunkSection section = chunk.getSection(secIdx);
					if (section == null || section.hasOnlyAir()) continue;

					// O(1) palette check: skip all 4096 blocks if palette doesn't have GOLD_BLOCK
					if (!section.maybeHas(state -> state.is(Blocks.GOLD_BLOCK))) {
						continue;
					}

					int sectionY = chunk.getSectionYFromSectionIndex(secIdx);
					int baseX = cx << 4;
					int baseY = sectionY << 4;
					int baseZ = cz << 4;

					for (int y = 0; y < 16; y++) {
						int worldY = baseY + y;
						if (worldY < minY || worldY > maxY) continue;
						double dy = (worldY + 0.5) - playerPos.y;

						for (int z = 0; z < 16; z++) {
							int worldZ = baseZ + z;
							double dz = (worldZ + 0.5) - playerPos.z;

							for (int x = 0; x < 16; x++) {
								int worldX = baseX + x;
								double dx = (worldX + 0.5) - playerPos.x;
								double distSq = dx * dx + dy * dy + dz * dz;

								if (distSq <= RADIUS_SQ && distSq < closestDistSq) {
									if (section.getBlockState(x, y, z).is(Blocks.GOLD_BLOCK)) {
										closestDistSq = distSq;
										closestPos = new BlockPos(worldX, worldY, worldZ);
									}
								}
							}
						}
					}
				}
			}
		}

		boolean previouslyDetected = lastFoundDistance >= 0;
		if (closestPos != null) {
			double dist = Math.sqrt(closestDistSq);
			lastFoundDistance = dist;
			lastFoundPos = closestPos;

			// If newly detected within radius, trigger first beep immediately
			if (!previouslyDetected) {
				playBeep(mc, dist);
				ticksSinceLastBeep = 0;
			}
		} else {
			lastFoundDistance = -1.0;
			lastFoundPos = null;
		}
	}

	private void playBeep(Minecraft mc, double distance) {
		try {
			// Pitch scales from 1.0 (50 blocks away) to 2.0 (close)
			float pitch = (float) (1.0 + (1.0 - Math.min(1.0, distance / RADIUS)) * 1.0);
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, 1.0f));
		} catch (Throwable t) {
			HivemindMod.LOGGER.warn("[Hivemind] Failed to play gold detector beep: {}", t.getMessage());
		}
	}
}
