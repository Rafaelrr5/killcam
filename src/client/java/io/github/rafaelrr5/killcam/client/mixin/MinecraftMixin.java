package io.github.rafaelrr5.killcam.client.mixin;

import io.github.rafaelrr5.killcam.client.KillcamClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Plays the killcam before the death screen opens. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
	private void killcam$beforeDeathScreen(Screen screen, CallbackInfo ci) {
		if (screen instanceof DeathScreen ds && KillcamClient.interceptDeathScreen((Minecraft) (Object) this, ds)) ci.cancel();
	}
}
