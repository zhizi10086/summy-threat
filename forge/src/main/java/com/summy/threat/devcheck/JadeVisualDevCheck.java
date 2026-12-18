package com.summy.threat.devcheck;

import com.summy.threat.SummyThreat;
import com.summy.threat.legendary.LegendaryActionContext;
import com.summy.threat.legendary.LegendaryActionInstance;
import com.summy.threat.legendary.LegendaryActionId;
import com.summy.threat.legendary.LegendaryActionRuntime;
import com.summy.threat.legendary.JadeSurfaceLight;
import com.summy.threat.legendary.ThreatVisualEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** 服务器只发出拍摄请求；渲染线程在同一帧内选择图层并截图。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class JadeVisualDevCheck {
    private static final boolean CHECK = Boolean.getBoolean("summy_threat.jadevfxcheck");
    static final boolean FOLLOW_UP = Boolean.getBoolean("summy_threat.jadeFollowUp");
    static final boolean CULL_CHECK = Boolean.getBoolean("summy_threat.jadeCullCheck");
    private static final int PERF_START = 140, PERF_SPAN = 110, GROUPS = 7;
    private static org.joml.Vector3f modelView;
    private static final String MASK_PROPERTY = "summy_threat.jadevfxLayer";
    private static final Queue<Capture> PENDING = new ConcurrentLinkedQueue<>();
    private static Capture current;
    private static Zombie target;
    private static final java.util.List<Running> actions = new java.util.ArrayList<>();
    private static final java.util.List<Zombie> actors = new java.util.ArrayList<>();
    private static volatile int clock;
    private static int perfGroup = -1;
    private static final java.util.ArrayList<Long> intervals = new java.util.ArrayList<>();
    private static long previous;
    private static boolean pack;
    private static int frames;
    private record Running(LegendaryActionContext context, LegendaryActionInstance action, int start) { }


    private JadeVisualDevCheck() { }

    static void tick(ServerPlayer player, int tick) {
        clock = tick;
        ServerLevel level = player.serverLevel();
        if (tick == 20) {
            ThreatDevCheck.prepareWorld(player);
            // 清理旧自检场景，整面石墙分别验证柱脚、中段和顶部受光。
            for (int x = 292; x <= 318; x++) {
                for (int z = -8; z <= 8; z++) {
                    for (int y = 100; y <= 120; y++) {
                        BlockPos position = new BlockPos(x, y, z);
                        if (!level.isEmptyBlock(position)) level.setBlockAndUpdate(position, Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (int x = 299; x <= 314; x++) {
                for (int y = 100; y <= 116; y++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, 3), Blocks.STONE.defaultBlockState());
                }
            }
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            var abilities = player.getAbilities();
            abilities.invulnerable = true;
            abilities.mayfly = true;
            abilities.flying = true;
            player.onUpdateAbilities();
            player.teleportTo(level, 302.5, 104.55, -15.5, -14.04F, .59F);
            for (var rule : java.util.List.of(GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DAYLIGHT)) {
                level.getGameRules().getRule(rule).set(false, player.server);
            }
            level.setDayTime(18000);
            level.setWeatherParameters(6000, 0, false, false);
            ThreatDevCheck.logDetailed("JADE_VFX_SETUP worldTime=18000 weather=clear wall=z3 target=306.5,100,0.5");
            Minecraft.getInstance().execute(() -> {
                Minecraft client = Minecraft.getInstance();
                client.options.hideGui = true;
                client.options.setCameraType(CameraType.FIRST_PERSON);
                client.options.fov().set(52);
                client.options.fovEffectScale().set(0D);
            });
        }
        if (CULL_CHECK) {
            culling(player, tick);
            return;
        }
        if (tick == 40) {
            for (var entity : level.getEntities(player, player.getBoundingBox().inflate(64),
                    value -> value instanceof net.minecraft.world.entity.monster.Enemy || value instanceof ThreatVisualEntity)) {
                entity.discard();
            }
            view(player, 306.5, 106.45, -2.9, 0, 62);
            target = actor(player, 306.5);
            start(player, target, tick);
        }
        if (tick == 54 || tick == 67) capture(tick, "warning_" + tick, "combined");
        if (tick == 76) capture(tick, "floor", "ground");
        if (tick == 78) view(player, 304, 102.51, -4.1, -28.52F, 11);
        if (tick == 84) capture(tick, "touch", "combined");
        if (tick == 85) capture(tick, "touch_only", "contact");
        if (tick == 86) capture(tick, "miss", "strike");
        if (tick == 88) target.setInvulnerable(false);
        if (tick >= 90 && tick <= 96) capture(tick, "hit_" + tick, "combined");
        if (tick == 102 || tick == 103) capture(tick, "strike_" + tick, "strike");
        if (tick == 106) {
            target.setInvulnerable(true);
            target.clearFire();
            view(player, 308.5, 106.45, -3.5, 0, 57);
        }
        if (tick >= 114 && tick <= 125) target.teleportTo(306.5 + .36 * (tick - 113), 100, .5);
        if (tick >= 112 && tick <= 140) capture(tick, "move_" + tick, tick == 127 ? "ground" : "combined");
        if (FOLLOW_UP) {
            followUp(player, tick);
            advance(tick);
            return;
        }
        if (tick == 148) {
            target.teleportTo(306.5, 100, .5);
            view(player, 302.5, 106.17, -15.5, -14.04F, .59F);
        }
        if (tick == 180) capture(tick, "combined", "combined");
        if (tick == 183) setOcclusionWall(level, true);
        if (tick == 195) capture(tick, "blocked", "combined");
        if (tick == 196) capture(tick, "control", "off");
        if (tick == 201) {
            setOcclusionWall(level, false);
            view(player, 304.02, 111.26, -4.10, -28.33F, -4.81F);
        }
        if (tick == 225) capture(tick, "orb", "combined");
        if (tick >= 229 && tick <= 241) capture(tick, "exit_" + tick, "combined");
        if (tick == 252) {
            clearActors();
            view(player, 306.5, 101.62, .5, 0, 11);
            start(player, player, tick);
        }
        if (tick == 274 || tick == 299) capture(tick, "first_" + tick, "combined");
        if (tick == 300) capture(tick, "first_control", "off");
        if (tick == 312) view(player, 307.8, 101.62, .5, 0, 11);
        if (tick == 314) capture(tick, "first_side", "combined");
        if (tick == 323) view(player, 307.8, 101.62, .5, 0, 68);
        if (tick == 332) capture(tick, "first_down", "combined");
        if (tick == 342) {
            stopActions();
            view(player, 302.5, 106.17, -15.5, -14.04F, .59F);
            // 各档使用相同的八个实体，避免把新增模型开销算作光束成本。
            for (int i = 0; i < 8; i++) actor(player, 301.25 + 1.5 * i);
        }
        for (int i = 0; i < 4; i++) {
            int begin = 350 + i * 125, count = new int[]{0, 1, 4, 8}[i];
            if (tick == begin) {
                stopActions();
                for (int k = 0; k < count; k++) start(player, actors.get(k), tick);
            }
            if (tick == begin + 40) capture(tick, "perf_" + count, "combined");
        }
        if (tick == 850) {
            stopActions();
            clearActors();
            Minecraft.getInstance().execute(() -> shaders(true));
        }
        if (tick == 917 || tick == 1110) {
            stopActions();
            clearActors();
            target = actor(player, 306.5);
            start(player, target, tick);
        }
        if (tick == 977 || tick == 1159) {
            capture(tick, "pack_" + tick, "combined");
            capture(tick, "pack_off_" + tick, "off");
        }
        if (tick == 989) setOcclusionWall(level, true);
        if (tick == 1015) {
            capture(tick, "pack_blocked", "combined");
            capture(tick, "pack_blocked_control", "off");
        }
        if (tick == 1024) {
            setOcclusionWall(level, false);
            view(player, 306.5, 106.45, -2.9, 0, 62);
        }
        if (tick == 1045) capture(tick, "pack_floor", "combined");
        if (tick == 1055) {
            stopActions();
            clearActors();
            view(player, 302.5, 106.17, -15.5, -14.04F, .59F);
            Minecraft.getInstance().execute(() -> shaders(false));
        }
        if (tick == 1180) {
            stopActions();
            clearActors();
        }
        advance(tick);
    }

    // 定向复验：沿用上一轮直线移动的场地和时间，再追加折返、独立施法者与远处退场。
    private static void followUp(ServerPlayer player, int tick) {
        if (tick >= 141 && tick <= 152) target.teleportTo(310.82 - .36 * (tick - 140), 100, .5);
        if (tick >= 153 && tick <= 158) target.teleportTo(306.5 + .36 * (tick - 152), 100, .5);
        if (tick >= 141 && tick <= 169) capture(tick, "turn_" + tick, tick == 155 ? "ground" : "combined");
        if (tick == 177) target.teleportTo(306.5, 100, .5);
        if (tick == 202) view(player, 304.02, 111.26, -4.10, -28.33F, -4.81F);
        if (tick >= 229 && tick <= 238) capture(tick, "near_" + tick, "combined");
        if (tick == 252) {
            stopActions();
            clearActors();
            // 玩家仅扩充生命储备，不提供护甲、吸收或抗性。保留原版受击晃动和火焰。
            player.getInventory().clearContent();
            player.removeAllEffects();
            player.setAbsorptionAmount(0);
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            player.setHealth(player.getMaxHealth());
            player.serverLevel().getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, player.server);
            view(player, 306.5, 101.62, .5, 0, 11);
            Zombie caster = actor(player, 300.5);
            caster.getPersistentData().putInt(com.summy.threat.scaling.MonsterScaler.TAG_TL, 20);
            caster.setTarget(player);
            start(caster, player, tick);
        }
        if (tick == 286) capture(tick, "protected", "combined");
        if (tick == 288) {
            player.setInvulnerable(false);
            player.getAbilities().invulnerable = false;
            player.getAbilities().flying = false;
            player.getAbilities().mayfly = false;
            player.onUpdateAbilities();
        }
        if (tick == 300) view(player, 306.5, 101.62, .5, 0, 68);
        if (tick >= 290 && tick <= 309) {
            capture(tick, "hurt_" + tick, "combined");
            if (tick == 294 || tick == 304) capture(tick, "control_" + tick, "off");
        }
        if (tick == 310) {
            stopActions();
            clearActors();
            player.clearFire();
            player.setInvulnerable(true);
            player.getAbilities().invulnerable = true;
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            view(player, 306.5, 106.1, -29.5, 0, 0);
        }
        if (tick == 325) {
            target = actor(player, 306.5);
            start(player, target, tick);
        }
        if (tick >= 514 && tick <= 523) capture(tick, "far_" + tick, "combined");
        if (tick == 535) {
            stopActions();
            clearActors();
        }
    }

    // 同一世界、同一批模型。两组只切换渲染筛选，八束上限和动作时间轴不变。
    private static void culling(ServerPlayer player, int tick) {
        if (tick == 40) {
            for (var entity : player.serverLevel().getEntities(player, player.getBoundingBox().inflate(64),
                    value -> value instanceof net.minecraft.world.entity.monster.Enemy || value instanceof ThreatVisualEntity)) {
                entity.discard();
            }
            view(player, 306.5, 106.1, -15.5, 0, 0);
            for (int i = 0; i < 8; i++) actor(player, 301.25 + 1.5 * i);
            for (int i = 0; i < 8; i++) actor(player, 301.25 + 1.5 * i).teleportTo(301.25 + 1.5 * i, 100, -25.5);
        }
        if (tick == 50) start(player, actors.get(3), tick);
        // 预热复用第 80 刻无敌、第 90 刻实扣的断言。计时前恢复固定无敌靶。
        if (tick == 88) actors.get(3).setInvulnerable(false);
        if (tick == 94) {
            actors.get(3).setInvulnerable(true);
            actors.get(3).clearFire();
        }
        if (tick == 112) stopActions();
        int local = tick - PERF_START;
        if (local >= 0 && local < PERF_SPAN * GROUPS) {
            int group = local / PERF_SPAN;
            if (local % PERF_SPAN == 0) {
                stopActions();
                if (group > 0) {
                    int from = group == 3 || group == 4 ? 0 : 8;
                    for (int i = from; i < from + 8; i++) start(player, actors.get(i), tick);
                    if (group >= 5) start(player, actors.get(3), tick);
                }
            }
            if (local % PERF_SPAN == 42) capture(tick, "group_" + group, "combined");
        }
        if (tick == 920) {
            stopActions();
            clearActors();
            target = actor(player, 306.5);
            start(player, target, tick);
        }
        if (tick == 972 || tick == 1044) compare(tick, "whole_" + tick);
        if (tick == 978) view(player, 306.5, 106.1, -15.5, -45, 0);
        if (tick == 990) {
            compare(tick, "wall");
            capture(tick, "wall_dark", "off");
            capture(tick, "wall_axis", "axis-light");
        }
        if (tick == 995) view(player, 306.5, 106.1, -15.5, 180, 0);
        if (tick == 1006) capture(tick, "away", "combined");
        if (tick == 1010) view(player, 306.5, 106.1, -15.5, -40, 0);
        if (tick == 1021) compare(tick, "edge");
        if (tick == 1025) view(player, 302.5, 106.17, -15.5, -14.04F, .59F);
        if (tick == 1050) {
            stopActions();
            clearActors();
            view(player, 306.5, 101.62, .5, 0, 0);
            Zombie caster = actor(player, 300.5);
            caster.getPersistentData().putInt(com.summy.threat.scaling.MonsterScaler.TAG_TL, 20);
            caster.setTarget(player);
            start(caster, player, tick);
        }
        if (tick == 1095) view(player, 306.5, 101.62, 10.5, 0, 0);
        if (tick == 1102) {
            compare(tick, "first");
            capture(tick, "first_dark", "off");
        }
        if (tick == 1112) {
            stopActions();
            view(player, 302.5, 106.17, -15.5, -14.04F, .59F);
            Minecraft.getInstance().execute(() -> shaders(true));
        }
        if (tick == 1185 || tick == 1350) {
            target = actor(player, 306.5);
            start(player, target, tick);
        }
        if (tick == 1240 || tick == 1410) compare(tick, "pack_" + tick);
        if (tick == 1248) setOcclusionWall(player.serverLevel(), true);
        if (tick == 1268) {
            capture(tick, "blocked", "combined");
            capture(tick, "blocked_dark", "off");
        }
        if (tick == 1280 || tick == 1420) {
            stopActions();
            clearActors();
            if (tick == 1280) {
                setOcclusionWall(player.serverLevel(), false);
                Minecraft.getInstance().execute(() -> shaders(false));
            }
        }
        advance(tick);
    }

    private static void advance(int tick) {
        for (Running run : actions) {
            var victim = run.context.target();
            float before = victim.getHealth();
            boolean active = run.action.tick(run.context, tick - run.start);
            if (!active && tick == run.start + 190) run.action.stop(run.context, LegendaryActionInstance.StopReason.COMPLETED);
            if (FOLLOW_UP && victim instanceof ServerPlayer player && (tick == 282 || tick == 292 || tick == 302)) {
                boolean immune = player.isInvulnerable() || player.getAbilities().invulnerable;
                boolean landed = player.getHealth() < before;
                ThreatDevCheck.checkDetailed("第一人称结算 " + tick, tick == 282 ? immune && !landed : !immune && landed,
                        "hp=" + before + "->" + player.getHealth() + " immune=" + immune + " fire=" + player.isOnFire()
                                + " caster=" + run.context.owner().getId() + " player=" + player.getId());
            }
            if (tick <= 112 && (tick % 10 == 0 || victim.getHealth() != before)) {
                ThreatDevCheck.logDetailed("JADE_SETTLE tick=" + tick + " hp=" + before + "->" + victim.getHealth()
                        + " protected=" + victim.isInvulnerable() + " at=" + victim.position());
                if (tick == 80 || tick == 90) ThreatDevCheck.checkDetailed("触地与命中分离 " + tick,
                        tick == 80 ? before == victim.getHealth() : victim.getHealth() < before, "hp=" + victim.getHealth());
            }
        }
    }

    private static void view(ServerPlayer player, double x, double eyeY, double z, float yaw, float pitch) {
        player.teleportTo(player.serverLevel(), x, eyeY - 1.62, z, yaw, pitch);
    }

    private static Zombie actor(ServerPlayer player, double x) {
        Zombie zombie = java.util.Objects.requireNonNull(EntityType.ZOMBIE.create(player.serverLevel()));
        zombie.moveTo(x, 100, .5, 0F, 0F);
        zombie.setBaby(false);
        zombie.setNoAi(true);
        zombie.setInvulnerable(true);
        zombie.setPersistenceRequired();
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10000);
        zombie.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        player.serverLevel().addFreshEntity(zombie);
        zombie.setHealth(zombie.getMaxHealth());
        actors.add(zombie);
        return zombie;
    }

    // 走正式动作处理器，测试上下文允许指定无 AI 靶；显式推进年龄以便同服并发多个实例。
    private static void start(net.minecraft.world.entity.LivingEntity owner, net.minecraft.world.entity.LivingEntity victim, int tick) {
        var id = LegendaryActionId.JADE_LIGHT;
        var context = new LegendaryActionContext((ServerLevel) owner.level(), owner, victim, id, owner.position(), true);
        var action = LegendaryActionRuntime.handlers().handler(id).orElseThrow().start(context);
        ThreatDevCheck.checkDetailed("翠玉之光启动", action != null, "tick=" + tick + " target=" + victim.getId());
        if (action != null) actions.add(new Running(context, action, tick));
    }

    private static void stopActions() {
        for (Running run : actions) run.action.stop(run.context, LegendaryActionInstance.StopReason.CANCELLED);
        actions.clear();
    }

    private static void clearActors() {
        actors.forEach(Zombie::discard);
        actors.clear();
    }

    private static void shaders(boolean enabled) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("oculus")) return;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            Object config = api.getMethod("getConfig").invoke(iris);
            Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig").getMethod("setShadersEnabledAndApply", boolean.class)
                    .invoke(config, enabled);
            pack = (boolean) api.getMethod("isShaderPackInUse").invoke(iris);
            ThreatDevCheck.checkDetailed("光影切换", pack == enabled, "requested=" + enabled + " active=" + pack);
        } catch (ReflectiveOperationException | LinkageError failed) {
            ThreatDevCheck.checkDetailed("光影切换", false, failed.toString());
        }
    }

    // 统计同一进程内帧首到下一帧首的间隔，包含交换等待，去掉起手、截图及切换时间。
    private static void sampleFrames() {
        int local = clock - 350;
        int group = local >= 0 && local < 500 && local % 125 >= 55 && local % 125 < 120 ? local / 125 : -1;
        if (CULL_CHECK) {
            local = clock - PERF_START;
            int slot = local >= 0 && local < GROUPS * PERF_SPAN ? local / PERF_SPAN : -1;
            group = slot >= 0 && local % PERF_SPAN >= 55 && local % PERF_SPAN < 106 ? slot : -1;
            // 0 空场。1/2 背后，3/4 正面，5/6 混合。奇数全屏对照，偶数裁剪。
            boolean baseline = slot > 0 && (slot & 1) != 0;
            if (baseline != Boolean.getBoolean("summy_threat.jadeUnculled")) {
                System.setProperty("summy_threat.jadeUnculled", Boolean.toString(baseline));
            }
        }
        if (group != perfGroup) {
            if (perfGroup >= 0) {
                ThreatDevCheck.logDetailed("JADE_TIMES group=" + perfGroup + " ns=" + intervals + " " + JadeSurfaceLight.devcheckState());
            }
            intervals.clear();
            previous = 0;
            perfGroup = group;
        }
        if (group >= 0) {
            long now = System.nanoTime();
            if (previous != 0) intervals.add(now - previous);
            previous = now;
        }
    }

    private static void setOcclusionWall(ServerLevel level, boolean enabled) {
        for (int x = 304; x <= 308; x++) {
            for (int y = 100; y <= 114; y++) {
                level.setBlockAndUpdate(new BlockPos(x, y, -4),
                        (enabled ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            }
        }
    }

    private static void capture(int tick, String label, String layer) {
        PENDING.add(new Capture(tick, label, layer));
    }

    private static void compare(int tick, String label) {
        capture(tick, label, "combined");
        capture(tick, label + "_full", "combined");
    }

    // 从目标模型即将绘制时的真实视图矩阵取原点，不重复调用待验证的锁定圈算法。
    @SubscribeEvent
    public static void model(net.minecraftforge.client.event.RenderLivingEvent.Pre<?, ?> event) {
        if (FOLLOW_UP && current != null && event.getEntity() instanceof Zombie) {
            modelView = event.getPoseStack().last().pose().getTranslation(new org.joml.Vector3f());
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!CHECK) return;
        Minecraft client = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START) {
            sampleFrames();
            frames++;
            modelView = null;
            current = client.level != null && client.screen == null ? PENDING.poll() : null;
            // 性能计时结束后单独取一帧全屏对照。相邻画面同机位，动画仍随实际时间推进。
            if (CULL_CHECK && clock >= PERF_START + GROUPS * PERF_SPAN && current != null && current.label.endsWith("_full")) {
                System.setProperty("summy_threat.jadeUnculled", "true");
            }
            System.setProperty(MASK_PROPERTY, current == null ? "combined" : current.layer);
            return;
        }
        if (current == null || client.level == null || client.screen != null) return;
        Capture request = current;
        current = null;
        var framebuffer = client.getMainRenderTarget();
        var camera = client.gameRenderer.getMainCamera();
        String phase = "absent";
        for (var entity : client.level.entitiesForRendering()) {
            if (entity instanceof ThreatVisualEntity visual && LegendaryActionId.JADE_LIGHT.id().equals(visual.visualId())) {
                phase = visual.phase() + ":" + visual.progress() + " entity=" + visual.position() + " offset=" + visual.offset();
                break;
            }
        }
        String evidence = "JADE_VFX_CAPTURE label=" + request.label + " mask=" + request.layer
                + " unculled=" + Boolean.getBoolean("summy_threat.jadeUnculled")
                + " requestTick=" + request.tick + " gameTime=" + client.level.getGameTime()
                + " frame=" + frames + " pack=" + pack + " phase=" + phase + " resolution=" + framebuffer.width + "x" + framebuffer.height
                + " camera=" + camera.getPosition() + " yaw=" + camera.getYRot() + " pitch=" + camera.getXRot()
                + (modelView == null ? "" : " modelView=" + modelView.x + "," + modelView.y + "," + modelView.z)
                + (client.player == null ? "" : " health=" + client.player.getHealth() + " hurt=" + client.player.hurtTime
                        + " burning=" + client.player.isOnFire())
                + " first=" + !camera.isDetached() + " master=" + client.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER) + " " + JadeSurfaceLight.devcheckState();
        Screenshot.grab(client.gameDirectory, (CULL_CHECK ? "st_jade_vfx_r14_" : FOLLOW_UP ? "st_jade_vfx_r13_" : "st_jade_vfx_r12_") + request.label + ".png", framebuffer,
                message -> ThreatDevCheck.logDetailed(evidence + " result=" + message.getString()));
    }

    private record Capture(int tick, String label, String layer) { }
}
