package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.summy.threat.SummyThreat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.List;
import static com.summy.threat.legendary.MotionRenderer.*;
import static com.summy.threat.legendary.MotionRenderer.Kind.*;
import static com.summy.threat.legendary.ThreatVisualEntity.*;
import static com.summy.threat.legendary.ControlFrame.*;
import static java.lang.Math.*;

/** 贴身防护：只在本帧合并同一宿主的反馈。地面事件与移动躯体分别裁剪。 */
final class GuardFrame {
    private static ShaderInstance shadow;
    private static final IdentityHashMap<Entity,State> states=new IdentityHashMap<>();
    private static final class State {
        double fold=99, intake=99, gain;
        boolean armored;
        MotionRenderer source;
    }
    static void register(RegisterShadersEvent e){
        shadow=null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),ResourceLocation.fromNamespaceAndPath(
                    SummyThreat.MOD_ID,"guard_shadow"),DefaultVertexFormat.POSITION_TEX_COLOR),s->shadow=s);
        } catch(IOException ex){ SummyThreat.LOGGER.warn("防护暗底不可用，保留轮廓与流光",ex); }
    }
    static void shadows(BufferBuilder b,Matrix4f clip){
        if(shadow==null)return;
        boolean started=false;
        for(var p:frames){
            if(p.quality>=2 || !p.kind.status() && p.kind!=PLATE && p.kind!=CROWN && p.kind!=VEIL)continue;
            if(!started){
                RenderSystem.setShader(()->shadow);
                shadow.safeGetUniform("ClipMatrix").set(clip);
                b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
                started=true;
            }
            if(p.kind.status())TlStrokes.brush(p,b,null,true).draw();
            else new GuardStrokes(p,b,null,true).draw();
        }
        if(started){var mesh=b.endOrDiscardIfEmpty();if(mesh!=null)BufferUploader.drawWithShader(mesh);}
    }
    static void begin(){states.clear();}
    static boolean handles(ThreatVisualEntity v){
        if(v.category()!=BOSS)return false;
        return switch(v.visualId()){
            case "withering_shroud","phoenix_ember" -> v.role()==AURA || v.role()==MARKER;
            case "reactive_carapace","crown_of_decay","spell_eater" -> v.role()==AURA;
            default -> false;
        };
    }
    static boolean late(MotionRenderer f,long when){return f.v.firstSnapshot>when+1;}
    static double flash(double a,double end){return a<0?0:cut(.3,end,a);}
    static boolean active(MotionRenderer f){return f.t>=f.wind && f.t<f.wind+(double)f.duration && f.v.phase()==ACTIVE;}
    static double glint(MotionRenderer f){return !active(f)||late(f,f.tag.getLong("start")+f.wind)?0:flash(f.t-f.wind,4.25);}
    static double fold(MotionRenderer f){var s=states.get(f.owner);return s==null?99:s.fold;}
    static double intake(MotionRenderer f){var s=states.get(f.owner);return s==null?99:s.intake;}
    static boolean armored(MotionRenderer f){var s=states.get(f.owner);return s!=null && s.armored;}
    static double tall(MotionRenderer f){return max(.55,f.v.offset().y()-.32);}
    static double wide(MotionRenderer f){return max(.7,min(2,f.r/.95));}
    static boolean assemble(MotionRenderer f,List<Part> out,Vec3 ground){
        if(!handles(f.v))return false;
        boolean pulse=f.tag.getBoolean("pulse"), marker=f.v.role()==MARKER;
        if((pulse||marker) && (late(f,f.tag.getLong("start")) || f.t>=f.duration))return true;
        if(marker){
            f.at(out,f.v.visualId().equals("phoenix_ember")?COAL:SCAR,ground,2.7);
            return true;
        }
        if(f.owner==null || !f.owner.isAlive())return true;
        State s=f.view==null?new State():states.computeIfAbsent(f.owner,key->new State());
        Kind k;
        switch(f.v.visualId()){
            case "withering_shroud" -> {
                if(pulse){s.fold=f.t;return true;}
                k=VEIL;
            }
            case "reactive_carapace" -> {k=PLATE;s.armored=active(f);}
            case "crown_of_decay" -> k=CROWN;
            case "spell_eater" -> {k=pulse?INTAKE:MOUTH;if(pulse)s.intake=f.t;}
            default -> k=pulse?PLUME:SPENT;
        }
        if(k==PLATE || k==VEIL){
            double end=f.wind+(double)f.duration;
            if(f.t>=end+6 || f.v.phase()==FADING && f.t<end)return true;
        }else if(!pulse && f.v.phase()==FADING && (k!=CROWN || f.tag.getInt("points")>0))return true;
        Vec3 feet=f.owner.getPosition(f.partial);
        int before=out.size();
        if(k==PLUME)f.add(out,k,feet,ground,3.4*wide(f));
        else f.at(out,k,feet,2.6*wide(f));
        if(before==out.size())return true;
        double g=switch(k){
            case PLATE -> active(f)?.095+.62*glint(f):0;
            case VEIL -> active(f)?.19:0;
            case CROWN -> f.tag.getInt("points")*.059;
            case INTAKE -> .39*cut(.6,4,f.t)+.83*sm(1,5,f.t)*cut(5,8,f.t);
            case PLUME -> 1.3*cut(.09,2.57,f.t)+.86*sm(3.3,7.54,f.t)*cut(7.54,11.8,f.t);
            default -> 0;
        };
        if(g>s.gain){s.source=f;s.gain=g;}
        return true;
    }
    // 雾幕折动信号与常驻幕可按任意顺序抵达。提交受光前再进行最后一次仲裁。
    static double gain(Part p){
        State s=states.get(p.f.owner);
        if(s==null)return 0;
        double wrap=.19+.47*flash(s.fold,6);
        if(s.fold<6 && wrap>s.gain)return p.kind==VEIL && active(p.f)?wrap:0;
        return s.source==p.f?s.gain:0;
    }
    static Vec3 light(Part p){return p.a.add(0,p.kind==CROWN?tall(p.f)+.26:tall(p.f)*.57,0);}
    static int color(Part p){return switch(p.kind){case INTAKE->0x298fff;case PLATE->0x14c798;case PLUME->0xff540f;default->0x7ccb6b;};}
}
