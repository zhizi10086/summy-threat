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
    private static int captured, start, presses;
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
            caster = EntityType.ZOMBIE.create(level);
            caster.moveTo(300.5,100,9.5,180,0);
            caster.setNoAi(true);
            caster.setPersistenceRequired();
            level.addFreshEntity(caster);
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
        if (t==404) p.teleportTo(level,300.5,100,.5,0,12);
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
        if (t==730) report(t,"finished");
    }
    static void client(Minecraft mc) {
        int t=clock;
        if (t>=480 && t<527 && t>=presses+4 && SealClient.locked(mc.player)) {
            presses=t;
            int index=(t-480)/4;
            (index%2==0?mc.options.keyLeft:mc.options.keyRight).setDown(true);
        } else if (t>=480 && t<=540) {
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
        }
        if (captured!=t && (t==86 || t==105 || t==135 || t==175 || t==370 || t==378 || t==433 || t==455 || t==476 || t==496 || t==506 || t==530)) {
            captured=t;
            String name="control-"+t+".png";
            Screenshot.grab(mc.gameDirectory,name,mc.getMainRenderTarget(), msg -> report(t,"capture="+name));
            report(t,"camera="+mc.options.getCameraType()+" locked="+SealClient.locked(mc.player));
        }
    }
    private static void report(int t,String msg) { ThreatDevCheck.logDetailed("CONTROL t="+t+" "+msg); }
}
