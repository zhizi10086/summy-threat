package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TargetedActionTest {
    @Test void targetedSkillsEnterNaturalPoolAndKeepTargetedSelection() {
        var pool = LegendaryActionPool.eligible(LegendaryBossProfile.genericBoss());
        assertEquals(9, pool.size());
        assertTrue(pool.contains(LegendaryActionId.MAGNETIC_FIELD));
        assertTrue(pool.contains(LegendaryActionId.BINDING_SEAL));
        assertTrue(LegendaryActionId.MAGNETIC_FIELD.targetedOnly());
        assertTrue(LegendaryActionId.BINDING_SEAL.targetedOnly());
    }
    @Test void sweptSphere() {
        assertEquals(.2, ActionMath.entry(new Vec3(-24.5,0,0), new Vec3(100,0,0),4.5),1e-8);
        assertEquals(.99, ActionMath.entry(new Vec3(-103.5,0,0), new Vec3(100,0,0),4.5),1e-8);
        assertEquals(.5, ActionMath.entry(new Vec3(-10,4.5,0), new Vec3(20,0,0),4.5),1e-8);
        assertEquals(0, ActionMath.entry(Vec3.ZERO, Vec3.ZERO,4.5));
        assertFalse(Double.isFinite(ActionMath.entry(new Vec3(-10,4.6,0),new Vec3(20,0,0),4.5)));
        assertFalse(Double.isFinite(ActionMath.entry(new Vec3(10,0,0),new Vec3(1,0,0),4.5)));
    }
    @Test void frozenPoint() {
        assertTrue(ActionMath.hits(new Vec3(.9,-1.5,0),.9));
        assertFalse(ActionMath.hits(new Vec3(.7,0,.7),.9));
        assertFalse(ActionMath.hits(new Vec3(0,1.51,0),.9));
    }
    @Test void decayAndDuplicate() {
        var bar = new ActionMath.Escape();
        assertTrue(bar.press(1,1,0));
        assertFalse(bar.press(2,-1,1));
        assertFalse(bar.press(2,-1,2));
        assertFalse(bar.press(3,1,4));
        assertEquals(10,bar.at(5));
        assertEquals(9,bar.at(6));
        int[] gaps = {2,4,5,6,8,9,10,11,12}, counts = {8,8,8,9,11,13,15,19,0};
        for (int i=0; i<gaps.length; i++) {
            bar = new ActionMath.Escape();
            int full = 0;
            for (int t=12,k=1; t<240; t+=gaps[i],k++) {
                assertTrue(bar.press(k,k%2==0?1:-1,t));
                if (bar.at(t)==80) { full=k; break; }
            }
            assertEquals(counts[i],full);
        }
    }
}
