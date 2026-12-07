package io.github.rafaelrr5.killcam.dev.mixin;

import io.github.rafaelrr5.killcam.dev.KillcamDev;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dev only: grab finished frames (world + overlay) while the killcam plays. */
@Mixin(GameRenderer.class)
abstract class DevGameRendererMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void killcamdev$afterFrame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
		KillcamDev.afterFrame();
	}
}
