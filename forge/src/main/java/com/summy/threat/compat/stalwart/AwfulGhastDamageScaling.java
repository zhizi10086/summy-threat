package com.summy.threat.compat.stalwart;

import com.summy.threat.SummyThreat;
import com.summy.threat.combat.BossHardcodedDamageScaling;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 原弹的爆炸无实体来源，只在已知碰撞回调中关联原生伤害对象。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID)
public final class AwfulGhastDamageScaling {

	private static final ResourceLocation GHAST = ResourceLocation.fromNamespaceAndPath("stalwart_dungeons", "awful_ghast");
	private static final ResourceLocation SHOT = ResourceLocation.fromNamespaceAndPath("stalwart_dungeons", "projectile_awful_gun");
	private static final ThreadLocal<Impact> IMPACT = new ThreadLocal<>();

	private AwfulGhastDamageScaling() {}

	public static void withImpact(Projectile projectile, LevelAccessor world, double x, double y, double z, Runnable callback) {
		if (!(world instanceof ServerLevel level) || !SHOT.equals(EntityType.getKey(projectile.getType()))
				|| !(projectile.getOwner() instanceof LivingEntity owner) || !GHAST.equals(EntityType.getKey(owner.getType()))
				|| !MonsterScaler.isBoss(owner)) {
			callback.run();
			return;
		}
		var previous = IMPACT.get();
		IMPACT.set(new Impact(owner, level, new Vec3(x, y, z)));
		try {
			callback.run();
		} finally {
			if (previous == null) IMPACT.remove();
			else IMPACT.set(previous);
		}
	}

	@SubscribeEvent(priority = EventPriority.HIGHEST)
	public static void onExplosionStart(ExplosionEvent.Start event) {
		var impact = IMPACT.get();
		if (impact == null || impact.source != null || event.getLevel() != impact.level) return;
		var explosion = event.getExplosion();
		var source = explosion.getDamageSource();
		if (source.is(DamageTypes.EXPLOSION) && source.getEntity() == null && source.getDirectEntity() == null
				&& impact.position.equals(explosion.getPosition())) {
			impact.source = source;
		}
	}

	public static float scaleBlast(LivingEntity victim, DamageSource source, float amount) {
		var impact = IMPACT.get();
		if (impact == null || impact.source != source || victim == impact.owner || victim.level() != impact.level) return amount;
		return BossHardcodedDamageScaling.scaleFixed(impact.owner, amount);
	}

	private static final class Impact {
		private final LivingEntity owner;
		private final ServerLevel level;
		private final Vec3 position;
		private DamageSource source;

		private Impact(LivingEntity owner, ServerLevel level, Vec3 position) {
			this.owner = owner;
			this.level = level;
			this.position = position;
		}
	}
}
