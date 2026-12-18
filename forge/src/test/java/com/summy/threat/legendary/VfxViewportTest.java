package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VfxViewportTest {
    // 方形画面、纵横 90°。深度十格时左右边界刚好在 ±10，便于独立核对投影。
    private final Matrix4f projection = new Matrix4f().perspective((float) (Math.PI / 2), 1, .05F, 256);
    private final VfxViewport view = new VfxViewport(Vec3.ZERO, new Matrix4f(), projection, 1080, 1080);

    @Test
    void keepHaloAtEdgeAndRejectBoxesEntirelyOutside() {
        Vec3 side = new Vec3(13, 0, -10);
        assertFalse(view.box(side, 1, 1, 1).visible());
        var halo = view.box(side, 4, 4, 4);
        assertTrue(halo.visible() && halo.left() > 0 && halo.right() == 1);
        assertFalse(view.box(new Vec3(0, 0, 10), 5, 6, 5).visible());
        assertFalse(view.box(new Vec3(20, 0, 0), 1, 12, 1).visible());
        assertEquals(VfxViewport.Rect.FULL, view.box(Vec3.ZERO, 1, 12, 1));
    }

    @Test
    void farWorldAndYawPreserveTheSameFrame() {
        Vec3 eye = new Vec3(25000000, 80, -28000000);
        var yaw = new VfxViewport(eye, new Matrix4f().rotateY((float) Math.PI / 2), projection, 1080, 1080);
        var bounds = yaw.box(eye.add(10, 0, .25), .1, .1, .1);
        assertTrue(bounds.visible() && bounds.left() > 0 && bounds.right() < .05F);
        assertFalse(yaw.box(eye.add(-10, 0, 0), 1, 1, 1).visible());
    }

    @Test
    void movingFootLeavesSparksUntilHistoryExpires() {
        var trail = new JadeGroundTrail();
        trail.sample(100, new Vec3(0, 0, -10));
        trail.sample(101, new Vec3(0, 0, 10));
        assertTrue(trail.visible(view, 108));
        assertFalse(trail.visible(view, 110));
    }
}
