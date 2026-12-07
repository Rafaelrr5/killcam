package io.github.rafaelrr5.killcam.logic;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogicTest {
	// ---- RingBuffer

	@Test
	void ringBufferKeepsNewestInOrder() {
		RingBuffer<Integer> b = new RingBuffer<>(3);
		for (int i = 1; i <= 5; i++) b.add(i);
		assertEquals(List.of(3, 4, 5), b.snapshot());
		b.clear();
		assertEquals(0, b.size());
		b.add(9);
		assertEquals(List.of(9), b.snapshot());
	}

	// ---- Timeline

	@Test
	void timelinePlaysNormalThenSlowThenHolds() {
		// 200 frames, replay 5 s = 100 ticks: start 99, death 199, last 20 ticks slow at 0.25.
		Timeline t = Timeline.of(200, 5, 0.25, 1.0);
		assertEquals(99, t.startIndex);
		assertEquals(199, t.deathIndex);
		assertEquals(99, t.position(0), 1e-9);
		assertEquals(99 + 20, t.position(1.0), 1e-9); // normal speed: 20 ticks per second
		double normalEnd = 80 / 20.0; // 4 s
		assertEquals(179, t.position(normalEnd), 1e-9);
		assertEquals(179 + 5, t.position(normalEnd + 1.0), 1e-9); // slow: 20 * 0.25 ticks per second
		double slowEnd = normalEnd + 20 / 20.0 / 0.25; // +4 s
		assertEquals(199, t.position(slowEnd + 0.01), 1e-9);
		assertEquals(0.5, t.holdElapsed(slowEnd + 0.5), 1e-9);
		assertEquals(slowEnd + 1.0, t.totalSeconds(), 1e-9);
		assertFalse(t.done(slowEnd + 0.99));
		assertTrue(t.done(slowEnd + 1.0));
	}

	@Test
	void timelineIsMonotonicAndBounded() {
		Timeline t = Timeline.of(60, 5, 0.3, 1.2); // shorter buffer than requested
		assertEquals(0, t.startIndex);
		double prev = -1;
		for (double s = 0; s <= t.totalSeconds() + 1; s += 0.01) {
			double p = t.position(s);
			assertTrue(p >= prev - 1e-9, "position went backwards at " + s);
			assertTrue(p >= t.startIndex && p <= t.deathIndex);
			prev = p;
		}
		assertEquals(1.0, t.progress(t.totalSeconds()), 1e-9);
	}

	@Test
	void timelineHandlesSingleFrame() {
		Timeline t = Timeline.of(1, 5, 0.3, 1.0);
		assertEquals(0, t.position(0.5), 1e-9);
		assertEquals(1.0, t.totalSeconds(), 1e-9);
		assertEquals(1.0, t.progress(0), 1e-9);
	}

	@Test
	void timelineRejectsBadInput() {
		assertThrows(IllegalArgumentException.class, () -> Timeline.of(0, 5, 0.3, 1));
		assertThrows(IllegalArgumentException.class, () -> Timeline.of(10, 5, 0, 1));
	}

	// ---- CameraPath

	@Test
	void lookAtPointsAtTarget() {
		// Minecraft: yaw 0 faces +Z, yaw 90 faces -X, pitch positive looks down.
		assertArrayEquals(new double[] {0, 0}, CameraPath.lookAt(new double[] {0, 0, 0}, new double[] {0, 0, 5}), 1e-9);
		assertEquals(90, CameraPath.lookAt(new double[] {0, 0, 0}, new double[] {-5, 0, 0})[0], 1e-9);
		assertEquals(45, CameraPath.lookAt(new double[] {0, 5, 0}, new double[] {0, 0, 5})[1], 1e-9);
	}

	@Test
	void chaseCameraSitsBehindThePlayer() {
		double[] p = {10, 64, 10};
		double[] pose = CameraPath.pose(p, 0f, null, 0, 0); // facing +Z
		assertEquals(10, pose[0], 1e-9);
		assertEquals(10 - CameraPath.CHASE_BACK, pose[2], 1e-9);
		assertEquals(64 + CameraPath.CHASE_UP, pose[1], 1e-9);
		assertEquals(0, pose[3], 1e-6); // looking towards +Z, at the player
	}

	@Test
	void finalShotFramesPlayerAndKiller() {
		double[] p = {0, 64, 0};
		double[] k = {6, 64, 0};
		double[] pose = CameraPath.pose(p, 0f, k, 1.0, 0.5);
		double[] mid = {3, 64 + CameraPath.LOOK_HEIGHT, 0};
		double[] expect = CameraPath.lookAt(new double[] {pose[0], pose[1], pose[2]}, mid);
		assertEquals(expect[0], pose[3], 1e-6);
		assertEquals(expect[1], pose[4], 1e-6);
		// Far enough to see both.
		assertTrue(Math.sqrt(CameraPath.dist2(new double[] {pose[0], pose[1], pose[2]}, mid)) >= 4.0);
	}

	@Test
	void cameraPathIsContinuousAndFinite() {
		double[] p = {0, 64, 0};
		double[] k = {3, 64, 4};
		double[] last = null;
		for (int i = 0; i <= 1000; i++) {
			double u = i / 1000.0;
			double[] pose = CameraPath.pose(p, 30f, k, u, 0);
			for (double v : pose) assertTrue(Double.isFinite(v));
			if (last != null) {
				assertTrue(Math.sqrt(CameraPath.dist2(last, pose)) < 0.1, "camera jumped at progress " + u);
			}
			last = pose;
		}
		// Continuous into the hold, too.
		double[] hold = CameraPath.pose(p, 30f, k, 1.0, 0.001);
		assertTrue(Math.sqrt(CameraPath.dist2(last, hold)) < 0.1);
	}

	@Test
	void noKillerOrbitsThePlayer() {
		double[] p = {0, 64, 0};
		for (double h = 0.001; h < 3; h += 0.25) {
			double[] pose = CameraPath.pose(p, 0f, null, 1.0, h);
			double r = Math.hypot(pose[0], pose[2]);
			assertEquals(CameraPath.ORBIT_RADIUS, r, 1e-6);
		}
	}

	@Test
	void smoothYawUnwrapsAcrossTheSeam() {
		float[] s = CameraPath.smoothYaw(new float[] {170, -170, -170, -170}, 1.0);
		assertEquals(190, s[1], 1e-4); // took the short way round, not -170 via 0
		float[] slow = CameraPath.smoothYaw(new float[] {0, 90}, 0.5);
		assertEquals(45, slow[1], 1e-4);
	}

	// ---- KillerPicker

	@Test
	void killerIsLastAttackerInWindowThatIsInTheReplay() {
		var hits = List.of(new KillerPicker.Hit(100, 7), new KillerPicker.Hit(150, 9), new KillerPicker.Hit(190, -1));
		assertEquals(9, KillerPicker.pick(hits, 1, 200, java.util.Set.of(7, 9)));
		// The last attacker left the recorded area: fall back to the one before.
		assertEquals(7, KillerPicker.pick(hits, 1, 200, java.util.Set.of(7)));
		// Too old.
		assertEquals(-1, KillerPicker.pick(List.of(new KillerPicker.Hit(10, 7)), 1, 200, java.util.Set.of(7)));
		// Self-damage (e.g. own arrow) is not a killer.
		assertEquals(-1, KillerPicker.pick(List.of(new KillerPicker.Hit(195, 1)), 1, 200, java.util.Set.of(1)));
	}

	// ---- Config

	@Test
	void configClampsAndFallsBack() {
		KillcamConfig c = KillcamConfig.parse("{\"seconds\": 99, \"slowMotion\": 0, \"radius\": 2, \"autoPlay\": false}");
		assertEquals(10, c.seconds);
		assertEquals(0.1, c.slowMotion);
		assertEquals(8, c.radius);
		assertFalse(c.autoPlay);
		KillcamConfig broken = KillcamConfig.parse("not json");
		assertEquals(5.0, broken.seconds);
		assertTrue(broken.autoPlay);
	}

	@Test
	void configLoadWritesDefaultsAndRoundTrips(@TempDir Path dir) throws Exception {
		Path f = dir.resolve("config/killcam.json");
		KillcamConfig c = KillcamConfig.load(f);
		assertTrue(Files.exists(f));
		assertEquals(5.0, c.seconds);
		Files.writeString(f, "{\"seconds\": 7.5}");
		assertEquals(7.5, KillcamConfig.load(f).seconds);
		assertTrue(Files.readString(f).contains("\"slowMotion\""));
	}
}
