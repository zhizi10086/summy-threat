package com.summy.threat.legendary;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RayTimingTest {
    @Test void approvedOpenAndPillarShots() {
        assertEquals(8, RayTiming.count(24));
        assertEquals(5, RayTiming.count(15.11));
        assertEquals(0, RayTiming.count(3));
        assertEquals(.7125, RayTiming.birth(1), 1e-8);
        for (double length : new double[]{.25,3,3.01,15.11,24,48}) {
            int count=RayTiming.count(length);
            for(int i=0;i<count;i++) {
                assertTrue(RayTiming.distance(i)<length-.9);
                assertTrue(RayTiming.birth(i)+5.5<=RayTiming.sonicLifetime(length));
            }
            assertTrue(RayTiming.travel(length)+3.8<=RayTiming.sonicLifetime(length));
        }
    }
    @Test void clocksKeepTheLockAndTheImpactIndependentOfWindup() {
        assertEquals(-25,RayTiming.age(-60,60,true,false));
        assertEquals(-10,RayTiming.age(-10,60,true,false));
        assertEquals(-22,RayTiming.age(-40,40,false,false));
        assertEquals(0,RayTiming.age(0,0,false,false));
        assertEquals(6,RayTiming.age(10,25,true,false));
        assertEquals(8,RayTiming.age(40./3,22,false,false),1e-8);
        assertEquals(4.3,RayTiming.age(4.3,25,false,true));
    }
}
