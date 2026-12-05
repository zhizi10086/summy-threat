package com.summy.threat.leader;

import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 区域首领技能的表现同步、瞬时粒子和音效。 */
public final class LeaderVisuals {
	private static final float CORE_SCALE = 1.65F;
	private static final DustParticleOptions BLOCK_DUST =
			new DustParticleOptions(new Vector3f(0.48F, 0.38F, 0.27F), 1.2F);

	private LeaderVisuals() {
	}

	public static boolean supports(LeaderAbilityId id) {
		return id != null && switch (id.id()) {
			case "command_aura", "intimidation_aura", "bastion_aura",
					"suppression_aura", "bloodlust_aura", "tectonic_rupture",
					"armor_breaker", "hunt_ray", "gravity_pulse", "phase_lunge",
					"iron_guard", "collapse_field" -> true;
			default -> false;
		};
	}

	public static double auraRadius(LeaderAbilityId id) {
		if (id == null) {
			return 0.0D;
		}
		return id.aura() ? LeaderSkillConfig.number(id.id(), "radius") : 0.0D;
	}

	static void tectonicWarning(LivingEntity owner, Vec3 point, long elapsed, int windup, double radius) {
		warning(owner, LeaderAbilityId.TECTONIC_RUPTURE, point, (float) radius, elapsed, windup, Vec3.ZERO);
	}

	static void tectonicImpact(LivingEntity owner, Vec3 point, double radius) {
		impact(owner, LeaderAbilityId.TECTONIC_RUPTURE, point, (float) radius, 0, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()),
					point.x, point.y + 0.15D, point.z, 12, 2.0D, 0.25D, 2.0D, 0.04D);
			level.sendParticles(ParticleTypes.CRIT,
					point.x, point.y + 0.25D, point.z, 8, 1.4D, 0.3D, 1.4D, 0.04D);
		}
	}

	static void armorWarning(LivingEntity owner, LivingEntity target, long elapsed, int windup) {
		var id = LeaderAbilityId.ARMOR_BREAKER;
		SkillVisuals.show(owner, ThreatVisualEntity.LEADER, id.id(), id.color(), "main",
				ThreatVisualEntity.PRIMARY, ThreatVisualEntity.WARNING, target.position(), 1.2F,
				progress(elapsed, windup), target.getBbHeight(), 0, Vec3.ZERO, 3, target.getId());
	}

	static void armorImpact(LivingEntity owner, LivingEntity target) {
		// 碎甲从命中瞬间的躯干位置飞出，之后不跟着目标移动。
		Vec3 point = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
		impact(owner, LeaderAbilityId.ARMOR_BREAKER, point,
				Math.max(0.60F, Math.min(1.4F, target.getBbWidth())), 0, Vec3.ZERO);
	}

	/** 徘徊者原生射线的锁向提示，终点按相同的方块碰撞裁切。 */
	public static void prowlerLaserLock(LivingEntity owner, Vec3 origin, Vec3 axis, int age) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		Vec3 end = level.clip(new ClipContext(origin, origin.add(axis.scale(30.0D)),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
		SkillVisuals.show(owner, ThreatVisualEntity.LEADER, "prowler_laser_lock", 0xFF694B, "main",
				ThreatVisualEntity.BEAM, ThreatVisualEntity.WARNING, origin, 1.0F,
				progress(age, 20), 1.0F, ThreatVisualEntity.LOCKED, end.subtract(origin), 2);
	}

	public static void finishProwlerLaserLock(LivingEntity owner) {
		SkillVisuals.clear(owner, "prowler_laser_lock");
	}

	static void rayCharge(LivingEntity owner, Vec3 origin, Vec3 end, long elapsed, int windup) {
		warning(owner, LeaderAbilityId.HUNT_RAY, origin, 1.0F, elapsed, windup, end.subtract(origin));
	}

	static void rayImpact(LivingEntity owner, Vec3 origin, Vec3 end) {
		impact(owner, LeaderAbilityId.HUNT_RAY, origin, 1.0F, 0, end.subtract(origin));
	}

	static void rayBlockBurst(ServerLevel level, Vec3 point) {
		SkillVisuals.rayBlockBurst(level, point);
	}

	static void gravityWarning(LivingEntity owner, long elapsed, int windup, double radius) {
		warning(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), (float) radius, elapsed, windup, Vec3.ZERO);
	}

	static void gravityImpact(LivingEntity owner, double radius) {
		impact(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), (float) radius, 0, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.DRAGON_BREATH,
					owner.getX(), owner.getY() + 0.5D, owner.getZ(), 12, 2.5D, 0.5D, 2.5D, 0.03D);
		}
	}

	static void gravityPull(LivingEntity owner, LivingEntity target) {
		LeaderAbilityId id = LeaderAbilityId.GRAVITY_PULSE;
		Vec3 start = target.getBoundingBox().getCenter();
		Vec3 end = owner.getBoundingBox().getCenter();
		SkillVisuals.show(owner, ThreatVisualEntity.LEADER, id.id(), id.color(),
				"pull:" + target.getUUID(), ThreatVisualEntity.BEAM, ThreatVisualEntity.ACTIVE,
				start, 0.18F, 1.0F, 1.0F, 0, end.subtract(start), 2);
	}

	static void phaseWarning(LivingEntity owner, Vec3 start, Vec3 end, long elapsed, int windup) {
		warning(owner, LeaderAbilityId.PHASE_LUNGE, start, 1.0F, elapsed, windup, end.subtract(start));
	}

	static void phaseImpact(LivingEntity owner, Vec3 start, Vec3 end) {
		impact(owner, LeaderAbilityId.PHASE_LUNGE, start, 1.0F, 0, end.subtract(start));
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(dust(LeaderAbilityId.PHASE_LUNGE.color(), 0.85F),
					start.x, start.y + 0.3D, start.z, 8, 0.6D, 0.3D, 0.6D, 0.03D);
		}
	}

	static void ironGuard(LivingEntity owner, int hits, long remaining, int duration, int hitsRequired) {
		float width = Math.max(0.72F, owner.getBbWidth() * 0.62F);
		show(owner, LeaderAbilityId.IRON_GUARD, ThreatVisualEntity.ACTIVE,
				owner.position(), width, progress(duration - remaining, duration), owner.getBbHeight(),
				hits * 3 / hitsRequired, Vec3.ZERO, 3);
	}

	static void ironHit(LivingEntity owner, int hits) {
		if (!(owner.level() instanceof ServerLevel level)) {
			return;
		}
		level.sendParticles(ParticleTypes.CRIT,
				owner.getX(), owner.getY() + owner.getBbHeight() * 0.55D, owner.getZ(),
				10, 0.75D, 0.45D, 0.75D, 0.03D);
		play(level, owner.position(), net.minecraft.sounds.SoundEvents.BELL_RESONATE,
				0.5F, 1.15F + Math.min(2, hits) * 0.08F);
	}

	static void ironCounter(LivingEntity owner, double radius) {
		impact(owner, LeaderAbilityId.IRON_GUARD, owner.position(), (float) radius, 3, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.CRIT,
					owner.getX(), owner.getY() + 0.35D, owner.getZ(),
					14, 2.2D, 0.35D, 2.2D, 0.03D);
		}
	}

	static void collapseWarning(LivingEntity owner, Vec3 point, long elapsed, int windup, double radius) {
		warning(owner, LeaderAbilityId.COLLAPSE_FIELD, point, (float) radius, elapsed,
				windup, Vec3.ZERO);
	}

	static void collapseField(LivingEntity owner, Vec3 point, long elapsed, long sincePulse, int duration, double radius) {
		float pulse = 1.0F - progress(sincePulse, 6);
		show(owner, LeaderAbilityId.COLLAPSE_FIELD, ThreatVisualEntity.ACTIVE,
				point, (float) radius, progress(elapsed, duration), pulse, 0, Vec3.ZERO, 3);
	}

	static void collapsePulse(ServerLevel level, Vec3 point) {
		level.sendParticles(BLOCK_DUST,
				point.x, point.y + 0.15D, point.z, 12, 3.6D, 0.2D, 3.6D, 0.025D);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()),
				point.x, point.y + 0.1D, point.z, 8, 3.0D, 0.15D, 3.0D, 0.02D);
	}

	static void finish(LivingEntity owner, LeaderAbilityId id) {
		SkillVisuals.finish(owner, id.id(), "main");
	}

	private static void warning(LivingEntity owner, LeaderAbilityId id, Vec3 origin, float radius,
			long elapsed, int length, Vec3 offset) {
		show(owner, id, ThreatVisualEntity.WARNING, origin, radius,
				progress(elapsed, length), 0.0F, 0, offset, 3);
	}

	private static float progress(long elapsed, int length) {
		return Math.max(0.0F, Math.min(1.0F, elapsed / (float) length));
	}

	private static void impact(LivingEntity owner, LeaderAbilityId id, Vec3 origin,
			float radius, int flags, Vec3 offset) {
		show(owner, id, ThreatVisualEntity.IMPACT, origin, radius, 1.0F, 1.0F, flags, offset, 6);
	}

	private static void show(LivingEntity owner, LeaderAbilityId id, byte phase, Vec3 origin,
			float radius, float progress, float intensity, int flags, Vec3 offset, int lifetime) {
		SkillVisuals.show(owner, ThreatVisualEntity.LEADER, id.id(), id.color(), "main",
				ThreatVisualEntity.PRIMARY, phase, origin, radius, progress, intensity, flags, offset, lifetime);
	}

	public static void hitFlash(LivingEntity target, int color) {
		if (!(target.level() instanceof ServerLevel level)) {
			return;
		}
		level.sendParticles(dust(color, CORE_SCALE),
				target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
				14, 0.55D, 0.4D, 0.55D, 0.03D);
	}

	public static void play(ServerLevel level, Vec3 point, SoundEvent sound,
			float volume, float pitch) {
		level.playSound(null, point.x, point.y, point.z, sound, SoundSource.HOSTILE, volume, pitch);
	}

	private static DustParticleOptions dust(int color, float scale) {
		return new DustParticleOptions(rgb(color), scale);
	}

	private static Vector3f rgb(int color) {
		return new Vector3f(((color >> 16) & 0xFF) / 255.0F,
				((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
	}
}
