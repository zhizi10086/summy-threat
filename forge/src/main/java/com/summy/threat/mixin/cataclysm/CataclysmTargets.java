package com.summy.threat.mixin.cataclysm;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.objectweb.asm.Opcodes.*;

/** 逐个确认注入位置。只读灾变类结构，既不加载实体类，也不根据自报版本选择减伤分支。 */
final class CataclysmTargets {
	private static final String ENTITY = "com/github/L_Ender/cataclysm/entity/";
	private static final String ANIMATED = ENTITY + "AnimationMonster/BossMonsters/LLibrary_Boss_Monster";
	private static final String INTERNAL = ENTITY + "InternalAnimationMonster/IABossMonsters/IABoss_monster";
	private static final String APTRGANGR = ENTITY + "InternalAnimationMonster/Draugar/Aptrgangr_Entity";
	private static final String CLAWDIAN = ENTITY + "InternalAnimationMonster/AcropolisMonsters/Clawdian_Entity";
	private static final String KOBOLEDIATOR = ENTITY + "InternalAnimationMonster/Kobolediator_Entity";
	private static final String BEAM = ENTITY + "projectile/Death_Laser_Beam_Entity";
	private static final String MINECRAFT_ENTITY = "net/minecraft/world/entity/Entity";
	private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
	private static final String SOURCE = "net/minecraft/world/damagesource/DamageSource";
	private static final String HURT = "(L" + SOURCE + ";F)Z";
	private static final String SOURCE_PREDICATE = "(L" + SOURCE + ";)Z";
	private static final String TAG = "Lnet/minecraft/tags/TagKey;";
	private static final String MOD_TAG = "com/github/L_Ender/cataclysm/init/ModTag";

	enum IntakeShape {
		LINEAR, BUCKET, OLD_BUCKET, UNKNOWN;

		boolean supported() {
			return this == LINEAR || this == BUCKET;
		}
	}

	private enum HurtAnchor {
		INVULNERABLE, INVULNERABILITY_BYPASS, PARENT_HURT, CAP, MIN, REDUCED_DAMAGE, DAMAGE_TIME,
		TIMER_READ, TIMER_WRITE, RANGE_LIMIT, BUCKET_BYPASS, BUCKET_READ, BUCKET_WRITE, REGEN, UNRECOGNIZED
	}

	private static final List<HurtAnchor> LINEAR = List.of(
			HurtAnchor.INVULNERABILITY_BYPASS, HurtAnchor.PARENT_HURT, HurtAnchor.CAP, HurtAnchor.MIN,
			HurtAnchor.REDUCED_DAMAGE, HurtAnchor.TIMER_READ, HurtAnchor.TIMER_READ, HurtAnchor.DAMAGE_TIME,
			HurtAnchor.REGEN, HurtAnchor.PARENT_HURT, HurtAnchor.REDUCED_DAMAGE,
			HurtAnchor.DAMAGE_TIME, HurtAnchor.TIMER_WRITE);

	private static final List<HurtAnchor> BUCKET = List.of(
			HurtAnchor.INVULNERABLE, HurtAnchor.INVULNERABILITY_BYPASS, HurtAnchor.PARENT_HURT, HurtAnchor.CAP, HurtAnchor.MIN,
			HurtAnchor.RANGE_LIMIT, HurtAnchor.BUCKET_READ, HurtAnchor.BUCKET_BYPASS,
			HurtAnchor.BUCKET_READ, HurtAnchor.CAP, HurtAnchor.BUCKET_READ, HurtAnchor.BUCKET_WRITE,
			HurtAnchor.BUCKET_READ, HurtAnchor.BUCKET_WRITE, HurtAnchor.PARENT_HURT, HurtAnchor.REGEN, HurtAnchor.BUCKET_WRITE);

	private static final List<HurtAnchor> OLD_BUCKET = List.of(
			HurtAnchor.INVULNERABILITY_BYPASS, HurtAnchor.PARENT_HURT, HurtAnchor.CAP, HurtAnchor.MIN,
			HurtAnchor.RANGE_LIMIT, HurtAnchor.BUCKET_BYPASS, HurtAnchor.BUCKET_READ, HurtAnchor.CAP,
			HurtAnchor.BUCKET_READ, HurtAnchor.BUCKET_WRITE, HurtAnchor.BUCKET_READ, HurtAnchor.BUCKET_WRITE,
			HurtAnchor.REGEN, HurtAnchor.PARENT_HURT);

	private CataclysmTargets() {}

	static boolean isIntakeMixin(String mixin) {
		return mixin.equals("CataclysmAnimatedBossIntakeMixin") || mixin.equals("CataclysmInternalBossIntakeMixin");
	}

	static boolean matches(String mixin, ClassNode target) {
		if (target == null) return false;
		return switch (mixin) {
			case "CataclysmAnimatedBossIntakeMixin" -> ANIMATED.equals(target.name) && intakeShape(target).supported();
			case "CataclysmInternalBossIntakeMixin" -> INTERNAL.equals(target.name) && intakeShape(target).supported();
			case "AptrgangrGrabMixin" -> APTRGANGR.equals(target.name) && matchesAptrgangr(target);
			case "ClawdianGrabMixin" -> CLAWDIAN.equals(target.name) && matchesClawdian(target);
			case "KobolediatorOpeningSlashMixin" -> KOBOLEDIATOR.equals(target.name) && matchesKobolediator(target);
			case "ProwlerDeathLaserMixin" -> BEAM.equals(target.name) && matchesBeam(target);
			case "AbyssalBurnAnchoringMixin" -> matchesAbyssalBurn(target);
			default -> false;
		};
	}

	private static boolean matchesAbyssalBurn(ClassNode target) {
		var tick = instructions(target, "m_6742_", "(L" + LIVING + ";I)V");
		if (!target.name.equals("com/github/L_Ender/cataclysm/effects/EffectAbyssal_Burn")
				|| uniqueHurt(tick, 1) < 0) return false;
		return tick.stream().anyMatch(op -> call(op, INVOKESTATIC, "net/minecraftforge/event/ForgeEventFactory",
				"onChorusFruitTeleport", "(L" + LIVING + ";DDD)Lnet/minecraftforge/event/entity/EntityTeleportEvent$ChorusFruit;"));
	}

	static IntakeShape intakeShape(ClassNode target) {
		if (target == null) return IntakeShape.UNKNOWN;
		String parent = switch (target.name) {
			case ANIMATED -> ENTITY + "AnimationMonster/LLibrary_Monster";
			case INTERNAL -> ENTITY + "InternalAnimationMonster/Internal_Animation_Monster";
			default -> "";
		};
		if (!parent.equals(target.superName)) return IntakeShape.UNKNOWN;
		List<AbstractInsnNode> hurt = instructions(target, "m_6469_", HURT);
		List<HurtAnchor> anchors = new ArrayList<>();
		List<Integer> indices = new ArrayList<>();
		for (int i = 0; i < hurt.size(); i++) {
			HurtAnchor anchor = hurtAnchor(hurt, i, target.name, parent);
			if (anchor != null) {
				anchors.add(anchor);
				indices.add(i);
			}
		}
		if (anchors.equals(LINEAR) && hasField(target, "reducedDamageTicks", "I")
				&& jumpsTo(hurt, indices.get(4) + 1, IFEQ, indices.get(8) - 2)) {
			return IntakeShape.LINEAR;
		}
		if (anchors.equals(BUCKET) && hasField(target, "damageBucket", "F")
				&& jumpsTo(hurt, indices.get(7) + 1, IFNE, indices.get(14) - 3)) {
			return IntakeShape.BUCKET;
		}
		if (anchors.equals(OLD_BUCKET) && hasField(target, "damageBucket", "F")
				&& jumpsTo(hurt, indices.get(5) + 1, IFNE, indices.get(12) - 2)) {
			return IntakeShape.OLD_BUCKET;
		}
		return IntakeShape.UNKNOWN;
	}

	private static HurtAnchor hurtAnchor(List<AbstractInsnNode> hurt, int i, String owner, String parent) {
		var insn = hurt.get(i);
		if (call(insn, INVOKEVIRTUAL, SOURCE, "m_269533_", "(" + TAG + ")Z")) {
			if (i >= 2 && variable(hurt.get(i - 2), ALOAD, 1) && hurt.get(i - 1) instanceof FieldInsnNode field
					&& field.getOpcode() == GETSTATIC && TAG.equals(field.desc)) {
				if (field.owner.equals("net/minecraft/tags/DamageTypeTags") && field.name.equals("f_268738_")
						&& jumpsTo(hurt, i + 1, IFEQ, i + 7) && hurt.get(i + 6).getOpcode() == IRETURN) {
					return HurtAnchor.INVULNERABILITY_BYPASS;
				}
				if (field.owner.equals(MOD_TAG) && field.name.equals("BYPASSES_HURT_TIME")) return HurtAnchor.BUCKET_BYPASS;
				if (field.owner.equals(MOD_TAG) && field.name.equals("BLOCK_SELF_REGEN")) return HurtAnchor.REGEN;
			}
			return HurtAnchor.UNRECOGNIZED;
		}
		if (call(insn, INVOKESPECIAL, parent, "m_6469_", HURT)) {
			return i >= 3 && variable(hurt.get(i - 3), ALOAD, 0) && variable(hurt.get(i - 2), ALOAD, 1)
					&& variable(hurt.get(i - 1), FLOAD, 2) ? HurtAnchor.PARENT_HURT : HurtAnchor.UNRECOGNIZED;
		}
		if (call(insn, INVOKEVIRTUAL, owner, "m_6673_", SOURCE_PREDICATE)) return HurtAnchor.INVULNERABLE;
		if (call(insn, INVOKEVIRTUAL, owner, "DamageCap", "()F")) return HurtAnchor.CAP;
		if (call(insn, INVOKEVIRTUAL, owner, "ReducedDamage", SOURCE_PREDICATE)) return HurtAnchor.REDUCED_DAMAGE;
		if (call(insn, INVOKEVIRTUAL, owner, "DamageTime", "()I")) return HurtAnchor.DAMAGE_TIME;
		if (call(insn, INVOKEVIRTUAL, owner, "RangeLimit", "()D")) return HurtAnchor.RANGE_LIMIT;
		if (call(insn, INVOKESTATIC, "java/lang/Math", "min", "(FF)F")) {
			return i >= 2 && i + 1 < hurt.size() && call(hurt.get(i - 2), INVOKEVIRTUAL, owner, "DamageCap", "()F")
					&& variable(hurt.get(i - 1), FLOAD, 2) && variable(hurt.get(i + 1), FSTORE, 2)
					? HurtAnchor.MIN : HurtAnchor.UNRECOGNIZED;
		}
		if (insn instanceof FieldInsnNode field && owner.equals(field.owner)) {
			if (field.name.equals("reducedDamageTicks") && field.desc.equals("I")) {
				return field.getOpcode() == GETFIELD ? HurtAnchor.TIMER_READ : HurtAnchor.TIMER_WRITE;
			}
			if (field.name.equals("damageBucket") && field.desc.equals("F")) {
				return field.getOpcode() == GETFIELD ? HurtAnchor.BUCKET_READ : HurtAnchor.BUCKET_WRITE;
			}
		}
		return null;
	}

	private static boolean matchesAptrgangr(ClassNode target) {
		var grab = instructions(target, "ChargeGrab", "(DDDFIZ)V");
		int hit = uniqueHurt(grab, 1);
		// 唯一浮点参数必须直接进入抓取 hurt，并且该参数在方法中没有第二个用途。
		return hit > 0 && variable(grab.get(hit - 1), FLOAD, 7)
				&& grab.stream().filter(op -> variable(op, FLOAD, 7) || variable(op, FSTORE, 7)).count() == 1
				&& hasRideAfter(grab, hit);
	}

	private static boolean matchesClawdian(ClassNode target) {
		var grab = instructions(target, "HoldAttack", "(FFFFI)V");
		int hit = uniqueHurt(grab, 2);
		// 固定值既要是注入目标方法里唯一的 1.0F，也要直接进入上马分支的 hurt。
		return hit > 0 && isOneFloat(grab.get(hit - 1)) && grab.stream().filter(CataclysmTargets::isOneFloat).count() == 1
				&& hasRideAfter(grab, hit);
	}

	private static int uniqueHurt(List<AbstractInsnNode> method, int expectedCount) {
		int first = -1;
		int count = 0;
		for (int i = 0; i < method.size(); i++) {
			if (call(method.get(i), INVOKEVIRTUAL, LIVING, "m_6469_", HURT)) {
				if (count++ == 0) first = i;
			}
		}
		return count == expectedCount ? first : -1;
	}

	private static boolean hasRideAfter(List<AbstractInsnNode> method, int hit) {
		return method.subList(hit + 1, method.size()).stream().anyMatch(
				op -> call(op, INVOKEVIRTUAL, LIVING, "m_7998_", "(L" + MINECRAFT_ENTITY + ";Z)Z"));
	}

	private static boolean matchesKobolediator(ClassNode target) {
		var ai = instructions(target, "m_8107_", "()V");
		int firstTick = -1;
		int secondTick = -1;
		for (int i = 1; i < ai.size() - 1; i++) {
			if (isInt(ai.get(i), 18)) {
				if (firstTick >= 0) return false;
				firstTick = i;
			}
			if (isInt(ai.get(i), 36)) {
				if (secondTick >= 0) return false;
				secondTick = i;
			}
		}
		return firstTick > 0 && secondTick > firstTick && isAttackTick(ai, firstTick) && isAttackTick(ai, secondTick)
				&& ai.subList(firstTick, secondTick).stream()
				.filter(op -> call(op, INVOKEVIRTUAL, target.name, "AreaAttack", "(FFFFI)V")).count() == 1;
	}

	private static boolean isAttackTick(List<AbstractInsnNode> ai, int tick) {
		return ai.get(tick - 1) instanceof FieldInsnNode field && field.getOpcode() == GETFIELD
				&& field.name.equals("attackTicks") && field.desc.equals("I") && ai.get(tick + 1).getOpcode() == IF_ICMPNE;
	}

	private static boolean matchesBeam(ClassNode target) {
		var define = instructions(target, "m_8097_", "()V");
		var aim = instructions(target, "updateWithProwler", "()V");
		var end = instructions(target, "calculateEndPos", "()V");
		return MINECRAFT_ENTITY.equals(target.superName)
				&& hasField(target, "caster", "L" + LIVING + ";")
				&& hasField(target, "renderYaw", "F") && hasField(target, "renderPitch", "F")
				&& !instructions(target, "getYaw", "()F").isEmpty() && !instructions(target, "getPitch", "()F").isEmpty()
				&& !instructions(target, "setYaw", "(F)V").isEmpty() && !instructions(target, "setPitch", "(F)V").isEmpty()
				&& define.stream().anyMatch(op -> call(op, INVOKEVIRTUAL, "net/minecraft/network/syncher/SynchedEntityData",
						"m_135372_", "(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;)V"))
				&& aim.stream().anyMatch(op -> call(op, INVOKEVIRTUAL, target.name, "setYaw", "(F)V"))
				&& aim.stream().anyMatch(op -> call(op, INVOKEVIRTUAL, target.name, "setPitch", "(F)V"))
				&& end.stream().anyMatch(op -> readsFloat(op, target.name, "renderYaw"))
				&& end.stream().anyMatch(op -> readsFloat(op, target.name, "renderPitch"));
	}

	private static boolean readsFloat(AbstractInsnNode op, String owner, String name) {
		return op instanceof FieldInsnNode field && field.getOpcode() == GETFIELD
				&& field.owner.equals(owner) && field.name.equals(name) && field.desc.equals("F");
	}

	private static boolean hasField(ClassNode target, String name, String desc) {
		return target.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(desc)
				&& (field.access & ACC_STATIC) == 0);
	}

	private static List<AbstractInsnNode> instructions(ClassNode target, String name, String desc) {
		for (MethodNode method : target.methods) {
			if (!method.name.equals(name) || !method.desc.equals(desc)
					|| (method.access & (ACC_STATIC | ACC_ABSTRACT | ACC_NATIVE)) != 0) continue;
			var instructions = new ArrayList<AbstractInsnNode>();
			for (AbstractInsnNode insn : method.instructions) {
				if (insn.getOpcode() >= 0) instructions.add(insn);
			}
			return instructions;
		}
		return List.of();
	}

	private static boolean jumpsTo(List<AbstractInsnNode> method, int from, int opcode, int to) {
		if (from < 0 || to < 0 || from >= method.size() || to >= method.size()
				|| !(method.get(from) instanceof JumpInsnNode jump) || jump.getOpcode() != opcode) return false;
		for (var next = jump.label.getNext(); next != null; next = next.getNext()) {
			if (next.getOpcode() >= 0) return next == method.get(to);
		}
		return false;
	}

	private static boolean call(AbstractInsnNode op, int opcode, String owner, String name, String desc) {
		return op instanceof MethodInsnNode call && call.getOpcode() == opcode
				&& call.owner.equals(owner) && call.name.equals(name) && call.desc.equals(desc);
	}

	private static boolean variable(AbstractInsnNode op, int opcode, int slot) {
		return op instanceof VarInsnNode variable && variable.getOpcode() == opcode && variable.var == slot;
	}

	private static boolean isOneFloat(AbstractInsnNode op) {
		return op.getOpcode() == FCONST_1 || op instanceof LdcInsnNode ldc && Float.valueOf(1.0F).equals(ldc.cst);
	}

	private static boolean isInt(AbstractInsnNode op, int value) {
		return op instanceof IntInsnNode constant && constant.operand == value
				|| op instanceof LdcInsnNode ldc && Integer.valueOf(value).equals(ldc.cst);
	}
}
