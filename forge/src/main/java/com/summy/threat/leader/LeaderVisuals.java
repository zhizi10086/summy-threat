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
		return switch (id.id()) {
			case "command_aura", "bastion_aura", "bloodlust_aura" -> 8.0D;
			case "intimidation_aura", "suppression_aura" -> 6.0D;
			default -> 0.0D;
		};
	}

	public static void legendaryResistance(LivingEntity entity) {
		if (!(entity.level() instanceof ServerLevel level)) {
			return;
		}
		bodyOrbit(level, entity, 0xFFE895, 0.9D, 12, entity.tickCount / 10.0D, 1.15F);
		level.sendParticles(ParticleTypes.END_ROD,
				entity.getX(), entity.getY() + entity.getBbHeight() * 0.65D, entity.getZ(),
				2, 0.35D, 0.35D, 0.35D, 0.01D);
	}

	static void tectonicWarning(LivingEntity owner, Vec3 point, long elapsed) {
		warning(owner, LeaderAbilityId.TECTONIC_RUPTURE, point, 4.5F, elapsed, 20, Vec3.ZERO);
	}

	static void tectonicImpact(LivingEntity owner, Vec3 point) {
		impact(owner, LeaderAbilityId.TECTONIC_RUPTURE, point, 4.5F, 0, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState()),
					point.x, point.y + 0.15D, point.z, 12, 2.0D, 0.25D, 2.0D, 0.04D);
			level.sendParticles(ParticleTypes.CRIT,
					point.x, point.y + 0.25D, point.z, 8, 1.4D, 0.3D, 1.4D, 0.04D);
		}
	}

	static void armorWarning(LivingEntity owner, Vec3 point, long elapsed) {
		warning(owner, LeaderAbilityId.ARMOR_BREAKER, point, 1.2F, elapsed, 16, Vec3.ZERO);
	}

	static void armorImpact(LivingEntity owner, LivingEntity target) {
		Vec3 point = target.position();
		impact(owner, LeaderAbilityId.ARMOR_BREAKER, point, 1.2F, 0, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.CRIT,
					point.x, point.y + target.getBbHeight() * 0.55D, point.z,
					16, 0.9D, 0.55D, 0.9D, 0.08D);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
					point.x, point.y + 0.15D, point.z, 12, 0.9D, 0.25D, 0.9D, 0.04D);
		}
	}

	static void rayCharge(LivingEntity owner, Vec3 origin, Vec3 end, long elapsed) {
		warning(owner, LeaderAbilityId.HUNT_RAY, origin, 1.0F, elapsed, 25, end.subtract(origin));
	}

	static void rayImpact(LivingEntity owner, Vec3 origin, Vec3 end) {
		impact(owner, LeaderAbilityId.HUNT_RAY, origin, 1.0F, 0, end.subtract(origin));
	}

	static void rayBlockBurst(ServerLevel level, Vec3 point) {
		level.sendParticles(ParticleTypes.CRIT, point.x, point.y, point.z,
				10, 0.12D, 0.12D, 0.12D, 0.10D);
	}

	static void gravityWarning(LivingEntity owner, long elapsed) {
		warning(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), 8.0F, elapsed, 20, Vec3.ZERO);
	}

	static void gravityImpact(LivingEntity owner) {
		impact(owner, LeaderAbilityId.GRAVITY_PULSE, owner.position(), 8.0F, 0, Vec3.ZERO);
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

	static void phaseWarning(LivingEntity owner, Vec3 start, Vec3 end, long elapsed) {
		warning(owner, LeaderAbilityId.PHASE_LUNGE, start, 1.0F, elapsed, 16, end.subtract(start));
	}

	static void phaseImpact(LivingEntity owner, Vec3 start, Vec3 end) {
		impact(owner, LeaderAbilityId.PHASE_LUNGE, start, 1.0F, 0, end.subtract(start));
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(dust(LeaderAbilityId.PHASE_LUNGE.color(), 0.85F),
					start.x, start.y + 0.3D, start.z, 8, 0.6D, 0.3D, 0.6D, 0.03D);
		}
	}

	static void ironGuard(LivingEntity owner, int hits, long remaining) {
		float width = Math.max(0.72F, owner.getBbWidth() * 0.62F);
		show(owner, LeaderAbilityId.IRON_GUARD, ThreatVisualEntity.ACTIVE,
				owner.position(), width, progress(60L - remaining, 60), owner.getBbHeight(),
				hits, Vec3.ZERO, 3);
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

	static void ironCounter(LivingEntity owner) {
		impact(owner, LeaderAbilityId.IRON_GUARD, owner.position(), 5.0F, 3, Vec3.ZERO);
		if (owner.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.CRIT,
					owner.getX(), owner.getY() + 0.35D, owner.getZ(),
					14, 2.2D, 0.35D, 2.2D, 0.03D);
		}
	}

	static void collapseWarning(LivingEntity owner, Vec3 point, long elapsed) {
		warning(owner, LeaderAbilityId.COLLAPSE_FIELD, point, 5.0F, elapsed, 20, Vec3.ZERO);
	}

	static void collapseField(LivingEntity owner, Vec3 point, long elapsed, long sincePulse) {
		float pulse = 1.0F - progress(sincePulse, 6);
		show(owner, LeaderAbilityId.COLLAPSE_FIELD, ThreatVisualEntity.ACTIVE,
				point, 5.0F, progress(elapsed, 160), pulse, 0, Vec3.ZERO, 3);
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

	private static void bodyOrbit(ServerLevel level, LivingEntity entity, int color,
			double radius, int count, double phase, float scale) {
		DustParticleOptions dust = dust(color, scale);
		for (int i = 0; i < count; i++) {
			double angle = phase + Math.PI * 2.0D * i / count;
			level.sendParticles(dust,
					entity.getX() + Math.cos(angle) * radius,
					entity.getY() + entity.getBbHeight() * 0.5D
							+ Math.sin(angle * 2.0D) * entity.getBbHeight() * 0.22D,
					entity.getZ() + Math.sin(angle) * radius,
					1, 0.02D, 0.02D, 0.02D, 0.0D);
		}
	}

	private static DustParticleOptions dust(int color, float scale) {
		return new DustParticleOptions(rgb(color), scale);
	}

	private static Vector3f rgb(int color) {
		return new Vector3f(((color >> 16) & 0xFF) / 255.0F,
				((color >> 8) & 0xFF) / 255.0F, (color & 0xFF) / 255.0F);
	}
}
