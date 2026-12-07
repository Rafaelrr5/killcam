package io.github.rafaelrr5.killcam.client;

import io.github.rafaelrr5.killcam.client.mixin.DeathScreenAccessor;
import io.github.rafaelrr5.killcam.logic.KillcamConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;

public final class KillcamClient implements ClientModInitializer {
	private static final Recorder RECORDER = new Recorder();
	private static KillcamConfig config = new KillcamConfig();
	/** Set while we hand the original death screen back, so the hook lets it through. */
	private static boolean passThrough;
	private static boolean wasDead;

	@Override
	public void onInitializeClient() {
		config = KillcamConfig.load(FabricLoader.getInstance().getConfigDir().resolve("killcam.json"));
		RECORDER.setRadius(config.radius);

		ClientTickEvents.END_CLIENT_TICK.register(KillcamClient::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());

		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> {
			Replay r = Replay.active();
			if (r == null) return;
			r.render(ctx.camera(), ctx.consumers());
			if (ctx.consumers() instanceof MultiBufferSource.BufferSource b) b.endBatch();
		});

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof DeathScreen ds && Replay.hasReplayFor(ds)) {
				Screens.getButtons(screen).add(Button.builder(Component.translatable("killcam.watch"), b -> Replay.replayLast(ds))
						.bounds(w / 2 - 100, h / 4 + 120, 200, 20).build());
			}
		});
	}

	private static void reset() {
		Replay.forget();
		RECORDER.clear();
		wasDead = false;
	}

	private static void tick(Minecraft mc) {
		Replay active = Replay.active();
		if (active != null && !(mc.screen instanceof KillcamScreen)) active.stop(false);
		if (mc.player == null || mc.level == null) return;
		boolean dead = mc.player.isDeadOrDying();
		if (!dead) {
			if (wasDead) {
				// Respawned: drop the old recording and any replay still running.
				Replay.forget();
				RECORDER.clear();
			}
			RECORDER.tick(mc);
		}
		wasDead = dead;
	}

	public static Recorder recorder() {
		return RECORDER;
	}

	/**
	 * Hook for Minecraft#setScreen. Returns true when the death screen was replaced by the killcam.
	 */
	public static boolean interceptDeathScreen(Minecraft mc, DeathScreen screen) {
		if (passThrough || Replay.active() != null) return false;
		// The death packet can arrive before the client has ticked with 0 health: record that last frame now.
		if (mc.player != null && !wasDead) RECORDER.tick(mc);
		Component message = ((DeathScreenAccessor) screen).killcam$causeOfDeath();
		Replay r = Replay.create(mc, RECORDER, config, screen, message);
		if (r == null) return false;
		if (!config.autoPlay) {
			// No automatic replay, but the death screen still offers the button.
			Replay.keepForButton(r);
			return false;
		}
		mc.setScreen(new KillcamScreen(r));
		Replay.start(r);
		return true;
	}

	static void openDeathScreenDirect(DeathScreen screen) {
		passThrough = true;
		try {
			Minecraft.getInstance().setScreen(screen);
		} finally {
			passThrough = false;
		}
	}
}
