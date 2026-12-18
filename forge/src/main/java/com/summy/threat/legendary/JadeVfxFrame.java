package com.summy.threat.legendary;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 各层共用服务端视觉阶段。预览的播放速度不进入实机时序。 */
record JadeVfxFrame(Vec3 foot, float source, float exit, float charge, float pre, float fire,
                    float age, float contact, float power, float impact, float opacity, boolean warning, boolean fading) {
    static JadeVfxFrame of(ThreatVisualEntity entity, float partial) {
        var offset = entity.interpolatedOffset(partial);
        Vec3 foot = entity.getPosition(partial).add(offset.x(), offset.y(), offset.z());
        boolean warning = entity.drawnPhase() == ThreatVisualEntity.WARNING;
        boolean fading = entity.phase() == ThreatVisualEntity.FADING;
        int wait = entity.jadeWarningTicks(), duration = entity.jadeActiveTicks();
        float progress = Mth.clamp(entity.progress(), 0F, 1F);
        float source = warning ? Math.min(wait, progress * wait + partial)
                : wait + (fading ? duration : Math.min(duration, progress * duration + partial));
        float sinceFire = source - wait;
        float contact = entity.jadeContactAge(sinceFire);
        float power = Mth.clamp(entity.intensity(), 0F, 1F);
        float pulse = pulse(contact);
        return new JadeVfxFrame(foot, source, entity.fadeElapsed(partial), smooth(0, wait, source),
                warning ? smooth(-8, -.04, sinceFire) : 0F,
                warning || fading ? 0F : 1F - smooth(.3, 3.9, sinceFire),
                sinceFire, contact, power, pulse * (.52F + .48F * power), entity.opacity(partial), warning, fading);
    }

    // 命中脉冲由同步的结算刻重建，连续两击即使同属 IMPACT 也能重新起振。
    static float pulse(float age) { return age < 0 ? 0 : 1F - smooth(.35, 5, age); }

    float time() { return source + exit; }

    float surfaceEnergy() {
        return warning ? .16F + .24F * charge + .12F * pre : 1F + .26F * impact + .31F * fire;
    }

    float guard(Vec3 camera) {
        Vec3 delta = camera.subtract(foot);
        return delta.x * delta.x + delta.z * delta.z < .85 * .85
                && delta.y > -.3 && delta.y < ThreatVisualEntity.JADE_BEAM_HEIGHT + .3 ? 1F : .15F;
    }

    static float smooth(double low, double high, double value) {
        float t = (float) Mth.clamp((value - low) / (high - low), 0D, 1D);
        return t * t * (3F - 2F * t);
    }

    static double releaseAt(double height) {
        double top = ThreatVisualEntity.JADE_BEAM_HEIGHT;
        return .84 + (top - Mth.clamp(height, 0D, top)) * .434;
    }
}
