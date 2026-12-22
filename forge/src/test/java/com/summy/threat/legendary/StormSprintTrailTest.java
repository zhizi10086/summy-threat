package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StormSprintTrailTest {
    @Test
    void keepsStepHeightAndBreaksAtTheTurn() {
        StormSprintTrail trail = new StormSprintTrail();
        trail.tick(1, new Vec3(0.0D, 0.4D, 0.0D), true);
        trail.tick(2, new Vec3(1.0D, 0.9D, 0.0D), true);
        trail.tick(3, new Vec3(1.0D, 0.9D, 0.8D), true);

        var old = trail.fragments().stream().filter(piece -> piece.born() == 2).toList();
        var current = trail.fragments().stream().filter(piece -> piece.born() == 3).toList();
        assertFalse(old.isEmpty());
        assertFalse(current.isEmpty());
        assertTrue(old.stream().allMatch(piece -> piece.end().y > piece.start().y
                && piece.end().z == 0.0D && piece.expires() <= 5));
        assertTrue(current.stream().allMatch(piece -> piece.start().x == 1.0D
                && piece.end().x == 1.0D && piece.start().z > 0.0D));
    }

    @Test
    void repeatedReversalsKeepOnlySparseResidue() {
        StormSprintTrail trail = new StormSprintTrail();
        for (int tick = 0; tick < 18; tick++) {
            trail.tick(tick, new Vec3(tick % 2, 0.4D, 0.0D), true);
        }

        var fragments = trail.fragments();
        assertFalse(fragments.isEmpty());
        assertTrue(fragments.size() <= 3);
        assertTrue(fragments.stream().anyMatch(piece -> piece.born() == 17
                && piece.end().x > piece.start().x));
        assertTrue(fragments.stream().allMatch(piece -> piece.start().x >= 0.0D && piece.end().x <= 1.0D));
    }

    @Test
    void splitStepNeverDrawsAheadOfTheRenderedFeet() {
        StormSprintTrail trail = new StormSprintTrail();
        trail.tick(0, Vec3.ZERO, true);
        trail.tick(1, new Vec3(1, .5, 0), true);
        var first = trail.fragments().get(0);
        var second = trail.fragments().get(1);
        Vec3 foot = new Vec3(.25, .125, 0);
        assertEquals(0, first.visibleEnd(1, foot).distanceTo(foot), 1e-8);
        assertEquals(second.start(), second.visibleEnd(1, foot));
        assertEquals(second.end(), second.visibleEnd(2, Vec3.ZERO));
        assertNotEquals(first.part(), second.part());
    }

    @Test
    void standingStillExpiresAndPositionJumpClearsTheTrail() {
        StormSprintTrail trail = new StormSprintTrail();
        Vec3 stopped = new Vec3(1.0D, 0.4D, 0.0D);
        trail.tick(1, Vec3.ZERO, true);
        trail.tick(2, stopped, true);
        assertFalse(trail.fragments().isEmpty());
        trail.tick(3, stopped.add(0.005D, 0.0D, 0.0D), true);
        assertTrue(trail.fragments().stream().allMatch(piece -> piece.born() == 2));
        trail.tick(8, stopped, false);
        assertTrue(trail.fragments().isEmpty());
        trail.tick(9, stopped, true);
        trail.tick(10, stopped.add(0.8D, 0.0D, 0.0D), true);
        assertFalse(trail.fragments().isEmpty());
        trail.tick(11, stopped.add(10.0D, 0.0D, 0.0D), true);
        assertTrue(trail.fragments().isEmpty());
    }
}
