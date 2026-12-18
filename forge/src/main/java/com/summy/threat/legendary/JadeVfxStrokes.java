package com.summy.threat.legendary;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.summy.threat.SummyThreat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.List;

/** 对应原稿 geometry、strokeVS 与 strokeFS：下行光丝、亮粒、束身解体和球柱导流。 */
final class JadeVfxStrokes {
    private static final int MINT = 0x69ffd2, LEAF = 0x9dff5b, IVORY = 0xefffdb, DEEP = 0x17ed86;
    private static final double TAU = 2 * Math.PI;
    private static final double NEAR = .16;
    private static ShaderInstance shader;
    private static int count;
    private static float devShardDetail;

    private JadeVfxStrokes() { }

    static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID, "jade_strokes"),
                DefaultVertexFormat.POSITION_TEX_COLOR), value -> shader = value);
    }

    static void resetCount() { count = 0; devShardDetail = -1F; }
    static String devcheckState() { return "strokeShader=" + (shader != null) + " strokes=" + count + " shardDetail=" + devShardDetail; }

    static void render(List<ThreatVisualEntity> entities, RenderLevelStageEvent event, Matrix4f worldToView,
                       int pixelHeight, String layer) {
        resetCount();
        if (shader == null) return;
        boolean full = "combined".equals(layer) || "no-surface".equals(layer);
        boolean beam = full || "beam".equals(layer) || "details".equals(layer);
        boolean orb = full || "orb".equals(layer);
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f projection = event.getProjectionMatrix();
        // 在屏幕平面展开线片，保留端点真实深度；由世界深度附件裁去被遮挡部分。
        double minWidth = 3.7 / (pixelHeight * Math.abs(projection.m11()));
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (ThreatVisualEntity entity : entities) {
            if (!entity.shouldRender(camera.x, camera.y, camera.z)) continue;
            JadeVfxFrame frame = JadeVfxFrame.of(entity, event.getPartialTick());
            if (frame.opacity() <= 0F || frame.guard(camera) >= 1F) continue;
            Vec3 local = frame.foot().subtract(camera);
            var writer = new Writer(buffer, worldToView, local, frame.opacity(), minWidth);
            if (beam) beam(writer, frame);
            // 球顶装饰与战斗提示独立裁切。破碎期的边界包含最远外射和落下的碎片。
            if (orb && frame.exit() < 7.8F) {
                Vec3 top = frame.foot().add(0, ThreatVisualEntity.JADE_BEAM_HEIGHT, 0);
                if (event.getFrustum() == null || event.getFrustum().isVisible(
                        new AABB(top, top).inflate(frame.exit() > 0 ? 5.6 : 1.5))) {
                    collar(writer, frame);
                    if (frame.exit() > 0) {
                        // 以约 0.12 格的代表性晶片投影宽度分档。按固定编号渐隐，避免切档闪烁。
                        double depth = Math.max(NEAR, -writer.view(new Vec3(0, ThreatVisualEntity.JADE_BEAM_HEIGHT, 0)).z);
                        float detail = JadeVfxFrame.smooth(5, 9, .12 * pixelHeight * Math.abs(projection.m11()) / (2 * depth));
                        devShardDetail = detail;
                        shatter(writer, frame.exit(), detail);
                    }
                }
            }
            if (frame.warning()) continue;
            if (full || "contact".equals(layer)) contact(writer, frame, entity);
            if ((full || "strike".equals(layer)) && frame.contact() >= 0 && frame.contact() < 5) {
                strike(writer, frame, entity.jadeStrike().subtract(frame.foot()));
            }
        }
        var mesh = buffer.endOrDiscardIfEmpty();
        if (mesh == null) return;
        ShaderInstance previous = RenderSystem.getShader();
        try {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(() -> shader);
            var uniform = shader.getUniform("SceneProjection");
            if (uniform != null) uniform.set(projection);
            BufferUploader.drawWithShader(mesh);
        } finally {
            RenderSystem.setShader(() -> previous);
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    private static void beam(Writer writer, JadeVfxFrame frame) {
        double e = frame.exit(), t = frame.time();
        boolean live = !frame.warning() && !frame.fading();
        double energy = live ? 1 + .21 * frame.impact() : .18 + .21 * frame.charge();
        // 55 组错相的薄片、离轴亮点和细尾沿柱下行，避免形成等距螺旋。
        for (int i = 0; i < 55; i++) {
            double v = .011 + .019 * rand(821 + i);
            double f = fract(rand(i + 233) + frame.source() * v) + e * v;
            if (f >= 1) continue;
            double h = 11.96 - f * 11.91;
            double a = rand(119 + i) * TAU + t * .033 + i * 2.4;
            double r = (.13 + .27 * rand(i + 581)) * (live ? 1 : .67);
            double len = .16 + .98 * rand(934 + i), w = .009 + .034 * rand(i + 188);
            double release = JadeVfxFrame.releaseAt(h);
            double gain = cut(release, release + 1.68, e) * energy * (.39 + .74 * rand(i + 2461))
                    * JadeVfxFrame.smooth(0, .055, f) * cut(.94, 1, f);
            Vec3 head = pos(h, r * (.68 + .13 * Math.sin(a + h)), a);
            Vec3 tail = pos(Math.min(11.99, h + len), r * 1.16, a + .42);
            if (i % 3 == 0) {
                writer.stroke(tail, head, w * 2.6, DEEP, gain * .17, 1);
                writer.stroke(tail, head, w, i % 2 == 1 ? MINT : LEAF, gain * .71, 1);
            } else if (i % 3 == 1) {
                writer.fleck(pos(h, r * 1.64, a), .015 + .026 * rand(i + 460), i % 2 == 1 ? MINT : IVORY, gain);
            } else {
                writer.stroke(tail, head, w * .56, MINT, gain * .39, 0);
                writer.fleck(head, w * .72, IVORY, gain * .86);
            }
        }
        if (e <= 0) return;
        // 按高度逐段释放裂片，短尾追近亮头；退场期间不再循环重生。
        for (int i = 0; i < 196; i++) {
            double y = 11.92 * (i + rand(i + 3401)) / 196;
            double age = e - JadeVfxFrame.releaseAt(y) + .49 * (rand(i + 6504) - .5);
            if (age <= 0) continue;
            double a = i * 2.4 + rand(i + 1432), v = .076 + .31 * rand(2983 + i), dy = .106 + .355 * rand(5271 + i);
            Vec3 head = fragment(y, a, v, dy, age);
            double gain = JadeVfxFrame.smooth(0, .28, age) * cut(.55, 2.23 + 2.27 * rand(1301 + i), age)
                    * JadeVfxFrame.smooth(.01, .26, head.y);
            double tail = Math.max(0, age - (.31 + .74 * rand(7128 + i)) * cut(.6, 3.35, age));
            writer.stroke(fragment(y, a, v, dy, tail), head, .013 + .023 * rand(4606 + i),
                    i % 2 == 1 ? MINT : LEAF, gain * .89, 1);
            if (i % 3 != 0) writer.fleck(head, .013 + .022 * rand(2441 + i), i % 4 == 0 ? IVORY : MINT, gain * .86);
        }
    }

    private static Vec3 fragment(double y, double a, double v, double dy, double age) {
        double f = age / (1 + .22 * age);
        return pos(Math.max(.028, y - dy * f - .026 * age * age), .034 + v * f, a + .14 * age);
    }

    // 原稿 381–397：晶片在球面法向上离核，翻面只改变局部轴和可见厚度。
    private static void shatter(Writer writer, double exit, float detail) {
        for (int i = 0; i < 26; i++) {
            if (detail == 0 && (i & 2) != 0) continue;
            double age = exit - .16 - .51 * rand(i + 5240);
            if (age <= 0) continue;
            double k = JadeVfxFrame.smooth(0, .38, age) * cut(1.12 + rand(i + 7921) * 1.5, 4.1 + rand(i + 2344) * 3.7, age);
            if ((i & 2) != 0) k *= detail;
            if (k < .002) continue;
            double a = i * 2.4 + rand(i + 1732), v = rand(i + 1502) * 1.84 - .92;
            double d = .158 + (.25 + .49 * rand(i + 3147)) * age / (1 + .21 * age);
            Vec3 center = pos(12 + d * v - .042 * age * age, d * Math.sqrt(1 - v * v), a);
            double spin = i + age * (rand(i + 532) * 1.42 - .67), length = .064 + .123 * rand(i + 4835);
            double w = length * (.18 + .41 * Math.abs(Math.sin(i * .67 + age * .85)));
            Vec3 axis = pos(Math.sin(spin), Math.cos(spin), a).scale(length * .65);
            int hue = i % 4 == 0 ? IVORY : i % 4 == 1 ? LEAF : MINT;
            writer.stroke(center, center, length * 2.3, DEEP, .22 * k, 3);
            writer.stroke(center.subtract(axis), center.add(axis), w, hue, k * (.9 + .25 * Math.cos(spin)), 5);
        }
        for (int i = 0; i < 39; i++) {
            if (detail == 0 && (i & 2) != 0) continue;
            double age = exit - .25 - .46 * rand(i + 2349);
            if (age <= 0) continue;
            double a = i * 2.4 + .3 * rand(i + 4243), v = rand(4351 + i) * 1.76 - .88;
            double speed = .52 + rand(7117 + i) * .78;
            double tail = Math.max(0, age - .67 * cut(.71, 3.4, age));
            double gain = JadeVfxFrame.smooth(0, .39, age) * cut(.6, 2.8 + rand(i + 2236) * 2.1, age);
            if ((i & 2) != 0) gain *= detail;
            if (gain <= .001) continue;
            Vec3 head = spark(a, v, speed, age);
            writer.stroke(spark(a, v, speed, tail), head, .023, i % 2 == 1 ? MINT : LEAF, gain * .69, 1);
            writer.fleck(head, .012 + rand(2733 + i) * .014, IVORY, gain * .84);
        }
    }

    private static Vec3 spark(double a, double v, double speed, double age) {
        double d = .13 + age * speed / (1 + .32 * age);
        return pos(12 + d * v - .034 * age * age, d * Math.sqrt(1 - v * v), a);
    }

    // 原稿 426–438：出生时取一次世界坐标，之后只沿各自的抛物线运动。
    private static void contact(Writer writer, JadeVfxFrame frame, ThreatVisualEntity entity) {
        double age = frame.age() + frame.exit();
        for (int i = 0; i < 57; i++) {
            double span = 4.1 + rand(i + 789) * 4.6;
            double elapsed = fract(rand(1304 + i) + age / span) * span;
            int born = (int)Math.floor(age - elapsed);
            if (born < 0 || born >= entity.jadeActiveTicks()) continue;
            Vec3 floor = entity.jadeGround().at(born);
            if (floor == null) continue;
            Vec3 at = floor.subtract(frame.foot()).add(0, .045, 0);
            double a = i * 2.4 + rand(i + 675), r = .048 + .113 * elapsed * (.34 + rand(i + 261));
            double h = (.09 + .19 * rand(i + 175)) * elapsed * (1 - elapsed / span);
            Vec3 head = at.add(pos(h, r, a));
            double alpha = cut(.12, .99, elapsed / span) * (.44 + .67 * rand(i + 536));
            writer.fleck(head, .013 + .024 * rand(i + 12), i % 2 == 1 ? LEAF : MINT, alpha);
            if (i % 3 == 0 && elapsed < 3) writer.stroke(at.add(pos(h * .67, r * .61, a)), head, .023, IVORY, alpha * .73, 1);
        }
    }

    private static void strike(Writer writer, JadeVfxFrame frame, Vec3 at) {
        for (int i = 0; i < 42; i++) {
            double age = frame.contact() + .14 - rand(317 + i) * .7;
            if (age < 0) continue;
            double q = age / (1 + age * .22), a = i * 2.4 + rand(371 + i);
            double r = .14 + q * (.17 + .36 * rand(115 + i));
            double h = (.69 * rand(372 + i) - .39) * q - .054 * age * age;
            Vec3 head = at.add(pos(h, r, a));
            double k = (.67 + .44 * frame.power()) * cut(.43, 4.8, age);
            if (i % 3 != 0) writer.stroke(at.add(pos(h + .063 * age, r * .68, a)), head,
                    .016 + .026 * rand(633 + i), i % 2 == 1 ? MINT : LEAF, k, 1);
            else writer.fleck(head, .03, IVORY, k);
        }
    }

    private static void collar(Writer writer, JadeVfxFrame frame) {
        double t = frame.time(), e = frame.exit(), top = cut(0, 1.34, e);
        if (top <= 0) return;
        boolean live = !frame.warning() && !frame.fading();
        double strength = top * (live ? 1 + .21 * frame.impact() : .18 + .21 * frame.charge());
        // 三道亮弧从光核外围向下收束入柱，保留原有光核轮廓。
        for (int i = 0; i < 3; i++) {
            for (int k = 0; k < 28; k++) {
                double u = k / 28D;
                Vec3 a = arc(i, u, t, live), b = arc(i, u + .054, t, live);
                double gain = strength * Math.sin(u * Math.PI) * (.58 + .31 * Math.cos(8 * u - t * .65));
                writer.stroke(a, b, .049, LEAF, gain * .38, 0);
                writer.stroke(a, b, .014, MINT, gain * .82, 0);
            }
        }
        for (int i = 0; i < 32; i++) {
            double f = fract(rand(593 + i) + frame.source() * .034) + e * .034;
            if (f >= 1) continue;
            double a = i * 2.4 + t * .047;
            writer.fleck(pos(12.04 + .46 * Math.sin(a * 2) * (1 - f), .89 * (1 - f) + .11, a),
                    .012 + .026 * f, MINT, strength * Math.sin(f * Math.PI) * .75);
        }
    }

    private static Vec3 arc(int i, double u, double t, boolean live) {
        double a = i * TAU / 3 + t * .113 + u * 2.34;
        double r = (live ? .42 : .27) * (.87 + .08 * Math.sin(t * .4 + 4 * u)) * cut(.49, 1, u);
        return pos(12.28 - 1.02 * u * u, r, a);
    }

    private static Vec3 pos(double h, double r, double a) { return new Vec3(r * Math.cos(a), h, r * Math.sin(a)); }
    private static double fract(double x) { return x - Math.floor(x); }
    private static double cut(double low, double high, double x) { return 1 - JadeVfxFrame.smooth(low, high, x); }

    // 匹配原稿 Math.imul 和无符号右移的 32 位散列，同编号样本沿固定轨迹运动。
    private static double rand(int n) {
        int v = (n + 68123) * 0x85ebca6b;
        v = (v ^ (v >>> 16)) * 0x7feb352d;
        v = (v ^ (v >>> 15)) * 0x846ca68b;
        return Integer.toUnsignedLong(v ^ (v >>> 16)) / 4294967296D;
    }

    private record Writer(BufferBuilder buffer, Matrix4f worldToView, Vec3 local, float opacity, double minWidth) {
        void fleck(Vec3 at, double width, int tone, double gain) {
            stroke(at, at, width * 3.35, tone, gain * .17, 3);
            stroke(at, at, width, tone, gain, 2);
        }

        private Vector3f view(Vec3 p) {
            return worldToView.transformPosition(new Vector3f((float)(p.x + local.x), (float)(p.y + local.y), (float)(p.z + local.z)));
        }

        void stroke(Vec3 a, Vec3 b, double width, int tone, double gain, int kind) {
            if (gain * opacity <= .001) return;
            Vector3f p = view(a), q = view(b);
            if (Math.max(-p.z, -q.z) < NEAR) return;
            if (-p.z < NEAR) p.lerp(q, (float)((-NEAR - p.z) / (q.z - p.z)));
            if (-q.z < NEAR) q.lerp(p, (float)((-NEAR - q.z) / (p.z - q.z)));
            double dx = q.x / -q.z - p.x / -p.z, dy = q.y / -q.z - p.y / -p.z;
            double len = Math.hypot(dx, dy);
            if (len < 1.e-6) { dx = 1; dy = 0; } else { dx /= len; dy /= len; }
            vertex(p, 0, -1, dx, dy, width, tone, gain, kind);
            vertex(q, 1, -1, dx, dy, width, tone, gain, kind);
            vertex(q, 1,  1, dx, dy, width, tone, gain, kind);
            vertex(p, 0,  1, dx, dy, width, tone, gain, kind);
            count++;
        }

        private void vertex(Vector3f p, int u, int side, double dx, double dy, double w, int tone, double gain, int kind) {
            double depth = -p.z;
            double radius = Math.max(Math.min(w, 2 * depth), minWidth * depth);
            double end = (2 * u - 1) * .72;
            double nearDimming = 1 - .15 * (.12 + .54 * cut(.20, 2.5, depth));
            // UV.y 的整数段编码笔触类型，小数段编码横截面位置。透明度通道保留两倍动态范围。
            buffer.vertex(p.x + radius * (-dy * side + dx * end), p.y + radius * (dx * side + dy * end), p.z)
                    .uv(u, kind + (side > 0 ? .75F : .25F))
                    .color(((tone >> 16) & 255) / 255F, ((tone >> 8) & 255) / 255F, (tone & 255) / 255F,
                            (float)Math.min(1, gain * opacity * nearDimming * .5)).endVertex();
        }
    }
}
