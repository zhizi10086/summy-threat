package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 首领场内用原版浮尘，按客户端游戏刻补充，不占用服务端粒子包。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class LeaderAuraParticles {
	private static final int INTERVAL = 6;
	private static final int LIFETIME = 24;
	private static final Map<ThreatVisualEntity, List<Particle>> LIVE = new HashMap<>();
	private static ClientLevel lastLevel;

	private LeaderAuraParticles() {
	}

	@SubscribeEvent
	public static void onClientTick(TickEvent.ClientTickEvent event) {
		if (event.phase != TickEvent.Phase.END) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level != lastLevel) {
			LIVE.values().forEach(LeaderAuraParticles::removeParticles);
			LIVE.clear();
			lastLevel = level;
		}
		if (level == null || client.getCameraEntity() == null || client.isPaused()) {
			return;
		}
		LIVE.values().removeIf(particles -> {
			particles.removeIf(particle -> !particle.isAlive());
			return particles.isEmpty();
		});
		ParticleStatus setting = client.options.particles().get();
		if (setting == ParticleStatus.MINIMAL || level.getGameTime() % INTERVAL != 0L) {
			return;
		}
		// 只在附近活动光环内取点，淡出时停止生成。
		int count = setting == ParticleStatus.DECREASED ? 2 : 4;
		for (ThreatVisualEntity aura : level.getEntitiesOfClass(ThreatVisualEntity.class,
				client.getCameraEntity().getBoundingBox().inflate(24.0D),
				entity -> entity.category() == ThreatVisualEntity.LEADER
						&& entity.role() == ThreatVisualEntity.AURA
						&& entity.phase() == ThreatVisualEntity.ACTIVE && entity.tickCount >= INTERVAL)) {
			emit(client, level, aura, count);
		}
	}

	private static void emit(Minecraft client, ClientLevel level, ThreatVisualEntity aura, int count) {
		int color = aura.color();
		// 轻微混白，深色光环的浮尘在阴影中也能辨认。
		var rgb = new Vector3f(0.17F + 0.83F * ((color >> 16) & 255) / 255.0F,
				0.17F + 0.83F * ((color >> 8) & 255) / 255.0F,
				0.17F + 0.83F * (color & 255) / 255.0F);
		var dust = new DustParticleOptions(rgb, 0.83F);
		var samples = ThreatFieldMotes.Band.ring(aura.radius() * 0.22D, aura.radius() * 0.94D);
		long seed = aura.getUUID().getLeastSignificantBits() ^ level.getGameTime();
		List<Particle> particles = LIVE.computeIfAbsent(aura, ignored -> new ArrayList<>());
		for (int i = 0; i < count && particles.size() < ThreatFieldMotes.BUDGET; i++) {
			Vec3 point = samples.sample(seed, i, 0.0F);
			double height = 0.32D + 0.82D * ThreatFieldMotes.unit(seed, i * 4 + 2);
			Particle particle = client.particleEngine.createParticle(dust,
					aura.getX() + point.x, aura.getY() + height, aura.getZ() + point.z, 0.0D, 0.012D, 0.0D);
			if (particle != null) {
				particle.setLifetime(Math.min(LIFETIME, particle.getLifetime()));
				particles.add(particle);
			}
		}
	}

	@SubscribeEvent
	public static void onEntityLeave(EntityLeaveLevelEvent event) {
		if (event.getLevel().isClientSide() && event.getEntity() instanceof ThreatVisualEntity aura) {
			List<Particle> particles = LIVE.remove(aura);
			if (particles != null) {
				removeParticles(particles);
			}
		}
	}

	private static void removeParticles(List<Particle> particles) {
		particles.forEach(Particle::remove);
	}
}
