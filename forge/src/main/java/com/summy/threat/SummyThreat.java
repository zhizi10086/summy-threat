package com.summy.threat;

import com.summy.threat.armor.PlayerArmorRefill;
import com.summy.threat.attribute.AttributeCaps;
import com.summy.threat.command.SummyThreatCommand;
import com.summy.threat.ability.AbilityEffects;
import com.summy.threat.api.ThreatConfigApi;
import com.summy.threat.combat.MagicResistance;
import com.summy.threat.equipment.StarPrismService;
import com.summy.threat.equipment.ModRecipes;
import com.summy.threat.equipment.EximusArmorAttributes;
import com.summy.threat.equipment.EximusWeaponAttributes;
import com.summy.threat.equipment.PlayerEquipmentCooldowns;
import com.summy.threat.equipment.ArmorEquipmentAttributes;
import com.summy.threat.equipment.EximusArmorPassives;
import com.summy.threat.equipment.ArmorAffixEffects;
import com.summy.threat.equipment.WeaponRuntimeService;
import com.summy.threat.equipment.MeleeWeaponRuntime;
import com.summy.threat.equipment.RangedWeaponRuntime;
import com.summy.threat.equipment.TConstructRangedCompat;
import com.summy.threat.equipment.TetraRangedCompat;
import com.summy.threat.equipment.WeaponFinalRuntime;
import com.summy.threat.equipment.EquipmentConfigValidation;
import com.summy.threat.eximus.EximusArchetypeEffects;
import com.summy.threat.eximus.EximusSpawner;
import com.summy.threat.eximus.EximusShield;
import com.summy.threat.item.ModItems;
import com.summy.threat.leader.LeaderActiveEffects;
import com.summy.threat.leader.LeaderAuraEffects;
import com.summy.threat.leader.LegendaryResistance;
import com.summy.threat.leader.LeaderSpawnController;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.legendary.SkillVisuals;
import com.summy.threat.legendary.LegendaryActionHandlers;
import com.summy.threat.legendary.ModLegendaryEntities;
import com.summy.threat.legendary.FrightfulPresenceService;
import com.summy.threat.item.EquipmentDropHandler;
import com.summy.threat.reward.ThreatMaterialLoot;
import com.summy.threat.reward.ThreatRareLoot;
import com.summy.threat.reward.ThreatRewards;
import com.summy.threat.network.ModNetwork;
import com.summy.threat.pcf.CdfManager;
import com.summy.threat.pcf.PcfManager;
import com.summy.threat.pcf.SpawnRegion;
import com.summy.threat.potion.ThreatPotions;
import com.summy.threat.scaling.CombatMeter;
import com.summy.threat.scaling.MonsterScaler;
import com.summy.threat.scaling.ScalingState;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 模组入口：Summy Threat。
 *
 * <p>已实现：属性上限抬升、自定义护甲减伤公式、基础数值表（怪物侧 TL 缩放 + 玩家护甲重填）、
 * 生态分档（§5.0）、卓越者 / TL 能力 / 8 个卓越者原型、Boss 硬编码攻击接管与调试 / 测量命令。
 * PCF/CDF、TL 选择与持久化、单次穿甲与临时削甲、Mod Boss 自动反推、SR 背叛兼容与
 * Boss 传奇动作公共框架与 12 项动作效果已实现；Boss 常规能力和升级传奇抗性仍待实现。
 * 配置走 Forge 原生 SERVER 档，Forge 会把服务端的值自动同步给客户端，双端口径天然一致。
 */
@Mod(SummyThreat.MOD_ID)
public class SummyThreat {
	public static final String MOD_ID = "summy_threat";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/**
	 * 1.20.1 的推荐写法：由 Forge 注入 {@link FMLJavaModLoadingContext}，
	 * 不用已弃用（标记为待删除）的 {@code FMLJavaModLoadingContext.get()} / {@code ModLoadingContext.get()}。
	 */
	public SummyThreat(FMLJavaModLoadingContext context) {
		// SERVER 档配置：文件生成在存档的 serverconfig/summy_threat-server.toml
		context.getContainer().addConfig(new ServerConfigFile(context.getContainer()));
		net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
				net.minecraftforge.api.distmarker.Dist.CLIENT,
				() -> () -> com.summy.threat.client.config.ThreatConfigClient.register(context));

		IEventBus modBus = context.getModEventBus();
		// B15 材料注册。
		ModItems.ITEMS.register(modBus);
		ThreatPotions.register(modBus);
		ModRecipes.SERIALIZERS.register(modBus);
		ThreatMaterialLoot.SERIALIZERS.register(modBus);
		ModLegendaryEntities.ENTITY_TYPES.register(modBus);
		LegendaryActionHandlers.registerAll();
		// 创造页注入：BuildCreativeModeTabContentsEvent 是 **模组总线** 事件（IModBusEvent），
		// 挂在 Forge 总线上不会被调用（第一版就踩了这个坑，物品注册成功但创造页里找不到）。
		modBus.addListener(SummyThreat::onBuildCreativeTabContents);
		// 配置的"首次加载 / 客户端收到服务端同步 / 运行期重载"都会触发 ModConfigEvent，
		// 在这里统一应用上限：一处入口同时覆盖服务端与客户端。
		modBus.addListener(SummyThreat::onConfigEvent);
		// KJS 展示元数据与 B15 只读配置快照同步。
		ModNetwork.register();

		// 游戏事件总线：数值化 / 计量 / 命令 / 玩家护甲重填 / 开服时判定档位
		MinecraftForge.EVENT_BUS.register(SummyThreat.class);
		MinecraftForge.EVENT_BUS.register(MonsterScaler.class);
		MinecraftForge.EVENT_BUS.register(com.summy.threat.scaling.NoMercyCombat.class);
		// 武器出伤先于 A37 目标法抗：词条按出伤前基数放大，再进入目标魔法/护甲结算。
		MinecraftForge.EVENT_BUS.register(MeleeWeaponRuntime.class);
		MinecraftForge.EVENT_BUS.register(RangedWeaponRuntime.class);
		if (ModList.get().isLoaded("tconstruct")) {
			MinecraftForge.EVENT_BUS.register(TConstructRangedCompat.class);
		}
		if (ModList.get().isLoaded("tetra")) {
			TetraRangedCompat.register();
		}
		MinecraftForge.EVENT_BUS.register(MagicResistance.class);
		MinecraftForge.EVENT_BUS.register(ThreatPotions.class);
		MinecraftForge.EVENT_BUS.register(AbilityEffects.class);
		MinecraftForge.EVENT_BUS.register(StarPrismService.class);
		MinecraftForge.EVENT_BUS.register(EximusArmorAttributes.class);
		MinecraftForge.EVENT_BUS.register(EximusWeaponAttributes.class);
		MinecraftForge.EVENT_BUS.register(PlayerEquipmentCooldowns.class);
		MinecraftForge.EVENT_BUS.register(ArmorEquipmentAttributes.class);
		MinecraftForge.EVENT_BUS.register(EximusArmorPassives.class);
		MinecraftForge.EVENT_BUS.register(ArmorAffixEffects.class);
		MinecraftForge.EVENT_BUS.register(WeaponRuntimeService.class);
		MinecraftForge.EVENT_BUS.register(EquipmentConfigValidation.class);
		MinecraftForge.EVENT_BUS.register(EximusShield.class);
		MinecraftForge.EVENT_BUS.register(EximusArchetypeEffects.class);
		MinecraftForge.EVENT_BUS.register(EximusSpawner.class);
		MinecraftForge.EVENT_BUS.register(LeaderActiveEffects.class);
		MinecraftForge.EVENT_BUS.register(LeaderAuraEffects.class);
		MinecraftForge.EVENT_BUS.register(LeaderSpawnController.class);
		MinecraftForge.EVENT_BUS.register(LegendaryResistance.class);
		MinecraftForge.EVENT_BUS.register(com.summy.threat.boss.BossCombat.class);
		MinecraftForge.EVENT_BUS.register(LegendaryActionRuntime.class);
        MinecraftForge.EVENT_BUS.register(com.summy.threat.legendary.TargetedAction.class);
		MinecraftForge.EVENT_BUS.register(com.summy.threat.legendary.LegendaryDamageSettlement.class);
		MinecraftForge.EVENT_BUS.register(FrightfulPresenceService.class);
		MinecraftForge.EVENT_BUS.register(EquipmentDropHandler.class);
		MinecraftForge.EVENT_BUS.register(ThreatRareLoot.class);
		MinecraftForge.EVENT_BUS.register(ThreatRewards.class);
		MinecraftForge.EVENT_BUS.register(PcfManager.class);
		MinecraftForge.EVENT_BUS.register(CdfManager.class);
		MinecraftForge.EVENT_BUS.register(SpawnRegion.class);
		MinecraftForge.EVENT_BUS.register(SummyThreatCommand.class);
		MinecraftForge.EVENT_BUS.register(PlayerArmorRefill.class);
		// 放在最后注册：与 EximusShield 同为 LOWEST 时后执行，能读到本次护盾吸收量。
		MinecraftForge.EVENT_BUS.register(CombatMeter.class);
		MinecraftForge.EVENT_BUS.register(WeaponFinalRuntime.class);
		net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
				net.minecraftforge.api.distmarker.Dist.CLIENT,
				() -> () -> MinecraftForge.EVENT_BUS.register(
						com.summy.threat.client.EquipmentTooltipHandler.class));
	}

	private static void onConfigEvent(ModConfigEvent event) {
		if (!MOD_ID.equals(event.getConfig().getModId()) || !Config.SPEC.isLoaded()) {
			return;
		}
		var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
		if (server == null) {
			net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
					net.minecraftforge.api.distmarker.Dist.CLIENT,
					() -> com.summy.threat.client.ClientConfigApply::enqueue);
			return;
		}
		Runnable apply = () -> {
			if (net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer() == server
					&& Config.SPEC.isLoaded()) {
				ThreatConfigApi.notifyReload(ThreatConfigApi.snapshot());
			}
		};
		if (server.isSameThread()) {
			apply.run();
		} else {
			server.execute(apply);
		}
	}

	public static void applyServerConfiguration(net.minecraft.server.MinecraftServer server) {
		AttributeCaps.apply();
		boolean previouslyEnabled = ScalingState.enabled();
		int previousMax = ScalingState.loadedMaximum();
		var previousRule = ScalingState.preset();
		ScalingState.refresh();
		boolean switched = previousRule != ScalingState.preset();
		if (switched) com.summy.threat.scaling.NoMercyCombat.clear();
		if (server != null && ScalingState.enabled() && (switched || !previouslyEnabled || previousMax != ScalingState.loadedMaximum())) {
			for (var level : server.getAllLevels()) {
				for (var entity : level.getAllEntities()) {
					if (entity instanceof net.minecraft.world.entity.LivingEntity living) MonsterScaler.reconcileLevel(living);
				}
			}
		}
		if (server != null && previouslyEnabled != ScalingState.enabled()) {
			refreshMonsterMechanisms(server);
		} else if (server != null) {
			refreshCataclysmBossHealth(server);
		}
	}

	@SubscribeEvent
	public static void onDatapackSync(net.minecraftforge.event.OnDatapackSyncEvent event) {
		if (event.getPlayer() == null) refreshCataclysmBossHealth(event.getPlayerList().getServer());
	}

	private static void refreshCataclysmBossHealth(net.minecraft.server.MinecraftServer server) {
		for (var level : server.getAllLevels()) {
			for (var entity : level.getAllEntities()) {
				if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
					MonsterScaler.refreshCataclysmBossHealth(living);
				}
			}
		}
	}

	public static void refreshMonsterMechanisms(net.minecraft.server.MinecraftServer server) {
		boolean enabled = ScalingState.enabled();
		if (!enabled) {
			LegendaryActionRuntime.pauseBossActions(server);
			SkillVisuals.clearServer(server);
			EximusArchetypeEffects.pauseRuntime(server);
		}
		for (var level : server.getAllLevels()) {
			for (var entity : level.getAllEntities()) {
				if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
					if (!enabled && MonsterScaler.kindOf(living) == MonsterScaler.Kind.LEADER) {
						LeaderActiveEffects.cleanupLeader(living);
						LeaderAuraEffects.cleanupLeader(living);
					}
					MonsterScaler.refreshRuntimeMechanisms(living);
				}
			}
		}
	}

	@SubscribeEvent
	public static void resetConfiguration(net.minecraftforge.event.server.ServerAboutToStartEvent event) {
		ThreatConfigApi.resetNotifications();
	}

	@SubscribeEvent
	public static void onServerStarted(ServerStartedEvent event) {
		ThreatConfigApi.notifyReload(ThreatConfigApi.snapshot());
		ScalingState.Tier tier = ScalingState.tier();
		int globalTl = ScalingState.globalTl();
		if (tier == ScalingState.Tier.NONE) {
			LOGGER.info("[Summy Threat] 生态档位：none（三件套均未装，怪物侧整体短路）；全局 TL {}",
					globalTl == -2 ? "关闭" : globalTl == -1 ? "自动 PCF/CDF" : globalTl);
		} else {
			LOGGER.info("[Summy Threat] 生态档位：{}（r_hp={}，r_atk={}）；全局 TL {}", tier,
					ScalingState.rHp(), ScalingState.rAtk(),
					globalTl == -2 ? "关闭"
							: globalTl == -1 ? "自动 PCF/CDF"
							: globalTl + "（手动覆盖）");
		}
	}

	@SubscribeEvent
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
			// B15 已删除玩家卓越护盾；旧存档只清理残留键，不读取或迁移数值。
			player.getPersistentData().remove("summy_threat:player_eximus_shield");
			com.summy.threat.network.ModNetwork.sendRegistry(player);
		}
	}

	/** 把 B15 材料放入原版材料创造页。 */
	public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
		ThreatPotions.hideDrinkOnlyThrowableVariants(event);
		if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
			event.accept(ModItems.EXIMUS_ESSENCE.get());
			event.accept(ModItems.ABYSSAL_STAR_PRISM.get());
			if (!loggedIngredientsTab) {
				loggedIngredientsTab = true;
				LOGGER.info("[Summy Threat] 已向原版「材料」创造页注入卓越者精华与星渊棱晶");
			}
		}
	}

	/** 创造页注入只打一次日志（避免每次打开创造界面都刷屏） */
	private static boolean loggedIngredientsTab;
}
