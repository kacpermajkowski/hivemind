package com.example.hivemind.mixin.client;

import com.example.hivemind.manager.HivemindManager;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void hivemind$onKeyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
		// action == 1 corresponds to GLFW_PRESS
		if (action == 1 && event.key() == GLFW.GLFW_KEY_F12) {
			HivemindManager.getInstance().toggleHivemind();
		}
	}
}
