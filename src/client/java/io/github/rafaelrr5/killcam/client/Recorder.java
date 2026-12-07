package io.github.rafaelrr5.killcam.client;

import com.mojang.authlib.GameProfile;
import io.github.rafaelrr5.killcam.logic.RingBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;

/** Keeps the last few seconds of what the client sees, in memory only. */
public final class Recorder {
	/** 10 s at 20 ticks per second, plus one spare second. */
	static final int CAPACITY = 220;
	static final int MAX_ENTITIES = 64;
	private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

	/** What an entity looked like in one tick. */
	public record Snap(double x, double y, double z, float yRot, float xRot, float bodyRot, float headRot,
			float walkPos, float walkSpeed, int hurtTime, int deathTime, float attackAnim,
			List<SynchedEntityData.DataValue<?>> data, ItemStack[] equipment) {}

	/** Everything needed to build a stand-in for an entity, taken when it is first seen. */
	public record Proto(int id, EntityType<?> type, GameProfile profile, boolean localPlayer) {}

	public record Frame(long tick, Map<Integer, Snap> snaps) {}

	/** A hit the local player took (from the server's damage event). */
	public record Hit(long tick, int causeId, int directId, String typeId) {}

	private final RingBuffer<Frame> frames = new RingBuffer<>(CAPACITY);
	private final Map<Integer, Proto> protos = new LinkedHashMap<>();
	private final List<Hit> hits = new ArrayList<>();
	private final Map<Integer, Snap> last = new LinkedHashMap<>();
	private long tick;
	private int radius = 32;

	public void setRadius(int radius) {
		this.radius = radius;
	}

	public void clear() {
		frames.clear();
		protos.clear();
		hits.clear();
		last.clear();
	}

	public void tick(Minecraft mc) {
		tick++;
		var player = mc.player;
		var level = mc.level;
		if (player == null || level == null) return;

		double r2 = (double) radius * radius;
		List<Entity> seen = new ArrayList<>();
		for (Entity e : level.entitiesForRendering()) {
			if (e == player || !records(e) || e.distanceToSqr(player) > r2) continue;
			seen.add(e);
		}
		seen.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
		if (seen.size() > MAX_ENTITIES) seen = seen.subList(0, MAX_ENTITIES);

		Map<Integer, Snap> snaps = new LinkedHashMap<>();
		snaps.put(player.getId(), snap(player));
		protos.putIfAbsent(player.getId(), new Proto(player.getId(), player.getType(), player.getGameProfile(), true));
		for (Entity e : seen) {
			snaps.put(e.getId(), snap(e));
			GameProfile profile = e instanceof AbstractClientPlayer p ? p.getGameProfile() : null;
			protos.putIfAbsent(e.getId(), new Proto(e.getId(), e.getType(), profile, false));
		}
		frames.add(new Frame(tick, snaps));
		last.clear();
		last.putAll(snaps);
		long oldest = tick - CAPACITY;
		hits.removeIf(h -> h.tick < oldest);
		if (tick % 200 == 0) pruneProtos();
	}

	private void pruneProtos() {
		java.util.Set<Integer> live = new java.util.HashSet<>();
		for (Frame f : frames.snapshot()) live.addAll(f.snaps().keySet());
		protos.keySet().retainAll(live);
	}

	static boolean records(Entity e) {
		return e instanceof LivingEntity || e instanceof Projectile || e instanceof PrimedTnt;
	}

	private Snap snap(Entity e) {
		List<SynchedEntityData.DataValue<?>> data = e.getEntityData().getNonDefaultValues();
		if (e instanceof LivingEntity le) {
			ItemStack[] eq = equipment(le);
			return new Snap(e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot(), le.yBodyRot, le.yHeadRot,
					le.walkAnimation.position(), le.walkAnimation.speed(), le.hurtTime, le.deathTime, le.attackAnim, data, eq);
		}
		return new Snap(e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot(), e.getYRot(), e.getYRot(),
				0, 0, 0, 0, 0, data, null);
	}

	/** Reuses the previous tick's copies when nothing changed, so a quiet scene allocates almost nothing. */
	private ItemStack[] equipment(LivingEntity le) {
		Snap prev = last.get(le.getId());
		ItemStack[] old = prev == null ? null : prev.equipment();
		boolean same = old != null;
		ItemStack[] now = new ItemStack[SLOTS.length];
		for (int i = 0; i < SLOTS.length; i++) {
			ItemStack s = le.getItemBySlot(SLOTS[i]);
			if (same && !ItemStack.matches(old[i], s)) same = false;
			now[i] = s;
		}
		if (same) return old;
		for (int i = 0; i < now.length; i++) now[i] = now[i].copy();
		return now;
	}

	public void onLocalPlayerHurt(DamageSource source) {
		Entity cause = source.getEntity();
		Entity direct = source.getDirectEntity();
		String type = source.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("unknown");
		hits.add(new Hit(tick, cause == null ? -1 : cause.getId(), direct == null ? -1 : direct.getId(), type));
	}

	public int frameCount() {
		return frames.size();
	}

	public List<Frame> frames() {
		return frames.snapshot();
	}

	public Map<Integer, Proto> protos() {
		return new LinkedHashMap<>(protos);
	}

	public List<Hit> hits() {
		return new ArrayList<>(hits);
	}

	static EquipmentSlot[] slots() {
		return SLOTS;
	}
}
