package com.summy.threat.legendary;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 把结构的世界包围盒投到本帧屏幕。范围包含光晕、笔宽等外扩，不能只传施法者中心。 */
final class VfxViewport {
    private final Vec3 eye;
    private final double rayStretch;
    private final Matrix4f clip;
    private final float marginX, marginY;
    private final Vector4f corner = new Vector4f();

    VfxViewport(Vec3 eye, Matrix4f rotation, Matrix4f projection, int width, int height) {
        this.eye = eye;
        clip = new Matrix4f(projection).mul(rotation);
        // 十字芒按射线垂距的视图 xy 分量绘制。广角边缘的三维包围半径要按 1/|ray.z| 放大。
        Matrix4f inverse = new Matrix4f(projection).invert();
        double stretch = 1;
        for (int i = 0; i < 4; i++) {
            corner.set((i & 1) == 0 ? 1 : -1, (i & 2) == 0 ? 1 : -1, 1, 1);
            inverse.transform(corner);
            stretch = Math.max(stretch, Math.sqrt(corner.x * corner.x + corner.y * corner.y + corner.z * corner.z) / Math.abs(corner.z));
        }
        rayStretch = stretch;
        // 给导数、笔触的像素下限和取整留四像素。观察晃动会使几何和从眼点发出的射线有平移差。
        marginX = 8F / Math.max(1, width);
        marginY = 8F / Math.max(1, height);
    }

    double radialExtent(double radius) { return radius * rayStretch; }

    Rect box(Vec3 center, double x, double y, double z) {
        double dx = center.x - eye.x, dy = center.y - eye.y, dz = center.z - eye.z;
        float left = 1, bottom = 1, right = -1, top = -1;
        if (!Double.isFinite(x + y + z) || Math.abs(clip.m33()) > .00001F) return Rect.FULL;
        int behind = 0;
        // 先在齐次空间看八角是否全在同一侧之外。侧后方的长条可能跨眼平面，但完全不入画。
        int outside = 15;
        for (int i = 0; i < 8; i++) {
            corner.set((float)(dx + ((i & 1) == 0 ? x : -x)), (float)(dy + ((i & 2) == 0 ? y : -y)),
                    (float)(dz + ((i & 4) == 0 ? z : -z)), 1F);
            clip.transform(corner);
            if (!Float.isFinite(corner.x + corner.y + corner.w)) return Rect.FULL;
            float edgeX = corner.w + marginX * Math.abs(corner.w) + Math.abs(clip.m30());
            float edgeY = corner.w + marginY * Math.abs(corner.w) + Math.abs(clip.m31());
            outside &= (corner.x < -edgeX ? 1 : 0) | (corner.x > edgeX ? 2 : 0)
                    | (corner.y < -edgeY ? 4 : 0) | (corner.y > edgeY ? 8 : 0);
            if (corner.w <= 0) { behind++; continue; }
            // 同时包住几何投影和去掉投影平移的方向投影，覆盖手持视角晃动。
            float padX = marginX + Math.abs(clip.m30()) / corner.w;
            float padY = marginY + Math.abs(clip.m31()) / corner.w;
            float u = corner.x / corner.w, v = corner.y / corner.w;
            left = Math.min(left, u - padX);
            right = Math.max(right, u + padX);
            bottom = Math.min(bottom, v - padY);
            top = Math.max(top, v + padY);
        }
        if (behind == 8 || outside != 0) return Rect.EMPTY;
        // 穿过眼平面时只投影前方顶点会误切近景，宁可保留整屏。
        if (behind > 0) return Rect.FULL;
        if (left >= right || bottom >= top) return Rect.EMPTY;
        return new Rect(Math.max(-1, left), Math.max(-1, bottom), Math.min(1, right), Math.min(1, top));
    }

    /** 标准化设备坐标，直接供使用 gl_FragCoord 的解析光场提交四边形。 */
    record Rect(float left, float bottom, float right, float top) {
        static final Rect FULL = new Rect(-1, -1, 1, 1);
        static final Rect EMPTY = new Rect(0, 0, 0, 0);
        boolean visible() { return right > left && top > bottom; }
        float fraction() { return (right - left) * (top - bottom) * .25F; }
        Rect union(Rect other) {
            if (!visible()) return other;
            if (!other.visible()) return this;
            return new Rect(Math.min(left, other.left), Math.min(bottom, other.bottom),
                    Math.max(right, other.right), Math.max(top, other.top));
        }
    }
}
