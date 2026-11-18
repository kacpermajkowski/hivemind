package com.example.hivemind.mixin.client;

import com.example.hivemind.manager.HivemindManager;
import com.example.hivemind.network.InputData;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public class KeyboardInputMixin {
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void hivemind$onTick(CallbackInfo ci) {
		if (HivemindManager.getInstance().isFollower()) {
			InputData data = HivemindManager.getInstance().getCurrentTickInput();
			KeyboardInput input = (KeyboardInput) (Object) this;

			if (data != null) {
				input.keyPresses = new Input(
						data.forward,
						data.backward,
						data.left,
						data.right,
						data.jump,
						data.shift,
						data.sprint
				);

				float impulseZ = calculateImpulse(data.forward, data.backward);
				float impulseX = calculateImpulse(data.left, data.right);
				((ClientInputAccessor) input).setMoveVector(new Vec2(impulseX, impulseZ).normalized());
			} else {
				input.keyPresses = Input.EMPTY;
				((ClientInputAccessor) input).setMoveVector(Vec2.ZERO);
			}
			ci.cancel();
		}
	}

	@Unique
	private static float calculateImpulse(boolean pos, boolean neg) {
		return pos == neg ? 0.0F : (pos ? 1.0F : -1.0F);
	}
}
