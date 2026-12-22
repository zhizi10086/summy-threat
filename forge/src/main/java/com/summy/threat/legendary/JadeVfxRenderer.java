package com.summy.threat.legendary;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.summy.threat.SummyThreat;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.renderer.ShaderInstance;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.List;

/** 翠玉之光的屏幕空间渲染器：按 HTML 光场公式着色，并用复制的场景深度裁切。 */
final class JadeVfxRenderer {
	private static final float BEAM_HEIGHT = ThreatVisualEntity.JADE_BEAM_HEIGHT;
	private static ShaderInstance shader;
	private static TextureTarget depthCopy;
	private static int devLastDraws, devCopies;
	private static float devArea;
	private static final boolean CHECK = Boolean.getBoolean("summy_threat.jadevfxcheck");
	private static Vector3f devLockView;
	private static String devSkip = "尚未渲染";

	private JadeVfxRenderer() { }

	static void registerShader(RegisterShadersEvent event) throws IOException {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath(SummyThreat.MOD_ID, "jade_vfx");
		event.registerShader(new ShaderInstance(event.getResourceProvider(), id,
				DefaultVertexFormat.POSITION), value -> shader = value);
		JadeVfxStrokes.registerShader(event);
		ControlRenderer.register(event);
		RayRenderer.register(event);
		FieldRenderer.register(event);
		GroundRenderer.register(event);
		ArcRenderer.register(event);
	}

	// 在粒子之后复制世界深度，Oculus 合成后主目标的深度可能已经不是世界深度。
	private static net.minecraft.client.multiplayer.ClientLevel capturedLevel;
	private static boolean fromParticles;

	static void beginFrame() {
		capturedLevel = null;
		if (CHECK) {
			devLockView = null;
			devCopies = 0;
			devArea = 0;
			fromParticles = false;
		}
	}

	static void captureDepth(Minecraft client) {
		RenderTarget scene = client.getMainRenderTarget();
		int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
		int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
		int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		try {
			ensureDepthCopy(scene);
			depthCopy.copyDepthFrom(scene);
			if (CHECK) devCopies++;
			capturedLevel = client.level;
		} finally {
			GlStateManager._bindTexture(texture);
			GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
			GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
		}
	}

	static TextureTarget frameDepth(Minecraft client) {
		var scene = client.getMainRenderTarget();
		if (capturedLevel != client.level || depthCopy == null || depthCopy.width != scene.width
				|| depthCopy.height != scene.height) captureDepth(client);
		return depthCopy;
	}

	/** 只把当前帧的深度副本用于解析光场及笔触，绝不回写世界深度。 */
	static void render(List<JadeVfxView> entities, RenderLevelStageEvent event, Matrix4f worldToView) {
		if (shader == null || entities.isEmpty() || "off".equals(layer()) || layer().endsWith("-light")) {
			devLastDraws = 0;
			devSkip = shader == null ? "shader-null" : "masked-or-no-visible-entities";
			JadeVfxStrokes.resetCount();
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget scene = minecraft.getMainRenderTarget();
		fromParticles = capturedLevel == minecraft.level && depthCopy != null
				&& depthCopy.width == scene.width && depthCopy.height == scene.height;
		if (!fromParticles) captureDepth(minecraft);
		capturedLevel = null;
		scene.bindWrite(true);

		var camera = event.getCamera();
		Vec3 cameraPosition = camera.getPosition();
		Vector3f upView = worldToView.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
		devLastDraws = 0;
		devSkip = "none";
		Matrix4f inverseProjection = new Matrix4f(event.getProjectionMatrix()).invert();
		float pixelWorldScale = 2.0F / Math.max(1.0F,
				Math.abs(event.getProjectionMatrix().m11()) * scene.height);
		String layer = layer();
		boolean full = "combined".equals(layer) || "no-surface".equals(layer);
		float showBeam = full || "beam".equals(layer) ? 1F : 0F;
		float showOrb = full || "orb".equals(layer) ? 1F : 0F;
		boolean ground = full || "ground".equals(layer);

		ShaderInstance previousShader = RenderSystem.getShader();
		try {
			RenderSystem.disableDepthTest();
			RenderSystem.depthMask(false);
			RenderSystem.disableCull();
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
			RenderSystem.setShader(() -> shader);
			VfxBackdrop.bind(shader);
			shader.setSampler("DepthSampler", depthCopy.getDepthTextureId());
			setMatrix("InvProjMat", inverseProjection);
			setVector2("ScreenSize", scene.width, scene.height);
			setFloat("PixelWorldScale", pixelWorldScale);
			setFloat("BeamHeight", BEAM_HEIGHT);
			setVector3("UpView", upView);
			setVector3("EastView", worldToView.transformDirection(new Vector3f(1, 0, 0)).normalize());
			setFloat("ShowGround", ground ? 1F : 0F);
			setFloat("ShowBeam", showBeam);
			setFloat("ShowOrb", showOrb);

			for (JadeVfxView item : entities) {
				if (showBeam == 0F && showOrb == 0F && !ground) break;
				var bounds = item.field();
				if (!bounds.visible()) continue;
				ThreatVisualEntity entity = item.entity();
				JadeVfxFrame frame = item.frame();
				Vec3 local = frame.foot().subtract(cameraPosition);
				Vector3f footView = worldToView.transformPosition(new Vector3f((float) local.x, (float) local.y, (float) local.z));
				setVector3("FootView", footView);
				if (ground) {
					Vec3 target = item.target();
					Vec3 delta = target.subtract(frame.foot());
					Vector3f targetDelta = delta.toVector3f();
					setVector3("TargetDelta", targetDelta);
					// 自检直接还原本帧着色器的青圈中心，与生物渲染前的模型矩阵独立比对。
					if (CHECK) devLockView = worldToView.transformDirection(new Vector3f(targetDelta)).add(footView);
					setVector2("GroundY", floorY(entity, target, frame.foot()), floorY(entity, frame.foot(), frame.foot()));
					boolean first = item.first();
					setFloat("Front", first ? 1F : 0F);
					setFloat("Lateral", first ? -worldToView.transformDirection(targetDelta).x : 0F);
					setFloat("Pulse", JadeVfxFrame.pulse(frame.contact()));
				}
				setFloat("Time", frame.time());
				setFloat("Opacity", frame.opacity());
				setFloat("Impact", frame.impact());
				setFloat("Progress", frame.charge());
				setFloat("Pre", frame.pre());
				setFloat("Fire", frame.fire());
				setFloat("Guard", frame.guard(cameraPosition));
				setFloat("Warning", frame.warning() ? 1F : 0F);
				setFloat("Fading", frame.fading() ? 1F : 0F);
				setFloat("FadeElapsed", frame.exit());
				BufferBuilder quad = Tesselator.getInstance().getBuilder();
				quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
				// 只缩小覆盖区域。片元仍用整屏 gl_FragCoord，保留原有视线、深度和笔宽。
				quad.vertex(bounds.left(), bounds.bottom(), 0).endVertex();
				quad.vertex(bounds.right(), bounds.bottom(), 0).endVertex();
				quad.vertex(bounds.right(), bounds.top(), 0).endVertex();
				quad.vertex(bounds.left(), bounds.top(), 0).endVertex();
				if (CHECK) devArea += bounds.fraction();
				BufferUploader.drawWithShader(quad.end());
				devLastDraws++;
			}
		} finally {
			RenderSystem.setShader(() -> previousShader);
			RenderSystem.disableBlend();
			RenderSystem.defaultBlendFunc();
			RenderSystem.depthMask(true);
			RenderSystem.enableDepthTest();
			RenderSystem.enableCull();
			RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
			scene.bindWrite(true);
		}
		// 笔触依赖硬件深度测试。临时绑定场景颜色和私有深度，结束立即复原。
		depthCopy.bindWrite(false);
		try {
			GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
					GL11.GL_TEXTURE_2D, scene.getColorTextureId(), 0);
			JadeVfxStrokes.render(entities, event, worldToView, scene.height, layer);
		} finally {
			depthCopy.bindWrite(false);
			GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
					GL11.GL_TEXTURE_2D, depthCopy.getColorTextureId(), 0);
			scene.bindWrite(true);
		}
	}

	private static float floorY(ThreatVisualEntity entity, Vec3 anchor, Vec3 foot) {
		Vec3 floor = JadeGroundTrail.surface(entity.level(), anchor);
		return floor == null ? -1.0e6F : (float)(floor.y - foot.y);
	}

	static void resetDevState() {
		devLastDraws = 0;
		devSkip = "no-visible-entities";
		JadeVfxStrokes.resetCount();
	}

	static String layer() {
		return Boolean.getBoolean("summy_threat.jadevfxcheck")
				? System.getProperty("summy_threat.jadevfxLayer", "combined") : "combined";
	}

	static String devcheckState() {
		return "shader=" + (shader != null) + " depthCopy="
				+ (depthCopy == null ? "none" : depthCopy.width + "x" + depthCopy.height)
				+ (devLockView == null ? "" : " lockView=" + devLockView.x + "," + devLockView.y + "," + devLockView.z)
				+ " copies=" + devCopies + " screens=" + devArea
				+ " depthStage=" + (devCopies == 0 ? "none" : fromParticles ? "particles" : "level") + " draws=" + devLastDraws + " " + JadeVfxStrokes.devcheckState() + " skip=" + devSkip;
	}
	private static void ensureDepthCopy(RenderTarget scene) {
		if (depthCopy == null || depthCopy.isStencilEnabled() != scene.isStencilEnabled()) {
			if (depthCopy != null) depthCopy.destroyBuffers();
			depthCopy = new TextureTarget(scene.width, scene.height, true, Minecraft.ON_OSX);
			if (scene.isStencilEnabled()) depthCopy.enableStencil();
		} else if (depthCopy.width != scene.width || depthCopy.height != scene.height) {
			depthCopy.resize(scene.width, scene.height, Minecraft.ON_OSX);
		}
	}

	private static void setFloat(String name, float value) {
		var uniform = shader.getUniform(name);
		if (uniform != null) uniform.set(value);
	}

	private static void setVector2(String name, float x, float y) {
		var uniform = shader.getUniform(name);
		if (uniform != null) uniform.set(x, y);
	}

	private static void setVector3(String name, Vector3f value) {
		var uniform = shader.getUniform(name);
		if (uniform != null) uniform.set(value.x, value.y, value.z);
	}

	private static void setMatrix(String name, Matrix4f value) {
		var uniform = shader.getUniform(name);
		if (uniform != null) uniform.set(value);
	}
}