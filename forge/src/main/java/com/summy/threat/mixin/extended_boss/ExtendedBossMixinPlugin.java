package com.summy.threat.mixin.extended_boss;

import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.forgespi.locating.IModFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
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

/** 可选 Boss 只有在原生伤害结构已核实时才接入。 */
public final class ExtendedBossMixinPlugin implements IMixinConfigPlugin {
	private static final Logger LOGGER = LoggerFactory.getLogger("summy_threat/extended_boss");
	private static final String ROOT = "com/eeeab/eeeabsmobs/sever/";
	private static final String EEEAB_MOB = ROOT + "entity/EEEABMobEntity";
	static final String GUARDIAN_CLASS = "com.eeeab.eeeabsmobs.sever.entity.guling.EntityNamelessGuardian";
	static final String AWFUL_GUN = "net.mcreator.stalwartdungeons.entity.AwfulGunEntity";
	private static final String GUARDIAN_OWNER = ROOT + "entity/guling/EntityNamelessGuardian";
	private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
	private static final String SET_HEALTH = "m_21153_";
	private static final String SET_HEALTH_DESC = "(F)V";
	private static final String GET_MAX_HEALTH = "m_21233_";
	static final String LEECH_MAX_HEALTH = "L" + GUARDIAN_OWNER + ";" + GET_MAX_HEALTH + "()F";
	static final String LEECH_METHOD = "guardianHurtTarget(Lnet/minecraft/world/damagesource/DamageSource;L"
			+ GUARDIAN_OWNER + ";L" + LIVING + ";FFFZZZ)Z";
	private static final String CAP = ROOT + "config/EMConfigHandler$DamageCapConfig";
	static final String CAP_METHOD = "getNewHealthByCap(FL" + CAP + ";)F";
	private static final String CONFIG_VALUE = "net/minecraftforge/common/ForgeConfigSpec$DoubleValue";

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
		if ("GauntletLaserMixin".equals(mixin)) return BomdLaserMixinGate.shouldApply(targetClassName);
		if (mixin.equals("KinoraProjectileMixin") || mixin.equals("SaphyraProjectileMixin")
				|| mixin.equals("SaphyraMoonbeamMixin")) return MokelsProjectileMixinGate.shouldApply(targetClassName);
		if (MokelsAttackMixinGate.isTarget(targetClassName)) return MokelsAttackMixinGate.shouldApply(targetClassName);
		var mods = LoadingModList.get();
		if ("AwfulGhastProjectileMixin".equals(mixin)) {
			var stalwart = mods == null ? null : mods.getModFileById("stalwart_dungeons");
			return AWFUL_GUN.equals(targetClassName) && stalwart != null && stalwart.getMods().stream().anyMatch(
					mod -> "stalwart_dungeons".equals(mod.getModId()) && "1.2.8".equals(mod.getVersion().toString()));
		}
		var file = mods == null ? null : mods.getModFileById("eeeabsmobs");
		if (file == null) return false;
		String owner = targetClassName.replace('.', '/');
		boolean matches;
		try {
			matches = switch (mixin) {
				case "NamelessGuardianCap" -> owner.equals(EEEAB_MOB) && capStructure(readClass(file.getFile(), owner));
				case "NamelessGuardianRestoreMixin" -> owner.equals(LIVING) && restoreStructure(file.getFile());
				case "NamelessGuardianLeechMixin" -> owner.equals(GUARDIAN_OWNER) && leechStructure(readClass(file.getFile(), owner));
				default -> false;
			};
		} catch (IOException | IllegalArgumentException error) {
			LOGGER.info("无名守卫者桥接 {}：无法读取目标结构，保留原生（{}）", mixin, error.toString());
			return false;
		}
		LOGGER.info("无名守卫者桥接 {}：{}", mixin, matches ? "已启用" : "目标不匹配，保留原生");
		return matches;
	}

	static ClassNode readClass(IModFile file, String owner) throws IOException {
		var node = new ClassNode();
		try (var input = Files.newInputStream(file.findResource(owner + ".class"))) {
			new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		}
		return node;
	}

	private static boolean restoreStructure(IModFile file) throws IOException {
		// 守卫者沿继承链使用 EEEAB 的战斗 setter；若上游改写了这条路径，就交还原生读档。
		for (String owner = GUARDIAN_OWNER; owner.startsWith(ROOT); ) {
			var node = readClass(file, owner);
			var setters = node.methods.stream().filter(m -> m.name.equals(SET_HEALTH) && m.desc.equals(SET_HEALTH_DESC)).toList();
			if (owner.equals(EEEAB_MOB)) {
				if (setters.size() != 1) return false;
				boolean usesCap = false;
				boolean writesHealth = false;
				for (var instruction : setters.get(0).instructions) {
					usesCap |= invokes(instruction, Opcodes.INVOKEVIRTUAL, EEEAB_MOB, "getNewHealthByCap", "(FL" + CAP + ";)F");
					writesHealth |= invokes(instruction, Opcodes.INVOKESPECIAL, node.superName, SET_HEALTH, SET_HEALTH_DESC);
				}
				return usesCap && writesHealth;
			}
			if (!setters.isEmpty()) return false;
			owner = node.superName;
		}
		return false;
	}

	static boolean leechStructure(ClassNode node) {
		var methods = node.methods.stream().filter(m -> (m.name + m.desc).equals(LEECH_METHOD)).toList();
		if (methods.size() != 1) return false;
		int healthReads = 0;
		int leechTerms = 0;
		for (var instruction : methods.get(0).instructions) {
			if (invokes(instruction, Opcodes.INVOKEVIRTUAL, GUARDIAN_OWNER, GET_MAX_HEALTH, "()F")) healthReads++;
			if (!(instruction instanceof VarInsnNode receiver) || receiver.getOpcode() != Opcodes.ALOAD || receiver.var != 2) continue;
			var getter = next(instruction);
			var coefficient = next(getter);
			var product = next(coefficient);
			if (invokes(getter, Opcodes.INVOKEVIRTUAL, GUARDIAN_OWNER, GET_MAX_HEALTH, "()F")
					&& coefficient instanceof LdcInsnNode constant && Float.valueOf(0.015F).equals(constant.cst)
					&& product != null && product.getOpcode() == Opcodes.FMUL) leechTerms++;
		}
		return healthReads == 1 && leechTerms == 1;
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
