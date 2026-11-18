package com.example.hivemind.mixin.client;

import com.example.hivemind.manager.HivemindManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
	@Inject(method = "isMouseGrabbed", at = @At("HEAD"), cancellable = true)
	private void hivemind$isMouseGrabbed(CallbackInfoReturnable<Boolean> cir) {
		if (HivemindManager.getInstance().isFollower()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null && (mc.gui == null || mc.gui.screen() == null)) {
				cir.setReturnValue(true);
			}
		}
	}

	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void hivemind$onTurnPlayer(double movementTime, CallbackInfo ci) {
		if (HivemindManager.getInstance().isFollower()) {
			// Prevent local mouse movements on follower window from interfering with cloned orientation
			ci.cancel();
		}
	}
}
