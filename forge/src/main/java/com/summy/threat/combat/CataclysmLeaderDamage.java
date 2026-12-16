package com.summy.threat.combat;

import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** 在原版难度、盾与受伤帧判定前调整已核实的灾变技能段。 */
public final class CataclysmLeaderDamage {
	private CataclysmLeaderDamage() {
	}

	static float scaleNativeHit(LivingEntity owner, DamageSource source, float amount) {
		Entity direct = source.getDirectEntity();
		if (direct == null) {
			return amount;
		}
		ResourceLocation directId = EntityType.getKey(direct.getType());
		if (!directId.getNamespace().equals("cataclysm")) {
			return amount;
		}
		ResourceLocation ownerId = EntityType.getKey(owner.getType());
		if (!ownerId.getNamespace().equals("cataclysm")) {
			return amount;
		}
		String type = source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse("");
		if (MonsterScaler.kindOf(owner) == MonsterScaler.Kind.BOSS) {
			return isBossFixedHit(directId.getPath(), type)
					? BossHardcodedDamageScaling.scaleFixed(owner, amount) : amount;
		}
		double progress = MonsterScaler.cataclysmAttackProgress(owner);
		double anchor = CataclysmLeaderRules.hitAnchor(ownerId.toString(), directId.toString(), type);
		if (anchor != 1 && noMercyLeader(owner)) return BossHardcodedDamageScaling.scaleFixed(owner, amount);
		return (float) (amount * CataclysmLeaderRules.multiplier(anchor, progress));
	}

	/** 仅登记出伤来自攻击实体的已核实路径，保留本体属性段和状态跳伤。 */
	static boolean isBossFixedHit(String direct, String type) {
		return switch (direct) {
			case "death_laser_beam", "mini_abyss_blast", "abyss_blast", "portal_abyss_blast" -> type.equals("cataclysm:deathlaser");
			case "laser_beam" -> type.equals("cataclysm:laser");
			case "void_rune", "void_howitzer", "storm_serpent" -> type.equals("minecraft:indirect_magic")
					|| direct.equals("void_howitzer") && isExplosion(type);
			case "ender_guardian_bullet", "flare_bomb", "ignis_fireball", "ignis_abyss_fireball",
					"wither_missile", "wither_homing_missile", "wither_howitzer", "water_spear", "flame_jet" ->
					type.equals("minecraft:mob_projectile") || isExplosion(type);
			case "lightning_storm", "lightning_spear", "lightning_area_effect" -> type.equals("cataclysm:lightning");
			case "flame_strike" -> type.equals("cataclysm:flame_strike");
			case "phantom_halberd" -> type.equals("cataclysm:maledictio_magicae");
			case "cursed_sandstorm" -> type.equals("cataclysm:maledictio_sagitta");
			case "scylla_ceraunus" -> type.equals("cataclysm:storm_bringer");
			default -> false;
		};
	}

	private static boolean isExplosion(String type) {
		return type.equals("minecraft:explosion") || type.equals("minecraft:player_explosion");
	}

	private static boolean noMercyLeader(LivingEntity owner) {
		return MonsterScaler.isCataclysmLeaderType(owner) && !MonsterScaler.isSpawnerSource(owner)
				&& com.summy.threat.scaling.ScalingState.noMercy(owner.getPersistentData().getInt(MonsterScaler.TAG_TL));
	}

	/** 两个原生抓取入口与后续属性重击共用伤害类型，调用点单独处理。 */
	public static float scaleGrab(LivingEntity owner, float amount) {
		if (noMercyLeader(owner)) return BossHardcodedDamageScaling.scaleFixed(owner, amount);
		return (float) (amount * CataclysmLeaderRules.multiplier(1.20D,
				MonsterScaler.cataclysmAttackProgress(owner)));
	}
}
