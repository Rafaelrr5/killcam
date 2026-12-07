package io.github.rafaelrr5.killcam.client.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(WalkAnimationState.class)
public interface WalkAnimationStateAccessor {
	@Accessor("speedOld")
	void killcam$setSpeedOld(float v);

	@Accessor("speed")
	void killcam$setSpeed(float v);

	@Accessor("position")
	void killcam$setPosition(float v);
}
