package io.github.rafaelrr5.killcam.logic;

/**
 * Pure camera math for the replay. Positions are {x, y, z} (feet position of the entity);
 * the returned pose is {x, y, z, yawDeg, pitchDeg} in Minecraft's convention.
 */
public final class CameraPath {
	static final double CHASE_BACK = 4.5;
	static final double CHASE_UP = 1.8;
	static final double LOOK_HEIGHT = 1.1;
	static final double ORBIT_RADIUS = 4.5;
	static final double ORBIT_UP = 2.4;

	private CameraPath() {}

	/**
	 * @param player       player position at this moment
	 * @param playerYawDeg smoothed heading of the player
	 * @param killer       killer position at this moment, or null when there is none
	 * @param progress     0 at the first replayed frame, 1 at the moment of death
	 * @param holdSeconds  time spent on the death frame (0 while the replay still runs)
	 */
	public static double[] pose(double[] player, float playerYawDeg, double[] killer, double progress, double holdSeconds) {
		double yaw = Math.toRadians(playerYawDeg);
		// Minecraft: yaw 0 looks towards +Z, forward = (-sin, 0, cos).
		double fx = -Math.sin(yaw), fz = Math.cos(yaw);
		double[] chaseCam = {player[0] - fx * CHASE_BACK, player[1] + CHASE_UP, player[2] - fz * CHASE_BACK};
		double[] chaseLook = {player[0], player[1] + LOOK_HEIGHT, player[2]};

		double[] endCam, endLook;
		if (killer != null && dist2(player, killer) > 0.01) {
			double mx = (player[0] + killer[0]) / 2, my = (player[1] + killer[1]) / 2 + LOOK_HEIGHT, mz = (player[2] + killer[2]) / 2;
			double dx = killer[0] - player[0], dz = killer[2] - player[2];
			double len = Math.sqrt(dx * dx + dz * dz);
			// Side-on view of the pair: perpendicular to the line between them, on the side the chase camera was.
			double nx = len < 1e-6 ? -fx : -dz / len, nz = len < 1e-6 ? -fz : dx / len;
			if (nx * -fx + nz * -fz < 0) { nx = -nx; nz = -nz; }
			double r = Math.max(4.0, len * 0.9 + 2.0);
			double orbit = Math.toRadians(holdSeconds * 12.0);
			double ox = nx * Math.cos(orbit) - nz * Math.sin(orbit), oz = nx * Math.sin(orbit) + nz * Math.cos(orbit);
			endCam = new double[] {mx + ox * r, my + 1.2, mz + oz * r};
			endLook = new double[] {mx, my, mz};
		} else {
			double a = Math.atan2(-fz, -fx) + Math.toRadians(holdSeconds * 25.0);
			endCam = new double[] {player[0] + Math.cos(a) * ORBIT_RADIUS, player[1] + ORBIT_UP, player[2] + Math.sin(a) * ORBIT_RADIUS};
			endLook = chaseLook;
		}

		double w = holdSeconds > 0 ? 1 : smoothstep(0.55, 0.9, progress);
		double[] cam = lerp(chaseCam, endCam, w);
		double[] look = lerp(chaseLook, endLook, w);
		double[] yp = lookAt(cam, look);
		return new double[] {cam[0], cam[1], cam[2], yp[0], yp[1]};
	}

	/** {yawDeg, pitchDeg} to look from {@code from} to {@code to}. */
	public static double[] lookAt(double[] from, double[] to) {
		double dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2];
		double yaw = Math.toDegrees(Math.atan2(-dx, dz));
		double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		return new double[] {yaw, pitch};
	}

	/** Exponential smoothing of a yaw series in degrees, unwrapping across +-180. */
	public static float[] smoothYaw(float[] yaws, double alpha) {
		float[] out = new float[yaws.length];
		if (yaws.length == 0) return out;
		double acc = yaws[0];
		out[0] = yaws[0];
		for (int i = 1; i < yaws.length; i++) {
			double target = acc + wrapDegrees(yaws[i] - acc);
			acc += (target - acc) * alpha;
			out[i] = (float) acc;
		}
		return out;
	}

	static double wrapDegrees(double d) {
		d %= 360.0;
		if (d >= 180.0) d -= 360.0;
		if (d < -180.0) d += 360.0;
		return d;
	}

	static double smoothstep(double a, double b, double x) {
		double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
		return t * t * (3 - 2 * t);
	}

	static double[] lerp(double[] a, double[] b, double t) {
		return new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}

	static double dist2(double[] a, double[] b) {
		double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
		return dx * dx + dy * dy + dz * dz;
	}
}
