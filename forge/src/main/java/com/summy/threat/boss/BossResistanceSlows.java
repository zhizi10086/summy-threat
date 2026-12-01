package com.summy.threat.boss;

import com.summy.threat.SummyThreat;
import com.summy.threat.combat.SkillHostility;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 临时属性按来源合并，多个 Boss 命中同一目标时保留最强减速。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID)
public final class BossResistanceSlows {
	private static final UUID MODIFIER = UUID.fromString("94a972f3-7d9d-4e22-a499-8a6ff76952d9");
	private static final Map<LivingEntity, Map<LivingEntity, Slow>> ACTIVE = new HashMap<>();

	private BossResistanceSlows() {
	}

	static void apply(LivingEntity owner, LivingEntity target, double multiplier, long expiresAt) {
		if (expiresAt <= target.level().getGameTime() || multiplier >= 1.0D
				|| !SkillHostility.eligible(owner, target) || SkillHostility.enabled() && !SkillHostility.hates(owner, target)) {
			var sources = ACTIVE.get(target);
			if (sources != null && sources.remove(owner) != null) {
				update(target, sources);
				if (sources.isEmpty()) {
					ACTIVE.remove(target);
				}
			}
			return;
		}
		var sources = ACTIVE.computeIfAbsent(target, ignored -> new HashMap<>());
		var next = new Slow(multiplier, expiresAt);
		if (!next.equals(sources.put(owner, next))) {
			update(target, sources);
		}
	}

	static void clear(LivingEntity owner) {
		ACTIVE.entrySet().removeIf(entry -> {
			var sources = entry.getValue();
			if (sources.remove(owner) != null) {
				update(entry.getKey(), sources);
			}
			return sources.isEmpty();
		});
	}

	private static void update(LivingEntity target, Map<LivingEntity, Slow> sources) {
		double multiplier = sources.values().stream().mapToDouble(Slow::multiplier).min().orElse(1.0D);
		BossCombat.setSpeed(target, MODIFIER, "Summy Threat 传奇抗性减速", multiplier - 1.0D);
	}

	@SubscribeEvent
	public static void onLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity entity) {
			if (ACTIVE.remove(entity) != null) {
				BossCombat.setSpeed(entity, MODIFIER, "Summy Threat 传奇抗性减速", 0);
			}
			clear(entity);
		}
	}

	@SubscribeEvent
	public static void onStopped(ServerStoppedEvent event) {
		ACTIVE.clear();
	}

	static void refresh(LivingEntity target) {
		var sources = ACTIVE.get(target);
		if (sources == null) {
			return;
		}
		long now = target.level().getGameTime();
		if (sources.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now
				|| !SkillHostility.eligible(entry.getKey(), target)
				|| SkillHostility.enabled() && !SkillHostility.hates(entry.getKey(), target))) {
			update(target, sources);
		}
		if (sources.isEmpty()) {
			ACTIVE.remove(target);
		}
	}

	@SubscribeEvent
	public static void onTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
		if (event.getEntity().level() instanceof ServerLevel) {
			refresh(event.getEntity());
		}
	}

	private record Slow(double multiplier, long expiresAt) {
	}
}
