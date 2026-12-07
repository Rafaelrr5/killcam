package io.github.rafaelrr5.killcam.logic;

/**
 * Maps real time since the replay started to a position in the recorded frames (in ticks, fractional).
 * Plays at normal speed, slows down for the last second before death, then holds on the death frame.
 */
public final class Timeline {
	public static final double TICKS_PER_SECOND = 20.0;

	public final int startIndex;
	public final int deathIndex;
	public final double slowFactor;
	public final double holdSeconds;
	private final int normalTicks;
	private final int slowTicks;

	private Timeline(int startIndex, int deathIndex, int slowTicks, double slowFactor, double holdSeconds) {
		this.startIndex = startIndex;
		this.deathIndex = deathIndex;
		this.slowTicks = slowTicks;
		this.normalTicks = deathIndex - startIndex - slowTicks;
		this.slowFactor = slowFactor;
		this.holdSeconds = holdSeconds;
	}

	/**
	 * @param frameCount  recorded frames; the last one is the moment of death
	 * @param seconds     how much to replay before death
	 * @param slowFactor  playback speed of the final second (0..1]
	 * @param holdSeconds how long to stay on the death frame
	 */
	public static Timeline of(int frameCount, double seconds, double slowFactor, double holdSeconds) {
		if (frameCount < 1) throw new IllegalArgumentException("no frames");
		if (!(slowFactor > 0 && slowFactor <= 1)) throw new IllegalArgumentException("slowFactor must be in (0, 1]");
		int death = frameCount - 1;
		int start = Math.max(0, death - (int) Math.round(seconds * TICKS_PER_SECOND));
		int slow = Math.min((int) TICKS_PER_SECOND, death - start);
		return new Timeline(start, death, slow, slowFactor, Math.max(0, holdSeconds));
	}

	private double normalSeconds() {
		return normalTicks / TICKS_PER_SECOND;
	}

	private double slowSeconds() {
		return slowTicks / TICKS_PER_SECOND / slowFactor;
	}

	public double totalSeconds() {
		return normalSeconds() + slowSeconds() + holdSeconds;
	}

	/** Frame position for {@code t} seconds after the start, clamped to [startIndex, deathIndex]. */
	public double position(double t) {
		if (t <= 0) return startIndex;
		if (t < normalSeconds()) return startIndex + t * TICKS_PER_SECOND;
		double s = t - normalSeconds();
		if (s < slowSeconds()) return startIndex + normalTicks + s * TICKS_PER_SECOND * slowFactor;
		return deathIndex;
	}

	/** Seconds spent on the death frame so far (0 before it is reached). */
	public double holdElapsed(double t) {
		return Math.max(0, t - normalSeconds() - slowSeconds());
	}

	/** 0 at the first replayed frame, 1 at the moment of death. */
	public double progress(double t) {
		if (deathIndex == startIndex) return 1;
		return (position(t) - startIndex) / (deathIndex - startIndex);
	}

	public boolean done(double t) {
		return t >= totalSeconds();
	}
}
