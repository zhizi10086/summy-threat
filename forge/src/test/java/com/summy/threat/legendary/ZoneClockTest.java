package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ZoneClockTest {
    @Test void sectorArrivalAndBounds(){
        double[] radii={1.10,6.2849,11.2351,15.8705,20};
        for(int k=0;k<=4;k++)assertEquals(radii[k],DoomClockAction.front(k)*20,.0001);
        for(double size:new double[]{.25,20,48}){
            for(int i=0;i<4;i++){
                double a=i*Math.PI/2;
                assertNotNull(DoomClockAction.contact(null,Vec3.ZERO,a,size,0));
                Vec3 edge=new Vec3(Math.cos(a+Math.PI/4)*size,8,Math.sin(a+Math.PI/4)*size);
                assertNotNull(DoomClockAction.contact(null,edge,a,size,4));
                assertNull(DoomClockAction.contact(null,edge,a,size,3));
                assertNull(DoomClockAction.contact(null,edge,a,size,5));
                assertNull(DoomClockAction.contact(null,edge.add(0,.001,0),a,size,4));
            }
        }
    }
    @Test void continuousMotionAndDiscontinuity(){
        Vec3 p=new Vec3(7,0,0),q=new Vec3(1,0,0);
        assertNotNull(DoomClockAction.contact(p,q,0,20,1));
        assertNull(DoomClockAction.contact(p,q,Math.PI,20,1));
        assertNull(DoomClockAction.contact(new Vec3(10,0,0),q,0,20,1));
        assertNull(DoomClockAction.contact(null,q,0,20,1));
        assertNotNull(DoomClockAction.contact(new Vec3(1,0,-4),new Vec3(1,0,4),0,6,1));
    }
}
