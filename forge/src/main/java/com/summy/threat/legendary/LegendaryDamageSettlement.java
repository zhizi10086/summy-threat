package com.summy.threat.legendary;

import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.boss.BossCombat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.function.BooleanSupplier;

/** 以实际扣血调用为作用域，隔离取消事件和伤害源重入。 */
public final class LegendaryDamageSettlement {
	private static final ThreadLocal<Damage> ACTIVE = new ThreadLocal<>();
	private static final ThreadLocal<Hit> OUTGOING = new ThreadLocal<>();

	private LegendaryDamageSettlement() {
	}

	static boolean hit(LivingEntity target, DamageSource source, BooleanSupplier action) {
		Hit parent = OUTGOING.get();
		Hit hit = new Hit(target, source);
		OUTGOING.set(hit);
		try {
			action.getAsBoolean();
			return hit.settled;
		} finally {
			restore(OUTGOING, parent);
		}
	}

	public static void observe(LivingEntity target, DamageSource source, Runnable action) {
		Damage parent = ACTIVE.get();
		Hit outgoing = OUTGOING.get();
		var context = ThreatHitContext.current(target, source);
		boolean ownHit = outgoing != null && outgoing.target == target && outgoing.source == source
				&& context != null && (context.category() == ThreatCategory.LEGENDARY_ACTION
						|| context.category() == ThreatCategory.BOSS_ABILITY)
				&& (parent == null || parent.target != target || parent.source != source);
		boolean riposte = LegendaryActionState.selection(target) == LegendaryActionId.LEGENDARY_RIPOSTE;
		boolean echo = EchoSentenceService.active(target);
		boolean bossDefense = BossCombat.tracksDefense(target, source);
		if (parent == null && (target.level().isClientSide() || !(ownHit || riposte || echo || bossDefense))) {
			action.run();
			return;
		}
		Damage damage = new Damage(target, source, parent);
		ACTIVE.set(damage);
		try {
			action.run();
		} finally {
			restore(ACTIVE, parent);
		}
		boolean settled = damage.observed && !damage.cancelled
				&& ((damage.finalAmount > 0.0F && target.getHealth() < damage.healthBeforeApply)
						|| damage.absorptionConsumed);
		// 必须等 Forge 的伤害事件与实际扣血完成，再在原版进入死亡分支前应用一次性防死。
		if (bossDefense && settled && target.getHealth() <= 0.0F) {
			BossCombat.preventBossDeath(target, source);
		}
		// Forge 在完全吸收后仍可报告零伤害；只在结算未被取消时扣层。
		if (bossDefense && (settled || damage.fullBlock && !damage.cancelled)) {
			BossCombat.onSettledDamage(target, source, damage.healthBeforeApply, damage.spell, damage.fracture,
					damage.aegis, damage.ward);
		}
		if (settled) {
			if (ownHit) {
				outgoing.settled = true;
			}
			if (riposte) {
				LegendaryRiposteService.onSettledDamage(target, source, damage.beforeAbsorption);
			}
			if (echo) {
				EchoSentenceService.onSettledDamage(target, source);
			}
		}
	}

	public static void bossDefenseFeedback(LivingEntity target, DamageSource source, boolean spell, boolean fracture) {
		Damage damage = ACTIVE.get();
		if (damage != null && damage.target == target && damage.source == source) {
			damage.spell = spell;
			damage.fracture = fracture;
		}
	}

	public static float beforeAbsorption(LivingEntity target, DamageSource source, float amount) {
		Damage damage = ACTIVE.get();
		if (damage != null && damage.target == target && damage.source == source) {
			int reservedAegis = 0;
			int reservedWard = 0;
			for (Damage pending = damage.parent; pending != null; pending = pending.parent) {
				if (pending.target == target && pending.aegis) {
					reservedAegis++;
				}
				if (pending.target == target && pending.ward) {
					reservedWard++;
				}
			}
			float reduced = BossCombat.previewAegis(target, source, amount, reservedAegis);
			damage.aegis = reduced < amount;
			amount = BossCombat.previewWard(target, source, reduced, reservedWard);
			damage.ward = amount < reduced;
			damage.fullBlock = (damage.aegis || damage.ward) && amount == 0.0F;
			damage.beforeAbsorption = amount;
			damage.absorptionBeforeApply = target.getAbsorptionAmount();
		}
		return amount;
	}

	@SubscribeEvent(priority = EventPriority.MONITOR, receiveCanceled = true)
	public static void onDamage(LivingDamageEvent event) {
		Damage damage = ACTIVE.get();
		if (damage != null && damage.target == event.getEntity() && damage.source == event.getSource()) {
			damage.observed = true;
			damage.cancelled = event.isCanceled();
			damage.finalAmount = event.getAmount();
			damage.healthBeforeApply = damage.target.getHealth();
			damage.absorptionConsumed = damage.target.getAbsorptionAmount() < damage.absorptionBeforeApply;
		}
	}

	private static <T> void restore(ThreadLocal<T> slot, T parent) {
		if (parent == null) {
			slot.remove();
		} else {
			slot.set(parent);
		}
	}

	private static final class Damage {
		final LivingEntity target;
		final DamageSource source;
		final Damage parent;
		float healthBeforeApply;
		float absorptionBeforeApply;
		float finalAmount;
		boolean absorptionConsumed;
		float beforeAbsorption;
		boolean observed;
		boolean cancelled;
		boolean spell;
		boolean fracture;
		boolean aegis;
		boolean ward;
		boolean fullBlock;

		Damage(LivingEntity target, DamageSource source, Damage parent) {
			this.target = target;
			this.source = source;
			this.parent = parent;
		}
	}

	private static final class Hit {
		final LivingEntity target;
		final DamageSource source;
		boolean settled;

		Hit(LivingEntity target, DamageSource source) {
			this.target = target;
			this.source = source;
		}
	}
}
