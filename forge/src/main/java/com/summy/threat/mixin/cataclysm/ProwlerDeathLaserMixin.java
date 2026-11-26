package com.summy.threat.mixin.cataclysm;

import com.summy.threat.leader.LeaderVisuals;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.invoke.MethodHandles;

@Pseudo
@Mixin(targets = "com.github.L_Ender.cataclysm.entity.projectile.Death_Laser_Beam_Entity", remap = false)
public abstract class ProwlerDeathLaserMixin {
	@Unique private static final EntityDataAccessor<Boolean> summyThreat$LOCKED = SynchedEntityData.defineId(
			MethodHandles.lookup().lookupClass().asSubclass(Entity.class), EntityDataSerializers.BOOLEAN);
	@Shadow public LivingEntity caster;
	@Shadow public float renderYaw;
	@Shadow public float renderPitch;
	@Shadow public abstract float getYaw();
	@Shadow public abstract float getPitch();
	@Shadow public abstract void setYaw(float yaw);
	@Shadow public abstract void setPitch(float pitch);

	@Inject(method = "m_8097_()V", at = @At("TAIL"))
	private void summyThreat$defineLock(CallbackInfo ci) {
		((Entity) (Object) this).getEntityData().define(summyThreat$LOCKED, false);
	}

	@Inject(method = "updateWithProwler()V", at = @At("HEAD"), cancellable = true)
	private void summyThreat$lockDirection(CallbackInfo ci) {
		Entity beam = (Entity) (Object) this;
		var data = beam.getEntityData();
		Vec3 origin = caster.position().add(0.0D, 1.8D, 0.0D);
		if (!data.get(summyThreat$LOCKED)) {
			if (beam.tickCount > 1 || !(caster instanceof Mob mob) || mob.getTarget() == null
					|| MonsterScaler.kindOf(mob) != MonsterScaler.Kind.LEADER
					|| MonsterScaler.cataclysmAttackProgress(mob) <= 0) {
				return;
			}
			// 用射线实际发射点瞄准目标躯干。只在生成时取一次目标位置。
			Vec3 aim = mob.getTarget().getBoundingBox().getCenter().subtract(origin);
			if (aim.lengthSqr() < 1.0E-6D) {
				return;
			}
			setYaw((float) Math.atan2(aim.z, aim.x));
			setPitch((float) Math.atan2(aim.y, aim.horizontalDistance()));
			data.set(summyThreat$LOCKED, true);
		}
		beam.setPos(origin);
		if (beam.tickCount <= 20) {
			double horizontal = Math.cos(getPitch());
			Vec3 axis = new Vec3(Math.cos(getYaw()) * horizontal, Math.sin(getPitch()),
					Math.sin(getYaw()) * horizontal);
			LeaderVisuals.prowlerLaserLock(caster, origin, axis, beam.tickCount);
		} else if (beam.tickCount == 21) {
			LeaderVisuals.finishProwlerLaserLock(caster);
		}
		ci.cancel();
	}

	@Inject(method = "calculateEndPos()V", at = @At("HEAD"))
	private void summyThreat$matchRenderedDirection(CallbackInfo ci) {
		// 灾变客户端会先读施法者头部角度；锁定光束改用与服务端碰撞相同的同步角度。
		Entity beam = (Entity) (Object) this;
		if (beam.level().isClientSide && beam.getEntityData().get(summyThreat$LOCKED)) {
			renderYaw = getYaw();
			renderPitch = getPitch();
		}
	}
}
