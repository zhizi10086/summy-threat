package com.summy.threat.devcheck;

import com.summy.threat.legendary.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** 只编进开发自检包。各阶段由服务端游戏刻推进；客户端只注入本机按键并拍摄。 */
final class ControlDevCheck {
    private static volatile int clock;
    private static int start, presses, shotFrame;
    private static boolean orbited;
    private static volatile boolean sceneReady;
    private static Zombie caster;
    private static LegendaryActionContext context;
    private static LegendaryActionInstance action;
    private static Projectile shot;
    private static String shotId;
    private static float health;
    private static final String[] IDS = {"minecraft:arrow", "minecraft:spectral_arrow", "minecraft:arrow",
            "xtraarrows:diamond_arrow", "aether:golden_dart", "cataclysm:ender_guardian_bullet", "minecraft:arrow", "minecraft:arrow"};
    static void tick(ServerPlayer p, int t) throws Exception {
        var level = p.serverLevel();
        clock = t;
        if (t == 20) {
            // 旧测试档的出生点离场地较远；先为测试区提供区块票，等客户端收到地形后再启动分镜。
            for (int x = 17; x <= 20; x++) for (int z = -1; z <= 1; z++) level.setChunkForced(x, z, true);
            ThreatDevCheck.prepareWorld(p);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            p.setInvulnerable(false);
            p.getAbilities().invulnerable = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
            p.setHealth(p.getMaxHealth());
            p.removeAllEffects();
            p.teleportTo(level,300.5,100,.5,0,10);
            level.setDayTime(18000);
            level.setWeatherParameters(6000,0,false,false);
            for (var e: level.getEntities(p,p.getBoundingBox().inflate(32),v -> v instanceof LivingEntity)) e.discard();
            for (int x=286; x<=314; x++) for (int z=-10; z<=13; z++) for (int y=100;y<110;y++) {
                BlockPos b=new BlockPos(x,y,z);
                if (!level.isEmptyBlock(b)) level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
            }
            if (p.getAbilities().mayfly) throw new IllegalStateException("取证玩家未进入生存模式");
        }
        if (t == 32) {
            caster = EntityType.ZOMBIE.create(level);
            caster.moveTo(300.5,100,9.5,180,0);
            caster.setNoAi(true);
            caster.setPersistenceRequired();
            report(t, "casterAdded=" + level.addFreshEntity(caster) + " visible=" + caster.hasLineOfSight(p));
            caster.setTarget(p);
            Minecraft.getInstance().execute(() -> {
                var mc=Minecraft.getInstance();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.fov().set(100);
                mc.options.hideGui = false;
            });
        }
        if (t < 40) return;
        if (t == 60 || t == 345 || t == 410) {
            var id = t==60 ? LegendaryActionId.MAGNETIC_FIELD : LegendaryActionId.BINDING_SEAL;
            caster.setTarget(p);
            context = new LegendaryActionContext(level, caster, p, id, caster.position(), false);
            action = LegendaryActionRuntime.handlers().handler(id).orElseThrow().start(context);
            start=t;
            report(t,"start="+id+" accepted="+(action!=null));
        }
        if (action!=null) {
            if (!action.tick(context,t-start)) {
                action.stop(context,LegendaryActionInstance.StopReason.COMPLETED);
                report(t,"end="+context.action()+" age="+(t-start));
                action=null;
            }
        }
        if (t==80 || t==455 || t==535) report(t,"conflict="+LegendaryActionRuntime.startTest(p,p,LegendaryActionId.BINDING_SEAL));
        if (t>=110 && t<270 && (t-110)%20==0) {
            int i=(t-110)/20;
            shotId=IDS[i]+"-"+i;
            p.invulnerableTime=0;
            p.setHealth(p.getMaxHealth());
            health=p.getHealth();
            var type=BuiltInRegistries.ENTITY_TYPE.getOptional(new ResourceLocation(IDS[i])).orElse(null);
            if (type==null) { report(t,"missing="+shotId); return; }
            shot=(Projectile)type.create(level);
            shot.setOwner(i==6?p:caster);
            shot.setNoGravity(true);
            shot.setPos(i==6?300.5:291.5,101.05,i==6?.5:2.5);
            if (shot instanceof AbstractArrow arrow) {
                arrow.setBaseDamage(1);
                if (i==2 && arrow instanceof Arrow normal) normal.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.GLOWING,40));
            } else {
                shot.getClass().getMethod("setUp",int.class,double.class,double.class,double.class,double.class,double.class,double.class)
                        .invoke(shot,1,1d,0d,0d,291.5d,101.05d,2.5d);
            }
            if (i==7) level.setBlockAndUpdate(new BlockPos(293,101,2),Blocks.STONE.defaultBlockState());
            shot.setDeltaMovement(i==0?24:i==6?8:2,0,0);
            level.addFreshEntity(shot);
            report(t,"fire="+shotId+" class="+shot.getClass().getName()+" speed="+shot.getDeltaMovement().length());
        }
        if (shot!=null && t>110) {
            if ((t-110)%20==1 || MagneticFlight.marked(shot,p)) report(t,"track="+shotId+" pos="+shot.position()+" v="+shot.getDeltaMovement()+" marked="+MagneticFlight.marked(shot,p));
            if (shot.isRemoved() || (t-110)%20==19) {
                report(t,"result="+shotId+" loss="+(health-p.getHealth())+" pos="+shot.position()+" removed="+shot.isRemoved()+" glow="+p.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING));
                shot.discard();
                shot=null;
                p.removeAllEffects();
                p.teleportTo(level,300.5,100,.5,0,10);
            }
        }
        if (t==315) Minecraft.getInstance().execute(() -> {
            var mc=Minecraft.getInstance();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.fov().set(72);
        });
        if (t==369) p.teleportTo(level,302,100,.5,0,12);
        if (t==390) p.teleportTo(level,300.5,100,.5,0,12);
        if (t==404) {
            p.teleportTo(level,300.5,100,.5,0,12);
            p.getInventory().setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
        }
        if (t==420) p.sendSystemMessage(net.minecraft.network.chat.Component.literal("[验收] 聊天在缚印期间保留"));
        if (t==400 || t==460) {
            p.invulnerableTime=0;
            float before=p.getHealth();
            p.hurt(p.damageSources().mobAttack(caster),10);
            report(t,"combat loss="+(before-p.getHealth())+" bound="+TargetedAction.bound(p)+" v="+p.getDeltaMovement());
        }
        if (t==466) {
            p.push(1,1,1);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LEVITATION,20));
        }
        if (t>=440 && t<=535 && t%5==0) report(t,"bound="+TargetedAction.bound(p)+" pos="+p.position());
        if (t==665) caster.discard();
        if (t==730) {
            for (int x = 17; x <= 20; x++) for (int z = -1; z <= 1; z++) level.setChunkForced(x, z, false);
            report(t,"finished");
        }
    }
    static boolean waitingForScene(int serverTick) { return serverTick == 31 && !sceneReady; }

    static void client(Minecraft mc) {
        if (!sceneReady && clock >= 20 && mc.screen == null && mc.player.getX() > 285
                && mc.level.hasChunkAt(BlockPos.containing(300.5, 100, .5))) {
            sceneReady = true;
            report(clock, "client scene ready");
        }
        int t=clock;
        if (t>=480 && t<527 && t>=presses+4 && SealClient.locked(mc.player)) {
            presses=t;
            int index=(t-480)/4;
            (index%2==0?mc.options.keyLeft:mc.options.keyRight).setDown(true);
        } else if (t>=480 && t<=540) {
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
        }
        if (t >= 477 && t < 494 && !orbited && SealClient.locked(mc.player)) {
            orbited = true;
            SealClient.orbit(430, 75);
        }
    }

    // 渲染完成后按真实状态分段取证，避免服务端和渲染线程错开时拍到上一帧。
    static void captureHud(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;
        int t = clock, units = SealClient.units();
        boolean held = SealClient.locked(mc.player), cameraActive = SealClient.controlled();
        String name = switch (shotFrame) {
            case 0 -> t >= 425 && t < 441 && !held ? "01-before" : null;
            case 1 -> t >= 458 && t < 475 && held ? "02-bound" : null;
            case 2 -> t >= 487 && t < 530 && held && orbited && units >= 20 ? "03-orbit-progress" : null;
            case 3 -> t >= 492 && t < 550 && SealClient.successful() ? "04-escaped" : null;
            case 4 -> t >= 545 && t < 665 && !held && !cameraActive ? "05-restored" : null;
            default -> null;
        };
        if (name == null) return;
        shotFrame++;
        var camera = mc.gameRenderer.getMainCamera();
        String state = name + " view=" + mc.options.getCameraType() + " locked=" + held + " cameraActive=" + cameraActive
                + " progress=" + units + " cameraYaw=" + camera.getYRot() + " playerYaw=" + mc.player.getYRot()
                + " health=" + mc.player.getHealth();
        ThreatDevCheck.checkDetailed("缚印取证 " + name,
                mc.options.getCameraType() == (cameraActive ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON), state);
        Screenshot.grab(mc.gameDirectory, "seal-hud-" + name + ".png", mc.getMainRenderTarget(), msg -> report(t, msg.getString()));
        report(t, state);
    }

    static void finish() {
        ThreatDevCheck.checkDetailed("缚印分段证据齐全", shotFrame == 5, "screenshots=" + shotFrame + "/5");
    }
    private static void report(int t,String msg) { ThreatDevCheck.logDetailed("CONTROL t="+t+" "+msg); }
}
