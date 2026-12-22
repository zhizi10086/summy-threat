package com.summy.threat.leader;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PhaseLungePathTest {
	private static final AABB BODY = new AABB(-.3, 0, -.3, .3, 1.95, .3);
	private static final AABB WALL = new AABB(4, 0, -50, 5, 4, 50);

	@Test void obliqueContactReflectsOnlyTheNormalComponent() {
		for (double half : new double[]{.15,.3,.975,1.8}) for (int angle : new int[]{0,15,45,75}) {
			Vec3 d = new Vec3(1, 0, Math.tan(Math.toRadians(angle))).normalize();
			var box = new AABB(-half,0,-half,half,1.95,half);
			var stop = PhaseLungePath.sweep(box, Vec3.ZERO, d.scale(20), List.of(WALL), true);
			assertEquals(4, stop.contact().x, 1e-6);
			assertTrue(stop.end().x + half < 4);
			var r = PhaseLungePath.reflection(d, stop.normal(), stop.end().length()).normalize();
			assertEquals(-d.x, r.x, 1e-6);
			assertEquals(d.z, r.z, 1e-6);
		}
	}

	@Test void blockSeamIsNotAnInsideCorner() {
		var delta = new Vec3(8,0,8);
		var a = new AABB(4,0,4,5,4,5);
		var b = new AABB(4,0,3,5,4,4);
		for (var blocks : List.of(List.of(a,b),List.of(b,a))) {
			assertEquals(new Vec3(-1,0,0),PhaseLungePath.sweep(BODY,Vec3.ZERO,delta,blocks,true).normal());
		}
		var corner = PhaseLungePath.sweep(BODY,Vec3.ZERO,delta,List.of(b,new AABB(3,0,4,4,4,5)),true);
		assertEquals(Vec3.ZERO,corner.normal());
		assertEquals(-.75,PhaseLungePath.reflection(delta.normalize(),corner.normal(),5).dot(delta.normalize()),1e-6);
	}

	@Test void stairsRequireHeadroomAndOnlyLiftTheLandingFootprint() {
		var slab = new AABB(2,0,-1,3,.5,1);
		var roof = new AABB(1,2,-1,3,3,1);
		var delta = new Vec3(2.5,0,0);
		assertEquals(.5,PhaseLungePath.sweep(BODY,Vec3.ZERO,delta,List.of(slab),true).feet().y);
		assertEquals(0,PhaseLungePath.sweep(BODY,Vec3.ZERO,delta.scale(2),List.of(slab),true).feet().y);
		assertTrue(PhaseLungePath.sweep(BODY,Vec3.ZERO,delta,List.of(slab,roof),true).blocked());
		assertTrue(PhaseLungePath.sweep(BODY,Vec3.ZERO,delta,List.of(slab),false).blocked());
	}

	@Test void contactCannotSnapBackOrStartInsideTheWall() {
		var start = new Vec3(3.699,0,0);
		var stop = PhaseLungePath.sweep(BODY.move(start), start, new Vec3(4,0,0),List.of(WALL),true);
		assertEquals(start, stop.end());
		assertEquals(Vec3.ZERO,PhaseLungePath.reflection(new Vec3(1,0,0),stop.normal(),0));
		assertNull(PhaseLungePath.sweep(BODY.move(4,0,0),new Vec3(4,0,0),start,List.of(WALL),true));
	}
}
