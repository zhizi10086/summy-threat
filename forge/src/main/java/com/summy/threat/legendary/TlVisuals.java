package com.summy.threat.legendary;

import com.summy.threat.SummyThreat;
import com.summy.threat.network.TlSignal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static com.summy.threat.legendary.MotionRenderer.Kind.*;
import static java.lang.Math.*;

/** 普通 TL 第一批：落点独立留存；相位由观察者的可见性边沿决定；狂怒只读真实修正。 */
@Mod.EventBusSubscriber(modid=SummyThreat.MOD_ID, value=Dist.CLIENT)
public final class TlVisuals {
    private TlVisuals() {}
    private static final List<TlSignal> arrivals = new ArrayList<>();
    private static final Map<LivingEntity,State> states = new IdentityHashMap<>();
    // 记录客户端实体最近接受的普通信号，阻止旧包在状态清理后重新激活。
    private static final Map<LivingEntity,SignalStamp> signalHistory = new IdentityHashMap<>();
    private static final long NEVER = -100000;
    private static final class State {
        long phase=NEVER, reveal=NEVER, rise=NEVER, flash=NEVER, exit=NEVER, resume=NEVER;
        boolean active, hidden, folded;
        Vec3 oldPoint, newPoint;
        float oldYaw, newYaw;
    }

    private record SignalStamp(long tick, TlSignal.Type type) {}

    // 服务端刻单调前进；同刻冲突时结束信号优先，避免开始包覆盖结束状态。
    private static boolean stale(LivingEntity entity, TlSignal packet) {
        var previous=signalHistory.get(entity);
        if(previous==null)return false;
        if(packet.tick()<previous.tick())return true;
        return packet.tick()==previous.tick()
                && previous.type()==TlSignal.Type.EXIT
                && packet.type()!=TlSignal.Type.EXIT;
    }

    private static void remember(LivingEntity entity, TlSignal packet) {
        signalHistory.put(entity,new SignalStamp(packet.tick(),packet.type()));
    }

    private static LivingEntity resolve(TlSignal p) {
        var level=Minecraft.getInstance().level;
        return level!=null && level.getEntity(p.id()) instanceof LivingEntity m && m.isAlive()
                && m.getUUID().equals(p.uuid()) ? m : null;
    }
    private static boolean hidden(LivingEntity m) {
        var player=Minecraft.getInstance().player;
        return player==null || m.isInvisibleTo(player);
    }
    public static void accept(TlSignal packet) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || !mc.level.dimension().location().equals(packet.dimension()))return;
        long now=mc.level.getGameTime(), start=min(now,packet.tick());
        if(packet.type()==TlSignal.Type.ARRIVAL){
            if(now-start<20)arrivals.add(packet);
            return;
        }
        var m=resolve(packet);
        if(m==null)return;
        if(stale(m,packet))return;
        remember(m,packet);
        var s=states.computeIfAbsent(m,ignored->new State());
        switch(packet.type()){
            case PHASE -> {
                // 消息先于原版隐身标志同步。冻结此时的旧点，等本观察者真的看不见才折入。
                if(!hidden(m) && !s.folded){
                    s.oldPoint=m.getPosition(mc.getFrameTime());s.oldYaw=m.yBodyRot;s.phase=start;
                }
            }
            case ENTER,RESUME -> {
                if(s.active)return;
                s.active=true;s.exit=NEVER;s.rise=start;
                boolean seen=packet.type()==TlSignal.Type.ENTER && !hidden(m);
                s.resume=seen?NEVER:start;
                if(seen && start-s.flash>=30)s.flash=start;
            }
            case EXIT -> {
                if(s.active){s.active=false;s.exit=hidden(m)?NEVER:start;}
            }
            default -> {}
        }
    }

    // 用客户端刻观察显隐，不要求目标始终在视锥里。原版续隐不按预计时长伪造显形。
    private static boolean advance(LivingEntity m,State s,long now) {
        var mc=Minecraft.getInstance();
        if(!m.isAlive() || m.level()!=mc.level || mc.level.getEntity(m.getId())!=m)return true;
        boolean invisible=hidden(m);
        if(invisible){
            s.reveal=NEVER;s.exit=NEVER;
            if(s.oldPoint!=null && !s.folded){s.folded=true;s.phase=now;}
        }else{
            if(s.folded){
                s.folded=false;s.newPoint=m.getPosition(mc.getFrameTime());s.newYaw=m.yBodyRot;
                s.reveal=now;s.oldPoint=null;
            }else if(now-s.phase>5)s.oldPoint=null;
            if(s.hidden && s.active)s.resume=now;
        }
        s.hidden=invisible;
        return !s.active && s.oldPoint==null && now-s.reveal>=8 && now-s.exit>=4 && now-s.flash>=30;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END || !pending())return;
        var level=Minecraft.getInstance().level;
        if(level==null){clear();return;}
        long now=level.getGameTime();
        TlResults.tick(now);
        arrivals.removeIf(a->!a.dimension().equals(level.dimension().location()) || now-a.tick()>=20);
        states.entrySet().removeIf(e->advance(e.getKey(),e.getValue(),now));
        signalHistory.entrySet().removeIf(e->e.getKey().level()!=level
                || !e.getKey().isAlive() || level.getEntity(e.getKey().getId())!=e.getKey());
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload e){if(e.getLevel().isClientSide())clear();}
    private static void clear(){TlResults.clear();states.clear();arrivals.clear();signalHistory.clear();}
    static boolean pending(){return TlResults.pending() || !states.isEmpty() || !arrivals.isEmpty() || !signalHistory.isEmpty();}

    record Paint(double age,double yaw,double width,double height,int seed,double hot,double strength,double tail){
        double gain(MotionRenderer.Kind kind){return switch(kind){
            case AID -> 1.13*cut(2,16,age);
            case FOLD,REVEAL -> .78*cut(0,kind==FOLD?5:8,age);
            case FURY -> .23*strength+.68*hot;
            default -> 0;
        };}
        Vec3 light(MotionRenderer.Part p){return switch(p.kind){
            case AID -> p.a.add(0,.23,0);
            case FURY -> p.a.add(-sin(yaw)*.38,1.25*height/1.95,cos(yaw)*.38);
            default -> p.a.add(0,height*.51,0);
        };}
    }
    static boolean collect(RenderLevelStageEvent event,VfxViewport view,Matrix4f rotation,MultiBufferSource.BufferSource buffers){
        var mc=Minecraft.getInstance();float partial=event.getPartialTick();
        double now=mc.level.getGameTime()+(double)partial;
        int first=MotionRenderer.frames.size();
        for(var a:arrivals){
            double age=max(0,now-a.tick());if(age>=20)continue;
            submit(event,view,AID,a.ground(),null,age,0,a.seed(),0,1,0);
            var owner=resolve(a);
            if(age<12 && owner!=null && !hidden(owner))submit(event,view,SOUL,owner.getPosition(partial),owner,age,
                    Mth.rotLerp(partial,owner.yBodyRotO,owner.yBodyRot),a.seed(),0,1,0);
        }
        for(var entry:states.entrySet()){
            var m=entry.getKey();var s=entry.getValue();
            if(advance(m,s,(long)now))continue;
            if(s.folded && now-s.phase<5)submit(event,view,FOLD,s.oldPoint,m,now-s.phase,s.oldYaw,0,0,1,0);
            if(s.hidden)continue;
            if(now-s.reveal<8)submit(event,view,REVEAL,s.newPoint,m,now-s.reveal,s.newYaw,0,0,1,0);
            if(!s.active && now-s.exit>=4)continue;
            double rise=now-s.rise,tail=s.active?0:now-s.exit;
            double hot=s.active && s.resume==NEVER && s.rise==s.flash?cut(.5,6,rise):0;
            double strength=s.active?(s.resume==NEVER?.55+.45*sm(0,2,rise):sm(0,4,now-s.resume)):cut(0,4,tail);
            submit(event,view,FURY,m.getPosition(partial),m,rise,Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot),0,hot,strength,tail);
        }
        TlResults.collect(event,view,now);
        if(MotionRenderer.frames.size()==first)return false;
        if(RayRenderer.inkReady())return true;
        // 与实体回退相同的深测材质。此处已经减过相机坐标，只传旋转矩阵。
        var local=MotionRenderer.frames.subList(first,MotionRenderer.frames.size());
        var type=RenderType.lightning();var buf=buffers.getBuffer(type);
        for(var p:local){p.quality=2;TlStrokes.brush(p,buf,rotation,false).draw();}
        buffers.endBatch(type);local.clear();return false;
    }
    private static void submit(RenderLevelStageEvent event,VfxViewport view,MotionRenderer.Kind kind,Vec3 at,
                               LivingEntity body,double age,double yaw,int seed,double hot,double strength,double tail){
        double width=body==null?.6:max(.24,min(2.4,body.getBbWidth()));
        double height=body==null?1.95:max(.45,min(5,body.getBbHeight()));
        double size=kind==AID?1.9:max(1.4,width*1.8);
        if(!view.box(at.add(0,height*.55,0),size,height+1.5,size).visible())return;
        var paint=new Paint(age,toRadians(yaw),width,height,seed,hot,strength,tail);
        double pixel=1.85/abs(event.getProjectionMatrix().m11())/Minecraft.getInstance().getMainRenderTarget().height;
        var frame=new MotionRenderer(event.getCamera(),event.getPartialTick(),view,pixel,paint);
        var part=new MotionRenderer.Part(frame,kind,at,at);part.status=paint;
        MotionRenderer.frames.add(part);
    }
}
