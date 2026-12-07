package io.github.rafaelrr5.killcam.client;

import io.github.rafaelrr5.killcam.Killcam;
import io.github.rafaelrr5.killcam.client.mixin.WalkAnimationStateAccessor;
import io.github.rafaelrr5.killcam.logic.CameraPath;
import io.github.rafaelrr5.killcam.logic.KillcamConfig;
import io.github.rafaelrr5.killcam.logic.KillerPicker;
import io.github.rafaelrr5.killcam.logic.Timeline;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Plays a recording back with stand-in entities and a scripted camera. One replay at a time. */
public final class Replay {
	static final double HOLD_SECONDS = 1.6;

	private static Replay current;
	private static Replay lastFinished;

	final DeathScreen deathScreen;
	final Component deathMessage;
	final String killerName;
	private final List<Recorder.Frame> frames;
	private final Map<Integer, Entity> ghosts = new LinkedHashMap<>();
	private final Map<Integer, List<?>> appliedData = new LinkedHashMap<>();
	private final Map<Integer, Object> appliedEquipment = new LinkedHashMap<>();
	private final int playerId;
	private final int killerId;
	private final float[] playerYaw;
	private final Timeline timeline;
	private long startNanos;
	private double position;
	private double hold;
	private double progress;
	private boolean savedHideGui;

	private Replay(DeathScreen deathScreen, Component deathMessage, List<Recorder.Frame> frames,
			Map<Integer, Recorder.Proto> protos, int playerId, int killerId, KillcamConfig cfg, ClientLevel level) {
		this.deathScreen = deathScreen;
		this.deathMessage = deathMessage;
		this.frames = frames;
		this.playerId = playerId;
		this.timeline = Timeline.of(frames.size(), cfg.seconds, cfg.slowMotion, HOLD_SECONDS);

		for (Recorder.Proto p : protos.values()) {
			Entity g = createGhost(p, level);
			if (g != null) ghosts.put(p.id(), g);
		}
		this.killerId = ghosts.containsKey(killerId) ? killerId : -1;
		Entity killer = this.killerId < 0 ? null : ghosts.get(this.killerId);
		this.killerName = killer == null ? null : killer.getDisplayName().getString();

		float[] yaws = new float[frames.size()];
		float prev = 0;
		for (int i = 0; i < yaws.length; i++) {
			Recorder.Snap s = frames.get(i).snaps().get(playerId);
			yaws[i] = s == null ? prev : s.bodyRot();
			prev = yaws[i];
		}
		this.playerYaw = CameraPath.smoothYaw(yaws, 0.08);
	}

	private static Entity createGhost(Recorder.Proto p, ClientLevel level) {
		try {
			Entity e;
			if (p.profile() != null) {
				e = new RemotePlayer(level, p.profile());
			} else {
				e = p.type().create(level);
			}
			if (e != null) e.setId(p.id());
			return e;
		} catch (RuntimeException ex) {
			Killcam.LOGGER.debug("Killcam: no stand-in for {}: {}", p.type(), ex.toString());
			return null;
		}
	}

	/** Builds a replay of what was just recorded, or returns null when there is too little to show. */
	static Replay create(Minecraft mc, Recorder rec, KillcamConfig cfg, DeathScreen screen, Component message) {
		if (mc.player == null || mc.level == null || rec.frameCount() < 10) return null;
		List<Recorder.Frame> frames = rec.frames();
		int playerId = mc.player.getId();
		Set<Integer> present = new HashSet<>();
		for (Recorder.Frame f : frames) present.addAll(f.snaps().keySet());
		List<KillerPicker.Hit> hits = new ArrayList<>();
		for (Recorder.Hit h : rec.hits()) hits.add(new KillerPicker.Hit(h.tick(), h.causeId()));
		long deathTick = frames.get(frames.size() - 1).tick();
		int killer = KillerPicker.pick(hits, playerId, deathTick, present);
		return new Replay(screen, message, frames, rec.protos(), playerId, killer, cfg, mc.level);
	}

	// ---- lifecycle

	static void start(Replay r) {
		Minecraft mc = Minecraft.getInstance();
		if (current != null) current.stop(false);
		current = r;
		r.startNanos = System.nanoTime();
		r.savedHideGui = mc.options.hideGui;
		mc.options.hideGui = true;
		r.update();
		Killcam.LOGGER.info("Killcam: replay started, {} frames, {} stand-ins, killer={}", r.frames.size(), r.ghosts.size(),
				r.killerId < 0 ? "none" : r.killerName);
	}

	/** Ends the replay. {@code toDeathScreen}: open the death screen it replaced. */
	void stop(boolean toDeathScreen) {
		if (current != this) return;
		Minecraft mc = Minecraft.getInstance();
		current = null;
		lastFinished = this;
		mc.options.hideGui = savedHideGui;
		appliedData.clear();
		appliedEquipment.clear();
		Killcam.LOGGER.info("Killcam: replay finished");
		if (toDeathScreen) KillcamClient.openDeathScreenDirect(deathScreen);
	}

	/** Plays the last replay again (from the death screen button). */
	static boolean replayLast(DeathScreen screen) {
		Replay r = lastFinished;
		if (r == null || r.deathScreen != screen) return false;
		Minecraft.getInstance().setScreen(new KillcamScreen(r));
		start(r);
		return true;
	}

	static void keepForButton(Replay r) {
		lastFinished = r;
	}

	static boolean hasReplayFor(DeathScreen screen) {
		return lastFinished != null && lastFinished.deathScreen == screen;
	}

	static void forget() {
		if (current != null) current.stop(false);
		lastFinished = null;
	}

	public static Replay active() {
		return current;
	}

	public static boolean hides(Entity e) {
		return current != null && Recorder.records(e);
	}

	boolean done() {
		return timeline.done(elapsed());
	}

	double elapsed() {
		return (System.nanoTime() - startNanos) / 1e9;
	}

	/** Hearts the killer had left at the moment of death (half-heart precision), or -1. */
	float killerHearts() {
		if (killerId < 0 || !(ghosts.get(killerId) instanceof LivingEntity le)) return -1;
		return Math.round(le.getHealth()) / 2f;
	}

	double holdSeconds() {
		return hold;
	}

	// ---- per frame

	/** Called once per rendered frame, before the camera is placed. */
	void update() {
		double t = elapsed();
		position = timeline.position(t);
		hold = timeline.holdElapsed(t);
		progress = timeline.progress(t);
	}

	private Recorder.Snap snapAt(int index, int id) {
		return frames.get(Math.max(0, Math.min(frames.size() - 1, index))).snaps().get(id);
	}

	private double[] posOf(int id) {
		int i = (int) Math.floor(position);
		double f = position - i;
		Recorder.Snap a = snapAt(i, id), b = snapAt(i + 1, id);
		if (a == null) a = b;
		if (a == null) return null;
		if (b == null) b = a;
		return new double[] {a.x() + (b.x() - a.x()) * f, a.y() + (b.y() - a.y()) * f, a.z() + (b.z() - a.z()) * f};
	}

	/** Camera pose {x, y, z, yaw, pitch}, pulled in front of walls. */
	public double[] cameraPose(Camera camera, ClientLevel level) {
		update();
		double[] player = posOf(playerId);
		if (player == null) return null;
		double[] killer = killerId < 0 ? null : posOf(killerId);
		int i = Math.max(0, Math.min(playerYaw.length - 1, (int) Math.floor(position)));
		double[] pose = CameraPath.pose(player, playerYaw[i], killer, progress, hold);

		Vec3 target = new Vec3(player[0], player[1] + 1.1, player[2]);
		Vec3 want = new Vec3(pose[0], pose[1], pose[2]);
		var hit = level.clip(new ClipContext(target, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
		if (hit.getType() == HitResult.Type.BLOCK) {
			Vec3 back = target.subtract(hit.getLocation()).normalize().scale(0.3);
			Vec3 p = hit.getLocation().add(back);
			pose[0] = p.x; pose[1] = p.y; pose[2] = p.z;
		}
		return pose;
	}

	/** Draws every stand-in at the current replay position. */
	public void render(Camera camera, MultiBufferSource buffers) {
		Minecraft mc = Minecraft.getInstance();
		var dispatcher = mc.getEntityRenderDispatcher();
		Vec3 cam = camera.getPosition();
		int i = (int) Math.floor(position);
		float partial = (float) (position - i);
		PoseStack pose = new PoseStack();
		for (var entry : ghosts.entrySet()) {
			int id = entry.getKey();
			Entity g = entry.getValue();
			Recorder.Snap a = snapAt(i, id);
			if (a == null) continue;
			Recorder.Snap b = snapAt(i + 1, id);
			if (b == null) b = a;
			apply(g, id, a, b, i);
			if (id == playerId && hold > 0 && g instanceof LivingEntity le) {
				// The player falls over while the camera holds on the death.
				int ticks = (int) Math.floor(hold * 20);
				le.deathTime = Math.min(20, ticks);
				partial = (float) (hold * 20 - ticks);
			}
			double x = g.xo + (g.getX() - g.xo) * partial;
			double y = g.yo + (g.getY() - g.yo) * partial;
			double z = g.zo + (g.getZ() - g.zo) * partial;
			float yaw = g.yRotO + (g.getYRot() - g.yRotO) * partial;
			try {
				int light = dispatcher.getPackedLightCoords(g, partial);
				dispatcher.render(g, x - cam.x, y - cam.y, z - cam.z, yaw, partial, pose, buffers, light);
			} catch (RuntimeException ex) {
				Killcam.LOGGER.debug("Killcam: could not draw {}: {}", g.getType(), ex.toString());
			}
			partial = (float) (position - i);
		}
	}

	private void apply(Entity g, int id, Recorder.Snap a, Recorder.Snap b, int index) {
		g.xo = a.x(); g.yo = a.y(); g.zo = a.z();
		g.xOld = a.x(); g.yOld = a.y(); g.zOld = a.z();
		g.setPosRaw(b.x(), b.y(), b.z());
		g.yRotO = a.yRot(); g.setYRot(b.yRot());
		g.xRotO = a.xRot(); g.setXRot(b.xRot());
		g.tickCount = index;
		List<?> data = b.data();
		if (data != null && appliedData.get(id) != data) {
			try {
				@SuppressWarnings({"unchecked", "rawtypes"})
				List<net.minecraft.network.syncher.SynchedEntityData.DataValue<?>> d = (List) data;
				g.getEntityData().assignValues(d);
			} catch (RuntimeException ex) {
				Killcam.LOGGER.debug("Killcam: entity data mismatch for {}: {}", g.getType(), ex.toString());
			}
			appliedData.put(id, data);
		}
		if (g instanceof LivingEntity le) {
			le.yBodyRotO = a.bodyRot(); le.yBodyRot = b.bodyRot();
			le.yHeadRotO = a.headRot(); le.yHeadRot = b.headRot();
			var walk = (WalkAnimationStateAccessor) le.walkAnimation;
			walk.killcam$setSpeedOld(a.walkSpeed());
			walk.killcam$setSpeed(b.walkSpeed());
			walk.killcam$setPosition(b.walkPos());
			le.hurtTime = b.hurtTime();
			le.deathTime = b.deathTime();
			le.oAttackAnim = a.attackAnim(); le.attackAnim = b.attackAnim();
			if (b.equipment() != null && appliedEquipment.get(id) != b.equipment()) {
				appliedEquipment.put(id, b.equipment());
				var slots = Recorder.slots();
				for (int s = 0; s < slots.length; s++) le.setItemSlot(slots[s], b.equipment()[s]);
			}
		}
	}
}
