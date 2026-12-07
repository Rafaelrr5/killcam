package io.github.rafaelrr5.killcam.dev.mixin;

import com.mojang.blaze3d.platform.Window;
import io.github.rafaelrr5.killcam.dev.KillcamDev;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Dev only: create the window hidden so the scripted run never takes over the desktop. */
@Mixin(Window.class)
abstract class DevWindowMixin {
	@Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
	private void killcamdev$hidden(CallbackInfo ci) {
		if (KillcamDev.ENABLED) GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
	}
}
