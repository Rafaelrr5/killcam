package io.github.rafaelrr5.killcam.client.mixin;

import io.github.rafaelrr5.killcam.client.Replay;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The replay owns the camera while it plays. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "setup", at = @At("TAIL"))
	private void killcam$replayCamera(BlockGetter level, Entity entity, boolean detached, boolean mirror, float partial, CallbackInfo ci) {
		Replay r = Replay.active();
		var mc = Minecraft.getInstance();
		if (r == null || mc.level == null) return;
		double[] p = r.cameraPose((Camera) (Object) this, mc.level);
		if (p == null) return;
		setRotation((float) p[3], (float) p[4]);
		setPosition(p[0], p[1], p[2]);
	}
}
