package com.example.hivemind.mixin.client;

import com.example.hivemind.manager.HivemindManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftMixin {
	@Inject(method = "startAttack", at = @At("HEAD"))
	private void hivemind$onStartAttack(CallbackInfoReturnable<Boolean> cir) {
		if (HivemindManager.getInstance().isController()) {
			HivemindManager.getInstance().recordAttackClick();
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"))
	private void hivemind$onStartUseItem(CallbackInfo ci) {
		if (HivemindManager.getInstance().isController()) {
			HivemindManager.getInstance().recordUseClick();
		}
	}

	@Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
	private void hivemind$onPauseGame(boolean pauseOnly, CallbackInfo ci) {
		if (HivemindManager.getInstance().isActive()) {
			// Do not pause the game when losing window focus during Hivemind mode
			ci.cancel();
		}
	}
}
