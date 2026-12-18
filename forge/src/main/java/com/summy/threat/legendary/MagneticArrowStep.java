package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;

/** 沉浸工程在父类 tick 之前缓存旧速度，父类完成转向后需用新速度计算衰减。 */
public interface MagneticArrowStep {
    Vec3 summyThreat$guidedVelocity();
}
