package com.summy.threat.reward;

import com.summy.threat.Config;
import com.summy.threat.item.EquipmentDropHandler;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class ThreatRewards {
	private static final String ECHO_CREDIT = "summy_threat:echo_shard_credit";
	private static final String ECHO_PAID = "summy_threat:echo_shard_settled";

	private ThreatRewards() {}

	public static int effectiveTl(LivingEntity entity) {
		if (!Config.SPEC.isLoaded() || !Config.TL_REWARDS_ENABLED.get() || !ScalingState.enabled()
				|| !entity.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| MonsterScaler.isNativeOnly(entity)) return 0;
		return ScalingState.clampTl(entity.getPersistentData().getInt(MonsterScaler.TAG_TL));
	}

	@SubscribeEvent(priority = EventPriority.NORMAL)
	public static void onExperience(LivingExperienceDropEvent event) {
		LivingEntity victim = event.getEntity();
		// 末影龙在死亡动画中分批发放，保留原版经验量，不套 TL 经验倍率。
		if (victim instanceof Player || victim.getType() == EntityType.ENDER_DRAGON
				|| !(victim.level() instanceof ServerLevel) || event.getDroppedExperience() <= 0) return;
		int tl = effectiveTl(victim);
		if (tl == 0) return;
		// SR 在 LOWEST 读取本次事件的最终数值，再按击杀事务翻倍。
		event.setDroppedExperience(ThreatRewardRules.scaleCount(event.getDroppedExperience(),
				ThreatRewardRules.extend(Config.TL_XP_REWARD[Math.min(tl, 20)].get(), tl, false), victim.getRandom()::nextDouble));
	}

	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onDrops(LivingDropsEvent event) {
		LivingEntity victim = event.getEntity();
		if (!(victim.level() instanceof ServerLevel level) || victim instanceof Player
				|| !Config.SPEC.isLoaded() || !Config.ECHO_REWARDS_ENABLED.get()
				|| !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;
		CompoundTag victimData = victim.getPersistentData();
		if (victimData.getBoolean(ECHO_PAID)) return;
		int count = victim.getType() == EntityType.WARDEN ? 1 : 0;
		int tl = effectiveTl(victim);
		ServerPlayer player = tl > 0 ? EquipmentDropHandler.creditedPlayer(event.getSource()) : null;
		if (player != null) {
			int regional = switch (MonsterScaler.kindOf(victim)) {
				case BOSS -> tl >= 15 ? Config.ECHO_BOSS_HIGH.get() : Config.ECHO_BOSS.get();
				case LEADER -> tl >= 15 ? Config.ECHO_LEADER_HIGH.get() : Config.ECHO_LEADER.get();
				case NORMAL, EXIMUS -> 0;
			};
			count = Math.max(count, regional);
			if (MonsterScaler.kindOf(victim) == MonsterScaler.Kind.NORMAL && tl >= 5
					&& !MonsterScaler.isSpawnerSource(victim)) {
				CompoundTag data = player.getPersistentData();
				CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
				int credit = tl >= 20 ? Config.ECHO_CREDIT_TL20.get() : tl >= 15 ? Config.ECHO_CREDIT_TL15.get()
						: tl >= 10 ? Config.ECHO_CREDIT_TL10.get() : Config.ECHO_CREDIT_TL5.get();
				int progress = persisted.getInt(ECHO_CREDIT) + credit;
				count = Math.max(count, progress / ThreatRewardRules.ECHO_GOAL);
				persisted.putInt(ECHO_CREDIT, progress % ThreatRewardRules.ECHO_GOAL);
				data.put(Player.PERSISTED_NBT_TAG, persisted);
			}
		}
		victimData.putBoolean(ECHO_PAID, true);
		for (ItemEntity existing : event.getDrops()) {
			if (existing.getItem().is(Items.ECHO_SHARD)) count -= existing.getItem().getCount();
			if (count <= 0) break;
		}
		EquipmentDropHandler.spawnProtected(level, victim, Items.ECHO_SHARD, count);
	}
}
