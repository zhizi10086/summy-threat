package com.summy.threat.potion;

import com.summy.threat.Config;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.scaling.ScalingState;
import com.summy.threat.SummyThreat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 饮用时种下固定区域；维度存档保存锚点和到期刻，不持有区块。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID)
public final class QuietDomain extends SavedData {
	private static final String DATA_NAME = "summy_threat_quiet_domains";
	private static final int LEGACY_SECTION_RADIUS = 2;
	private static final DustParticleOptions DUST = new DustParticleOptions(new Vector3f(0.70F, 1.0F, 0.92F), 1.05F);
	private static final Map<ServerLevel, QuietDomain> LEVELS = new ConcurrentHashMap<>();
	private final Map<UUID, Field> fields = new HashMap<>();
	private long nextExpiry = Long.MAX_VALUE;

	private QuietDomain() {}

	public static void activate(ServerPlayer player, int ticks) {
		ServerLevel level = player.serverLevel();
		data(level).activate(player.getUUID(), SectionPos.of(player.blockPosition()), level.getGameTime(), ticks,
				Config.QUIET_DOMAIN_SECTION_RADIUS.get());
	}

	/** 静域的效果条目只提供药瓶颜色和时长。 */
	@SubscribeEvent
	public static void onEffectApplicable(MobEffectEvent.Applicable event) {
		if (event.getEffectInstance().getEffect() == ThreatPotions.QUIET_DOMAIN.effect()) {
			event.setResult(Event.Result.DENY);
		}
	}

	@SubscribeEvent
	public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
		// 清除旧版残留图标，维度存档里的区域照常计时。
		event.getEntity().removeEffect(ThreatPotions.QUIET_DOMAIN.effect());
	}

	@SubscribeEvent
	public static void onLevelTick(TickEvent.LevelTickEvent event) {
		if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
		long now = level.getGameTime();
		if (now % Config.QUIET_DOMAIN_DUST_INTERVAL.get() != 0) return;
		QuietDomain domain = LEVELS.get(level);
		if (domain == null) return;
		domain.prune(now);
		int samples = Config.QUIET_DOMAIN_DUST_SAMPLES.get();
		if (samples == 0 || domain.fields.isEmpty()) return;
		double span = Config.QUIET_DOMAIN_DUST_SPAN.get();

		// 按在场玩家分配每轮采样预算，重叠场地不额外增加数量。
		var random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			if (!domain.activeAt(player.blockPosition(), now, false)) continue;
			for (int i = 0; i < samples; i++) {
				double x = player.getX() + (random.nextDouble() - 0.5D) * span;
				double y = player.getY() + random.nextDouble() * 2;
				double z = player.getZ() + (random.nextDouble() - 0.5D) * span;
				BlockPos pos = BlockPos.containing(x, y, z);
				if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !level.isEmptyBlock(pos)
						|| !domain.activeAt(pos, now, false)) continue;
				level.sendParticles(player, DUST, false, x, y, z, 1, 0, 0, 0, 0);
			}
		}
	}

	private synchronized void activate(UUID owner, SectionPos center, long now, int ticks, int radius) {
		prune(now);
		long end = now + ticks;
		fields.put(owner, new Field(center, end, radius));
		nextExpiry = Math.min(nextExpiry, end);
		setDirty();
	}

	public static boolean blocksAutomatic(ServerLevel level, LivingEntity entity, MobSpawnType spawnType) {
		// 全局调试档和明确的手动召唤优先于临时区域；存档恢复不调用此入口。
		return ScalingState.globalTl() == -1 && spawnType != MobSpawnType.COMMAND
				&& spawnType != MobSpawnType.SPAWN_EGG && spawnType != MobSpawnType.DISPENSER
				&& activeAt(level, entity.blockPosition());
	}

	public static boolean blocksAutomatic(ServerLevel level, LivingEntity entity) {
		return blocksAutomatic(level, entity, SpawnRegion.recordedSpawnType(entity));
	}

	public static boolean activeAt(ServerLevel level, BlockPos pos) {
		QuietDomain data = data(level);
		return data != null && data.activeAt(pos, level.getGameTime(), level.getServer().isSameThread());
	}

	private synchronized boolean activeAt(BlockPos pos, long now, boolean mainThread) {
		if (mainThread) prune(now);
		if (fields.isEmpty()) return false;
		SectionPos point = SectionPos.of(pos);
		for (Field field : fields.values()) {
			if (field.end() > now && field.contains(point)) return true;
		}
		return false;
	}

	private synchronized void prune(long now) {
		if (now < nextExpiry) return;
		if (fields.values().removeIf(field -> field.end() <= now)) setDirty();
		nextExpiry = fields.values().stream().mapToLong(Field::end).min().orElse(Long.MAX_VALUE);
	}

	private static QuietDomain data(ServerLevel level) {
		// 区块生成线程只读已加载的区域，不接触原版 SavedData 存档缓存。
		if (!level.getServer().isSameThread()) return LEVELS.get(level);
		return LEVELS.computeIfAbsent(level, key -> key.getDataStorage()
				.computeIfAbsent(QuietDomain::load, QuietDomain::new, DATA_NAME));
	}

	@SubscribeEvent
	public static void onLevelLoad(LevelEvent.Load event) {
		if (event.getLevel() instanceof ServerLevel level) data(level);
	}

	@SubscribeEvent
	public static void onLevelUnload(LevelEvent.Unload event) {
		if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
	}

	static QuietDomain load(CompoundTag tag) {
		QuietDomain data = new QuietDomain();
		for (Tag element : tag.getList("Fields", Tag.TAG_COMPOUND)) {
			CompoundTag field = (CompoundTag) element;
			if (!field.hasUUID("Owner")) continue;
			long end = field.getLong("End");
			// 已生成的静域保留原范围；旧存档没有半径字段，一律沿用 2。
			int radius = field.contains("Radius", Tag.TAG_INT) ? field.getInt("Radius") : LEGACY_SECTION_RADIUS;
			data.fields.put(field.getUUID("Owner"), new Field(SectionPos.of(field.getLong("Center")), end, radius));
			data.nextExpiry = Math.min(data.nextExpiry, end);
		}
		return data;
	}

	@Override
	public synchronized CompoundTag save(CompoundTag tag) {
		ListTag entries = new ListTag();
		for (var entry : fields.entrySet()) {
			CompoundTag field = new CompoundTag();
			field.putUUID("Owner", entry.getKey());
			field.putLong("Center", entry.getValue().center().asLong());
			field.putLong("End", entry.getValue().end());
			field.putInt("Radius", entry.getValue().radius());
			entries.add(field);
		}
		tag.put("Fields", entries);
		return tag;
	}

	private record Field(SectionPos center, long end, int radius) {
		private boolean contains(SectionPos point) {
			return Math.abs(center.x() - point.x()) <= radius
					&& Math.abs(center.y() - point.y()) <= radius
					&& Math.abs(center.z() - point.z()) <= radius;
		}
	}
}
