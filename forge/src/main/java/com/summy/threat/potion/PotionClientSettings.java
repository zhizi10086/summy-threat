package com.summy.threat.potion;

import com.summy.threat.Config;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** 药水提示读取服端快照；未进入存档时按默认值显示。 */
public record PotionClientSettings(int magicPoints, int healingPercent, int shieldDamagePercent, int sectionRadius) {
	private static volatile PotionClientSettings client;

	public static PotionClientSettings current() {
		var snapshot = client;
		return snapshot != null ? snapshot : new PotionClientSettings(Config.POTION_MAGIC_POINTS.getDefault(),
				Config.POTION_HEALING_PERCENT.getDefault(), Config.POTION_SHIELD_DAMAGE_PERCENT.getDefault(),
				Config.QUIET_DOMAIN_SECTION_RADIUS.getDefault());
	}

	public static CompoundTag capture() {
		var tag = new CompoundTag();
		tag.putInt("magic", Config.POTION_MAGIC_POINTS.get());
		tag.putInt("healing", Config.POTION_HEALING_PERCENT.get());
		tag.putInt("shield", Config.POTION_SHIELD_DAMAGE_PERCENT.get());
		tag.putInt("domain", Config.QUIET_DOMAIN_SECTION_RADIUS.get());
		return tag;
	}

	public static void apply(CompoundTag tag) {
		client = tag.contains("domain", Tag.TAG_INT) ? new PotionClientSettings(tag.getInt("magic"),
				tag.getInt("healing"), tag.getInt("shield"), tag.getInt("domain")) : null;
	}

	public static void clear() {
		client = null;
	}
}
