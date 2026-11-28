package com.summy.threat.compat.aetherbomd;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;

import java.util.function.BooleanSupplier;

/** 只识别已核实的固定伤害；基于攻击属性的招式和状态效果沿用原生结算。 */
public final class AetherBomdDamageScaling {

	private static final ResourceLocation PLANT = ResourceLocation.fromNamespaceAndPath("ancient_aether", "mutated_aechor_plant");
	private static final ResourceLocation NEEDLE = ResourceLocation.fromNamespaceAndPath("ancient_aether", "mutated_aechor_needle");
	private static final ResourceLocation BOMB = ResourceLocation.fromNamespaceAndPath("ancient_aether", "spore_bomb");
	private static final ResourceLocation GAUNTLET = ResourceLocation.fromNamespaceAndPath("bosses_of_mass_destruction", "gauntlet");
	private static final ResourceLocation OBSIDILITH = ResourceLocation.fromNamespaceAndPath("bosses_of_mass_destruction", "obsidilith");
	private static final ThreadLocal<LaserHit> LASER_HIT = new ThreadLocal<>();

	private AetherBomdDamageScaling() {}

	public static boolean isFixedAttack(LivingEntity owner, DamageSource source) {
		ResourceLocation ownerId = EntityType.getKey(owner.getType());
		Entity direct = source.getDirectEntity();
		if (PLANT.equals(ownerId) && source.is(DamageTypes.ARROW)
				&& direct instanceof AbstractArrow projectile && projectile.getOwner() == owner) {
			ResourceLocation projectileId = EntityType.getKey(projectile.getType());
			return NEEDLE.equals(projectileId) || BOMB.equals(projectileId);
		}
		// 这三个爆炸分支由原生 Boss 直接引爆。只缩放命中输入，不改变范围、地形或击退。
		return (GAUNTLET.equals(ownerId) || OBSIDILITH.equals(ownerId)) && direct == owner
				&& source.getEntity() == owner && source.is(DamageTypes.PLAYER_EXPLOSION);
	}

	public static boolean withGauntletLaser(Mob owner, Entity target, BooleanSupplier hit) {
		float attack = (float) owner.getAttributeValue(Attributes.ATTACK_DAMAGE);
		var previous = LASER_HIT.get();
		LASER_HIT.set(new LaserHit(owner, target, attack - attack * 0.75F));
		try {
			return hit.getAsBoolean();
		} finally {
			if (previous == null) LASER_HIT.remove();
			else LASER_HIT.set(previous);
		}
	}

	public static float scaleLaserHit(LivingEntity victim, DamageSource source, float amount) {
		var laser = LASER_HIT.get();
		if (laser == null || victim != laser.target() || source.getDirectEntity() != laser.owner()
				|| source.getEntity() != laser.owner() || !source.is(DamageTypes.MOB_ATTACK)) {
			return amount;
		}
		// 只扣原生激光相对于近战少掉的 1/4 攻击属性，保留附魔附伤。
		return Math.max(0.0F, amount - laser.attributeReduction());
	}

	private record LaserHit(Mob owner, Entity target, float attributeReduction) {}
}
