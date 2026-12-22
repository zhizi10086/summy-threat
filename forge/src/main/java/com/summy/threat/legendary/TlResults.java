package com.summy.threat.legendary;

import com.summy.threat.network.TlResult;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import java.util.*;
import static com.summy.threat.network.TlResult.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** tl-lab-v2：同一击共用端点和一盏灯。缓存只有首次收到时已追踪的实体，不补播。 */
public final class TlResults {
    private TlResults() {}
    private static final int[] LIFE={12,8,12,10,14};
    private static final int[] COLORS={0xff174f,0xa348f8,0x93df13,0xff9412,0x0eb873};
    private static final double[] LIGHT={.73,.57,.48,1.24,.52};
    private static final List<Pulse> pulses=new ArrayList<>();
    private static final class Pulse {
        LivingEntity a,b;
        final long tick;
        int mask;
        final int[] overlaps=new int[5];
        boolean multi;
        final int stacks;
        final boolean renew,weak;
        Pulse(TlResult p,LivingEntity a,LivingEntity b,int mask){
            tick=p.tick();this.a=a;this.b=b;this.mask=mask;stacks=p.stacks();
            renew=(p.flags()&RENEW)!=0;weak=(p.flags()&WEAK)!=0;
        }
        int life(int i){return i==2 && renew?6:LIFE[i];}
        boolean same(int i,LivingEntity from,LivingEntity to){
            return i==4?a==from:i==0||i==1?a==from && b==to:b==to;
        }
    }
    private static boolean available(LivingEntity m){
        var mc=Minecraft.getInstance();
        return m!=null && m.isAlive() && m.level()==mc.level && mc.player!=null && !m.isInvisibleTo(mc.player)
                && mc.level.getEntity(m.getId())==m;
    }
    private static LivingEntity resolve(int id,UUID uuid){
        return Minecraft.getInstance().level.getEntity(id) instanceof LivingEntity m && m.getUUID().equals(uuid) && available(m)?m:null;
    }
    public static void accept(TlResult p){
        var mc=Minecraft.getInstance();
        if(mc.level==null || !mc.level.dimension().location().equals(p.dimension()))return;
        if((p.flags()&CLEAR)!=0){
            dirty=true;
            for(var old:pulses)if(old.b!=null && old.b.getUUID().equals(p.targetUuid()))old.mask&=~ERODE;
            return;
        }
        if(mc.level.getGameTime()-p.tick()>=14)return;
        LivingEntity a=resolve(p.source(),p.sourceUuid()),b=resolve(p.target(),p.targetUuid());
        if(a==null && b==null)return;
        int mask=p.flags()&31;
        for(int j=pulses.size()-1;j>=0 && mask!=0;j--){
            var old=pulses.get(j);
            if(p.tick()-old.tick>=4)continue;
            for(int i=0;i<5;i++)if((old.mask&mask&(1<<i))!=0 && old.same(i,a,b))mask&=~(1<<i);
        }
        if(mask==0)return;
        if(pulses.size()>=128)pulses.remove(0);
        pulses.add(new Pulse(p,a,b,mask));
        dirty=true;
    }
    static boolean pending(){return !pulses.isEmpty();}
    static void clear(){pulses.clear();}
    static void tick(long now){
        dirty=true;
        pulses.removeIf(q->{
            if(!available(q.a))q.a=null;
            if(!available(q.b))q.b=null;
            if(q.a==null && q.b==null)return true;
            for(int i=0;i<5;i++)if(now-q.tick>=q.life(i))q.mask&=~(1<<i);
            return q.mask==0;
        });
    }
    private static boolean open(Vec3 from,Vec3 to){
        var mc=Minecraft.getInstance();
        return mc.level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mc.player)).getType()==HitResult.Type.MISS;
    }
    private static Vec3 endpoint(LivingEntity m,Vec3 eye,float dt,VfxViewport view){
        if(!available(m))return null;
        var mc=Minecraft.getInstance();
        if(m==mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson())return null;
        Vec3 c=m.getPosition(dt).add(0,min(3.5,m.getBbHeight()*.55),0);
        return view.box(c,1.55,1.8,1.55).visible() && open(eye,c)?c:null;
    }
    record Pose(Vec3 a,Vec3 b,Vec3 axis,Vec3 normal,Vec3 foot,boolean linked,boolean multi,
                int stacks,boolean renew,boolean weak,int seed,double[] weight,double gain,Vec3 light,int color) {}
    // 叠加计数只在事件变化或逻辑刻重算，不在每个渲染帧两两比较。
    private static boolean dirty;
    private record Group(LivingEntity a,LivingEntity b,int type) {}
    private record Strike(LivingEntity a,long tick) {}
    private static Group group(Pulse q,int i){return new Group(i==2||i==3?null:q.a,i==4?null:q.b,i);}
    private static void count(){
        var hits=new HashMap<Group,Integer>();var actors=new HashMap<Strike,Integer>();
        for(var q:pulses){
            if(q.a!=null && q.mask!=0)actors.merge(new Strike(q.a,q.tick),1,Integer::sum);
            for(int i=0;i<5;i++)if((q.mask&(1<<i))!=0)hits.merge(group(q,i),1,Integer::sum);
        }
        for(var q:pulses){
            q.multi=Integer.bitCount(q.mask)>1 || actors.getOrDefault(new Strike(q.a,q.tick),0)>1;
            for(int i=0;i<5;i++)if((q.mask&(1<<i))!=0)q.overlaps[i]=hits.get(group(q,i));
        }
        dirty=false;
    }
    static void collect(RenderLevelStageEvent event,VfxViewport view,double now){
        if(pulses.isEmpty())return;
        if(dirty)count();
        var mc=Minecraft.getInstance();float dt=event.getPartialTick();var eye=event.getCamera().getPosition();
        double pixel=1.85/abs(event.getProjectionMatrix().m11())/mc.getMainRenderTarget().height;
        var points=new IdentityHashMap<LivingEntity,Vec3>();
        for(var q:pulses){
            if(q.mask==0)continue;
            if(q.a!=null && !points.containsKey(q.a))points.put(q.a,endpoint(q.a,eye,dt,view));
            if(q.b!=null && !points.containsKey(q.b))points.put(q.b,endpoint(q.b,eye,dt,view));
            Vec3 ca=points.get(q.a),cb=points.get(q.b);
            if(ca==null && cb==null)continue;
            boolean solo=(q.mask&SPROUT)!=0;
            boolean pair=!solo && ca!=null && cb!=null && ca.distanceToSqr(cb)<=25 && open(ca,cb);
            Vec3 focus=ca!=null?ca:cb;
            Vec3 x=pair?cb.subtract(ca).multiply(1,0,1).normalize():eye.subtract(focus).cross(new Vec3(0,-1,0)).normalize();
            if(x.lengthSqr()<.01)x=new Vec3(1,0,0);
            Vec3 z=new Vec3(-x.z,0,x.x);if(z.dot(eye.subtract(focus))<0)z=z.scale(-1);
            Vec3 a=ca==null?null:ca.add(x.scale(solo?0:.26)).add(z.scale(solo?.25:.165)).add(0,solo?.038:.018,0);
            Vec3 b=cb==null?null:cb.add(x.scale(-.19)).add(z.scale(.243));
            double h=max(0,now-q.tick);int mask=0;double[] weight=new double[5];boolean multi=q.multi;
            for(int i=0;i<5;i++){
                if((q.mask&(1<<i))==0 || h>=q.life(i) || (i==4 && a==null) || ((i==2||i==3)&&b==null))continue;
                if(i==0 && a==null && h>=4)continue;
                weight[i]=(i==4 && q.weak?.57:1)/sqrt(q.overlaps[i]);mask|=1<<i;
            }
            if(mask==0)continue;
            double gain=0;int color=0;Vec3 light=focus;
            for(int i=0;i<5;i++)if(weight[i]>0){
                if(multi)weight[i]*=.68;
                double v=weight[i]*LIGHT[i]*(i==2 && q.renew?.18:1)*(i==0?sm(3,7,h)*cut(7,12,h):i==4?sm(0,4,h)*cut(4,14,h):cut(.55,i==1?5:7,h));
                Vec3 source=i==0||i==4?a:b!=null?b:a;
                if(v>gain && source!=null){gain=v;color=COLORS[i];light=source;}
            }
            var paint=new TlVisuals.Paint(h,0,.6,1.95,0,0,1,0);
            var frame=new MotionRenderer(event.getCamera(),dt,view,pixel,paint);
            var part=new MotionRenderer.Part(frame,MotionRenderer.Kind.RESULT,a==null?b:a,b==null?a:b);
            part.status=paint;
            part.result=new Pose(a,b,x,z,solo?q.a.getPosition(dt):null,pair,multi,q.stacks,q.renew,q.weak,(int)(q.tick%100000)*13,weight,gain,light,color);
            MotionRenderer.frames.add(part);
        }
    }
}
