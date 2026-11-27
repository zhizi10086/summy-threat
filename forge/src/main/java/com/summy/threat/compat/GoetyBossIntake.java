package com.summy.threat.compat;

import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.Optional;

/** Goety 共用的限伤成长：只读 ST 已应用的常规生命倍率。 */
public final class GoetyBossIntake {
	private static final String REVELATION = "goety_revelation";
	private static final ClassValue<Optional<Method>> APOLLYON_FLAG = new ClassValue<>() {
		@Override
		protected Optional<Method> computeValue(Class<?> type) {
			try {
				Method method = type.getMethod("allTitlesApostle_1_20_1$isApollyon");
				return method.getReturnType() == boolean.class ? Optional.of(method) : Optional.empty();
			} catch (NoSuchMethodException | LinkageError e) {
				return Optional.empty();
			}
		}
	};

	private GoetyBossIntake() {}

	public static float cap(LivingEntity boss, float nativeCap) {
		if (boss.level().isClientSide || !ScalingState.enabled()
				|| !boss.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| boss.getPersistentData().getInt(MonsterScaler.TAG_TL) <= 0
				|| MonsterScaler.kindOf(boss) != MonsterScaler.Kind.BOSS) return nativeCap;
		float scaled = (float) (nativeCap * MonsterScaler.appliedHealthMultiplier(boss));
		return Float.isFinite(scaled) && scaled >= nativeCap ? scaled : nativeCap;
	}

	public static float apostleCap(LivingEntity boss, float nativeCap) {
		if (!ModList.get().isLoaded(REVELATION)) return cap(boss, nativeCap);
		try {
			// 启示录的读档与同步状态都用这个形态字段。未知版本或读值失败时走原生。
			var flag = APOLLYON_FLAG.get(boss.getClass());
			if (flag.isPresent() && Boolean.FALSE.equals(flag.get().invoke(boss))) return cap(boss, nativeCap);
		} catch (ReflectiveOperationException | LinkageError ignored) {
			// 共享类不等于同一个限伤入口。
		}
		return nativeCap;
	}
}
