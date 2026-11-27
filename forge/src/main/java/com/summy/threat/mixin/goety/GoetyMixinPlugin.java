package com.summy.threat.mixin.goety;

import net.minecraftforge.fml.loading.LoadingModList;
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

/** 仅对具备原生配置 → 浮点转换 → 唯一限伤调用的目标启用桥接。 */
public final class GoetyMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/goety");
	private static final String ENTITY_ROOT = "com.Polarice3.Goety.common.entities.";
	static final String CONFIG = "com/Polarice3/Goety/config/AttributesConfig";
	static final String CONFIG_VALUE = "net/minecraftforge/common/ForgeConfigSpec$ConfigValue";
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

	static boolean matches(ClassNode node, String key) {
		var methods = node.methods.stream().filter(method ->
				method.name.equals(ACTUALLY_HURT_NAME) && method.desc.equals(ACTUALLY_HURT_DESC)).toList();
		if (methods.size() != 1) return false;
		int fields = 0;
		int valid = 0;
		int minsAfterField = 0;
		for (var insn : methods.get(0).instructions) {
			if (insn instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC
					&& field.owner.equals(CONFIG) && field.name.equals(key) && field.desc.equals("L" + CONFIG_VALUE + ";")) {
				fields++;
				var get = next(insn);
				var cast = next(get);
				var floatValue = next(cast);
				var min = next(floatValue);
				if (invoke(get, Opcodes.INVOKEVIRTUAL, CONFIG_VALUE, "get", "()Ljava/lang/Object;")
						&& cast instanceof TypeInsnNode type && type.getOpcode() == Opcodes.CHECKCAST
						&& type.desc.equals("java/lang/Double")
						&& invoke(floatValue, Opcodes.INVOKEVIRTUAL, "java/lang/Double", "floatValue", "()F")
						&& invoke(min, Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(FF)F")) valid++;
			}
			if (fields > 0 && invoke(insn, Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(FF)F")) minsAfterField++;
		}
		return fields == 1 && valid == 1 && minsAfterField == 1;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var hook = HOOKS.get(mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1));
		if (hook == null || !targetClassName.equals(hook.target())) return false;
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("goety");
		if (file == null) return false;
		ClassNode target = new ClassNode();
		try (var stream = Files.newInputStream(file.getFile().findResource(targetClassName.replace('.', '/') + ".class"))) {
			new ClassReader(stream).accept(target, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		} catch (IOException | IllegalArgumentException e) {
			LOGGER.info("Goety 限伤桥接：{}，无法读取结构，保留原生（{}）", targetClassName, e.toString());
			return false;
		}
		boolean apply = matches(target, hook.field());
		LOGGER.info("Goety 限伤桥接：{}，{}", targetClassName,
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
