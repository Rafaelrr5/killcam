package io.github.rafaelrr5.killcam.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings in config/killcam.json. Invalid or missing values fall back to defaults; numbers are clamped. */
public final class KillcamConfig {
	public boolean autoPlay = true;
	public double seconds = 5.0;
	public double slowMotion = 0.3;
	public int radius = 32;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	public static KillcamConfig parse(String json) {
		KillcamConfig c = new KillcamConfig();
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			if (o.has("autoPlay")) c.autoPlay = o.get("autoPlay").getAsBoolean();
			if (o.has("seconds")) c.seconds = o.get("seconds").getAsDouble();
			if (o.has("slowMotion")) c.slowMotion = o.get("slowMotion").getAsDouble();
			if (o.has("radius")) c.radius = o.get("radius").getAsInt();
		} catch (RuntimeException e) {
			return new KillcamConfig();
		}
		return c.clamped();
	}

	KillcamConfig clamped() {
		seconds = clampOr(seconds, 2, 10, 5.0);
		slowMotion = clampOr(slowMotion, 0.1, 1, 0.3);
		radius = Math.max(8, Math.min(64, radius));
		return this;
	}

	private static double clampOr(double v, double lo, double hi, double fallback) {
		if (Double.isNaN(v) || Double.isInfinite(v)) return fallback;
		return Math.max(lo, Math.min(hi, v));
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	/** Reads the file, or writes defaults when it is missing or broken. Never throws. */
	public static KillcamConfig load(Path file) {
		KillcamConfig c = new KillcamConfig();
		try {
			if (Files.exists(file)) c = parse(Files.readString(file, StandardCharsets.UTF_8));
			Files.createDirectories(file.getParent());
			Files.writeString(file, c.toJson(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			io.github.rafaelrr5.killcam.Killcam.LOGGER.warn("Could not read or write {}: {}. Using defaults.", file, e.toString());
		}
		return c;
	}
}
