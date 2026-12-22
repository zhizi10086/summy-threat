package com.summy.threat.leader;

import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.ThreatVisualEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** 区域首领技能的表现同步、瞬时粒子和音效。 */
public final class LeaderVisuals {
	private static final float CORE_SCALE = 1.65F;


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

	static void gravityWarning(LivingEntity owner, long elapsed, int windup, double radius) {
		warning(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), (float) radius, elapsed, windup, Vec3.ZERO);
		SkillVisuals.waveClock(owner, LeaderAbilityId.GRAVITY_PULSE.id(), "main", owner.level().getGameTime() - elapsed,
				windup, 0, -1, 0, null);
	}

	static void gravityImpact(LivingEntity owner, double radius, long now, int windup) {
		// 内扫尘流由客户端按实际结算点生成，不再同时发龙息粒子。
		impact(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), (float) radius, 0, Vec3.ZERO);
		SkillVisuals.waveClock(owner, LeaderAbilityId.GRAVITY_PULSE.id(), "main", now - windup,
				windup, 0, -1, 0, null);
	}

	static void gravityPull(LivingEntity owner, LivingEntity target, long begin, long until) {
		LeaderAbilityId id = LeaderAbilityId.GRAVITY_PULSE;
		Vec3 start = target.getBoundingBox().getCenter();
		Vec3 end = owner.getBoundingBox().getCenter();
		SkillVisuals.show(owner, ThreatVisualEntity.LEADER, id.id(), id.color(),
				"pull:" + target.getUUID(), ThreatVisualEntity.BEAM, ThreatVisualEntity.ACTIVE,
				start, 0.18F, 1.0F, 1.0F, 0, end.subtract(start), 2);
		SkillVisuals.waveClock(owner, id.id(), "pull:" + target.getUUID(), begin, 0, (int) (until - begin),
				target.getId(), 0, null);
	}

	static void phaseWarning(LivingEntity owner, Vec3 start, Vec3 end, long elapsed, int windup, boolean clipped) {
		var id = LeaderAbilityId.PHASE_LUNGE;
		warning(owner, id, start, 1.0F, elapsed, windup, end.subtract(start));
		SkillVisuals.motionPath(owner, id.id(), start, end, owner.level().getGameTime() - elapsed, windup, clipped, false, null);
	}

	static void phaseImpact(LivingEntity owner, Vec3 start, Vec3 end, long trigger, int windup, Vec3 contact) {
		var id = LeaderAbilityId.PHASE_LUNGE;
		show(owner, id, ThreatVisualEntity.IMPACT, start, 1, 1, 1, 0, end.subtract(start), 10);
		SkillVisuals.motionPath(owner, id.id(), start, end, trigger - windup, windup, contact != null, true, contact);
	}

	static void ironGuard(LivingEntity owner, int hits, long remaining, int duration, int hitsRequired) {
		float width = Math.max(0.72F, owner.getBbWidth() * 0.62F);
		show(owner, LeaderAbilityId.IRON_GUARD, ThreatVisualEntity.ACTIVE,
				owner.position(), width, progress(duration - remaining, duration), owner.getBbHeight(),
				hits * 3 / hitsRequired, Vec3.ZERO, 3);
		SkillVisuals.ironClock(owner, LeaderAbilityId.IRON_GUARD.id(), owner.level().getGameTime() + remaining - duration,
				duration, hits, hitsRequired);
	}

	static void ironCounter(LivingEntity owner, Vec3 center, double radius) {
		var id = LeaderAbilityId.IRON_GUARD;
		show(owner, id, ThreatVisualEntity.IMPACT, center, (float) radius, 1, owner.getBbHeight(), 3, Vec3.ZERO, 11);
		SkillVisuals.slotClock(owner, id.id(), "main", center, owner.level().getGameTime(), 0, 9, 0, 0, 0);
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
