package com.summy.threat.compat.mokels;

import com.summy.threat.combat.BossHardcodedDamageScaling;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;

/** Mixin 启动门槛与游戏运行时使用的实体类分开。 */
public final class MokelsDamageScaling {
	private static final String WITCH = "mokels_witch_boss";
	private static final String MOON_SCALE = "summy_threat:moonbeam_attack_scale";

	private MokelsDamageScaling() {}

	public static float scale(Entity caster, String namespace, String path, float damage) {
		if (!(caster instanceof LivingEntity living) || living.level().isClientSide()) return damage;
		return hasType(living, namespace, path) && MonsterScaler.isBoss(living)
				? BossHardcodedDamageScaling.scaleFixed(living, damage) : damage;
	}

	public static void scaleKinoraArrow(Entity caster, Entity projectile) {
		scaleArrow(projectile, "minecraft", "arrow",
				scale(caster, "mokels_boss_mantyd", "boss_mantyd", 1.0F));
	}

	public static void scaleSaphyraArrow(Entity caster, Entity projectile, boolean falling) {
		scaleArrow(projectile, WITCH, falling ? "witch_boss_projectilefall" : "witch_boss_projectile",
				scale(caster, WITCH, "witchboss", 1.0F));
	}

	public static void rememberMoonbeamCaster(Entity caster, Entity moonbeam) {
		if (moonbeam == null || !hasType(moonbeam, WITCH, "moonbeam")) return;
		float scale = scale(caster, WITCH, "witchboss", 1.0F);
		// 只记录这一发月束的倍率，保持上游弹体无主，且跨区块卸载不会丢失来源判定。
		if (scale != 1.0F) moonbeam.getPersistentData().putFloat(MOON_SCALE, scale);
	}

	public static void scaleMoonbeamArrow(Entity moonbeam, Entity projectile) {
		if (!hasType(moonbeam, WITCH, "moonbeam") || !moonbeam.getPersistentData().contains(MOON_SCALE)) return;
		scaleArrow(projectile, WITCH, "witch_boss_projectilefall", moonbeam.getPersistentData().getFloat(MOON_SCALE));
	}

	private static void scaleArrow(Entity projectile, String namespace, String path, float scale) {
		if (scale != 1.0F && Float.isFinite(scale) && scale > 0.0F && projectile instanceof AbstractArrow arrow
				&& hasType(arrow, namespace, path) && arrow.getOwner() == null) {
			arrow.setBaseDamage(arrow.getBaseDamage() * scale);
		}
	}

	private static boolean hasType(Entity entity, String namespace, String path) {
		var type = EntityType.getKey(entity.getType());
		return namespace.equals(type.getNamespace()) && path.equals(type.getPath());
	}
}
