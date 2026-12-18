package com.summy.threat.legendary;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 翠玉之光的有限范围环境受光；仅画在可见的不透明整格表面，不改世界照明。 */
@Mod.EventBusSubscriber(modid = SummyThreat.MOD_ID, value = Dist.CLIENT)
public final class JadeSurfaceLight {
	private static final int MAX_LIGHTS = 8;
	private static final int SEARCH_RADIUS = 4;
	private static final int FACE_SAMPLES = 3;
	private static final int RESAMPLES_PER_FRAME = 2;
	private static final double TOP = ThreatVisualEntity.JADE_BEAM_HEIGHT;
	private static final double LIGHT_RADIUS = SEARCH_RADIUS + 0.5D;
	private static final long RESAMPLE_TICKS = 4L;
	private static final double MOVE_THRESHOLD_SQR = 0.25D;
	static final float MAX_ALPHA = 0.92F;
	private static final Map<UUID, CachedLight> CACHE = new HashMap<>();
	private static final MultiBufferSource.BufferSource BUFFERS =
			MultiBufferSource.immediate(new BufferBuilder(32768));
	private static net.minecraft.client.multiplayer.ClientLevel lastLevel;
	private static long devRenderStages;
	private static int devVisibleLights;
	private static int devCachedPatches;
	private static String devSkipReason = "尚未渲染";

	// 与 SR 一样仅避开阴影通道，安装 Oculus 或启用光影均不应抹掉战斗提示。
	private static final java.util.function.BooleanSupplier SHADOW = shadowPass();

	private static java.util.function.BooleanSupplier shadowPass() {
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object instance = api.getMethod("getInstance").invoke(null);
			var shadow = api.getMethod("isRenderingShadowPass");
			return () -> {
				try { return (boolean) shadow.invoke(instance); }
				catch (ReflectiveOperationException | LinkageError ignored) { return false; }
			};
		} catch (ReflectiveOperationException | LinkageError ignored) {
			return () -> false;
		}
	}

	private static boolean isBeam(ThreatVisualEntity visual) {
		return visual.category() == ThreatVisualEntity.LEGENDARY && visual.role() == ThreatVisualEntity.BEAM
				&& LegendaryActionId.JADE_LIGHT.id().equals(visual.visualId());
	}

	@SubscribeEvent
	public static void newFrame(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
		if (event.phase == net.minecraftforge.event.TickEvent.Phase.START) JadeVfxRenderer.beginFrame();
	}

	private JadeSurfaceLight() { }

	@SubscribeEvent
	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
			Minecraft client = Minecraft.getInstance();
			if (client.level == null || SHADOW.getAsBoolean()) return;
			Vec3 eye = event.getCamera().getPosition();
			for (var entity : client.level.entitiesForRendering()) {
				if (entity instanceof ThreatVisualEntity visual && isBeam(visual) && visual.shouldRender(eye.x, eye.y, eye.z)) {
					JadeVfxRenderer.captureDepth(client);
					break;
				}
			}
			return;
		}
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || SHADOW.getAsBoolean()) return;
		boolean devcheck = Boolean.getBoolean("summy_threat.jadevfxcheck");
		if (devcheck) devRenderStages++;
		Minecraft minecraft = Minecraft.getInstance();
		var level = minecraft.level;
		if (level == null || minecraft.player == null) {
			if (devcheck) {
				devSkipReason = level == null ? "无世界" : minecraft.player == null ? "无玩家" : "界面打开";
				devVisibleLights = 0;
				devCachedPatches = 0;
			}
			CACHE.clear();
			lastLevel = null;
			return;
		}
		if (lastLevel != level) {
			CACHE.clear();
			lastLevel = level;
		}

		Vec3 camera = event.getCamera().getPosition();
		long gameTime = level.getGameTime();
		List<ThreatVisualEntity> visible = new ArrayList<>();
		for (var entity : level.entitiesForRendering()) {
			if (entity instanceof ThreatVisualEntity visual && isBeam(visual)
					&& visual.opacity(event.getPartialTick()) > 0.0F
					&& visual.shouldRender(camera.x, camera.y, camera.z)) {
				visible.add(visual);
			}
		}
		if (devcheck) {
			devSkipReason = "正常";
			devVisibleLights = visible.size();
		}
		visible.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(camera.x, camera.y, camera.z)));
		if (visible.size() > MAX_LIGHTS) visible = visible.subList(0, MAX_LIGHTS);
		Set<UUID> retained = new HashSet<>();
		for (ThreatVisualEntity entity : visible) retained.add(entity.getUUID());
		CACHE.keySet().retainAll(retained);
		String layer = JadeVfxRenderer.layer();
		if (visible.isEmpty()) {
			if (devcheck) devCachedPatches = 0;
			JadeVfxRenderer.resetDevState();
			return;
		}
		// Forge 47.4.23 的 AFTER_LEVEL 事件传入投影栈，而不是 LevelRenderer 的观察栈。
		// 还原 GameRenderer 本帧发布的视图旋转（含滚转）。世界坐标只减一次相机位置，
		// 三层都在观察空间操作；只有最终投影及深度反算使用 event.getProjectionMatrix()。
		Matrix4f worldToView = new Matrix4f().set(new Matrix3f(RenderSystem.getInverseViewRotationMatrix()).invert());
		boolean axis = "combined".equals(layer) || "axis-light".equals(layer);
		boolean orb = "combined".equals(layer) || "orb-light".equals(layer);
		if (axis || orb) {
			var frames = new ArrayList<LightFrame>();
			for (ThreatVisualEntity entity : visible) {
				frames.add(new LightFrame(entity.getUUID(), JadeVfxFrame.of(entity, event.getPartialTick())));
			}
			// 每帧最多重采两个光场，优先更新最旧者；移动超限时停用过期的遮挡结果。
			frames.sort(Comparator.comparingLong(item -> CACHE.containsKey(item.id)
					? CACHE.get(item.id).sampledAt : Long.MIN_VALUE));
			int resamples = 0;
			RenderType renderType = RenderType.lightning();
			VertexConsumer vertices = BUFFERS.getBuffer(renderType);
			for (LightFrame item : frames) {
				JadeVfxFrame frame = item.frame;
				CachedLight light = CACHE.get(item.id);
				if ((light == null || light.shouldResample(frame.foot(), gameTime)) && resamples < RESAMPLES_PER_FRAME) {
					light = new CachedLight(frame.foot(), gameTime, sample(level, frame.foot()));
					CACHE.put(item.id, light);
					resamples++;
				}
				if (light == null || light.origin.distanceToSqr(frame.foot()) >= MOVE_THRESHOLD_SQR) continue;
				for (Patch patch : light.patches) drawPatch(vertices, worldToView, camera, frame, patch, axis, orb);
			}
			BUFFERS.endBatch(renderType);
		}
		// 面片受光、解析光场和独立几何共享同一相机视图。
		JadeVfxRenderer.render(visible, event, worldToView);
		if (devcheck) devCachedPatches = cachedPatchCountForDevcheck();
	}

	static float attenuation(double distance, double cosine) {
		float distanceFade = (float) Math.max(0.0D, 1.0D - distance / LIGHT_RADIUS);
		float incidence = (float) Math.max(0.0D, Math.min(1.0D, cosine));
		return MAX_ALPHA * distanceFade * distanceFade * (float) Math.sqrt(incidence);
	}

	/** 返回当前测试场中受光缓存的面片数量。 */
	public static int cachedPatchCountForDevcheck() {
		return CACHE.values().stream().mapToInt(light -> light.patches.size()).sum();
	}

	/** 返回静默测试记录的渲染阶段与受光状态。 */
	public static String devcheckState() {
		return "stage=" + devRenderStages + " visible=" + devVisibleLights
				+ " patches=" + devCachedPatches + " skip=" + devSkipReason + " renderer={" + JadeVfxRenderer.devcheckState() + "}";
	}

	// 取表面样点到有限柱轴的最近点，顶部球光独立做遮挡判断。
	static Vec3 axisSource(Vec3 foot, Vec3 surface) {
		return foot.add(0, net.minecraft.util.Mth.clamp(surface.y - foot.y, .44D, TOP - .02D), 0);
	}

	static Vec3 orbSource(Vec3 foot) { return foot.add(0, TOP, 0); }

	private static List<Patch> sample(Level level, Vec3 foot) {
		List<Patch> patches = new ArrayList<>();
		BlockPos center = BlockPos.containing(foot);
		Vec3 orb = orbSource(foot);
		int range = (int) Math.ceil(LIGHT_RADIUS + 1);
		double roughRadiusSqr = (LIGHT_RADIUS + .9) * (LIGHT_RADIUS + .9);
		for (int x = -range; x <= range; x++) {
			for (int z = -range; z <= range; z++) {
				for (int y = -range; y <= TOP + range; y++) {
					BlockPos pos = center.offset(x, y, z);
					Vec3 cube = Vec3.atCenterOf(pos);
					if (cube.distanceToSqr(axisSource(foot, cube)) > roughRadiusSqr
							|| !level.getBlockState(pos).isSolidRender(level, pos)) continue;
					for (Direction side : Direction.values()) {
						BlockPos neighbor = pos.relative(side);
						if (level.getBlockState(neighbor).isSolidRender(level, neighbor)) continue;
						Vec3 normal = Vec3.atLowerCornerOf(side.getNormal());
						Vec3 face = cube.add(normal.scale(.508));
						Vec3 reference = side.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
						Vec3 right = reference.cross(normal).scale(1D / FACE_SAMPLES);
						Vec3 up = normal.cross(right);
						Vec3 corner = face.subtract(right.add(up).scale(FACE_SAMPLES * .5));
						for (int row = 0; row < FACE_SAMPLES; row++) {
							for (int col = 0; col < FACE_SAMPLES; col++) {
								Vec3 a = corner.add(right.scale(col)).add(up.scale(row));
								Vec3 sample = a.add(right.add(up).scale(.5));
								boolean axisVisible = illuminated(level, axisSource(foot, sample), sample, normal);
								boolean orbVisible = illuminated(level, orb, sample, normal);
								if (axisVisible || orbVisible) patches.add(new Patch(a, a.add(right), a.add(right).add(up),
										a.add(up), normal, axisVisible, orbVisible));
							}
						}
					}
				}
			}
		}
		return List.copyOf(patches);
	}

	private static boolean illuminated(Level level, Vec3 source, Vec3 surface, Vec3 normal) {
		Vec3 toward = source.subtract(surface);
		if (toward.lengthSqr() >= LIGHT_RADIUS * LIGHT_RADIUS || toward.dot(normal) <= 0) return false;
		Vec3 start = source.subtract(toward.normalize().scale(.03));
		return level.clip(new ClipContext(start, surface, ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, null)).getType() == HitResult.Type.MISS;
	}

	private static void drawPatch(VertexConsumer vertices, Matrix4f pose, Vec3 camera, JadeVfxFrame frame,
			Patch patch, boolean axis, boolean orb) {
		axis &= patch.axisVisible;
		orb &= patch.orbVisible;
		if (!axis && !orb) return;
		drawVertex(vertices, pose, camera, frame, patch.a, patch.normal, axis, orb);
		drawVertex(vertices, pose, camera, frame, patch.b, patch.normal, axis, orb);
		drawVertex(vertices, pose, camera, frame, patch.c, patch.normal, axis, orb);
		drawVertex(vertices, pose, camera, frame, patch.d, patch.normal, axis, orb);
	}

	static float sourceAt(Vec3 source, Vec3 world, Vec3 normal) {
		Vec3 delta = source.subtract(world);
		return attenuation(delta.length(), delta.normalize().dot(normal));
	}

	private static void drawVertex(VertexConsumer vertices, Matrix4f pose, Vec3 camera, JadeVfxFrame frame,
			Vec3 world, Vec3 normal, boolean axis, boolean orb) {
		Vec3 foot = frame.foot(), axisPoint = axisSource(foot, world);
		double release = JadeVfxFrame.releaseAt(axisPoint.y - foot.y);
		float axisLight = axis ? sourceAt(axisPoint, world, normal) * .90F
				* (1F - JadeVfxFrame.smooth(release, release + 2.6, frame.exit())) : 0F;
		float orbLight = orb ? sourceAt(orbSource(foot), world, normal) * .60F
				* (1F - JadeVfxFrame.smooth(.21, 2.15, frame.exit())) : 0F;
		float hue = orbLight / Math.max(.001F, axisLight + orbLight);
		float alpha = Math.min(1F, (axisLight + orbLight) * frame.opacity() * frame.surfaceEnergy());
		vertices.vertex(pose, (float)(world.x - camera.x), (float)(world.y - camera.y), (float)(world.z - camera.z))
				.color(.29F + .12F * hue, 1F, .45F + .25F * hue, alpha).endVertex();
	}

	private static final class CachedLight {
		private final Vec3 origin;
		private final long sampledAt;
		private final List<Patch> patches;

		private CachedLight(Vec3 origin, long sampledAt, List<Patch> patches) {
			this.origin = origin;
			this.sampledAt = sampledAt;
			this.patches = patches;
		}

		private boolean shouldResample(Vec3 current, long now) {
			return now - sampledAt >= RESAMPLE_TICKS || origin.distanceToSqr(current) >= MOVE_THRESHOLD_SQR;
		}
	}

	private record Patch(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, boolean axisVisible, boolean orbVisible) { }
	private record LightFrame(UUID id, JadeVfxFrame frame) { }
}
