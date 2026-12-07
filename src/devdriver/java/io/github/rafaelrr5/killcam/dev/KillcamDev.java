package io.github.rafaelrr5.killcam.dev;

import io.github.rafaelrr5.killcam.client.KillcamScreen;
import io.github.rafaelrr5.killcam.client.Replay;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.Input;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dev-only scripted run (loom runFootage): makes a world, gets the player killed, and saves frames of the killcam,
 * the death screen, a second viewing through the button, and the skip. Never shipped in the mod jar.
 */
public final class KillcamDev implements ClientModInitializer {
	public static final String OUT = System.getProperty("killcam.dev");
	public static final boolean ENABLED = OUT != null;
	static final String SCENE = System.getProperty("killcam.dev.scene", "skeleton");
	static final Logger LOG = LoggerFactory.getLogger("killcam-dev");

	private static File outDir;
	private static boolean created;
	private static int t;
	private static int stage;
	private static int stageTick;
	private static long lastShot;
	private static int shots;
	private static String prefix = "replay";

	@Override
	public void onInitializeClient() {
		if (!ENABLED) return;
		outDir = new File(OUT);
		outDir.mkdirs();
		ClientTickEvents.END_CLIENT_TICK.register(KillcamDev::tick);
	}

	/** Walks the player forward while set. */
	static final class Walk extends Input {
		boolean on = true;

		@Override
		public void tick(boolean slow, float factor) {
			forwardImpulse = on ? 1 : 0;
			up = on;
			leftImpulse = 0;
		}
	}

	private static Walk walk;

	private static void cmd(Minecraft mc, String c) {
		mc.player.connection.sendCommand(c);
	}

	private static void tick(Minecraft mc) {
		mc.options.pauseOnLostFocus = false;
		if (!created && (mc.screen instanceof TitleScreen || mc.screen instanceof AccessibilityOnboardingScreen)) {
			created = true;
			GameRules rules = new GameRules();
			rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
			rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
			rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
			LevelSettings s = new LevelSettings("killcam-dev-" + System.currentTimeMillis(), GameType.CREATIVE, false,
					Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
			mc.createWorldOpenFlows().createFreshLevel(s.levelName(), s, new WorldOptions(7L, false, false),
					ra -> ra.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
					mc.screen);
			return;
		}
		if (mc.level == null) return;
		t++;
		stageTick++;
		switch (stage) {
			case 0 -> {
				if (mc.player == null || t < 40) return;
				for (String c : new String[] {
						"time set 1000", "weather clear",
						"fill -12 -61 -4 12 -61 30 minecraft:grass_block",
						"fill -3 -60 18 -3 -58 22 minecraft:oak_log", "fill 4 -60 6 6 -60 6 minecraft:oak_leaves",
						"tp @s 0 -60 0 0 0",
						"summon skeleton 0 -60 16 {Rotation:[180f,0f],ArmorItems:[{},{},{},{id:\"minecraft:leather_helmet\",count:1}],HandItems:[{id:\"minecraft:bow\",count:1},{}],PersistenceRequired:1b}",
						"summon zombie -5 -60 9 {Rotation:[200f,0f],PersistenceRequired:1b}",
						"summon pig 6 -60 3"}) cmd(mc, c);
				next(1);
			}
			case 1 -> {
				if (stageTick < 30) return;
				cmd(mc, "gamemode survival");
				cmd(mc, "damage @s 15 minecraft:generic");
				walk = new Walk();
				mc.player.input = walk;
				LOG.info("DEV: scene ready, player walking at {} health", mc.player.getHealth());
				next(2);
			}
			case 2 -> {
				if (walk != null && stageTick == 40) walk.on = false; // stop and take hits
				if (Replay.active() != null) {
					LOG.info("DEV: killcam started after {} ticks", stageTick);
					prefix = "replay";
					next(3);
				} else if (stageTick > 600) {
					LOG.error("DEV: player never died; killing");
					cmd(mc, "kill @s");
					next(2);
				}
			}
			case 3 -> {
				if (Replay.active() == null && mc.screen instanceof DeathScreen) {
					LOG.info("DEV: death screen back after the replay ({} frames saved)", shots);
					next(4);
				} else if (stageTick > 600) fail(mc, "replay never ended");
			}
			case 4 -> {
				if (stageTick == 30) shot(mc, "death_screen");
				if (stageTick == 35) {
					Button watch = findButton(mc, "killcam.watch");
					if (watch == null) { fail(mc, "no Watch killcam button"); return; }
					watch.onPress();
					prefix = "again";
					LOG.info("DEV: replay again started: {}", Replay.active() != null);
					next(5);
				}
			}
			case 5 -> {
				if (stageTick == 30) {
					if (!(mc.screen instanceof KillcamScreen ks)) { fail(mc, "second replay not showing"); return; }
					ks.keyPressed(GLFW.GLFW_KEY_SPACE, 0, 0);
					LOG.info("DEV: skipped with Space; screen now {}", mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
				}
				if (stageTick == 50) {
					shot(mc, "after_skip");
					LOG.info("DEV: done, active={}, screen={}, frames={}", Replay.active() != null,
							mc.screen == null ? "none" : mc.screen.getClass().getSimpleName(), shots);
					next(6);
				}
			}
			case 6 -> {
				if (stageTick == 20) mc.stop();
			}
			default -> {}
		}
	}

	private static Button findButton(Minecraft mc, String key) {
		if (mc.screen == null) return null;
		for (AbstractWidget w : Screens.getButtons(mc.screen)) {
			if (w instanceof Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
					&& tc.getKey().equals(key)) return b;
		}
		return null;
	}

	private static void fail(Minecraft mc, String why) {
		LOG.error("DEV: FAILED: {}", why);
		mc.stop();
	}

	private static void next(int s) {
		stage = s;
		stageTick = 0;
	}

	/** Every rendered frame: save one about every 50 ms while a replay plays. */
	public static void afterFrame() {
		if (!ENABLED || Replay.active() == null) return;
		long now = System.nanoTime();
		if (now - lastShot < 50_000_000L) return;
		lastShot = now;
		shot(Minecraft.getInstance(), String.format(Locale.ROOT, "%s_%04d", prefix, shots));
	}

	private static void shot(Minecraft mc, String name) {
		NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget());
		int w = img.getWidth(), h = img.getHeight();
		int[] px = new int[w * h];
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int abgr = img.getPixelRGBA(x, y);
			px[y * w + x] = (abgr & 0xFF00FF00) | ((abgr >> 16) & 0xFF) | ((abgr & 0xFF) << 16);
		}
		img.close();
		shots++;
		File out = new File(outDir, name + ".jpg");
		Util.ioPool().execute(() -> {
			try {
				BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
				bi.setRGB(0, 0, w, h, px, 0, w);
				ImageIO.write(bi, "jpg", out);
			} catch (Exception e) {
				LOG.error("frame {} failed", name, e);
			}
		});
	}
}
