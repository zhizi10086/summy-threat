package com.summy.threat.scaling;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** 只统计与这只怪实际交手的玩家；存档只保存已达到的人数，不保存玩家名单。 */
public final class NoMercyCombat {
	private static final Map<Mob, Map<UUID, Long>> RECENT = new WeakHashMap<>();

	private NoMercyCombat() {}

	public static void clear() {
		RECENT.clear();
	}

	@SubscribeEvent(priority = EventPriority.HIGH)
	public static void onHit(LivingHurtEvent event) {
		if (event.getEntity().level().isClientSide() || event.getAmount() <= 0
				|| ScalingState.preset().partyLimit() == 1) return;
		if (event.getEntity() instanceof Mob mob && event.getSource().getEntity() instanceof ServerPlayer player) {
			engage(mob, player);
		} else if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof Mob mob) {
			engage(mob, player);
		}
	}

	private static boolean eligible(Mob mob, ServerPlayer player) {
		return player != null && player.isAlive() && !(player instanceof FakePlayer) && !player.isCreative()
				&& !player.isSpectator() && player.level() == mob.level() && mob.distanceToSqr(player) <= 64 * 64;
	}

	private static void engage(Mob mob, ServerPlayer player) {
		int limit = ScalingState.preset().partyLimit();
		if (!mob.getPersistentData().getBoolean(MonsterScaler.TAG_SCALED)
				|| !ScalingState.noMercy(mob.getPersistentData().getInt(MonsterScaler.TAG_TL))
				|| MonsterScaler.participants(mob) >= limit || !eligible(mob, player)) return;
		long now = mob.level().getGameTime();
		var recent = RECENT.computeIfAbsent(mob, ignored -> new HashMap<>());
		recent.put(player.getUUID(), now);
		var players = player.serverLevel().getServer().getPlayerList();
		recent.entrySet().removeIf(e -> now - e.getValue() > 200 || !eligible(mob, players.getPlayer(e.getKey())));
		if (recent.size() > MonsterScaler.participants(mob)) {
			MonsterScaler.reconcileLevel(mob, Math.min(limit, recent.size()));
			if (recent.size() >= limit) RECENT.remove(mob);
		}
	}
}
