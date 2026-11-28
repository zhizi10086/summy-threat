package com.summy.threat.mixin.extended_boss;

import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import net.minecraftforge.fml.loading.LoadingModList;
import org.slf4j.LoggerFactory;

public final class MokelsProjectileMixinGate {
	static final String MOONBEAM_CLASS = "net.mcreator.mokelswitchboss.procedures.MoonbeamOnEntityTickUpdateProcedure";
	static final String ADD_LEVEL = "Lnet/minecraft/world/level/Level;m_7967_(Lnet/minecraft/world/entity/Entity;)Z";
	static final String ADD_SERVER = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z";
	static final String SPAWN = "Lnet/minecraft/world/entity/EntityType;m_262496_(Lnet/minecraft/server/level/ServerLevel;"
			+ "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/MobSpawnType;)Lnet/minecraft/world/entity/Entity;";
	private static final String WITCH = "mokels_witch_boss";

	private MokelsProjectileMixinGate() {}

	static boolean shouldApply(String target) {
		// 字节码哈希只锁定用到匿名回调序号的过程，不要求整个模组 JAR 相同。
		String digest = switch (target) {
			case MokelsAttackMixinGate.KINORA_CLASS -> "85f2b08920e784f9229d52cc91dd80aaf5ed654a218973581764cb38f96d1c44";
			case MokelsAttackMixinGate.SAPHYRA_CLASS -> "7ed3a0067b91e734c6dce305f0819488376044f13bb20cb23c9e9669004f67ca";
			case MOONBEAM_CLASS -> "9fb90f9a4f3fc547444e80651ac44f3296c004e39ecbd532c7b25ecf80e45747";
			default -> null;
		};
		if (digest == null) return false;
		String id = target.equals(MokelsAttackMixinGate.KINORA_CLASS) ? "mokels_boss_mantyd" : WITCH;
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById(id);
		if (file == null || file.getMods().stream().noneMatch(mod -> id.equals(mod.getModId())
				&& "1.0.0".equals(mod.getVersion().toString()))) return false;
		try (var input = Files.newInputStream(file.getFile().findResource(target.replace('.', '/') + ".class"))) {
			return digest.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readAllBytes())));
		} catch (IOException | NoSuchAlgorithmException | IllegalArgumentException error) {
			LoggerFactory.getLogger("summy_threat/extended_boss").info("{} 的弹体保留原生：{}", target, error.toString());
			return false;
		}
	}
}
