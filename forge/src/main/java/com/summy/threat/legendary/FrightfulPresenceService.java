package com.summy.threat.legendary;

import com.summy.threat.network.ModNetwork;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 畏怖同样可作用于敌对生物；提示包只发给真实玩家。 */
public final class FrightfulPresenceService {
	private static final int DURATION_TICKS = 120;
	private static final int IMMUNITY_TICKS = 600;
	private static final Map<UUID, FearState> ACTIVE = new HashMap<>();
	private static final Map<ImmunityKey, Long> IMMUNITY = new HashMap<>();

	private FrightfulPresenceService() {
	}

	static void apply(LegendaryActionContext context, List<LivingEntity> targets, long now) {
		for (LivingEntity target : targets) {
			if (!LegendaryActionCombat.canAffect(context, target)
					|| IMMUNITY.getOrDefault(new ImmunityKey(target.getUUID(), context.owner().getUUID()), 0L) > now) {
				continue;
			}
			FearState state = ACTIVE.get(target.getUUID());
			if (state != null && state.context.owner() != context.owner()) {
				end(state, false, now);
				state = null;
			}
			if (state == null) {
				state = new FearState(context, target, now);
				ACTIVE.put(target.getUUID(), state);
			} else {
				// 同源重施时，减速和减伤改用本次起手的数值。
				removeSlow(state);
				state.context = context;
			}
			int duration = context.parameters().ticks("duration_ticks", DURATION_TICKS);
			state.endAt = now + duration;
			applySlow(state);
			notifyPlayer(target, duration, LegendaryVisuals.dragonColor(context.owner()));
			showFear(state);
		}
	}

	@SubscribeEvent
	public static void onServerTick(TickEvent.ServerTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		for (FearState state : List.copyOf(ACTIVE.values())) {
			tick(state);
		}
		long now = event.getServer().overworld().getGameTime();
		if (now % 200L == 0L) {
			IMMUNITY.values().removeIf(until -> until <= now);
		}
	}

	private static void tick(FearState state) {
		LivingEntity owner = state.context.owner();
		LivingEntity target = state.target;
		long now = state.context.level().getGameTime();
		if (!valid(state) || now >= state.endAt) {
			end(state, true, now);
			return;
		}
		double distance = owner.distanceTo(target);
		if (distance <= 20.0D) {
			applySlow(state);
		} else {
			removeSlow(state);
		}
		if (LegendaryActionCombat.hasLineOfSight(owner, target)) {
			state.lastVisibleAt = now;
		} else if (now - state.lastVisibleAt >= 20L) {
			end(state, true, now);
			return;
		}
		if (distance > 28.0D) {
			if (state.lastFarAt < 0L) state.lastFarAt = now;
			else if (now - state.lastFarAt >= 20L) {
				end(state, true, now);
				return;
			}
		} else {
			state.lastFarAt = -1L;
		}
		showFear(state);
	}

	public static float modifyPreAbsorptionDamage(LivingEntity dragon, DamageSource source, float amount) {
		if (source.getEntity() instanceof LivingEntity attacker) {
			FearState state = ACTIVE.get(attacker.getUUID());
			if (state != null && state.context.owner() == dragon && valid(state)
					&& state.endAt > state.context.level().getGameTime()) {
				return amount * (float) (1.0D - state.context.parameters().get("damage_reduction", 0.2D));
			}
		}
		return amount;
	}

	private static boolean valid(FearState state) {
		LivingEntity owner = state.context.owner();
		// 正常结束只结束施法会话，已施加的畏怖仍按自己的时长计时。
		return owner.isAlive() && owner.level() == state.target.level()
				&& (state.context.test() || ScalingState.enabled())
				&& (state.context.test() && state.context.target() == state.target
						? state.target.isAlive() && !com.summy.threat.combat.SkillHostility.excludedPlayer(state.target)
						: LegendaryActionRuntime.validTarget(owner, state.target));
	}

	@SubscribeEvent(priority = EventPriority.MONITOR)
	public static void onDeath(LivingDeathEvent event) {
		if (!event.isCanceled()) clearTarget(event.getEntity());
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
			clearTarget(living);
		}
	}

	private static void clearTarget(LivingEntity target) {
		FearState state = ACTIVE.get(target.getUUID());
		if (state != null) end(state, false, target.level().getGameTime());
	}

	@SubscribeEvent
	public static void onServerStopped(ServerStoppedEvent event) {
		ACTIVE.values().forEach(FrightfulPresenceService::removeSlow);
		ACTIVE.clear();
		IMMUNITY.clear();
	}

	static void clearFormal(net.minecraft.server.MinecraftServer server) {
		for (FearState state : List.copyOf(ACTIVE.values())) {
			if (!state.context.test()) end(state, false, state.context.level().getGameTime());
		}
	}

	static void clearOwner(UUID ownerId, ServerLevel level) {
		for (FearState state : List.copyOf(ACTIVE.values())) {
			if (state.context.owner().getUUID().equals(ownerId)) end(state, false, level.getGameTime());
		}
	}

	private static void end(FearState state, boolean grantImmunity, long now) {
		ACTIVE.remove(state.target.getUUID(), state);
		SkillVisuals.clear(state.context.owner(), LegendaryActionId.FRIGHTFUL_PRESENCE.id(), state.slot);
		removeSlow(state);
		notifyPlayer(state.target, 0, 0);
		if (grantImmunity) {
			IMMUNITY.put(new ImmunityKey(state.target.getUUID(), state.context.owner().getUUID()), now + state.context.parameters().ticks("immunity_ticks", IMMUNITY_TICKS));
		}
	}

	private static void notifyPlayer(LivingEntity target, int ticks, int color) {
		if (target instanceof ServerPlayer player && player.connection != null && player.connection.isAcceptingMessages()) {
			ModNetwork.sendFrightfulPresence(player, ticks, color);
		}
	}

	// 本人暗角仍走原定向包。旁观只看实际生效的状态，脚痕跟随真实减速修饰符。
	private static void showFear(FearState state) {
		var owner = state.context.owner();
		var target = state.target;
		var speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
		var slow = speed == null ? null : speed.getModifier(state.modifierId);
		String id = LegendaryActionId.FRIGHTFUL_PRESENCE.id();
		SkillVisuals.show(owner, ThreatVisualEntity.LEGENDARY, id, LegendaryVisuals.dragonColor(owner), state.slot,
				ThreatVisualEntity.MARKER, ThreatVisualEntity.ACTIVE, target.position(), 3, 1, 1,
				slow != null && slow.getAmount() < 0 ? 1 : 0, net.minecraft.world.phys.Vec3.ZERO, 2, target.getId());
		var visual = SkillVisuals.fearMarker(owner, state.slot);
		if (visual == null || visual.controlData().getLong("end") == state.endAt) return;
		var data = visual.controlData().copy();
		data.putLong("start", state.startedAt);
		data.putLong("end", state.endAt);
		data.putInt("owner", owner.getId());
		data.putDouble("x", state.anchor.x);
		data.putDouble("y", state.anchor.y);
		data.putDouble("z", state.anchor.z);
		visual.controlData(data);
	}

	private static void applySlow(FearState state) {
		var speed = state.target.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null && speed.getModifier(state.modifierId) == null) {
			speed.addTransientModifier(new AttributeModifier(state.modifierId,
					"summy_threat:frightful_presence", -state.context.parameters().get("movement_slow_ratio", 0.15D), AttributeModifier.Operation.MULTIPLY_TOTAL));
		}
	}

	private static void removeSlow(FearState state) {
		var speed = state.target.getAttribute(Attributes.MOVEMENT_SPEED);
		if (speed != null) speed.removeModifier(state.modifierId);
	}

	private record ImmunityKey(UUID target, UUID owner) {
	}

	private static final class FearState {
		private LegendaryActionContext context;
		private final LivingEntity target;
		private final UUID modifierId;
		private final String slot;
		private final long startedAt;
		private final net.minecraft.world.phys.Vec3 anchor;
		private long endAt;
		private long lastVisibleAt;
		private long lastFarAt = -1L;

		private FearState(LegendaryActionContext context, LivingEntity target, long now) {
			this.context = context;
			this.target = target;
			this.anchor = target.position();
			this.startedAt = now;
			this.slot = "fear:" + target.getUUID();
			this.lastVisibleAt = now;
			this.modifierId = UUID.nameUUIDFromBytes(("summy_threat:frightful_presence:"
					+ target.getUUID() + ":" + context.owner().getUUID()).getBytes(StandardCharsets.UTF_8));
		}
	}
}
