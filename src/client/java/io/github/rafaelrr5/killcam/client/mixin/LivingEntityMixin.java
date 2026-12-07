package io.github.rafaelrr5.killcam.client.mixin;

import io.github.rafaelrr5.killcam.client.KillcamClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Notes who hit the local player, from the damage event the server sends. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Inject(method = "handleDamageEvent", at = @At("HEAD"))
	private void killcam$noteHit(DamageSource source, CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().player) KillcamClient.recorder().onLocalPlayerHurt(source);
	}
}
