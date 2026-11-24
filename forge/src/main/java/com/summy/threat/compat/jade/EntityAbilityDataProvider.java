package com.summy.threat.compat.jade;

import com.summy.threat.boss.BossCombat;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.leader.LeaderAbilityState;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IServerDataProvider;

/** 服务端只同步当前实体的提示字段，不改变已抽取的能力或冷却。 */
public enum EntityAbilityDataProvider implements IServerDataProvider<EntityAccessor> {
	INSTANCE;

	public static final String KEY_TL = "tl";
	public static final String KEY_KIND = "kind";
	public static final String KEY_ABILITIES = "abilities";
	public static final String KEY_LEADER_ABILITIES = "leader_abilities";
	public static final String KEY_BOSS_ABILITIES = "boss_abilities";
	public static final String KEY_LEGENDARY_ACTION = "legendary_action";
	public static final String KEY_LEGENDARY_RESISTANCE = "legendary_resistance";
	public static final String KEY_ARCHETYPE = "archetype";
	public static final String KEY_SHIELD = "eximus_shield";
	public static final String KEY_SHIELD_MAX = "eximus_shield_max";

	@Override
	public void appendServerData(CompoundTag data, EntityAccessor accessor) {
		if (!(accessor.getEntity() instanceof Mob mob)) {
			return;
		}
		CompoundTag persistent = mob.getPersistentData();
		if (!persistent.getBoolean(MonsterScaler.TAG_SCALED)) {
			return;
		}
		data.putInt(KEY_TL, persistent.getInt(MonsterScaler.TAG_TL));
		data.putString(KEY_KIND, MonsterScaler.kindOf(mob).name());
		String archetype = persistent.getString(MonsterScaler.TAG_ARCHETYPE);
		if (!archetype.isEmpty()) {
			data.putString(KEY_ARCHETYPE, archetype);
		}
		if (EximusShield.isActive(mob)) {
			data.putDouble(KEY_SHIELD, EximusShield.current(mob));
			data.putDouble(KEY_SHIELD_MAX, EximusShield.max(mob));
		}
		String abilities = persistent.getString(MonsterScaler.TAG_ABILITIES);
		if (!abilities.isEmpty()) {
			data.putString(KEY_ABILITIES, abilities);
		}
		String leaderAbilities = LeaderAbilityState.csv(mob);
		if (!leaderAbilities.isEmpty()) {
			data.putString(KEY_LEADER_ABILITIES, leaderAbilities);
		}
		var bossAbilities = BossCombat.selectedAbilityIds(mob);
		if (!bossAbilities.isEmpty()) {
			data.putString(KEY_BOSS_ABILITIES, String.join(",", bossAbilities));
		}
		var action = LegendaryActionRuntime.selectedActionForDisplay(mob);
		if (action != null) {
			data.putString(KEY_LEGENDARY_ACTION, action.id());
		}
		// 区域首领也可能有基础层；是否显示以实际抗性规则为准。
		if (LegendaryResistance.isProtected(mob)) {
			data.putString(KEY_LEGENDARY_RESISTANCE, BossCombat.selectedResistanceUpgradeId(mob));
		}
	}

	@Override
	public ResourceLocation getUid() {
		return new ResourceLocation("summy_threat", "entity_status_data");
	}
}
