package com.summy.threat.mixin.lost_aether;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;

/** 只接入保留两条已核实限伤分支的云鲸类。 */
public final class LostAetherMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/lost_aether");
	static final String WHALE_CLASS = "com.legacy.lost_aether.entity.AerwhaleKingEntity";
	static final String HURT = "m_6469_(Lnet/minecraft/world/damagesource/DamageSource;F)Z";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (!targetClassName.equals(WHALE_CLASS)) return false;
		var mods = LoadingModList.get();
		var file = mods == null ? null : mods.getModFileById("lost_aether_content");
		if (file == null) return false;
		try (var input = Files.newInputStream(file.getFile().findResource(WHALE_CLASS.replace('.', '/') + ".class"))) {
			var node = new ClassNode();
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			boolean matches = hasKnownDamageCaps(node);
			LOGGER.info("云鲸之王限伤接入：{}", matches ? "已启用" : "目标结构变化，保留原生");
			return matches;
		} catch (IOException | IllegalArgumentException error) {
			LOGGER.info("云鲸之王限伤接入：无法读取目标结构，保留原生（{}）", error.toString());
			return false;
		}
	}

	private static boolean hasKnownDamageCaps(ClassNode node) {
		var methods = node.methods.stream().filter(m -> (m.name + m.desc).equals(HURT)).toList();
		if (methods.size() != 1) return false;
		int normal = 0, stunned = 0;
		for (var instruction : methods.get(0).instructions) {
			if (!(instruction instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC
					|| !call.owner.equals("java/lang/Math") || !call.name.equals("min") || !call.desc.equals("(FF)F")) continue;
			var cap = previous(call);
			if (!(cap instanceof LdcInsnNode literal)) return false;
			var amount = previous(cap);
			if (Float.valueOf(5.0F).equals(literal.cst) && amount != null && amount.getOpcode() == Opcodes.FMUL) {
				normal++;
			} else if (Float.valueOf(18.0F).equals(literal.cst) && amount instanceof VarInsnNode load
					&& load.getOpcode() == Opcodes.FLOAD && load.var == 2) {
				stunned++;
			} else {
				return false;
			}
		}
		return normal == 1 && stunned == 1;
	}

	private static AbstractInsnNode previous(AbstractInsnNode node) {
		for (var prior = node.getPrevious(); prior != null; prior = prior.getPrevious()) {
			if (prior.getOpcode() >= 0) return prior;
		}
		return null;
	}

	@Override public void onLoad(String pkg) {}
	@Override public String getRefMapperConfig() { return null; }
	@Override public void acceptTargets(Set<String> mine, Set<String> others) {}
	@Override public List<String> getMixins() { return List.of(); }
	@Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
	@Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
