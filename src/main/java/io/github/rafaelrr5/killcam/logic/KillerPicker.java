package io.github.rafaelrr5.killcam.logic;

import java.util.List;
import java.util.Set;

/** Chooses who to frame as the killer from the hits the player took. */
public final class KillerPicker {
	/** Only hits this close to death count (5 s). */
	public static final long WINDOW_TICKS = 100;

	public record Hit(long tick, int causeId) {}

	private KillerPicker() {}

	/**
	 * @return the id of the last attacker that hit the player within the window and is in the replay, or -1
	 */
	public static int pick(List<Hit> hits, int localPlayerId, long deathTick, Set<Integer> inReplay) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (deathTick - h.tick() > WINDOW_TICKS) break;
			if (h.causeId() < 0 || h.causeId() == localPlayerId) continue;
			if (inReplay.contains(h.causeId())) return h.causeId();
		}
		return -1;
	}
}
