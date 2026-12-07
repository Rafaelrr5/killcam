package io.github.rafaelrr5.killcam.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Overlay shown while a replay plays: letterbox, label, the death message, and skip with Space/Escape. */
public final class KillcamScreen extends Screen {
	private final Replay replay;

	public KillcamScreen(Replay replay) {
		super(Component.translatable("killcam.title"));
		this.replay = replay;
	}

	@Override
	public void tick() {
		if (Replay.active() != replay) return;
		if (replay.done()) replay.stop(true);
	}

	@Override
	public boolean keyPressed(int key, int scancode, int modifiers) {
		if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
			replay.stop(true);
			return true;
		}
		return super.keyPressed(key, scancode, modifiers);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		// Keep the world fully visible: no blur, no dimming.
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		int bar = Math.max(18, height / 9);
		g.fill(0, 0, width, bar, 0xFF000000);
		g.fill(0, height - bar, width, height, 0xFF000000);

		boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
		int labelY = (bar - font.lineHeight) / 2;
		if (blink) g.fill(10, labelY + 1, 16, labelY + 7, 0xFFE03030);
		g.drawString(font, Component.translatable("killcam.label"), 20, labelY, 0xFFFFFFFF, false);
		Component skip = Component.translatable("killcam.skip");
		g.drawString(font, skip, width - font.width(skip) - 10, labelY, 0xFFAAAAAA, false);

		int y = height - bar + (bar - font.lineHeight) / 2;
		float hearts = replay.killerHearts();
		if (replay.holdSeconds() > 0 && replay.killerName != null && hearts >= 0) {
			String h = hearts == Math.floor(hearts) ? String.valueOf((int) hearts) : String.valueOf(hearts);
			Component killer = Component.translatable("killcam.killer_health", replay.killerName, h);
			g.drawCenteredString(font, killer, width / 2, y - font.lineHeight - 4 - bar / 2, 0xFFFF5555);
		}
		g.drawCenteredString(font, replay.deathMessage, width / 2, y, 0xFFFFFFFF);
		super.render(g, mouseX, mouseY, partial);
	}
}
