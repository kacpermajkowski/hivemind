package com.example.hivemind.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Invoker("startAttack")
	boolean invokeStartAttack();

	@Invoker("startUseItem")
	void invokeStartUseItem();

	@Invoker("continueAttack")
	void invokeContinueAttack(boolean leftClick);

	@Accessor("rightClickDelay")
	int getRightClickDelay();

	@Accessor("rightClickDelay")
	void setRightClickDelay(int delay);

	@Accessor("missTime")
	int getMissTime();

	@Accessor("missTime")
	void setMissTime(int missTime);
}
