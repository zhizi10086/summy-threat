package com.summy.threat.mixin.extended_boss;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 已核实的扣血结构才接入。陌生版本与未安装时使用原生路径。 */
public final class ExtendedBossMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/extended_boss");
	private static final String ROOT = "com/eeeab/eeeabsmobs/sever/";
	private static final String CAP = ROOT + "config/EMConfigHandler$DamageCapConfig";
	static final String CAP_METHOD = "getNewHealthByCap(FL" + CAP + ";)F";
	private static final String CONFIG_VALUE = "net/minecraftforge/common/ForgeConfigSpec$DoubleValue";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("eeeabsmobs");
		if (file == null) return false;
		var node = new ClassNode();
		try (var input = Files.newInputStream(file.getFile().findResource(targetClassName.replace('.', '/') + ".class"))) {
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		} catch (IOException | IllegalArgumentException error) {
			LOGGER.info("无名守卫者限伤桥接：无法读取目标结构，保留原生（{}）", error.toString());
			return false;
		}
		boolean matches = capStructure(node);
		LOGGER.info("无名守卫者限伤桥接：{}", matches ? "已启用" : "目标不匹配，保留原生");
		return matches;
	}

	static boolean capStructure(ClassNode node) {
		var methods = node.methods.stream().filter(m -> (m.name + m.desc).equals(CAP_METHOD)).toList();
		if (methods.size() != 1) return false;
		int capFields = 0, conversions = 0, limits = 0;
		int conversionLocal = -1;
		for (var n : methods.get(0).instructions) {
			if (n instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETFIELD && field.owner.equals(CAP)
					&& field.name.equals("damageCap") && field.desc.equals("L" + CONFIG_VALUE + ";")) {
				capFields++;
				var get = next(n);
				var cast = next(get);
				var convert = next(cast);
				var store = next(convert);
				if (invokes(get, Opcodes.INVOKEVIRTUAL, CONFIG_VALUE, "get", "()Ljava/lang/Object;")
						&& cast instanceof TypeInsnNode t && t.getOpcode() == Opcodes.CHECKCAST && t.desc.equals("java/lang/Double")
						&& invokes(convert, Opcodes.INVOKEVIRTUAL, "java/lang/Double", "floatValue", "()F")
						&& store instanceof VarInsnNode v && v.getOpcode() == Opcodes.FSTORE) conversionLocal = v.var;
			}
			if (invokes(n, Opcodes.INVOKEVIRTUAL, "java/lang/Double", "floatValue", "()F")) conversions++;
			if (invokes(next(n), Opcodes.INVOKESTATIC, "java/lang/Math", "min", "(FF)F")
					&& n instanceof VarInsnNode v && v.getOpcode() == Opcodes.FLOAD && v.var == conversionLocal) limits++;
		}
		return capFields == 1 && conversions == 1 && limits == 2;
	}

	private static AbstractInsnNode next(AbstractInsnNode node) {
		for (var following = node == null ? null : node.getNext(); following != null; following = following.getNext()) {
			if (following.getOpcode() >= 0) return following;
		}
		return null;
	}

	private static boolean invokes(AbstractInsnNode node, int opcode, String owner, String name, String desc) {
		return node instanceof MethodInsnNode m && m.getOpcode() == opcode && m.owner.equals(owner)
				&& m.name.equals(name) && m.desc.equals(desc);
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
