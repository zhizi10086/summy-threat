package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 用施法者、技能和槽位复用表现代理。服务端技能保留自己的结算状态。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID)
public final class SkillVisuals {
	private record Slot(String id, String key) {
	}

	private static final Map<LivingEntity, Map<Slot, ThreatVisualEntity>> OWNED = new HashMap<>();
	private static final Set<ThreatVisualEntity> PENDING_REMOVE = new HashSet<>();

	private SkillVisuals() {
	}

	// 同一施法复用一个代理。不同起手刻分槽，短冷却时上一发仍可独立消散。
	static void ray(LivingEntity owner, byte category, String id, int color, String slot, byte phase,
			Vec3 origin, Vec3 offset, int life, net.minecraft.nbt.CompoundTag snapshot) {
		show(owner, category, id, color, slot, ThreatVisualEntity.PRIMARY, phase, origin,
				1F, phase == ThreatVisualEntity.IMPACT ? 1 : 0, 1, 0, offset, life);
		var owned = OWNED.get(owner);
		var visual = owned == null ? null : owned.get(new Slot(id, slot));
		if (visual != null) visual.controlData(snapshot);
	}

	public static void show(LivingEntity owner, byte category, String id, int color, String slot,
			byte role, byte phase, Vec3 origin, float radius, float progress, float intensity,
			int flags, Vec3 offset, int lifetime) {
		show(owner, category, id, color, slot, role, phase, origin, radius, progress, intensity,
				flags, offset, lifetime, -1);
	}

	public static void show(LivingEntity owner, byte category, String id, int color, String slot,
			byte role, byte phase, Vec3 origin, float radius, float progress, float intensity,
			int flags, Vec3 offset, int lifetime, int targetId) {
		if (!(owner.level() instanceof ServerLevel level) || !owner.isAlive() || !ScalingState.enabled()) {
			return;
		}
		var owned = OWNED.computeIfAbsent(owner, ignored -> new HashMap<>());
		var key = new Slot(id, slot);
		var visual = owned.get(key);
		if (visual == null || visual.isRemoved() || visual.level() != level) {
			visual = ThreatVisualEntity.createSkill(owner, level, category, id, role, color, origin);
			if (visual != null) {
				visual.refreshSkill(phase, origin, radius, progress, intensity, flags, offset, lifetime);
				visual.setSkillTarget(targetId);
				if (level.addFreshEntity(visual)) {
					owned.put(key, visual);
				}
			}
		} else {
			visual.refreshSkill(phase, origin, radius, progress, intensity, flags, offset, lifetime);
			visual.setSkillTarget(targetId);
		}
	}

	/** 场域只同步这次施法的常量。毒雾和持续牵引沿用首次出现的时钟。 */
	public static void field(LivingEntity owner, String id, int color, String slot, byte role, byte phase,
			Vec3 origin, Vec3 offset, float radius, float progress, long start, int wind, int duration,
			int interval, int index, float halfWidth, int target) {
		show(owner, ThreatVisualEntity.EXIMUS, id, color, slot, role, phase, origin, radius, progress,
				1F, 0, offset, role == ThreatVisualEntity.PRIMARY || id.equals("magnet") ? 2 : 7);
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, slot));
		if (v == null) return;
		var old = v.controlData();
		if (start < 0) start = old.contains("start") ? old.getLong("start") : owner.level().getGameTime();
		if (old.contains("start") && old.getLong("start") == start && old.getFloat("height") == owner.getBbHeight()
				&& old.getFloat("width") == owner.getBbWidth() && old.getInt("interval") == interval) return;
		var tag = new net.minecraft.nbt.CompoundTag();
		tag.putInt("owner", owner.getId());
		tag.putInt("victim", target);
		tag.putLong("start", start);
		tag.putInt("wind", wind);
		tag.putInt("duration", duration);
		tag.putInt("interval", interval);
		tag.putInt("index", index);
		tag.putFloat("halfWidth", halfWidth);
		tag.putFloat("height", owner.getBbHeight());
		tag.putFloat("width", owner.getBbWidth());
		v.controlData(tag);
	}

	/** 路径或圆域共用一份快照。只在追踪点变化时重发坐标，固定后不使用实体网络插值。 */
	public static void ground(LivingEntity owner, byte category, String id, int color, String slot, byte phase,
			Vec3 point, double radius, long start, int wind, int duration, int interval,
			Vec3 path, int count, int charge) {
		show(owner, category, id, color, slot, ThreatVisualEntity.PRIMARY, phase, point, (float) radius,
				Math.min(1F, (owner.level().getGameTime() - start) / (float) Math.max(1, wind)),
				1F, count, path, phase == ThreatVisualEntity.IMPACT ? 5 : 3);
		slotClock(owner, id, slot, point, start, wind, duration, interval, charge, 0);
	}

	/** 弧线只同步事件时钟。沿用代理已有的目标列表，不能用起手刻覆盖跟踪目标。 */
	public static void arcClock(LivingEntity owner, String id, String slot, long start, int wind,
			int interval, int index, int count, int fired, int target) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, slot));
		if (v == null) return;
		var old = v.controlData();
		if (old.contains("start") && old.getLong("start") == start && old.getInt("fired") == fired
				&& old.getInt("victim") == target) return;
		var data = old.copy();
		data.putInt("owner", owner.getId());
		data.putInt("victim", target);
		data.putLong("start", start);
		data.putInt("wind", wind);
		data.putInt("interval", interval);
		data.putInt("index", index);
		data.putInt("count", count);
		data.putInt("fired", fired);
		// 守护同一路七刻内只重启亮节；重新建立的弧才换种子。
		boolean refresh = id.equals("guardian") && old.contains("start") && start - old.getLong("start") < 7
				&& old.getInt("victim") == target;
		data.putLong("born", refresh ? old.getLong("born") : start);
		if (id.equals("gravity_tether") && v.role() == ThreatVisualEntity.BEAM) {
			data.putInt("links", new Vec3(v.offset()).length() > 6.7 ? 15 : 14);
		}
		v.controlData(data);
	}

	/** 只清除已失去支援资格的短连线，不遍历周围生物或尝试重分配伤害。 */
	public static void pruneTransfers(LivingEntity owner, java.util.function.Predicate<LivingEntity> keep) {
		var owned = OWNED.get(owner);
		if (owned == null) return;
		for (var v : owned.values()) {
			if (!v.visualId().equals("guardian") || v.role() != ThreatVisualEntity.BEAM || v.phase() == ThreatVisualEntity.FADING) continue;
			var entity = owner.level().getEntity(v.controlData().getInt("victim"));
			if (!(entity instanceof LivingEntity victim) || !victim.isAlive() || !keep.test(victim)) {
				v.finish(LegendaryActionInstance.StopReason.COMPLETED);
			}
		}
	}

	/** 三个落点保留各自的标记槽，只共享起手和命中时刻。 */
	public static void slotClock(LivingEntity owner, String id, String slot, Vec3 point, long start,
			int wind, int duration, int interval, int charge, int index) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, slot));
		if (v == null) return;
		groundClock(v, owner.getId(), point, start, wind, duration, interval, charge, index);
	}

	static void groundClock(ThreatVisualEntity v, int owner, Vec3 point, long start,
			int wind, int duration, int interval, int charge, int index) {
		var old = v.controlData();
		if (old.contains("start") && old.getLong("start") == start && old.getDouble("x") == point.x
				&& old.getDouble("y") == point.y && old.getDouble("z") == point.z) return;
		var data = new net.minecraft.nbt.CompoundTag();
		data.putInt("owner", owner);
		data.putInt("index", index);
		data.putLong("start", start);
		data.putDouble("x", point.x);
		data.putDouble("y", point.y);
		data.putDouble("z", point.z);
		data.putInt("wind", wind);
		data.putInt("duration", duration);
		data.putInt("interval", interval);
		data.putInt("charge", charge);
		v.controlData(data);
	}

	// 一次写入时钟与名单，避免独立刷新 DETAILS 时覆盖另一半数据。
	static net.minecraft.nbt.CompoundTag waveData(LivingEntity owner, long start, int wind, int duration) {
		var data = new net.minecraft.nbt.CompoundTag();
		data.putInt("owner", owner.getId());
		data.putLong("start", start);
		data.putInt("wind", wind);
		data.putInt("duration", duration);
		return data;
	}

	public static void waveClock(LivingEntity owner, String id, String slot, long start, int wind, int duration,
			int target, int need, long[] hits) {
		var owned = OWNED.get(owner);
		var visual = owned == null ? null : owned.get(new Slot(id, slot));
		if (visual == null) return;
		var data = waveData(owner, start, wind, duration);
		if (target >= 0) data.putInt("victim", target);
		if (need > 0) data.putInt("need", need);
		if (hits != null && hits.length > 0) data.putLongArray("hits", hits);
		visual.controlData(data);
	}

	/** 贴身防护：续租不重置时钟。事件保留最近两次不同刻，供吞噬衔接前一股余光。 */
	public static void defense(LivingEntity owner, String id, String slot, long start, int wind, int duration) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, slot));
		if (v == null) return;
		var old = v.controlData();
		if (old.contains("start") && (start < 0 || old.getLong("start") == start)) return;
		long now = owner.level().getGameTime();
		var tag = waveData(owner, start < 0 ? now : start, wind, duration);
		if (slot.equals("hit")) {
			tag.putBoolean("pulse", true);
			if (old.contains("start")) tag.putLong("previous", old.getLong("start"));
			if (id.equals("phoenix_ember")) {
				var rune = owned.get(new Slot(id, "rune"));
				if (rune != null) {
					tag.putDouble("x", rune.getX());
					tag.putDouble("y", rune.getY());
					tag.putDouble("z", rune.getZ());
				}
			}
		}
		if (v.role() == ThreatVisualEntity.MARKER) {
			tag.putDouble("x", v.getX());
			tag.putDouble("y", v.getY());
			tag.putDouble("z", v.getZ());
		}
		v.controlData(tag);
	}

	/** 人数变档只更新变化的尖；归零明确发撤场时间，不再续租。 */
	public static void crown(LivingEntity owner, String id, int count) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, "guard"));
		if (v == null) return;
		var old = v.controlData();
		int before = old.getInt("points"), after = Math.min(3, count);
		if (before == after) return;
		long now = owner.level().getGameTime();
		var tag = old.contains("start") ? old.copy() : waveData(owner, now, 0, 0);
		for (int i = Math.min(before, after); i < Math.max(before, after); i++) tag.putLong("tip" + i, now);
		tag.putInt("points", after);
		v.controlData(tag);
		if (after == 0) finish(owner, id, "guard");
	}

	/** 只同步本次确实走过的退段。首个包就是撞点，后面最多三次更新，同步中断不预测。 */
	public static void recoilStep(LivingEntity owner, long impact, int step) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot("phase_lunge", "main"));
		if (v == null || v.isRemoved()) return;
		var old = v.controlData();
		if (!old.contains("wallX") || old.getLong("start") + old.getInt("wind") != impact) return;
		var data = old.copy();
		data.putInt("step", step);
		if (step > 0) {
			data.putDouble("rx" + step, owner.getX());
			data.putDouble("ry" + step, owner.getY());
			data.putDouble("rz" + step, owner.getZ());
		}
		v.controlData(data);
	}

	/** 同步成对坐标：客户端不能把新方向接到上一帧尚未追上的起点。 */
	public static void motionPath(LivingEntity owner, String id, Vec3 from, Vec3 to, long start,
			int wind, boolean clipped, boolean landed, Vec3 contact) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, "main"));
		if (v == null) return;
		var data = waveData(owner, start, wind, 8);
		data.putDouble("x", from.x);
		data.putDouble("y", from.y);
		data.putDouble("z", from.z);
		data.putDouble("dx", to.x);
		data.putDouble("dy", to.y);
		data.putDouble("dz", to.z);
		data.putBoolean("wall", clipped);
		if (landed) data.putDouble("foot", owner.getY());
		if (contact != null) {
			data.putDouble("wallX", contact.x);
			data.putDouble("wallY", contact.y);
			data.putDouble("wallZ", contact.z);
		}
		v.controlData(data);
	}

	/** 受击脉冲按真实次数更新，五次蓄满等配置下同一片甲也能连续响应。 */
	public static void ironClock(LivingEntity owner, String id, long start, int duration, int hits, int required) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot(id, "main"));
		if (v == null) return;
		var old = v.controlData();
		if (old.contains("hits") && old.getLong("start") == start && old.getInt("hits") == hits) return;
		var data = waveData(owner, start, 0, duration);
		data.putInt("hits", hits);
		data.putInt("need", required);
		if (hits > 0) data.putLong("last", owner.level().getGameTime());
		v.controlData(data);
	}

	// 同一快照同时保存地面扇根和空中判定原点。方向沿用 show 的 offset。
	public static void wingClock(LivingEntity owner, Vec3 ground, Vec3 head, long start, int wind) {
		var owned = OWNED.get(owner);
		var v = owned == null ? null : owned.get(new Slot("wing_gale", "cast"));
		if (v == null || v.controlData().contains("headY") && v.controlData().getLong("start") == start) return;
		var data = new net.minecraft.nbt.CompoundTag();
		data.putInt("owner", owner.getId());
		data.putLong("start", start);
		data.putInt("wind", wind);
		data.putDouble("x", ground.x);
		data.putDouble("y", ground.y);
		data.putDouble("z", ground.z);
		// 向下投影不改变水平坐标。
		data.putDouble("headY", head.y);
		v.controlData(data);
	}

	static ThreatVisualEntity fearMarker(LivingEntity owner, String slot) {
		var owned = OWNED.get(owner);
		return owned == null ? null : owned.get(new Slot(LegendaryActionId.FRIGHTFUL_PRESENCE.id(), slot));
	}

	public static void finish(LivingEntity owner, String id, String slot) {
		var owned = OWNED.get(owner);
		var visual = owned == null ? null : owned.get(new Slot(id, slot));
		if (visual != null && visual.phase() != ThreatVisualEntity.FADING) {
			visual.finish(LegendaryActionInstance.StopReason.COMPLETED);
		}
	}

	/** 目标已失效时立即移除指定提示，不影响同一技能的其他阶段。 */
	public static void clear(LivingEntity owner, String id, String slot) {
		var owned = OWNED.get(owner);
		var visual = owned == null ? null : owned.remove(new Slot(id, slot));
		if (visual != null) {
			visual.discard();
		}
	}

	public static void clear(LivingEntity owner, String id) {
		var owned = OWNED.get(owner);
		if (owned != null) {
			owned.entrySet().removeIf(entry -> {
				if (!entry.getKey().id().equals(id)) {
					return false;
				}
				entry.getValue().discard();
				return true;
			});
		}
	}

	public static void clear(LivingEntity owner) {
		var owned = OWNED.remove(owner);
		if (owned != null) {
			owned.values().forEach(ThreatVisualEntity::discard);
		}
	}

	public static void clearServer(MinecraftServer server) {
		OWNED.keySet().stream()
				.filter(owner -> owner.level() instanceof ServerLevel level && level.getServer() == server)
				.toList().forEach(SkillVisuals::clear);
	}

	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onDeath(LivingDeathEvent event) {
		if (!event.isCanceled()) {
			clear(event.getEntity());
		}
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity owner) {
			var owned = OWNED.remove(owner);
			if (owned != null) {
				// 等区块解除追踪完成再删除，避免影响同一实体分区的遍历。
				PENDING_REMOVE.addAll(owned.values());
			}
		}
	}

	@SubscribeEvent
	public static void onTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		PENDING_REMOVE.forEach(ThreatVisualEntity::discard);
		PENDING_REMOVE.clear();
		OWNED.values().removeIf(owned -> {
			owned.values().removeIf(ThreatVisualEntity::isRemoved);
			return owned.isEmpty();
		});
	}

	@SubscribeEvent
	public static void onUnload(LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) {
			OWNED.entrySet().removeIf(entry -> {
				if (entry.getKey().level() != level) {
					return false;
				}
				entry.getValue().values().forEach(ThreatVisualEntity::discard);
				return true;
			});
		}
	}

	@SubscribeEvent
	public static void onStopped(ServerStoppedEvent event) {
		OWNED.clear();
		PENDING_REMOVE.clear();
	}
}
