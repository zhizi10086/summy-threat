package com.summy.threat.devcheck;

import com.summy.threat.legendary.ThreatVisualEntity;
import com.summy.threat.legendary.LegendaryActionId;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.legendary.LegendaryActionState;
import com.summy.threat.legendary.LegendaryActionStateData;
import com.summy.threat.scaling.MonsterScaler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameType;

import com.summy.threat.equipment.ThreatCategory;
import com.summy.threat.equipment.ThreatHitContext;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

/** 逐项启动 14 个传奇动作并核对关键可观察结果。 */
public final class LegendaryActionDevCheck {
	private static final boolean AUTO_ONLY =
			Boolean.getBoolean("summy_threat.legendaryautoonly");
	private static final List<LegendaryActionId> ACTIONS = List.of(
			LegendaryActionId.JADE_LIGHT,
			LegendaryActionId.MIRROR_STEP,
			LegendaryActionId.COLLAPSING_HORIZON,
			LegendaryActionId.LAIR_BREACH,
			LegendaryActionId.DOOM_CLOCK,
			LegendaryActionId.REVERSE_GRAVITY,
			LegendaryActionId.LEGENDARY_RIPOSTE,
			LegendaryActionId.FRIGHTFUL_PRESENCE,
			LegendaryActionId.DRAGON_LAIR_PULSE,
			LegendaryActionId.DRAGONFALL_EDICT,
			LegendaryActionId.DECAY_TIDE,
			LegendaryActionId.ECHO_SENTENCE,
			LegendaryActionId.MAGNETIC_FIELD,
			LegendaryActionId.BINDING_SEAL);
	private static final int START_DELAY = 20;
	private static final int ACTION_INTERVAL = 300;
	private static final int AUTO_START = START_DELAY + ACTION_INTERVAL * ACTIONS.size();
	private static final double TEST_HEALTH = 10_000.0D;

	private static boolean initialized;
	// 服务端完成最后一项断言及场景恢复后才通知客户端，避免两端计时不同步时提前退出。
	private static volatile boolean finished;
	private static int completedActions;

	static boolean complete() {
		return finished;
	}

	static int timeoutTicks() {
		// 预留自动段与加载卡顿的时间；此上限只判失败，不作为完成条件。
		return (AUTO_ONLY ? START_DELAY : AUTO_START) + 1200;
	}
	private static int currentAction = -1;
	private static double baseX;
	private static double baseY;
	private static double baseZ;
	private static final DamageProbe DAMAGE = new DamageProbe();
	private static boolean previousDoMobSpawning;
	private static boolean previousInvulnerable;
	private static GameType previousGameMode;
	private static CameraType previousCameraType;
	private static double previousMaxHealth;
	private static Zombie automaticBoss;
	private static Zombie concurrentBoss;
	private static boolean reentrantDeath;
	private static long automaticBossReadyAt;

	private LegendaryActionDevCheck() {
	}

	static void tick(ServerPlayer player, int elapsed) {
		if (finished) {
			return;
		}
		if (elapsed < 0) {
			return;
		}
		if (!initialized) {
			initialize(player);
		}
		if (elapsed < START_DELAY) {
			return;
		}
		if (AUTO_ONLY) {
			checkAutomaticTrigger(player, elapsed - START_DELAY);
			return;
		}
		if (elapsed >= AUTO_START) {
			checkAutomaticTrigger(player, elapsed - AUTO_START);
			return;
		}
		int actionIndex = (elapsed - START_DELAY) / ACTION_INTERVAL;
		int phase = (elapsed - START_DELAY) % ACTION_INTERVAL;
		if (actionIndex != currentAction) {
			startAction(player, actionIndex);
		}
		scenarioMove(player, ACTIONS.get(actionIndex), phase);
		checkAtPhase(player, ACTIONS.get(actionIndex), phase);
	}

	private static void initialize(ServerPlayer player) {
		initialized = true;
		previousGameMode = player.gameMode.getGameModeForPlayer();
		previousInvulnerable = player.isInvulnerable();
		player.setInvulnerable(false);
		var spawning = player.level().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
		previousDoMobSpawning = spawning.get();
		spawning.set(false, player.server);
		MinecraftForge.EVENT_BUS.register(DAMAGE);
		player.setGameMode(GameType.SURVIVAL);
		AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
		previousMaxHealth = maxHealth == null ? player.getMaxHealth() : maxHealth.getBaseValue();
		if (maxHealth != null) {
			maxHealth.setBaseValue(TEST_HEALTH);
		}
		player.setHealth(player.getMaxHealth());
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			previousCameraType = client.options.getCameraType();
			client.options.hideGui = true;
			client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		});
		ThreatDevCheck.logDetailed("传奇动作专项：" + (AUTO_ONLY ? "仅自动段" : ACTIONS.size() + " 项顺序测试") + "开始");
		player.serverLevel().setDayTime(18000L);
	}

	private static void startAction(ServerPlayer player, int actionIndex) {
		currentAction = actionIndex;
		ServerLevel level = player.serverLevel();
		baseX = 300.5D;
		baseY = 100.0D;
		baseZ = 0.5D;
		player.teleportTo(level, baseX, baseY, baseZ, 0.0F, 0.0F);
		player.setXRot(28.0F);
		player.setHealth(player.getMaxHealth());
		// 测试世界的旧怪和旧光柱会干扰本次动作的伤害及清理断言。
		for (var entity : level.getEntities(player, player.getBoundingBox().inflate(64.0D),
				entity -> entity instanceof Enemy || entity instanceof ThreatVisualEntity)) {
			entity.discard();
		}
		DAMAGE.player = player;
		DAMAGE.ability = ACTIONS.get(actionIndex);
		DAMAGE.hits = 0;
		player.invulnerableTime = 0;
		LegendaryActionId action = ACTIONS.get(actionIndex);
		LegendaryActionRuntime.TestStartResult result =
				LegendaryActionRuntime.startTest(player, player, action);
		ThreatDevCheck.checkDetailed("传奇动作启动 " + action.id()
						+ "（" + (actionIndex + 1) + "/" + ACTIONS.size() + "）",
				result == LegendaryActionRuntime.TestStartResult.STARTED, "result=" + result);
		ThreatDevCheck.logDetailed("LEGENDARY_START action=" + action.id()
				+ " index=" + actionIndex);
	}

	private static void scenarioMove(ServerPlayer player, LegendaryActionId action, int phase) {
		ServerLevel level = player.serverLevel();
		if (action == LegendaryActionId.COLLAPSING_HORIZON && phase == 40) {
			player.teleportTo(level, baseX + 12.0D, baseY, baseZ, 0.0F, 0.0F);
		} else if (action == LegendaryActionId.LAIR_BREACH && phase == 30) {
			player.teleportTo(level, baseX + 6.0D, baseY, baseZ, 0.0F, 0.0F);
		} else if (action == LegendaryActionId.DOOM_CLOCK && phase == 20) {
			player.teleportTo(level, baseX + 10.0D, baseY, baseZ, 0.0F, 0.0F);
		} else if (action == LegendaryActionId.DRAGON_LAIR_PULSE && phase == 20) {
			// 预警期就站到对角线，避开四波正交缺口，不在首波到达时传送。
			player.teleportTo(level, baseX + 4.0D, baseY, baseZ - 4.0D, 0.0F, 0.0F);
		} else if (action == LegendaryActionId.DRAGONFALL_EDICT && phase == 20) {
			player.teleportTo(level, baseX, baseY + 11.0D, baseZ, 0.0F, 0.0F);
			player.setNoGravity(true);
		} else if (action == LegendaryActionId.DECAY_TIDE && phase == 40) {
			player.teleportTo(level, baseX + 6.0D, baseY, baseZ, 0.0F, 0.0F);
		} else if (action == LegendaryActionId.ECHO_SENTENCE && phase == 60) {
			player.invulnerableTime = 0;
			player.hurt(player.damageSources().playerAttack(player), 1.0F);
		}
	}

	private static void checkAtPhase(ServerPlayer player, LegendaryActionId action, int phase) {
		ServerLevel level = player.serverLevel();
		if (phase == capturePhase(action)) {
			capture(action);
			if (hasVisualProxy(action)) {
				List<ThreatVisualEntity> visuals = visualProxies(level, action);
				ThreatDevCheck.checkDetailed("传奇动作 " + action.id() + " 使用单个主视觉代理",
						visuals.size() == 1 && visuals.get(0).role() == ThreatVisualEntity.PRIMARY,
						"visualCount=" + visuals.size());
			}
		}
		if (action == LegendaryActionId.JADE_LIGHT && phase == 60) {
			ThreatDevCheck.checkDetailed("翠玉之光产生接触光柱",
					!level.getEntitiesOfClass(ThreatVisualEntity.class,
							player.getBoundingBox().inflate(32.0D)).isEmpty(), "no beam");
			checkHealthLoss(player, "翠玉之光接触并命中玩家");
		} else if (action == LegendaryActionId.MIRROR_STEP && phase == 50) {
			ThreatDevCheck.checkDetailed("镜界折跃移动施法者",
					player.position().distanceToSqr(baseX, baseY, baseZ) > 1.0D,
					"pos=" + player.position());
		} else if (action == LegendaryActionId.COLLAPSING_HORIZON && phase == 115) {
			checkHealthLoss(player, "天穹收束命中安全圈外目标");
		} else if (action == LegendaryActionId.LAIR_BREACH && phase == 110) {
			checkHealthLoss(player, "巢穴裂变按顺序命中裂口");
		} else if (action == LegendaryActionId.DOOM_CLOCK && phase == 115) {
			checkHealthLoss(player, "终末轮盘首扇区按目标方向引爆");
		} else if (action == LegendaryActionId.REVERSE_GRAVITY && phase == 65) {
			ThreatDevCheck.checkDetailed("逆重力场产生净上升",
					player.getY() > baseY + 0.5D, "y=" + player.getY());
		} else if (action == LegendaryActionId.LEGENDARY_RIPOSTE && phase == 25) {
			checkHealthLoss(player, "传奇反击完成固定中心冲击");
		} else if (action == LegendaryActionId.FRIGHTFUL_PRESENCE && phase == 55) {
			ThreatDevCheck.checkDetailed("巨龙威仪降低移动速度",
					player.getAttributeValue(Attributes.MOVEMENT_SPEED) < 0.1D,
					"speed=" + player.getAttributeValue(Attributes.MOVEMENT_SPEED));
		} else if (action == LegendaryActionId.DRAGON_LAIR_PULSE && phase == 115) {
			checkHealthLoss(player, "龙巢脉冲缺口外波次命中");
		} else if (action == LegendaryActionId.DRAGONFALL_EDICT && phase == 75) {
			checkHealthLoss(player, "龙威坠界压制高空目标");
		} else if (action == LegendaryActionId.DECAY_TIDE && phase == 75) {
			checkHealthLoss(player, "凋亡潮汐波次命中低空目标");
		} else if (action == LegendaryActionId.ECHO_SENTENCE && phase == 90) {
			checkHealthLoss(player, "回响判罪生成并结算延迟声波");
		}
		if (phase == ACTION_INTERVAL - 1) {
			if (action == LegendaryActionId.DRAGONFALL_EDICT) {
				player.setNoGravity(false);
			}
			if (action == LegendaryActionId.JADE_LIGHT) {
				ThreatDevCheck.checkDetailed("翠玉之光结束后清理专用实体",
						level.getEntitiesOfClass(ThreatVisualEntity.class,
								player.getBoundingBox().inflate(64.0D)).isEmpty(),
						"beam remains");
			}
			if (hasVisualProxy(action)) {
				ThreatDevCheck.checkDetailed("传奇动作 " + action.id() + " 淡出后清理视觉代理",
						visualProxies(level, action).isEmpty(), "visual remains");
			}
			completedActions++;
			ThreatDevCheck.logDetailed("LEGENDARY_DONE action=" + action.id());
		}
	}

	private static boolean hasVisualProxy(LegendaryActionId action) {
		return action != LegendaryActionId.JADE_LIGHT;
	}

	private static List<ThreatVisualEntity> visualProxies(ServerLevel level, LegendaryActionId action) {
		return level.getEntitiesOfClass(ThreatVisualEntity.class,
				new net.minecraft.world.phys.AABB(baseX, baseY, baseZ,
						baseX, baseY, baseZ).inflate(64.0D),
				visual -> action.id().equals(visual.visualId()));
	}

	private static int capturePhase(LegendaryActionId action) {
		return switch (action) {
			case JADE_LIGHT -> 50;
			case MIRROR_STEP -> 41;
			case COLLAPSING_HORIZON -> 60;
			case LAIR_BREACH -> 48;
			case DOOM_CLOCK -> 50;
			case REVERSE_GRAVITY -> 55;
			case LEGENDARY_RIPOSTE -> 21;
			case FRIGHTFUL_PRESENCE -> 37;
			case DRAGON_LAIR_PULSE -> 55;
			case DRAGONFALL_EDICT -> 55;
			case DECAY_TIDE -> 52;
			case ECHO_SENTENCE -> 68;
            case MAGNETIC_FIELD, BINDING_SEAL -> 50;
		};
	}

	private static void checkAutomaticTrigger(ServerPlayer player, int phase) {
		ServerLevel level = player.serverLevel();
		if (automaticBoss == null) {
			baseX = player.getX();
			baseY = player.getY();
			baseZ = player.getZ();
			automaticBoss = EntityType.ZOMBIE.create(level);
			if (automaticBoss == null) {
				ThreatDevCheck.checkDetailed("传奇动作自动触发：创建测试 Boss",
						false, "create 返回 null");
				finish(player);
				automaticBoss = null;
				return;
			}
			prepareBoss(automaticBoss, player, baseX + 8.0D, baseY, baseZ, LegendaryActionId.JADE_LIGHT);
			concurrentBoss = EntityType.ZOMBIE.create(level);
			prepareBoss(concurrentBoss, player, baseX - 8.0D, baseY, baseZ, LegendaryActionId.COLLAPSING_HORIZON);
			ThreatDevCheck.logDetailed("LEGENDARY_AUTO_START");
		}
		player.teleportTo(level, baseX, baseY, baseZ, player.getYRot(), player.getXRot());
		if (phase == 150) {
			logAutomaticBossState(player, phase);
			ThreatDevCheck.checkDetailed("传奇动作前 200 tick 不触发",
					LegendaryActionState.ready(automaticBoss,
							level.getGameTime()), "ready=false");
		} else if (phase == 210) {
			logAutomaticBossState(player, phase);
			automaticBossReadyAt = automaticBoss.getPersistentData()
					.getLong(LegendaryActionStateData.TAG_NEXT_READY);
			long now = level.getGameTime();
			ThreatDevCheck.checkDetailed("传奇动作连续战斗 200 tick 后自动触发",
					!LegendaryActionState.ready(automaticBoss, now),
					"ready=true nextReady=" + automaticBossReadyAt + " now=" + now);
			ThreatDevCheck.checkDetailed("传奇动作自动触发进入 600 tick 冷却",
					automaticBossReadyAt >= now + 500L,
					"nextReady=" + automaticBossReadyAt + " now=" + now);
		} else if (phase == 225) {
			player.invulnerableTime = 0;
			DAMAGE.killOwner = automaticBoss;
			DAMAGE.player = player;
		} else if (phase == 250) {
			ThreatDevCheck.checkDetailed("同刻致死回调结束光柱，另一个 Boss 会话仍运行",
					reentrantDeath && !automaticBoss.isAlive()
							&& automaticRunningActions(automaticBoss.getUUID()) == 0
							&& automaticRunningActions(concurrentBoss.getUUID()) == 1,
					"death=" + reentrantDeath + " second=" + automaticRunningActions(concurrentBoss.getUUID()));
			concurrentBoss.discard();
			automaticBoss.discard();
			automaticBoss = null;
			ThreatDevCheck.logDetailed("LEGENDARY_AUTO_DONE");
			finish(player);
		}
	}

	private static void prepareBoss(Zombie boss, ServerPlayer player,
			double x, double y, double z, LegendaryActionId action) {
		boss.moveTo(x, y, z);
		boss.setNoAi(true);
		boss.setPersistenceRequired();
		boss.setTarget(player);
		LegendaryActionStateData.setSelection(boss.getPersistentData(), action);
		MonsterScaler.scaleNow(boss, 20, MonsterScaler.Kind.BOSS, false);
		player.serverLevel().addFreshEntity(boss);
	}

	private static void logAutomaticBossState(ServerPlayer player, int phase) {
		ServerLevel level = player.serverLevel();
		ThreatDevCheck.logDetailed("LEGENDARY_AUTO_DIAG phase=" + phase
				+ " kind=" + MonsterScaler.kindOf(automaticBoss)
				+ " alive=" + automaticBoss.isAlive()
				+ " removed=" + automaticBoss.isRemoved()
				+ " target=" + automaticBoss.getTarget()
				+ " selection=" + LegendaryActionState.selection(automaticBoss)
				+ " combatTicks=" + automaticCombatTicks(automaticBoss.getUUID())
				+ " running=" + automaticRunningActions(automaticBoss.getUUID())
				+ " players=" + level.getPlayers(value -> value.isAlive()
						&& !value.isCreative() && !value.isSpectator()).size()
				+ " distance=" + automaticBoss.distanceTo(player));
	}

	@SuppressWarnings("unchecked")
	private static int automaticCombatTicks(java.util.UUID ownerId) {
		try {
			Field field = LegendaryActionRuntime.class.getDeclaredField("COMBAT_TICKS");
			field.setAccessible(true);
			Map<java.util.UUID, Integer> ticks =
					(Map<java.util.UUID, Integer>) field.get(null);
			return ticks.getOrDefault(ownerId, 0);
		} catch (ReflectiveOperationException exception) {
			return -1;
		}
	}

	@SuppressWarnings("unchecked")
	private static int automaticRunningActions(java.util.UUID ownerId) {
		try {
			Field field = LegendaryActionRuntime.class.getDeclaredField("BOSS_ACTIONS");
			field.setAccessible(true);
			Map<java.util.UUID, ?> actions = (Map<java.util.UUID, ?>) field.get(null);
			return actions.containsKey(ownerId) ? 1 : 0;
		} catch (ReflectiveOperationException exception) {
			return -1;
		}
	}

	private static void checkHealthLoss(ServerPlayer player, String label) {
		ThreatDevCheck.checkDetailed(label, DAMAGE.hits > 0, "技能来源命中=" + DAMAGE.hits);
	}

	public static final class DamageProbe {
		ServerPlayer player;
		LegendaryActionId ability;
		int hits;
		Zombie killOwner;

		@SubscribeEvent(priority = EventPriority.MONITOR)
		public void observe(LivingDamageEvent event) {
			if (event.getEntity() == player && killOwner != null
					&& event.getSource().getEntity() == killOwner && event.getAmount() > 0.0F) {
				Zombie boss = killOwner;
				killOwner = null;
				boss.kill();
				reentrantDeath = !boss.isAlive();
			}
			if (event.getEntity() != player || event.getSource().getEntity() != player
					|| event.getAmount() <= 0.0F || ability == null) {
				return;
			}
			var hit = ThreatHitContext.current(player, event.getSource());
			if (hit != null && hit.category() == ThreatCategory.LEGENDARY_ACTION
					&& ability.id().equals(hit.abilityId())) {
				hits++;
			}
		}
	}

	private static void capture(LegendaryActionId action) {
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> Screenshot.grab(client.gameDirectory,
				"st_legendary_" + action.id(), client.getMainRenderTarget(),
				message -> ThreatDevCheck.logDetailed(
						"传奇动作截图 " + action.id() + "：" + message)));
	}

	private static void finish(ServerPlayer player) {
		if (finished) {
			return;
		}
		MinecraftForge.EVENT_BUS.unregister(DAMAGE);
		player.level().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(previousDoMobSpawning, player.server);
		player.setInvulnerable(previousInvulnerable);
		player.setNoGravity(false);
		player.teleportTo(player.serverLevel(), baseX, baseY, baseZ, 0.0F, 0.0F);
		AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			maxHealth.setBaseValue(previousMaxHealth);
		}
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
		GameType restore = previousGameMode == null ? GameType.SURVIVAL : previousGameMode;
		player.setGameMode(restore);
		Minecraft client = Minecraft.getInstance();
		client.execute(() -> {
			client.options.hideGui = false;
			client.options.setCameraType(previousCameraType == null
					? CameraType.FIRST_PERSON : previousCameraType);
		});
		int expected = AUTO_ONLY ? 0 : ACTIONS.size();
		ThreatDevCheck.checkDetailed("传奇动作顺序段完整", completedActions == expected,
				"completed=" + completedActions + "/" + expected);
		ThreatDevCheck.logDetailed("传奇动作专项结束");
		finished = true;
	}
}
