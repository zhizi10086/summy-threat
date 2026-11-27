package com.summy.threat.mixin.goety;

import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 按 Goety 入伤改版分流，并核对原生限伤参数实际进入的调用。 */
public final class GoetyMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/goety");
	private static final String ENTITY_ROOT = "com.Polarice3.Goety.common.entities.";
	private static final String MOD_ID = "goety";
	private static final DefaultArtifactVersion SHARED_INTAKE_SINCE = new DefaultArtifactVersion("2.5.60.0");
	static final String CONFIG = "com/Polarice3/Goety/config/AttributesConfig";
	static final String CONFIG_VALUE = "net/minecraftforge/common/ForgeConfigSpec$ConfigValue";
	private static final String MOB_UTIL = "com/Polarice3/Goety/utils/MobUtil";
	private static final String BOSS_HURT_DESC = "(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FF)V";
	static final String BOSS_HURT = "L" + MOB_UTIL + ";bossHurt" + BOSS_HURT_DESC;
	private static final String ACTUALLY_HURT_NAME = "m_6475_";
	private static final String ACTUALLY_HURT_DESC = "(Lnet/minecraft/world/damagesource/DamageSource;F)V";
	static final String ACTUALLY_HURT = ACTUALLY_HURT_NAME + ACTUALLY_HURT_DESC;

	private record Hook(String target, String field) {}
	private static final Map<String, Hook> HOOKS = Map.of(
			"ApostleCap", new Hook(ENTITY_ROOT + "boss.Apostle", "ApostleDamageCap"),
			"VizierCap", new Hook(ENTITY_ROOT + "boss.Vizier", "VizierDamageCap"),
			"RedstoneMonstrosityCap", new Hook(ENTITY_ROOT + "hostile.illagers.HostileRedstoneMonstrosity", "RedstoneMonstrosityDamageCap"),
			"EnderKeeperCap", new Hook(ENTITY_ROOT + "boss.EnderKeeper", "EnderKeeperDamageCap"));

	private static AbstractInsnNode next(AbstractInsnNode node) {
		for (node = node == null ? null : node.getNext(); node != null && node.getOpcode() < 0;
				node = node.getNext()) {}
		return node;
	}

	private static boolean invoke(AbstractInsnNode node, int opcode, String owner, String name, String desc) {
		return node instanceof MethodInsnNode method && method.getOpcode() == opcode && method.owner.equals(owner)
				&& method.name.equals(name) && method.desc.equals(desc);
	}

	private static boolean capCall(AbstractInsnNode node, boolean shared) {
		return shared ? invoke(node, Opcodes.INVOKESTATIC, MOB_UTIL, "bossHurt", BOSS_HURT_DESC)
				: invoke(node, Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(FF)F");
	}

	static boolean matches(ClassNode node, String key, boolean shared) {
		var methods = node.methods.stream().filter(method ->
				method.name.equals(ACTUALLY_HURT_NAME) && method.desc.equals(ACTUALLY_HURT_DESC)).toList();
		if (methods.size() != 1) return false;
		int fields = 0;
		int valid = 0;
		int calls = 0;
		for (var insn : methods.get(0).instructions) {
			if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
					&& field.owner.equals(CONFIG) && field.name.equals(key) && field.desc.equals("L" + CONFIG_VALUE + ";")) {
				fields++;
				var get = next(insn);
				var cast = next(get);
				var floatValue = next(cast);
				if (invoke(get, Opcodes.INVOKEVIRTUAL, CONFIG_VALUE, "get", "()Ljava/lang/Object;")
						&& cast instanceof TypeInsnNode type && type.getOpcode() == Opcodes.CHECKCAST
						&& type.desc.equals("java/lang/Double")
						&& invoke(floatValue, Opcodes.INVOKEVIRTUAL, "java/lang/Double", "floatValue", "()F")
						&& capCall(next(floatValue), shared)) valid++;
			}
			// 新入口匹配整段方法；旧入口从配置字段开始切片。
			if ((shared || fields > 0) && capCall(insn, shared)) calls++;
		}
		return fields == 1 && valid == 1 && calls == 1;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		boolean shared = mixin.equals("SharedBossCap");
		var hook = shared ? HOOKS.values().stream().filter(h -> h.target().equals(targetClassName)).findFirst().orElse(null)
				: HOOKS.get(mixin);
		if (hook == null || !targetClassName.equals(hook.target())) return false;
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById(MOD_ID);
		if (file == null) return false;
		var info = file.getMods().stream().filter(mod -> MOD_ID.equals(mod.getModId())).findFirst().orElse(null);
		if (info == null || (info.getVersion().compareTo(SHARED_INTAKE_SINCE) >= 0) != shared) return false;
		ClassNode target = new ClassNode();
		try (var stream = Files.newInputStream(file.getFile().findResource(targetClassName.replace('.', '/') + ".class"))) {
			new ClassReader(stream).accept(target, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.info("Goety 限伤桥接：{}，无法读取结构，保留原生（{}）", targetClassName, e.toString());
			return false;
		}
		boolean apply = matches(target, hook.field(), shared);
		LOGGER.info("Goety 限伤桥接：{}，版本={}，入口={}，{}", targetClassName, info.getVersion(),
				shared ? "bossHurt" : "Math.min",
				apply ? "结构已匹配，启用限伤" : "结构未匹配，保留原生");
		return apply;
	}

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() { return null; }

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() { return List.of(); }

	@Override
	public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
