package com.summy.threat.legendary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** 只收集球体路径附近的碰撞顶面。增强材质和基础笔刷共用同一份分层，不读高度图。 */
final class GroundTerrain {
    private static final Map<ThreatVisualEntity, GroundTerrain> CACHE = new WeakHashMap<>();
    private static final double EPS = 1e-6;
    private final long tick;
    private final Vec3 origin, path;
    private final double radius;
    private final Map<Long, List<Top>> columns = new HashMap<>();
    final List<Top> tops = new ArrayList<>();
    private final boolean[] supported;
    record Edge(int index, Vec3 from, Vec3 to) {}
    final List<Edge> edges=new ArrayList<>();

    record Top(double x, double z, double endX, double endZ, double y) {
        double near(double cx, double cz) {
            double dx = max(0, max(x-cx, cx-endX)), dz = max(0, max(z-cz, cz-endZ));
            return dx*dx + dz*dz;
        }
        // 楼梯拼块、雪层及上方的半块只遮住实际覆盖的部分。
        void subtract(AABB other, List<Top> result) {
            double l=max(x,other.minX), r=min(endX,other.maxX), b=max(z,other.minZ), t=min(endZ,other.maxZ);
            if(l>=r || b>=t) { result.add(this);return; }
            if(x<l)result.add(new Top(x,z,l,endZ,y));
            if(r<endX)result.add(new Top(r,z,endX,endZ,y));
            if(z<b)result.add(new Top(l,z,r,b,y));
            if(t<endZ)result.add(new Top(l,t,r,endZ,y));
        }
    }

    static GroundTerrain sample(ThreatVisualEntity v, GroundFrame a) {
        var old=CACHE.get(v);
        Vec3 path=a.axis.scale(a.step*a.count);
        // 代理不跨世界复用；同刻复用几何，下一刻即可反映搭拆和区块到达。
        if(old!=null && old.tick==v.level().getGameTime() && old.origin.equals(a.o) && old.path.equals(path)
                && old.radius==a.radius && old.supported.length==a.count)return old;
        var result=new GroundTerrain(v.level(),a,path);
        CACHE.put(v,result);
        return result;
    }
    static void clear() { CACHE.clear(); }
    boolean supported(int i) { return supported[i]; }
    private static long key(int x,int z) { return ((long)x<<32) | (z&0xffffffffL); }
    private GroundTerrain(Level level,GroundFrame a,Vec3 path) {
        tick=level.getGameTime();origin=a.o;radius=a.radius;this.path=path;
        supported=new boolean[a.count];
        Vec3[] points=new Vec3[a.count];
        for(int i=0;i<a.count;i++)points[i]=a.type<0?a.point(i):origin;
        // 极端自定义范围退到原锚点空间轮廓，避免按配置大小无界扫描或强载区块。
        if(radius>12 || path.length()>96)return;
        int low=max(level.getMinBuildHeight(),(int)floor(origin.y-radius)-1);
        int high=min(level.getMaxBuildHeight()-1,(int)floor(origin.y+radius)+1);
        var pos=new BlockPos.MutableBlockPos();
        var boxes=new ArrayList<AABB>();
        for(Vec3 c:points) {
            int reach=(int)ceil(radius)+1;
            int cx=(int)floor(c.x),cz=(int)floor(c.z);
            for(int x=cx-reach;x<=cx+reach;x++)for(int z=cz-reach;z<=cz+reach;z++) {
                long key=key(x,z);
                if(columns.containsKey(key) || new Top(x,z,x+1,z+1,0).near(c.x,c.z)>radius*radius)continue;
                if(!level.hasChunkAt(pos.set(x,low,z)))continue;
                boxes.clear();
                for(int y=low;y<=high;y++) {
                    var state=level.getBlockState(pos.set(x,y,z));
                    if(state.isAir())continue;
                    var shape=state.getCollisionShape(level,pos);
                    if(!shape.isEmpty())for(var box:shape.toAabbs())boxes.add(box.move(x,y,z));
                }
                var column=new ArrayList<Top>();
                columns.put(key,column);
                for(var box:boxes) {
                    double y=box.maxY;
                    if(abs(y-origin.y)>=radius)continue;
                    var parts=new ArrayList<Top>();
                    parts.add(new Top(box.minX,box.minZ,box.maxX,box.maxZ,y));
                    for(var cover:boxes)if(cover.minY<=y+EPS && cover.maxY>y+EPS) {
                        var next=new ArrayList<Top>();
                        for(var part:parts)part.subtract(cover,next);
                        parts=next;
                        if(parts.isEmpty())break;
                    }
                    for(var part:parts) {
                        column.add(part);
                        boolean used=false;
                        for(int i=0;i<points.length;i++) {
                            Vec3 p=points[i];double h=y-p.y;
                            if(part.near(p.x,p.z)+h*h<radius*radius) {used=true;supported[i]=true;}
                        }
                        if(used)tops.add(part);
                    }
                }
            }
        }
        // 台阶两侧恰好从圈内跳到圈外时，两个面都没有交圈，只在内侧补短边。
        for(var face:tops) {
            edge(face.x,face.z,face.endZ,face.y,-1,false,points);
            edge(face.endX,face.z,face.endZ,face.y,1,false,points);
            edge(face.z,face.x,face.endX,face.y,-1,true,points);
            edge(face.endZ,face.x,face.endX,face.y,1,true,points);
        }
    }
    private void edge(double fixed,double lo,double hi,double y,int side,boolean swap,Vec3[] points) {
        for(double a=lo;a<hi;a+=.5) {
            double b=min(hi,a+.5),m=(a+b)*.5, test=fixed+side*.001;
            double other=nearest(swap?m:test,y,swap?test:m);
            if(!Double.isFinite(other) || abs(other-y)<EPS || abs(other-y)>1.51)continue;
            for(int i=0;i<points.length;i++) {
                Vec3 p=points[i];double d=fixed-(swap?p.z:p.x),c=swap?p.x:p.z;
                double rr=radius*radius-d*d,inner=rr-(y-p.y)*(y-p.y),outer=rr-(other-p.y)*(other-p.y);
                if(inner<=0 || inner<=outer)continue;
                double u=sqrt(inner),v=sqrt(max(0,outer));
                for(int sign=-1;sign<=1;sign+=2) {
                    double start=max(a,c+(sign<0?-u:v)),end=min(b,c+(sign<0?-v:u));
                    if(end-start<.012)continue;
                    double at=fixed-side*.022;
                    edges.add(new Edge(i,swap?new Vec3(start,y+.024,at):new Vec3(at,y+.024,start),
                            swap?new Vec3(end,y+.024,at):new Vec3(at,y+.024,end)));
                }
            }
        }
    }
    // 只查相邻顶面，不把楼上的楼板误当作楼下这一格的台阶。
    double nearest(double x,double y,double z) {
        var column=columns.get(key((int)floor(x),(int)floor(z)));
        double best=Double.POSITIVE_INFINITY;
        if(column!=null)for(var t:column)if(t.near(x,z)<EPS*EPS && abs(t.y-y)<abs(best-y))best=t.y;
        return best;
    }
    Vec3 debris(Vec3 p) {
        double y=nearest(p.x,p.y,p.z);
        return Double.isFinite(y) && abs(y-p.y)<=radius?new Vec3(p.x,y,p.z):null;
    }
}
