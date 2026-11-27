package com.summy.threat.mixin.cataclysm;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.objectweb.asm.Opcodes.*;

class CataclysmTargetsTest {
	private static final String ENTITY = "com/github/L_Ender/cataclysm/entity/";
	private static final String ANIMATED = ENTITY + "AnimationMonster/BossMonsters/LLibrary_Boss_Monster";
	private static final String INTERNAL = ENTITY + "InternalAnimationMonster/IABossMonsters/IABoss_monster";
	private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
	private static final String SOURCE = "Lnet/minecraft/world/damagesource/DamageSource;";
	private static final String HURT = "(" + SOURCE + "F)Z";
	private static final String TAG = "Lnet/minecraft/tags/TagKey;";
	private static final String MOD_TAG = "com/github/L_Ender/cataclysm/init/ModTag";

	@Test
	void familiesResolveTheirOwnShapeAndOldBucketIsRecognized() {
		assertEquals("LINEAR", shape(linear(ANIMATED)));
		assertEquals("BUCKET", shape(bucket(INTERNAL, true)));
		assertEquals("BUCKET", shape(bucket(ANIMATED, true)));
		assertEquals("LINEAR", shape(linear(INTERNAL)));
		ClassNode oldBucket = bucket(INTERNAL, false);
		assertEquals("OLD_BUCKET", shape(oldBucket));
		assertFalse(CataclysmTargets.matches("CataclysmInternalBossIntakeMixin", oldBucket));
		assertFalse(CataclysmTargets.matches("CataclysmAnimatedBossIntakeMixin", bucket(INTERNAL, true)));
	}

	@Test
	void partialAndWrongSignaturesStayNative() {
		ClassNode noSettlement = linear(ANIMATED);
		MethodNode hurt = noSettlement.methods.get(0);
		for (var node : hurt.instructions.toArray()) {
			if (node instanceof MethodInsnNode call && call.getOpcode() == INVOKESPECIAL) {
				hurt.instructions.remove(node);
				break;
			}
		}
		assertEquals("UNKNOWN", shape(noSettlement));

		ClassNode missingBucketWrite = bucket(INTERNAL, true);
		for (var node : missingBucketWrite.methods.get(0).instructions.toArray()) {
			if (node instanceof FieldInsnNode field && field.getOpcode() == PUTFIELD && field.name.equals("damageBucket")) {
				missingBucketWrite.methods.get(0).instructions.remove(node);
				break;
			}
		}
		assertEquals("UNKNOWN", shape(missingBucketWrite));

		ClassNode wrongDescriptor = linear(INTERNAL);
		wrongDescriptor.methods.get(0).desc = "(" + SOURCE + "D)Z";
		assertEquals("UNKNOWN", shape(wrongDescriptor));
		assertEquals("UNKNOWN", shape(null));
	}

	@Test
	void grabHooksRequireTheirOwnSignaturesAndAmountUse() {
		ClassNode aptrgangr = new ClassNode();
		aptrgangr.name = ENTITY + "InternalAnimationMonster/Draugar/Aptrgangr_Entity";
		var charge = new MethodNode(ACC_PRIVATE, "ChargeGrab", "(DDDFIZ)V", null, null);
		aptrgangr.methods.add(charge);
		charge.instructions.add(new VarInsnNode(FLOAD, 7));
		charge.instructions.add(call(LIVING, "m_6469_", HURT));
		charge.instructions.add(call(LIVING, "m_7998_", "(Lnet/minecraft/world/entity/Entity;Z)Z"));
		assertTrue(CataclysmTargets.matches("AptrgangrGrabMixin", aptrgangr));
		charge.desc = "(DDDFI)V";
		assertFalse(CataclysmTargets.matches("AptrgangrGrabMixin", aptrgangr));

		ClassNode clawdian = new ClassNode();
		clawdian.name = ENTITY + "InternalAnimationMonster/AcropolisMonsters/Clawdian_Entity";
		var hold = new MethodNode(ACC_PRIVATE, "HoldAttack", "(FFFFI)V", null, null);
		clawdian.methods.add(hold);
		hold.instructions.add(new InsnNode(FCONST_1));
		hold.instructions.add(call(LIVING, "m_6469_", HURT));
		hold.instructions.add(call(LIVING, "m_7998_", "(Lnet/minecraft/world/entity/Entity;Z)Z"));
		hold.instructions.add(new InsnNode(D2F));
		hold.instructions.add(call(LIVING, "m_6469_", HURT));
		assertTrue(CataclysmTargets.matches("ClawdianGrabMixin", clawdian));
		hold.instructions.insert(new InsnNode(FCONST_1));
		assertFalse(CataclysmTargets.matches("ClawdianGrabMixin", clawdian));
	}

	private static String shape(ClassNode node) {
		return CataclysmTargets.intakeShape(node).name();
	}

	// 保留对应真实 hurt 的注入位置、调用顺序和条件跳转，省略无关的算术。
	private static ClassNode linear(String owner) {
		ClassNode node = boss(owner);
		MethodNode hurt = node.methods.get(0);
		node.fields.add(new FieldNode(ACC_PRIVATE, "reducedDamageTicks", "I", null, null));
		var afterReduction = new LabelNode();
		hurt.instructions.add(call(owner, "ReducedDamage", "(" + SOURCE + ")Z"));
		hurt.instructions.add(new JumpInsnNode(IFEQ, afterReduction));
		hurt.instructions.add(field(GETFIELD, owner, "reducedDamageTicks", "I"));
		hurt.instructions.add(field(GETFIELD, owner, "reducedDamageTicks", "I"));
		hurt.instructions.add(call(owner, "DamageTime", "()I"));
		hurt.instructions.add(afterReduction);
		tagCheck(hurt, MOD_TAG, "BLOCK_SELF_REGEN");
		settlement(node);
		hurt.instructions.add(call(owner, "ReducedDamage", "(" + SOURCE + ")Z"));
		hurt.instructions.add(call(owner, "DamageTime", "()I"));
		hurt.instructions.add(field(PUTFIELD, owner, "reducedDamageTicks", "I"));
		return node;
	}

	private static ClassNode bucket(String owner, boolean rollback) {
		ClassNode node = boss(owner);
		MethodNode hurt = node.methods.get(0);
		node.fields.add(new FieldNode(ACC_PRIVATE, "damageBucket", "F", null, null));
		hurt.instructions.add(call(owner, "RangeLimit", "()D"));
		if (rollback) {
			hurt.instructions.insert(call(owner, "m_6673_", "(" + SOURCE + ")Z"));
			hurt.instructions.add(field(GETFIELD, owner, "damageBucket", "F"));
		}
		tagCheck(hurt, MOD_TAG, "BYPASSES_HURT_TIME");
		var afterBucket = new LabelNode();
		hurt.instructions.add(new JumpInsnNode(IFNE, afterBucket));
		hurt.instructions.add(field(GETFIELD, owner, "damageBucket", "F"));
		hurt.instructions.add(call(owner, "DamageCap", "()F"));
		hurt.instructions.add(field(GETFIELD, owner, "damageBucket", "F"));
		hurt.instructions.add(field(PUTFIELD, owner, "damageBucket", "F"));
		hurt.instructions.add(field(GETFIELD, owner, "damageBucket", "F"));
		hurt.instructions.add(field(PUTFIELD, owner, "damageBucket", "F"));
		hurt.instructions.add(afterBucket);
		if (!rollback) tagCheck(hurt, MOD_TAG, "BLOCK_SELF_REGEN");
		settlement(node);
		if (rollback) {
			tagCheck(hurt, MOD_TAG, "BLOCK_SELF_REGEN");
			hurt.instructions.add(field(PUTFIELD, owner, "damageBucket", "F"));
		}
		return node;
	}

	private static ClassNode boss(String owner) {
		ClassNode node = new ClassNode();
		node.name = owner;
		node.superName = owner.equals(ANIMATED)
				? ENTITY + "AnimationMonster/LLibrary_Monster"
				: ENTITY + "InternalAnimationMonster/Internal_Animation_Monster";
		MethodNode hurt = new MethodNode(ACC_PUBLIC, "m_6469_", HURT, null, null);
		node.methods.add(hurt);
		tagCheck(hurt, "net/minecraft/tags/DamageTypeTags", "f_268738_");
		var normal = new LabelNode();
		hurt.instructions.add(new JumpInsnNode(IFEQ, normal));
		settlement(node);
		hurt.instructions.add(new InsnNode(IRETURN));
		hurt.instructions.add(normal);
		hurt.instructions.add(call(owner, "DamageCap", "()F"));
		hurt.instructions.add(new VarInsnNode(FLOAD, 2));
		hurt.instructions.add(new MethodInsnNode(INVOKESTATIC, "java/lang/Math", "min", "(FF)F", false));
		hurt.instructions.add(new VarInsnNode(FSTORE, 2));
		return node;
	}

	private static void settlement(ClassNode node) {
		var instructions = node.methods.get(0).instructions;
		instructions.add(new VarInsnNode(ALOAD, 0));
		instructions.add(new VarInsnNode(ALOAD, 1));
		instructions.add(new VarInsnNode(FLOAD, 2));
		instructions.add(new MethodInsnNode(INVOKESPECIAL, node.superName, "m_6469_", HURT, false));
	}

	private static void tagCheck(MethodNode hurt, String owner, String name) {
		hurt.instructions.add(new VarInsnNode(ALOAD, 1));
		hurt.instructions.add(field(GETSTATIC, owner, name, TAG));
		hurt.instructions.add(call("net/minecraft/world/damagesource/DamageSource", "m_269533_", "(" + TAG + ")Z"));
	}

	private static MethodInsnNode call(String owner, String name, String descriptor) {
		return new MethodInsnNode(INVOKEVIRTUAL, owner, name, descriptor, false);
	}

	private static FieldInsnNode field(int opcode, String owner, String name, String descriptor) {
		return new FieldInsnNode(opcode, owner, name, descriptor);
	}
}
