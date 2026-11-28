package com.summy.threat.combat;

import com.summy.threat.compat.aetherbomd.AetherBomdDamageScaling;
import com.summy.threat.compat.stalwart.AwfulGhastDamageScaling;
import com.summy.threat.equipment.ThreatHitContext;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.projectile.WitherSkull;

/** 在难度、盾牌和受伤冷却之前处理已查明的原生固定攻击，保留原 DamageSource。 */
public final class BossHardcodedDamageScaling {
	private static final ResourceLocation CORNELIA = ResourceLocation.fromNamespaceAndPath("aquamirae", "captain_cornelia");
	private static final ResourceLocation MAZE_ROSE = ResourceLocation.fromNamespaceAndPath("aquamirae", "maze_rose");
	private static final ResourceLocation POISONED_CHAKRA = ResourceLocation.fromNamespaceAndPath("aquamirae", "poisoned_chakra");
	private static final ResourceLocation DREAD_LICH = ResourceLocation.fromNamespaceAndPath("iceandfire", "dread_lich");
	private static final ResourceLocation DREAD_LICH_SKULL = ResourceLocation.fromNamespaceAndPath("iceandfire", "dread_lich_skull");

	private BossHardcodedDamageScaling() {
	}

	public static float scaleNativeHit(LivingEntity victim, DamageSource source, float amount) {
		if (victim.level().isClientSide() || amount <= 0.0F
				|| ThreatHitContext.current(victim, source) != null) {
			return amount;
		}
		LivingEntity owner = causingOwner(source);
		if (owner == null) {
			return AwfulGhastDamageScaling.scaleBlast(victim, source, amount);
		}
		if (victim == owner) {
			return amount;
		}
		amount = AetherBomdDamageScaling.scaleLaserHit(victim, source, amount);
		if (isHardcodedAttack(owner, source)) {
			return scaleFixed(owner, amount);
		}
		return CataclysmLeaderDamage.scaleNativeHit(owner, source, amount);
	}

	/** 与普通攻击属性读取同一个生成倍率。供必须在原生调用点拆分的攻击使用。 */
	public static float scaleFixed(LivingEntity owner, float amount) {
		return (float) (amount * MonsterScaler.hardcodedAttackMultiplier(owner));
	}

	static LivingEntity causingOwner(DamageSource source) {
		if (source.getEntity() instanceof LivingEntity living) {
			return living;
		}
		if (source.getDirectEntity() instanceof Projectile projectile
				&& projectile.getOwner() instanceof LivingEntity living) {
			return living;
		}
		return null;
	}

	private static boolean isHardcodedAttack(LivingEntity owner, DamageSource source) {
		Entity direct = source.getDirectEntity();
		boolean explosion = source.is(DamageTypes.EXPLOSION) || source.is(DamageTypes.PLAYER_EXPLOSION);
		if (owner instanceof EnderDragon) {
			return source.is(DamageTypes.MOB_ATTACK)
					|| direct instanceof AreaEffectCloud cloud && cloud.getOwner() == owner
					&& source.is(DamageTypes.INDIRECT_MAGIC);
		}
		if (owner instanceof WitherBoss) {
			return source.is(DamageTypes.WITHER_SKULL)
					|| explosion && (direct instanceof WitherBoss || direct instanceof WitherSkull);
		}
		if (owner instanceof Guardian) {
			return direct == owner && (source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.THORNS));
		}
		if (owner instanceof Warden) {
			return direct == owner && source.is(DamageTypes.SONIC_BOOM);
		}
		if (owner instanceof Creeper) {
			return direct == owner && explosion;
		}
		if (owner instanceof AbstractSkeleton || owner instanceof Pillager || owner instanceof Piglin) {
			return source.is(DamageTypes.ARROW) && direct instanceof AbstractArrow
					|| source.is(DamageTypes.FIREWORKS) && direct instanceof FireworkRocketEntity;
		}
		if (owner instanceof Drowned) {
			return source.is(DamageTypes.TRIDENT) && direct instanceof ThrownTrident;
		}
		if (owner instanceof Blaze) {
			return source.is(DamageTypes.FIREBALL) && direct instanceof SmallFireball;
		}
		if (owner instanceof Ghast) {
			return direct instanceof LargeFireball && (source.is(DamageTypes.FIREBALL) || explosion);
		}
		if (owner instanceof Shulker) {
			return source.is(DamageTypes.MOB_PROJECTILE) && direct instanceof ShulkerBullet;
		}
		if (owner instanceof Evoker) {
			return source.is(DamageTypes.INDIRECT_MAGIC) && direct instanceof EvokerFangs;
		}
		if (owner instanceof Witch) {
			// 瞬间伤害有药瓶/云作直接来源；持续中毒的跳伤既无药瓶也无施法者。
			return source.is(DamageTypes.INDIRECT_MAGIC)
					&& (direct instanceof ThrownPotion || direct instanceof AreaEffectCloud);
		}
		if (source.is(DamageTypes.MOB_PROJECTILE) && direct != null && CORNELIA.equals(EntityType.getKey(owner.getType()))) {
			// 只接科妮莉亚怒吼的两种原生环绕物。毒轮命中后的中毒跳伤没有这两个来源。
			ResourceLocation id = EntityType.getKey(direct.getType());
			return MAZE_ROSE.equals(id) || POISONED_CHAKRA.equals(id);
		}
		// 巫妖的普通近战和独立成长的召唤物不走此处。
		return AetherBomdDamageScaling.isFixedAttack(owner, source) || isIceAndFireBreath(owner, source)
				|| source.is(DamageTypes.ARROW) && direct instanceof Projectile projectile
				&& projectile.getOwner() == owner && DREAD_LICH.equals(EntityType.getKey(owner.getType()))
				&& DREAD_LICH_SKULL.equals(EntityType.getKey(direct.getType()));
	}

	private static boolean isIceAndFireBreath(LivingEntity owner, DamageSource source) {
		ResourceLocation id = EntityType.getKey(owner.getType());
		if (!id.getNamespace().equals("iceandfire")) {
			return false;
		}
		String damageId = switch (id.getPath()) {
			case "fire_dragon" -> "dragon_fire";
			case "ice_dragon" -> "dragon_ice";
			case "lightning_dragon" -> "dragon_lightning";
			default -> "";
		};
		return !damageId.isEmpty() && source.typeHolder().unwrapKey()
				.map(key -> key.location().equals(ResourceLocation.fromNamespaceAndPath("iceandfire", damageId))).orElse(false);
	}
}
