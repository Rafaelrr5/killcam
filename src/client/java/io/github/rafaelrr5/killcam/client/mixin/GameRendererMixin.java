package io.github.rafaelrr5.killcam.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.rafaelrr5.killcam.client.Replay;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No death tilt, hurt shake, hand or fire overlay over the replay. */
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void killcam$noTilt(PoseStack pose, float partial, CallbackInfo ci) {
		if (Replay.active() != null) ci.cancel();
	}

	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void killcam$noHand(Camera camera, float partial, Matrix4f matrix, CallbackInfo ci) {
		if (Replay.active() != null) ci.cancel();
	}
}
