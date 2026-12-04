package com.summy.threat.compat;

import com.summy.threat.legendary.DragonBossPolicy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;

import java.lang.reflect.Method;

/** 冰火原生分档状态；通过实体 ID 与稳定的只读接口隔离可选模组。 */
public final class IceAndFireRoles {
	private static final ResourceLocation SEA_SERPENT = new ResourceLocation("iceandfire", "sea_serpent");
	private static final ResourceLocation DREAD_LICH = new ResourceLocation("iceandfire", "dread_lich");
	private static final ClassValue<Accessors> ACCESSORS = new ClassValue<>() {
		@Override
		protected Accessors computeValue(Class<?> type) {
			return new Accessors(find(type, "getDragonStage"), find(type, "isAncient"));
		}
	};

	public enum Role { DEFAULT, NATIVE, ORDINARY }

	private IceAndFireRoles() {
	}

	public static Role role(LivingEntity entity) {
		ResourceLocation id = EntityType.getKey(entity.getType());
		if (!"iceandfire".equals(id.getNamespace())) {
			return Role.DEFAULT;
		}
		if (entity instanceof TamableAnimal animal && isDragon(entity)) {
			if (animal.isTame() || animal.getOwnerUUID() != null) {
				return Role.NATIVE;
			}
			int stage = dragonStage(entity);
			if (stage > 0 && stage < 4) {
				return Role.ORDINARY;
			}
		}
		if (DREAD_LICH.equals(id) || SEA_SERPENT.equals(id)
				&& Boolean.FALSE.equals(read(ACCESSORS.get(entity.getClass()).ancient(), entity))) {
			return Role.ORDINARY;
		}
		return Role.DEFAULT;
	}

	public static boolean isDragon(LivingEntity entity) {
		return DragonBossPolicy.isKnownIceFireDragon(EntityType.getKey(entity.getType()).toString());
	}

	public static int dragonStage(LivingEntity entity) {
		return isDragon(entity) && read(ACCESSORS.get(entity.getClass()).dragonStage(), entity) instanceof Integer stage
				? stage : 0;
	}

	/** 普通档也沿用同物系的攻击曲线，避免较弱类群在高 TL 反而更加致命。 */
	public static boolean usesBossAttackCurve(LivingEntity entity) {
		ResourceLocation id = EntityType.getKey(entity.getType());
		return "iceandfire".equals(id.getNamespace())
				&& (SEA_SERPENT.equals(id) || DREAD_LICH.equals(id) || isDragon(entity));
	}

	public static boolean canRefresh(LivingEntity entity) {
		return !entity.level().isClientSide && entity.isAddedToWorld() && entity.isAlive() && isDragon(entity);
	}

	private record Accessors(Method dragonStage, Method ancient) {
	}

	private static Method find(Class<?> owner, String name) {
		try {
			return owner.getMethod(name);
		} catch (NoSuchMethodException ignored) {
			return null;
		}
	}

	private static Object read(Method method, LivingEntity entity) {
		if (method == null) {
			return null;
		}
		try {
			return method.invoke(entity);
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}
}
