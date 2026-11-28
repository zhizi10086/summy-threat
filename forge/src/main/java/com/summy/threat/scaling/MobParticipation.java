package com.summy.threat.scaling;

import com.summy.threat.compat.GoetyBossIntake;
import com.summy.threat.compat.IceAndFireRoles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** 一般按完整实体 ID 划定兼容边界，仅对明确保留原设的整包使用命名空间。 */
enum MobParticipation {
	NATIVE,
	ORDINARY,
	ADVANCED;

	private static final ResourceLocation SLIDER = new ResourceLocation("aether", "slider");
	private static final ResourceLocation SUN_SPIRIT = new ResourceLocation("aether", "sun_spirit");
	private static final ResourceLocation IMMORTAL = new ResourceLocation("eeeabsmobs", "immortal");
	private static final ResourceLocation SHELTERER = new ResourceLocation("stalwart_dungeons", "shelterer");
	private static final ResourceLocation SHELTERER_WITHOUT_ARMOR =
			new ResourceLocation("stalwart_dungeons", "shelterer_without_armor");
	private static final ResourceLocation WROUGHTNAUT = new ResourceLocation("mowziesmobs", "ferrous_wroughtnaut");
	private static final ResourceLocation MOWZIE_NAGA = new ResourceLocation("mowziesmobs", "naga");
	private static final ResourceLocation APOSTLE = new ResourceLocation("goety", "apostle");
	private static final String FK_ID = "fkferrouswroughtnaut";
	private static final String FK_MIXIN = "io.zershyan.fkferrouswroughtnaut.mixin.MixinEntityWroughtnaut";
	private static final String VERIFIED_FK_SHA256 =
			"577f0e19f1f1e19724c5998f8e82d8ed3dc3f5fbeb8393577ed4d0341fec8268";

	private static final ClassValue<Boolean> VERIFIED_FK = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return verifiedFkApplied(type);
		}
	};

	static MobParticipation forEntity(LivingEntity entity) {
		ResourceLocation id = EntityType.getKey(entity.getType());
		if (APOSTLE.equals(id) && GoetyBossIntake.keepsNativeApostle(entity)) return NATIVE;
		var iceAndFire = IceAndFireRoles.role(entity);
		if (iceAndFire == IceAndFireRoles.Role.NATIVE) return NATIVE;
		if (iceAndFire == IceAndFireRoles.Role.ORDINARY) return ORDINARY;
		return forId(id, WROUGHTNAUT.equals(id) && VERIFIED_FK.get(entity.getClass()));
	}

	static boolean preservesHealthOnFirstLoad(LivingEntity entity) {
		ResourceLocation id = EntityType.getKey(entity.getType());
		return WROUGHTNAUT.equals(id) || MOWZIE_NAGA.equals(id);
	}

	static boolean usesCombatHealthSetter(LivingEntity entity) {
		return IMMORTAL.equals(EntityType.getKey(entity.getType()));
	}

	static MobParticipation forId(ResourceLocation id, boolean verifiedFkPatch) {
		// 妖怪归家全包沿用原设，包括不走普通 TL 入口的敌对单位。
		if ("youkaishomecoming".equals(id.getNamespace())
				|| SLIDER.equals(id) || SUN_SPIRIT.equals(id) || IMMORTAL.equals(id)
				// 脱甲时原包会生成另一只实体，两种形态都不接管 TL。
				|| SHELTERER.equals(id) || SHELTERER_WITHOUT_ARMOR.equals(id)
				|| WROUGHTNAUT.equals(id) && !verifiedFkPatch) {
			return NATIVE;
		}
		return MOWZIE_NAGA.equals(id) ? ORDINARY : ADVANCED;
	}

	private static boolean verifiedFkApplied(Class<?> type) {
		ModList mods = ModList.get();
		var file = mods == null ? null : mods.getModFileById(FK_ID);
		if (file == null) {
			return false;
		}
		// 同 ID 的包也可能缺失目标注入。同时验证首轮官方包指纹和实际合入的受击处理器。
		try (var input = Files.newInputStream(file.getFile().getFilePath())) {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] buffer = new byte[8192];
			for (int count; (count = input.read(buffer)) != -1;) {
				digest.update(buffer, 0, count);
			}
			if (!VERIFIED_FK_SHA256.equals(HexFormat.of().formatHex(digest.digest()))) {
				return false;
			}
			for (Class<?> current = type; current != null; current = current.getSuperclass()) {
				for (Method method : current.getDeclaredMethods()) {
					MixinMerged merged = method.getAnnotation(MixinMerged.class);
					if (merged != null && FK_MIXIN.equals(merged.mixin()) && isHurtHandler(method)) {
						return true;
					}
				}
			}
		} catch (IOException | NoSuchAlgorithmException | LinkageError | SecurityException e) {
			return false;
		}
		return false;
	}

	private static boolean isHurtHandler(Method method) {
		Class<?>[] parameters = method.getParameterTypes();
		return method.getReturnType() == void.class && parameters.length == 3
				&& parameters[0] == DamageSource.class && parameters[1] == float.class
				&& parameters[2] == CallbackInfoReturnable.class;
	}
}
